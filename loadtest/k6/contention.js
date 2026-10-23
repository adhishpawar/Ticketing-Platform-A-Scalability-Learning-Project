// Contention burst (concurrency check, not a baseline).
//
// MODE=same:   USERS customers book the SAME event (capacity CAPACITY) at the same instant.
// MODE=spread: USERS customers each book their OWN event (capacity CAPACITY), same instant.
//              The control: identical work without a shared row lock.
// Each VU sends exactly one booking (quantity 1..4 by VU id) and logs its outcome as a RESULT line.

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
const AUTH = `Basic ${encoding.b64encode(`${__ENV.ADMIN_USERNAME}:${__ENV.ADMIN_PASSWORD}`)}`;

const accepted = new Counter('bookings_accepted');
const rejected = new Counter('bookings_rejected');
const unexpected = new Counter('bookings_unexpected');

export const options = {
  scenarios: {
    burst: { executor: 'per-vu-iterations', vus: USERS, iterations: 1, maxDuration: '2m' },
  },
  // Always-true thresholds only expose sub-metrics in the summary (no performance targets).
  thresholds: {
    'http_req_duration{name:book}': ['max>=0'],
    bookings_accepted: ['count>=0'],
    bookings_rejected: ['count>=0'],
    bookings_unexpected: ['count>=0'],
  },
  summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max', 'count'],
};

export function setup() {
  const count = MODE === 'same' ? 1 : USERS;
  const startsAt = new Date(Date.now() + 30 * 24 * 3600 * 1000).toISOString();
  const ids = [];
  for (let i = 0; i < count; i++) {
    const res = http.post(`${BASE_URL}/api/admin/events`, JSON.stringify({
      name: `Contention ${MODE} r${ROUND} #${i}`,
      startsAt,
      capacity: CAPACITY,
      ticketPrice: { amount: '25.00', currency: 'EUR' },
    }), { headers: { 'Content-Type': 'application/json', Authorization: AUTH }, tags: { name: 'setup' } });
    if (res.status !== 201) throw new Error(`setup: create event failed ${res.status} ${res.body}`);
    ids.push(res.json().id);
  }
  // Everyone fires at the same wall-clock instant, a few seconds after setup.
  return { ids, startAt: Date.now() + 5000 };
}

export default function (data) {
  const vu = exec.vu.idInTest;
  const quantity = 1 + (vu % 4);
  const eventId = MODE === 'same' ? data.ids[0] : data.ids[vu - 1];
  const wait = (data.startAt - Date.now()) / 1000;
  if (wait > 0) sleep(wait);

  const res = http.post(`${BASE_URL}/api/events/${eventId}/bookings`, JSON.stringify({
    customerName: `Racer ${vu}`, customerEmail: `racer${vu}@example.com`, quantity,
  }), {
    headers: { 'Content-Type': 'application/json' },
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
  console.log(`RESULT,${MODE},${ROUND},${eventId},${vu},${quantity},${res.status},${code},${reference},${res.timings.duration.toFixed(2)}`);
}

export function handleSummary(data) {
  return { [`/results/k6-${MODE}-r${ROUND}.json`]: JSON.stringify(data, null, 2), stdout: '' };
}
