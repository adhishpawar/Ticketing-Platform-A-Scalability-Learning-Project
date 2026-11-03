# Statements per request: dataset B (8d659fd)

50 sequential requests per endpoint, one at a time, after one warm-up request. Counted from `pg_stat_statements` (application statements only).

| Endpoint | Requests | Statements | Statements per request |
|---|---|---|---|
| `GET /api/events?size=20` | 50 | 5100 | 102.0 |
| `GET /api/events/{id}` | 50 | 350 | 7.0 |
| `GET /api/venues/{id}/events?size=20` | 50 | 5200 | 104.0 |
| `GET /api/bookings/{reference}` | 50 | 150 | 3.0 |
| `POST /api/events/{id}/bookings` | 50 | 162 | 3.2 |
