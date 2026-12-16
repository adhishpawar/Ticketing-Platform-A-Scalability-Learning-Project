# Contention check: 20261215T164953Z-e779da8

Verdict: **PASS: no concurrency bug detected**

| Mode | Round | Requests | Accepted | Rejected | Other | Booked / capacity | p50 | p95 | p99 | Max (ms) | Peak lock waits | Pool acquire max (ms) | Conn hold max (ms) |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| same | 1 | 100 | 23 | 77 | 0 | 50 / 50 | 6724.6 | 7332.8 | 7372.6 | 7374.9 | 9 | 2574.9 | 2198.0 |
| spread | 1 | 100 | 100 | 0 | 0 | 250 / 5000 | 4558.6 | 5118.0 | 5126.6 | 5129.4 | 0 | 2574.9 | 2198.0 |

Median over rounds:

| Mode | p50 | p95 | p99 | Max | Peak lock waits |
|---|---|---|---|---|---|
| same | 6724.6 | 7332.8 | 7372.6 | 7374.9 | 9 |
| spread | 4558.6 | 5118.0 | 5126.6 | 5129.4 | 0 |

Invariant violations (whole database): 0
