# Run 20261109T144717Z-dc288e1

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
| 12439 | 40.11 | 39.84 | 1.007 | 40.8 | 21.5 | 59.9 | 114.3 | 550.9 | 1823.1 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/bookings/{reference}` | 272 | 17.0 | 6.9 | 42.3 | 125.0 | 985.0 |
| `GET /api/events` | 5537 | 55.4 | 30.9 | 149.0 | 597.0 | 1823.1 |
| `GET /api/events/{id}` | 3769 | 17.4 | 5.3 | 30.6 | 323.6 | 1551.9 |
| `GET /api/venues/{id}/events` | 1803 | 52.0 | 26.5 | 162.2 | 623.2 | 1575.0 |
| `POST /api/events/{id}/bookings` | 1058 | 34.6 | 12.5 | 73.5 | 524.8 | 1723.0 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 40.11 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 19.9 / 102.9 / 442.5 |
| HTTP statuses | 200: 10258, 201: 973 |
| Process CPU avg / max (% of the container's CPUs) | 34.5 / 82.6 |
| Requests in flight, time-averaged (Little's Law) | 1.391 |
| Heap used max (MB, of 512) | 352.2 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 28 / 3906.2 / 764.6 / 0 |
| JVM live threads max | 86 |
| Thread states max | blocked: 0, new: 0, runnable: 18, terminated: 0, timed-waiting: 64, waiting: 12 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 6 / 54 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 1.085 |
| Hikari active, 5 s samples: avg / max | 0.84 / 5 |
| Hikari pending max | 0 |
| Hikari acquire mean / p99 / max (ms) | 4.499 / 211.53 / 615.14 |
| Hikari connection hold mean / p99 / max (ms) | 26.79 / 226.14 / 1572.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 72.2 | 179.1 | 717.6MiB | 35 |
| 29-k6-run-9425139ea670 | 11.5 | 23.3 | 149.2MiB | 35 |
| 29-postgres-1 | 27.9 | 60.2 | 350MiB | 35 |
| 29-prometheus-1 | 3.7 | 108.1 | 26.94MiB | 35 |

## PostgreSQL (5 s samples, max in window)

Connections active 3 · idle 10 · idle in transaction 7 · waiting locks 0 · total 10 (45 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
