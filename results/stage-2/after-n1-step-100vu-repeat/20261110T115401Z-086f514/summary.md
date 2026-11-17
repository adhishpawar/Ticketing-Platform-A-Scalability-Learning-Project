# Run 20261110T115401Z-086f514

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
| 3065 | 9.91 | 9.98 | 0.993 | 16.4 | 11.1 | 23.1 | 35.1 | 132.7 | 609.1 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/bookings/{reference}` | 76 | 19.0 | 8.9 | 90.1 | 115.5 | 151.5 |
| `GET /api/events` | 1387 | 18.2 | 12.8 | 35.2 | 119.0 | 609.1 |
| `GET /api/events/{id}` | 889 | 9.7 | 6.1 | 16.3 | 59.3 | 602.0 |
| `GET /api/venues/{id}/events` | 453 | 15.9 | 11.9 | 34.3 | 91.9 | 212.6 |
| `POST /api/events/{id}/bookings` | 260 | 29.5 | 15.7 | 119.6 | 189.8 | 309.9 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 9.91 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 10.0 / 32.8 / 125.2 |
| HTTP statuses | 200: 2542, 201: 234 |
| Process CPU avg / max (% of the container's CPUs) | 9.4 / 23.3 |
| Requests in flight, time-averaged (Little's Law) | 0.142 |
| Heap used max (MB, of 512) | 347.6 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 7 / 883.4 / 605.9 / 0 |
| JVM live threads max | 41 |
| Thread states max | blocked: 0, new: 0, runnable: 13, terminated: 0, timed-waiting: 9, waiting: 22 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 2 / 10 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 0.106 |
| Hikari active, 5 s samples: avg / max | 0.11 / 1 |
| Hikari pending max | 0 |
| Hikari acquire mean / p99 / max (ms) | 0.424 / 3.42 / 38.89 |
| Hikari connection hold mean / p99 / max (ms) | 10.27 / 99.22 / 318.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 19.8 | 66.8 | 669.1MiB | 35 |
| 29-k6-run-316cb1c6f4af | 2.2 | 5.8 | 48.04MiB | 35 |
| 29-postgres-1 | 5.9 | 20.7 | 351.7MiB | 35 |
| 29-prometheus-1 | 0.4 | 0.9 | 31.49MiB | 35 |

## PostgreSQL (5 s samples, max in window)

Connections active 1 · idle 10 · idle in transaction 0 · waiting locks 0 · total 10 (48 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
