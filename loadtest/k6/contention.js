// Contention burst (concurrency check, not a baseline). Brought over from test/s1-concurrency-check
// and adapted to Stage 3: tiers (capacity lives on the tier row) and signed-in customers.
//
// MODE=same:   USERS customers book the SAME tier (capacity CAPACITY) at the same instant.
// MODE=spread: USERS customers each book their OWN tier (capacity CAPACITY), same instant.
//              The control: identical work without a shared row lock.
// Each VU sends exactly one booking (quantity 1..4 by VU id) and logs its outcome as a RESULT line.
//
// Known effect of authentication (HYPOTHESIS, not measured here): every booking request verifies a
// BCrypt hash (about 100 ms of CPU). With 200 requests sent at once and 2 app CPUs, the requests reach
// the database spread over several seconds instead of at the same instant, so the row lock sees fewer
// simultaneous waiters than in Stage 1. The spread control pays the same BCrypt cost, so the difference
// between the two modes still isolates the lock. Correctness checks (no overbooking, counters equal rows)
// are unaffected.

import http from 'k6/http';
import { sleep } from 'k6';
import exec from 'k6/execution';
import encoding from 'k6/encoding';
import { Counter } from 'k6/metrics';

const BASE_URL = __ENV.BASE_URL || 'http://app:8080';
const MODE = __ENV.MODE || 'same';
const USERS = parseInt(__ENV.USERS || '200', 10);
const CAPACITY = parseInt(__ENV.CAPACITY || '50', 10);
const ROUND = __ENV.ROUND || '1';
const ADMIN = `Basic ${encoding.b64encode(`${__ENV.ADMIN_USERNAME}:${__ENV.ADMIN_PASSWORD}`)}`;
// A local, fake password for the throw-away racer accounts (at least 12 characters).
const RACER_PASSWORD = __ENV.RACER_PASSWORD || 'racer-password-123';

const accepted = new Counter('bookings_accepted');
const rejected = new Counter('bookings_rejected');
const unexpected = new Counter('bookings_unexpected');

export const options = {
  scenarios: {
    burst: { executor: 'per-vu-iterations', vus: USERS, iterations: 1, maxDuration: '2m' },
  },
  setupTimeout: '5m',   // registering the racers hashes one password each
  // Always-true thresholds only expose sub-metrics in the summary (no performance targets).
  thresholds: {
    'http_req_duration{name:book}': ['max>=0'],
    bookings_accepted: ['count>=0'],
    bookings_rejected: ['count>=0'],
    bookings_unexpected: ['count>=0'],
  },
  summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max', 'count'],
};

function admin(path, body) {
  const res = http.post(`${BASE_URL}/api/admin/${path}`, JSON.stringify(body),
    { headers: { 'Content-Type': 'application/json', Authorization: ADMIN }, tags: { name: 'setup' } });
  if (res.status !== 201) throw new Error(`setup: POST /api/admin/${path} failed ${res.status} ${res.body}`);
  return res.json();
}

export function setup() {
  const tag = `${MODE} r${ROUND}`;
  const category = admin('categories', { name: `Contention ${tag}` });
  const venue = admin('venues', { name: `Contention venue ${tag}`, city: 'Contention' });
  const performer = admin('performers', { name: `Contention performer ${tag}` });
  const count = MODE === 'same' ? 1 : USERS;
  const startsAt = new Date(Date.now() + 30 * 24 * 3600 * 1000).toISOString();
  const targets = [];   // { eventId, tierId }: the booking route is per event, the body names the tier
  for (let i = 0; i < count; i++) {
    const event = admin('events', {
      name: `Contention ${tag} #${i}`,
      startsAt,
      venueId: venue.id,
      categoryId: category.id,
      performerIds: [performer.id],
      tiers: [{ name: 'General', price: { amount: '25.00', currency: 'EUR' }, capacity: CAPACITY }],
    });
    targets.push({ eventId: event.id, tierId: event.tiers[0].id });
  }
  // The racers: one account each. 409 means an earlier round already registered it.
  for (let vu = 1; vu <= USERS; vu++) {
    const res = http.post(`${BASE_URL}/api/customers`, JSON.stringify({
      name: `Racer ${vu}`, email: `racer${vu}@example.com`, password: RACER_PASSWORD,
    }), { headers: { 'Content-Type': 'application/json' }, tags: { name: 'setup' }, responseCallback: http.expectedStatuses(201, 409) });
    if (res.status !== 201 && res.status !== 409) throw new Error(`setup: register racer ${vu} failed ${res.status} ${res.body}`);
  }
  // Everyone fires at the same wall-clock instant, a few seconds after setup.
  return { targets, startAt: Date.now() + 5000 };
}

export default function (data) {
  const vu = exec.vu.idInTest;
  const quantity = 1 + (vu % 4);
  const { eventId, tierId } = MODE === 'same' ? data.targets[0] : data.targets[vu - 1];
  const auth = `Basic ${encoding.b64encode(`racer${vu}@example.com:${RACER_PASSWORD}`)}`;
  const wait = (data.startAt - Date.now()) / 1000;
  if (wait > 0) sleep(wait);

  const res = http.post(`${BASE_URL}/api/events/${eventId}/bookings`, JSON.stringify({ tierId, quantity }), {
    headers: { 'Content-Type': 'application/json', Authorization: auth },
    tags: { name: 'book' },
    responseCallback: http.expectedStatuses(201, 409),
  });

  let reference = '';
  let code = '';
  try {
    const body = res.json();
    reference = body.reference || '';
    code = body.code || '';
  } catch (e) { /* non-JSON body */ }
  if (res.status === 201) accepted.add(1);
  else if (res.status === 409) rejected.add(1);
  else unexpected.add(1);
  console.log(`RESULT,${MODE},${ROUND},${tierId},${vu},${quantity},${res.status},${code},${reference},${res.timings.duration.toFixed(2)}`);
}

export function handleSummary(data) {
  return { [`/results/k6-${MODE}-r${ROUND}.json`]: JSON.stringify(data, null, 2), stdout: '' };
}
