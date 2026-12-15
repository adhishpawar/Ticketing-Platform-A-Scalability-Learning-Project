#!/usr/bin/env bash
# Statements per request, per endpoint (docs/05-stage-2-plan.md S2-AC9).
#   Needs a seeded database and a running app (run.sh leaves the app stopped, so this starts one).
#   For each endpoint: reset pg_stat_statements, send K sequential requests, read how many SQL
#   statements the database executed, divide. Sequential and alone, so nothing else is counted.
#
# Usage: loadtest/statements-per-request.sh B <out-file.md> [requests-per-endpoint=50]
#   B: dataset B (seed-stage2.sql). The database is reset and seeded. (Dataset A predates customers.)
# Output: a Markdown table. Compare with the plan's PREDICTION (about 2 statements per list request
# in Stage 1; about 60 for a page of 20 events with lazy associations in Stage 2).
set -euo pipefail
export MSYS_NO_PATHCONV=1

cd "$(dirname "$0")/.."
DATASET="$1"; OUT="$2"; K="${3:-50}"
case "$DATASET" in B) SEED=loadtest/data/seed-stage2.sql ;; *) echo "only dataset B is supported" >&2; exit 2 ;; esac

set -a; . ./.env; set +a
LOADTEST_PASSWORD="${LOADTEST_PASSWORD:-loadtest-password}"
COMPOSE="docker compose --profile loadtest"
PSQL="docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -q -U $POSTGRES_USER -d $POSTGRES_DB"
mkdir -p "$(dirname "$OUT")"

./mvnw -B -q -DskipTests package
$COMPOSE build -q app
$COMPOSE up -d --wait postgres
DIAGNOSTICS_DIR="./results/diagnostics" $COMPOSE up -d --wait --force-recreate app
$PSQL < loadtest/data/reset.sql
$PSQL -v pw="$LOADTEST_PASSWORD" < "$SEED"
$PSQL -c "vacuum analyze"
$PSQL -c "create extension if not exists pg_stat_statements"

APP="docker compose exec -T app bash -c"
basic() { printf '%s' "$1:$LOADTEST_PASSWORD" | base64 | tr -d '\n'; }   # basic <email>: Basic credentials
http() {   # http <method> <path> [json-body] [email]: status line only, inside the app container
  auth=''; [ -n "${4:-}" ] && auth="Authorization: Basic $(basic "$4")\r\n"
  $APP "exec 3<>/dev/tcp/localhost/8080
        body='${3:-}'
        printf '%s %s HTTP/1.0\r\nHost: localhost\r\n${auth}Content-Type: application/json\r\nContent-Length: %s\r\n\r\n%s' '$1' '$2' \"\${#body}\" \"\$body\" >&3
        head -1 <&3" > /dev/null
}
calls() {
  # Application statements only: not pg_stat_* sampling, the reset itself, or transaction control.
  $PSQL -At -c "select coalesce(sum(calls), 0) from pg_stat_statements
                where dbid = (select oid from pg_database where datname = current_database())
                  and query !~* '(pg_stat|pg_locks|pg_database|current_setting|^set |^show |^begin|^commit|^rollback)'"
}

EVENT=$($PSQL -At -c "select id from event where starts_at > now() order by starts_at limit 1")
TIER=$($PSQL -At -c "select id from price_tier where event_id = $EVENT order by sort_order limit 1")
VENUE=$($PSQL -At -c "select venue_id from event where id = $EVENT")
REF=$($PSQL -At -c "select reference from booking order by id limit 1")
OWNER=$($PSQL -At -c "select c.email from booking b join customer c on c.id = b.customer_id order by b.id limit 1")
BUYER=customer1@example.com

measure() {   # measure <label> <method> <path> [body] [email]
  http "$2" "$3" "${4:-}" "${5:-}"   # warm-up request (class loading, first-use plans)
  $PSQL -c "select pg_stat_statements_reset()" > /dev/null
  for _ in $(seq 1 "$K"); do http "$2" "$3" "${4:-}" "${5:-}"; done
  local n; n=$(calls)
  awk -v label="$1" -v k="$K" -v n="$n" 'BEGIN { printf "| `%s` | %d | %d | %.1f |\n", label, k, n, n / k }'
}

{
  echo "# Statements per request: dataset $DATASET ($(git rev-parse --short HEAD))"
  echo
  echo "$K sequential requests per endpoint, one at a time, after one warm-up request. Counted from \`pg_stat_statements\` (application statements only)."
  echo
  echo "| Endpoint | Requests | Statements | Statements per request |"
  echo "|---|---|---|---|"
  measure "GET /api/events?size=20" GET "/api/events?page=0&size=20"
  measure "GET /api/events/{id}" GET "/api/events/$EVENT"
  measure "GET /api/venues/{id}/events?size=20" GET "/api/venues/$VENUE/events?page=0&size=20"
  measure "GET /api/bookings/{reference}" GET "/api/bookings/$REF" "" "$OWNER"
  measure "POST /api/events/{id}/bookings" POST "/api/events/$EVENT/bookings" \
    "{\"tierId\":$TIER,\"quantity\":1}" "$BUYER"
} > "$OUT"

$COMPOSE stop app > /dev/null
cat "$OUT"
