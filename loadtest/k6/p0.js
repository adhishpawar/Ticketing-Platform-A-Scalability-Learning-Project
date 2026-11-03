// P0: generator and environment ceiling (docs/00-investigation-design.md §G, docs/05-stage-2-plan.md §7.2).
//
// Closed model with NO think time against GET /actuator/health (no business logic, one tiny
// database check). Virtual users step up; every step is tagged so its throughput and latency can
// be read separately. This measures what the *environment* can do, not the application: if k6's
// own CPU is the limit, stepping the real workload past that point would measure k6.
//
// Output: per-step http_reqs / http_req_duration in /results/k6-summary.json. The run script
// samples docker stats, so k6's CPU at each step can be checked against the 70 % validity rule.

import http from 'k6/http';
import { check } from 'k6';

const TARGET = __ENV.TARGET || 'http://app:8081/actuator/health';
const STEP_VUS = (__ENV.STEP_VUS || '10,25,50,100,200,400,800').split(',').map((v) => parseInt(v, 10));
const STEP_S = parseInt(__ENV.STEP_S || '30', 10);

const scenarios = {};
STEP_VUS.forEach((vus, i) => {
  scenarios[`step_${vus}`] = {
    executor: 'constant-vus',
    vus,
    duration: `${STEP_S}s`,
    startTime: `${i * (STEP_S + 5)}s`,   // 5 s gap between steps
    gracefulStop: '0s',
    tags: { step: String(vus) },
  };
});

const thresholds = {};
STEP_VUS.forEach((vus) => {
  thresholds[`http_reqs{step:${vus}}`] = ['count>=0'];
  thresholds[`http_req_duration{step:${vus}}`] = ['max>=0'];
  thresholds[`http_req_failed{step:${vus}}`] = ['rate>=0'];
});

export const options = {
  scenarios,
  thresholds,
  summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max', 'count'],
};

export default function () {
  const res = http.get(TARGET);
  check(res, { 'health 200': (r) => r.status === 200 });
}

export function handleSummary(data) {
  return { '/results/k6-summary.json': JSON.stringify(data, null, 2), stdout: '' };
}
