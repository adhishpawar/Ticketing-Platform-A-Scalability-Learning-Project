// Stage 1 baseline workload (docs/02-stage-1-plan.md §10). All values are ASSUMPTIONS.
//
// Closed model: 50 virtual users; each loops "think ~Exp(mean 10 s), then send one action".
// Throughput is an outcome, not a setting. Prediction: X = N / (Z + R) ~ 50 / 10.1 ~ 4.95 req/s.
//
// Scenarios: "warmup" (ramp 0->50 VUs over 1 min, hold 1 min; excluded from results) and
// "steady" (50 VUs for 10 min, analysed). k6 tags every metric with its scenario.
//
// Randomness comes from a seeded PRNG per VU, so each VU's sequence of actions and think times
// is the same on every run.

import http from 'k6/http';
import { check, sleep } from 'k6';
import crypto from 'k6/crypto';
import exec from 'k6/execution';
import { Counter } from 'k6/metrics';

const BASE_URL = __ENV.BASE_URL || 'http://app:8080';
const SEED_BOOKINGS = parseInt(__ENV.SEED_BOOKINGS || '0', 10);
const VUS = parseInt(__ENV.VUS || '50', 10);
const MEAN_THINK_SECONDS = 10;
// Phase lengths in seconds. Defaults are the baseline; a smoke run overrides them.
const RAMP_S = parseInt(__ENV.RAMP_S || '60', 10);
const HOLD_S = parseInt(__ENV.HOLD_S || '60', 10);
const STEADY_S = parseInt(__ENV.STEADY_S || '600', 10);

const MIX = [
  { action: 'listEvents', weight: 60 },
  { action: 'viewEvent', weight: 30 },
  { action: 'book', weight: 8 },
  { action: 'viewBooking', weight: 2 },
];
const QUANTITY_WEIGHTS = [[1, 40], [2, 35], [3, 15], [4, 10]];

const ENDPOINTS = ['GET /api/events', 'GET /api/events/{id}', 'POST /api/events/{id}/bookings', 'GET /api/bookings/{reference}'];

const bookingConflicts = new Counter('booking_conflicts');

// No performance thresholds (plan §10): these "always true" thresholds only make k6 report the
// steady-scenario and per-endpoint sub-metrics in the summary.
const thresholds = {
  'http_reqs{scenario:steady}': ['count>=0'],
  'http_req_duration{scenario:steady}': ['max>=0'],
  'http_req_failed{scenario:steady}': ['rate>=0'],
  'checks{scenario:steady}': ['rate>=0'],
  'booking_conflicts{scenario:steady}': ['count>=0'],
  'iterations{scenario:steady}': ['count>=0'],
};
for (const name of ENDPOINTS) {
  thresholds[`http_req_duration{scenario:steady,name:${name}}`] = ['max>=0'];
  thresholds[`http_reqs{scenario:steady,name:${name}}`] = ['count>=0'];
}

export const options = {
  scenarios: {
    warmup: {
      executor: 'ramping-vus',
      startVUs: 0,
      stages: [{ duration: `${RAMP_S}s`, target: VUS }, { duration: `${HOLD_S}s`, target: VUS }],
      gracefulRampDown: '0s',
      gracefulStop: '0s',
    },
    steady: {
      executor: 'constant-vus',
      vus: VUS,
      duration: `${STEADY_S}s`,
      startTime: `${RAMP_S + HOLD_S}s`,
      gracefulStop: '30s',
    },
  },
  thresholds,
  summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max', 'count'],
  discardResponseBodies: false,
};

