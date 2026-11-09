# Statements per request: dataset A (dc288e1)

50 sequential requests per endpoint, one at a time, after one warm-up request. Counted from `pg_stat_statements` (application statements only).

| Endpoint | Requests | Statements | Statements per request |
|---|---|---|---|
| `GET /api/events?size=20` | 50 | 200 | 4.0 |
| `GET /api/events/{id}` | 50 | 200 | 4.0 |
| `GET /api/venues/{id}/events?size=20` | 50 | 250 | 5.0 |
| `GET /api/bookings/{reference}` | 50 | 150 | 3.0 |
| `POST /api/events/{id}/bookings` | 50 | 200 | 4.0 |
