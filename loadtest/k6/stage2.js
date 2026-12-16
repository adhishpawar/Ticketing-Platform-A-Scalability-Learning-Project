// Stage 2 workload (docs/05-stage-2-plan.md §7.3). All values are ASSUMPTIONS.
//
// Closed model: VUS virtual users (default 50); each loops "think ~Exp(mean 10 s), then one action".
// Throughput is an outcome, not a setting: X = N / (Z + R).
//
// Scenarios: "warmup" (ramp 0->VUS over RAMP_S, hold HOLD_S; excluded from results) and
// "steady" (VUS for STEADY_S, analysed). A2 uses 60 s + 60 s + 600 s (same as Stage 1); the
// step-ladder runs use 30 s + 30 s + 300 s.
//
// Event, venue and tier ids come from /results/targets.json, written by the run script from the
// database before k6 starts (upcoming events with their tiers; all venues). Reading them in
// k6's init stage costs no requests, so nothing but the workload reaches the application.
//
// Randomness comes from a seeded PRNG per VU: the sequence of actions and think times is the
// same on every run.

import http from 'k6/http';
import { check, sleep } from 'k6';
import exec from 'k6/execution';
import { Counter } from 'k6/metrics';
import { SharedArray } from 'k6/data';
import encoding from 'k6/encoding';

const BASE_URL = __ENV.BASE_URL || 'http://app:8080';
const SEED_BOOKINGS = parseInt(__ENV.SEED_BOOKINGS || '0', 10);
// Seeded customers are customer1@example.com .. customer<CUSTOMERS>@example.com, one shared password;
// seeded booking n belongs to customer 1 + (n-1) % CUSTOMERS (seed-stage2.sql).
const CUSTOMERS = parseInt(__ENV.CUSTOMERS || '0', 10);
const PASSWORD = __ENV.LOADTEST_PASSWORD || '';
const VUS = parseInt(__ENV.VUS || '50', 10);
const MEAN_THINK_SECONDS = 10;
const RAMP_S = parseInt(__ENV.RAMP_S || '60', 10);
const HOLD_S = parseInt(__ENV.HOLD_S || '60', 10);
const STEADY_S = parseInt(__ENV.STEADY_S || '600', 10);

const MIX = [
  { action: 'listEvents', weight: 45 },
  { action: 'venuePage', weight: 15 },
  { action: 'viewEvent', weight: 30 },
  { action: 'book', weight: 8 },
  { action: 'viewBooking', weight: 2 },
];
const QUANTITY_WEIGHTS = [[1, 40], [2, 35], [3, 15], [4, 10]];
const REFERENCE_ALPHABET = '0123456789ABCDEFGHJKMNPQRSTVWXYZ';

const ENDPOINTS = [
  'GET /api/events',
  'GET /api/venues/{id}/events',
  'GET /api/events/{id}',
  'POST /api/events/{id}/bookings',
  'GET /api/bookings/{reference}',
];

// targets.json: { events: [{ id, tiers: [tierId, ...] }], venues: [venueId, ...] }.
// One SharedArray element per event / venue: k6 parses an element only when it is read, so reading
// one event costs a few bytes. (A single element holding everything would be re-parsed on every
// read, which cost each VU memory and CPU in the first version of this script.)
const events = new SharedArray('events', () => JSON.parse(open('/results/targets.json')).events);
const venues = new SharedArray('venues', () => JSON.parse(open('/results/targets.json')).venues);

const bookingConflicts = new Counter('booking_conflicts');

// No performance thresholds (plan §7.4 are detection criteria, applied when analysing): these
// "always true" thresholds only make k6 report the steady-scenario and per-endpoint sub-metrics.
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
  if (!events.length || !venues.length) throw new Error('setup: targets.json has no events or venues');
  if (SEED_BOOKINGS <= 0) throw new Error('setup: SEED_BOOKINGS must be set');
  if (CUSTOMERS <= 0 || !PASSWORD) throw new Error('setup: CUSTOMERS and LOADTEST_PASSWORD must be set');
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

// Dataset B reference of booking n: n in base 32, zero-padded to 10 characters (seed-stage2.sql).
function seededReference(n) {
  let reference = '';
  let rest = n;
  for (let i = 0; i < 10; i++) {
    reference = REFERENCE_ALPHABET[rest % 32] + reference;
    rest = Math.floor(rest / 32);
  }
  return reference;
}

// HTTP Basic header for seeded customer <id>. The server checks a BCrypt hash on every request.
function basicAuth(customerId) {
  return 'Basic ' + encoding.b64encode(`customer${customerId}@example.com:${PASSWORD}`);
}

function randomPage() {
  return random() < 0.7 ? 0 : 1 + pickInt(3);
}

const actions = {
  listEvents() {
    const res = http.get(`${BASE_URL}/api/events?page=${randomPage()}&size=20`, { tags: { name: 'GET /api/events' } });
    check(res, { 'list 200': (r) => r.status === 200 });
  },
  venuePage() {
    const venueId = venues[pickInt(venues.length)];
    const res = http.get(`${BASE_URL}/api/venues/${venueId}/events?page=${randomPage()}&size=20`,
      { tags: { name: 'GET /api/venues/{id}/events' } });
    check(res, { 'venue page 200': (r) => r.status === 200 });
  },
  viewEvent() {
    const id = events[pickInt(events.length)].id;
    const res = http.get(`${BASE_URL}/api/events/${id}`, { tags: { name: 'GET /api/events/{id}' } });
    check(res, { 'event 200': (r) => r.status === 200 });
  },
  book() {
    const event = events[pickInt(events.length)];
    const tierId = event.tiers[pickInt(event.tiers.length)];
    const quantity = pickWeighted(QUANTITY_WEIGHTS, (q) => q[1])[0];
    const payload = JSON.stringify({ tierId, quantity });
    const customerId = 1 + (exec.vu.idInTest - 1) % CUSTOMERS;   // each VU is one signed-in customer
    const res = http.post(`${BASE_URL}/api/events/${event.id}/bookings`, payload, {
      headers: { 'Content-Type': 'application/json', Authorization: basicAuth(customerId) },
      tags: { name: 'POST /api/events/{id}/bookings' },
      // 409 (tier sold out) is a business outcome, not a failed request; counted separately.
      responseCallback: http.expectedStatuses(201, 409),
    });
    if (res.status === 409) bookingConflicts.add(1);
    check(res, { 'book 201': (r) => r.status === 201 });
  },
  viewBooking() {
    const n = 1 + pickInt(SEED_BOOKINGS);
    const owner = 1 + (n - 1) % CUSTOMERS;   // only the owner may view a booking
    const res = http.get(`${BASE_URL}/api/bookings/${seededReference(n)}`,
      { headers: { Authorization: basicAuth(owner) }, tags: { name: 'GET /api/bookings/{reference}' } });
    check(res, { 'booking 200': (r) => r.status === 200 });
  },
};

function think() {
  sleep(-Math.log(1 - random()) * MEAN_THINK_SECONDS);
}

// Each iteration is "think, then act" (see stage1-baseline.js for why): no burst of simultaneous
// requests opens the steady phase.
export default function () {
  if (!random) random = prng(exec.vu.idInTest * 2654435761);
  think();
  const { action } = pickWeighted(MIX, (m) => m.weight);
  actions[action]();
}

export function handleSummary(data) {
  return {
    '/results/k6-summary.json': JSON.stringify(data, null, 2),
    stdout: `k6 finished: ${data.metrics['http_reqs{scenario:steady}']?.values?.count ?? 0} steady-state requests\n`,
  };
}
