// Stage 3 workload (docs/06-stage-3-plan.md §7.3). All values are ASSUMPTIONS.
//
// Closed model: VUS virtual users (default 50); each loops "think ~Exp(mean 10 s), then one action".
// Throughput is an outcome, not a setting: X = N / (Z + R).
//
// Scenarios: "warmup" (ramp 0->VUS over RAMP_S, hold HOLD_S; excluded from results) and
// "steady" (VUS for STEADY_S, analysed). The run script scales the warm-up to the step so that at
// least 3,000 requests happen before measuring (Stage 2 observation O3).
//
// Mix: search 35 % | list 15 % | venue page 10 % | view event 20 % | history 10 % | book 8 % | view booking 2 %.
// Search: 70 % one filter, 25 % two, 5 % three (of city, date range, category); 70 % sort by date, 30 % by
// popularity. Paging: 70 % page 0, the rest pages 1-50 (search, list). Venue pages 1-3 (a venue has few
// events). History: 70 % page 0, the rest pages 1-3 (a customer rarely has more than 60 bookings).
// History customers are drawn with the dataset's skew (60 % from the 5 % who book most).
//
// Ids, cities, categories and "today" come from /results/targets.json, written by the run script
// from the database before k6 starts. Reading it in k6's init stage costs no requests, so nothing
// but the workload reaches the application. "today" is the database's UTC date, so date filters
// always fall in the upcoming window even when the dataset was restored from a template.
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
// Seeded customers are customer1@example.com .. customer<CUSTOMERS>@example.com, one shared password.
const CUSTOMERS = parseInt(__ENV.CUSTOMERS || '0', 10);
const PASSWORD = __ENV.LOADTEST_PASSWORD || '';
const VUS = parseInt(__ENV.VUS || '50', 10);
const MEAN_THINK_SECONDS = 10;
const RAMP_S = parseInt(__ENV.RAMP_S || '60', 10);
const HOLD_S = parseInt(__ENV.HOLD_S || '60', 10);
const STEADY_S = parseInt(__ENV.STEADY_S || '600', 10);

const MIX = [
  { action: 'search', weight: 35 },
  { action: 'listEvents', weight: 15 },
  { action: 'venuePage', weight: 10 },
  { action: 'viewEvent', weight: 20 },
  { action: 'history', weight: 10 },
  { action: 'book', weight: 8 },
  { action: 'viewBooking', weight: 2 },
];
const QUANTITY_WEIGHTS = [[1, 40], [2, 35], [3, 15], [4, 10]];
const FILTER_COUNT_WEIGHTS = [[1, 70], [2, 25], [3, 5]];
const FILTERS = ['city', 'dates', 'category'];
const REFERENCE_ALPHABET = '0123456789ABCDEFGHJKMNPQRSTVWXYZ';
// Seeded in seed-stage3.sql: 60 % of bookings belong to the first 5 % of customers.
const HEAVY_CUSTOMERS = Math.max(1, Math.floor(CUSTOMERS / 20));

const SEARCH_DATE = 'GET /api/events/search sort=date';
const SEARCH_POPULARITY = 'GET /api/events/search sort=popularity';
const ENDPOINTS = [
  SEARCH_DATE,
  SEARCH_POPULARITY,
  'GET /api/events',
  'GET /api/venues/{id}/events',
  'GET /api/events/{id}',
  'GET /api/me/bookings',
  'POST /api/events/{id}/bookings',
  'GET /api/bookings/{reference}',
];

// targets.json: { today, events: [{ id, tiers: [tierId, ...] }], venues: [id], cities: [name], categories: [id] }.
// One SharedArray element per item: k6 parses an element only when it is read.
const events = new SharedArray('events', () => JSON.parse(open('/results/targets.json')).events);
const venues = new SharedArray('venues', () => JSON.parse(open('/results/targets.json')).venues);
const cities = new SharedArray('cities', () => JSON.parse(open('/results/targets.json')).cities);
const categories = new SharedArray('categories', () => JSON.parse(open('/results/targets.json')).categories);
const TODAY = JSON.parse(open('/results/targets.json')).today;   // 'YYYY-MM-DD', UTC, from the database

const bookingConflicts = new Counter('booking_conflicts');

