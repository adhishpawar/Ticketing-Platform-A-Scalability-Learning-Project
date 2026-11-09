# Run 20261109T143008Z-dc288e1

Mode: baseline · commit `dc288e1305` · analysis window 280 s of steady state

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
| 12465 | 40.23 | 39.87 | 1.009 | 32.3 | 9.7 | 50.1 | 104.3 | 497.6 | 1863.9 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/bookings/{reference}` | 278 | 32.0 | 9.6 | 135.8 | 416.5 | 562.7 |
| `GET /api/events` | 5519 | 33.6 | 11.7 | 99.4 | 494.1 | 1863.9 |
| `GET /api/events/{id}` | 3785 | 25.1 | 5.4 | 70.9 | 443.4 | 1772.0 |
| `GET /api/venues/{id}/events` | 1817 | 34.2 | 10.1 | 90.4 | 470.4 | 1708.4 |
| `POST /api/events/{id}/bookings` | 1066 | 48.4 | 12.1 | 193.4 | 601.5 | 1290.5 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 40.23 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 8.6 / 64.9 / 244.3 |
| HTTP statuses | 200: 10289, 201: 974 |
| Process CPU avg / max (% of the container's CPUs) | 27.7 / 82.0 |
| Requests in flight, time-averaged (Little's Law) | 0.785 |
| Heap used max (MB, of 512) | 353.3 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 17 / 4633.7 / 1449.2 / 0 |
| JVM live threads max | 86 |
| Thread states max | blocked: 0, new: 0, runnable: 26, terminated: 0, timed-waiting: 64, waiting: 12 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 37 / 54 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 0.582 |
| Hikari active, 5 s samples: avg / max | 0.84 / 10 |
| Hikari pending max | 6 |
| Hikari acquire mean / p99 / max (ms) | 2.171 / 34.33 / 671.35 |
| Hikari connection hold mean / p99 / max (ms) | 14.31 / 159.50 / 1131.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 45.7 | 159.2 | 722.2MiB | 35 |
| 29-k6-run-b2eb91973cf2 | 11.0 | 55.1 | 149.5MiB | 35 |
| 29-postgres-1 | 14.9 | 51.7 | 358.5MiB | 35 |
| 29-prometheus-1 | 0.5 | 2.8 | 24.58MiB | 35 |

## PostgreSQL (5 s samples, max in window)

Connections active 1 · idle 10 · idle in transaction 9 · waiting locks 0 · total 10 (46 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
