# Run 20261110T113327Z-086f514

Mode: baseline · commit `086f514d7b` · analysis window 280 s of steady state

## Validity checks (not performance targets)

- PASS: unexpected_statuses_zero
- PASS: checks_all_passed
- PASS: throughput_matches_model_within_10pct
- PASS: k6_cpu_max_below_70pct_of_2_cpus
- PASS: invariants_hold

## Client side (k6, steady scenario)

X = server-side requests/s inside the analysis window; prediction uses k6's mean response time R.

| k6 requests | Measured X (req/s) | Predicted N/(Z+R) | Ratio | Mean | p50 | p90 | p95 | p99 | Max (ms) | 409s |
|---|---|---|---|---|---|---|---|---|---|---|
| 24844 | 80.13 | 79.94 | 1.002 | 7.8 | 5.7 | 11.0 | 14.5 | 55.6 | 537.0 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/bookings/{reference}` | 503 | 5.5 | 3.8 | 10.2 | 37.0 | 154.4 |
| `GET /api/events` | 11053 | 9.0 | 6.8 | 15.7 | 50.4 | 333.7 |
| `GET /api/events/{id}` | 7516 | 4.7 | 3.2 | 7.5 | 32.3 | 537.0 |
| `GET /api/venues/{id}/events` | 3676 | 7.3 | 5.6 | 13.8 | 37.7 | 446.1 |
| `POST /api/events/{id}/bookings` | 2096 | 14.1 | 8.5 | 31.0 | 153.0 | 341.4 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 80.13 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 5.0 / 12.8 / 35.8 |
| HTTP statuses | 200: 20520, 201: 1917 |
| Process CPU avg / max (% of the container's CPUs) | 16.3 / 63.7 |
| Requests in flight, time-averaged (Little's Law) | 0.519 |
| Heap used max (MB, of 512) | 354.4 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 27 / 1182.5 / 247.3 / 0 |
| JVM live threads max | 63 |
| Thread states max | blocked: 0, new: 0, runnable: 15, terminated: 0, timed-waiting: 41, waiting: 12 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 7 / 31 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 0.414 |
| Hikari active, 5 s samples: avg / max | 0.50 / 3 |
| Hikari pending max | 0 |
| Hikari acquire mean / p99 / max (ms) | 0.019 / 0.99 / 56.47 |
| Hikari connection hold mean / p99 / max (ms) | 5.14 / 31.51 / 339.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 31.7 | 105.4 | 721.6MiB | 36 |
| 29-k6-run-8bae3a755938 | 12.4 | 104.0 | 288.9MiB | 36 |
| 29-postgres-1 | 20.5 | 103.0 | 354MiB | 36 |
| 29-prometheus-1 | 0.6 | 7.0 | 29.36MiB | 36 |

## PostgreSQL (5 s samples, max in window)

Connections active 2 · idle 10 · idle in transaction 5 · waiting locks 0 · total 10 (49 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
