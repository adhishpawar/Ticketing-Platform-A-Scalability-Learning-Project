# Contention check: testC-testB-without-lock

Verdict: **FAIL**

Failures:
- same r1: db_counter_equals_accepted_qty
- same r1: db_rows_equal_counter
- same r2: db_counter_equals_accepted_qty
- same r2: db_rows_equal_counter
- same r2: capacity_used_before_rejecting
- verify-invariants.sql: 2 violations

| Mode | Round | Requests | Accepted | Rejected | Other | Booked / capacity | p50 | p95 | p99 | Max (ms) | Peak lock waits | Pool acquire max (ms) | Conn hold max (ms) |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| same | 1 | 200 | 184 | 16 | 0 | 50 / 50 | 1763.8 | 2346.7 | 2374.9 | 2376.1 | 6 | 1848.5 | 556.0 |
| same | 2 | 200 | 186 | 14 | 0 | 36 / 50 | 846.3 | 1350.5 | 1375.8 | 1385.0 | 4 | 1848.5 | 556.0 |
| spread | 1 | 200 | 200 | 0 | 0 | 500 / 10000 | 920.1 | 1370.8 | 1400.1 | 1407.2 | 0 | 1848.5 | 556.0 |
| spread | 2 | 200 | 200 | 0 | 0 | 500 / 10000 | 563.1 | 880.0 | 895.0 | 899.1 | 0 | 1848.5 | 556.0 |

Median over rounds:

| Mode | p50 | p95 | p99 | Max | Peak lock waits |
|---|---|---|---|---|---|
| same | 1305.0 | 1848.6 | 1875.4 | 1880.6 | 5.0 |
| spread | 741.6 | 1125.4 | 1147.6 | 1153.1 | 0.0 |

Invariant violations (whole database): 2