export function setup() {
  const ids = [];
  for (let page = 0; ; page++) {
    const res = http.get(`${BASE_URL}/api/events?page=${page}&size=100`, { tags: { name: 'setup' } });
    if (res.status !== 200) throw new Error(`setup: listing failed with ${res.status}`);
    const body = res.json();
    body.content.forEach((e) => ids.push(e.id));
    if (page + 1 >= body.page.totalPages) break;
  }
  if (ids.length === 0) throw new Error('setup: no upcoming events; was the dataset seeded?');
  // Stage 2: booking needs a tierId. The listing does not carry tier ids, so read each event once
  // here (setup requests are tagged "setup" and excluded from the analysis). Dataset A has one tier per event.
  const tierIds = {};
  for (const id of ids) {
    const res = http.get(`${BASE_URL}/api/events/${id}`, { tags: { name: 'setup' } });
    if (res.status !== 200) throw new Error(`setup: event ${id} failed with ${res.status}`);
    tierIds[id] = res.json().tiers[0].id;
  }
  if (SEED_BOOKINGS <= 0) throw new Error('setup: SEED_BOOKINGS must be set');
  return { eventIds: ids, tierIds };
}

// mulberry32: small deterministic PRNG.
function prng(seed) {
  let a = seed >>> 0;
  return () => {
    a = (a + 0x6d2b79f5) >>> 0;
    let t = a;
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

let random; // one generator per VU, created on its first iteration

function pickWeighted(items, weightOf) {
  const total = items.reduce((sum, item) => sum + weightOf(item), 0);
  let roll = random() * total;
  for (const item of items) {
    roll -= weightOf(item);
    if (roll < 0) return item;
  }
  return items[items.length - 1];
}

function pickInt(maxExclusive) {
  return Math.floor(random() * maxExclusive);
}

function seededReference(n) {
  return crypto.md5(`seed-${n}`, 'hex').substring(0, 10).toUpperCase();
}

const actions = {
  listEvents() {
    const page = random() < 0.7 ? 0 : 1 + pickInt(3);
    const res = http.get(`${BASE_URL}/api/events?page=${page}&size=20`, { tags: { name: 'GET /api/events' } });
    check(res, { 'list 200': (r) => r.status === 200 });
  },
  viewEvent(data) {
    const id = data.eventIds[pickInt(data.eventIds.length)];
    const res = http.get(`${BASE_URL}/api/events/${id}`, { tags: { name: 'GET /api/events/{id}' } });
    check(res, { 'event 200': (r) => r.status === 200 });
  },
  book(data) {
    const id = data.eventIds[pickInt(data.eventIds.length)];
    const quantity = pickWeighted(QUANTITY_WEIGHTS, (q) => q[1])[0];
    const payload = JSON.stringify({
      tierId: data.tierIds[id],
      customerName: `Load User ${exec.vu.idInTest}`,
      customerEmail: `load${exec.vu.idInTest}@example.com`,
      quantity,
    });
    const res = http.post(`${BASE_URL}/api/events/${id}/bookings`, payload, {
      headers: { 'Content-Type': 'application/json' },
      tags: { name: 'POST /api/events/{id}/bookings' },
      // 409 (sold out) is a business outcome, not a failed request; counted separately.
      responseCallback: http.expectedStatuses(201, 409),
    });
    if (res.status === 409) bookingConflicts.add(1);
    check(res, { 'book 201': (r) => r.status === 201 });
  },
  viewBooking() {
    const reference = seededReference(1 + pickInt(SEED_BOOKINGS));
    const res = http.get(`${BASE_URL}/api/bookings/${reference}`, { tags: { name: 'GET /api/bookings/{reference}' } });
    check(res, { 'booking 200': (r) => r.status === 200 });
  },
};

function think() {
  sleep(-Math.log(1 - random()) * MEAN_THINK_SECONDS);
}

// Each iteration is "think, then act". k6 reuses the same 50 VUs for the warm-up and steady
// scenarios (they do not overlap), and interrupts warm-up iterations mid-think; thinking first
// means every new iteration starts in the middle of an exponential (memoryless) think time, so
// no burst of simultaneous requests opens the steady phase.
export default function (data) {
  if (!random) random = prng(exec.vu.idInTest * 2654435761);
  think();
  const { action } = pickWeighted(MIX, (m) => m.weight);
  actions[action](data);
}

export function handleSummary(data) {
  return {
    '/results/k6-summary.json': JSON.stringify(data, null, 2),
    stdout: `k6 finished: ${data.metrics['http_reqs{scenario:steady}']?.values?.count ?? 0} steady-state requests\n`,
  };
}