// No performance thresholds (plan §7.4 are detection criteria, applied when analysing): these
// "always true" thresholds only make k6 report the steady-scenario and per-endpoint sub-metrics.
const thresholds = {
  'http_reqs{scenario:warmup}': ['count>=0'],   // reported so the run can prove its warm-up was long enough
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
  if (!cities.length || !categories.length || !TODAY) throw new Error('setup: targets.json has no cities, categories or today');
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

// Booking n's reference in dataset C: n in base 32, zero-padded to 10 characters (seed-stage3.sql).
function seededReference(n) {
  let reference = '';
  let rest = n;
  for (let i = 0; i < 10; i++) {
    reference = REFERENCE_ALPHABET[rest % 32] + reference;
    rest = Math.floor(rest / 32);
  }
  return reference;
}

// Owner of seeded booking n (seed-stage3.sql, CTE "owned"): h = n * 48271 mod 2147483647; 60 % of
// bookings go to the first 5 % of customers. Checked against the database: 0 mismatches in 100,000.
function seededOwner(n) {
  const h = (n * 48271) % 2147483647;
  const q = Math.floor(h / 100);
  return 1 + (h % 100 < 60 ? q % HEAVY_CUSTOMERS : q % CUSTOMERS);
}

// HTTP Basic header for seeded customer <id>. The server checks a BCrypt hash on every request.
function basicAuth(customerId) {
  return 'Basic ' + encoding.b64encode(`customer${customerId}@example.com:${PASSWORD}`);
}

// A customer drawn with the dataset's skew: heavy bookers are looked up more often.
function skewedCustomer() {
  return 1 + (random() < 0.6 ? pickInt(HEAVY_CUSTOMERS) : pickInt(CUSTOMERS));
}

function deepPage() { return random() < 0.7 ? 0 : 1 + pickInt(50); }   // search, list
function shortPage() { return random() < 0.7 ? 0 : 1 + pickInt(3); }   // venue, history

function addDays(isoDate, days) {
  const [y, m, d] = isoDate.split('-').map(Number);
  return new Date(Date.UTC(y, m - 1, d + days)).toISOString().slice(0, 10);
}

// 1, 2 or 3 distinct filters: city, a date range inside the upcoming window (7-36 days wide), category.
function searchQuery() {
  const count = pickWeighted(FILTER_COUNT_WEIGHTS, (c) => c[1])[0];
  const pool = FILTERS.slice();
  const query = [];
  for (let i = 0; i < count; i++) {
    const filter = pool.splice(pickInt(pool.length), 1)[0];
    if (filter === 'city') {
      query.push(`city=${encodeURIComponent(cities[pickInt(cities.length)])}`);
    } else if (filter === 'category') {
      query.push(`category=${categories[pickInt(categories.length)]}`);
    } else {
      const from = addDays(TODAY, 1 + pickInt(120));
      query.push(`from=${from}`, `to=${addDays(from, 6 + pickInt(30))}`);
    }
  }
  return query;
}

const actions = {
  search() {
    const sort = random() < 0.7 ? 'date' : 'popularity';
    const query = searchQuery().concat(`sort=${sort}`, `page=${deepPage()}`, 'size=20');
    const res = http.get(`${BASE_URL}/api/events/search?${query.join('&')}`,
      { tags: { name: sort === 'date' ? SEARCH_DATE : SEARCH_POPULARITY } });
    check(res, { 'search 200': (r) => r.status === 200 });
  },
  listEvents() {
    const res = http.get(`${BASE_URL}/api/events?page=${deepPage()}&size=20`, { tags: { name: 'GET /api/events' } });
    check(res, { 'list 200': (r) => r.status === 200 });
  },
  venuePage() {
    const venueId = venues[pickInt(venues.length)];
    const res = http.get(`${BASE_URL}/api/venues/${venueId}/events?page=${shortPage()}&size=20`,
      { tags: { name: 'GET /api/venues/{id}/events' } });
    check(res, { 'venue page 200': (r) => r.status === 200 });
  },
  viewEvent() {
    const id = events[pickInt(events.length)].id;
    const res = http.get(`${BASE_URL}/api/events/${id}`, { tags: { name: 'GET /api/events/{id}' } });
    check(res, { 'event 200': (r) => r.status === 200 });
  },
  history() {
    const customerId = skewedCustomer();
    const res = http.get(`${BASE_URL}/api/me/bookings?page=${shortPage()}&size=20`,
      { headers: { Authorization: basicAuth(customerId) }, tags: { name: 'GET /api/me/bookings' } });
    check(res, { 'history 200': (r) => r.status === 200 });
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
    const res = http.get(`${BASE_URL}/api/bookings/${seededReference(n)}`,
      { headers: { Authorization: basicAuth(seededOwner(n)) }, tags: { name: 'GET /api/bookings/{reference}' } });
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
