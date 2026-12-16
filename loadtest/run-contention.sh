#!/usr/bin/env bash
# Contention burst check (concurrency correctness + latency under a shared row lock).
#   loadtest/run-contention.sh <out-dir> [rounds=5] [users=200] [capacity=50]
# For each round runs MODE=same (everyone books one tier) and MODE=spread (control), samples
# PostgreSQL lock waits every 50 ms during each burst, then checks the database against the API.
# Brought over from test/s1-concurrency-check; adapted to tiers and signed-in customers (Stage 3).
#
# It starts from an EMPTY database (reset.sql truncates every table, dataset C included). To measure
# afterwards, run loadtest/run.sh, which restores dataset C from its template.
set -euo pipefail
export MSYS_NO_PATHCONV=1
cd "$(dirname "$0")/.."

OUT="$1"; ROUNDS="${2:-5}"; USERS="${3:-200}"; CAPACITY="${4:-50}"
mkdir -p "$OUT"
set -a; . ./.env; set +a
COMPOSE="docker compose --profile loadtest"
PSQL="docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -q -U $POSTGRES_USER -d $POSTGRES_DB"
log() { echo "[$(date -u +%H:%M:%S)] $*"; }

log "building and starting a fresh app"
./mvnw -B -q -DskipTests package
$COMPOSE build -q app
$COMPOSE up -d --wait postgres
DIAGNOSTICS_DIR="./$OUT/diagnostics" $COMPOSE up -d --wait --force-recreate app
$PSQL < loadtest/data/reset.sql

for round in $(seq 1 "$ROUNDS"); do
  for mode in same spread; do
    log "round $round mode=$mode users=$USERS capacity=$CAPACITY"
    # 50 ms lock-wait sampler for the duration of the burst
    ( for i in $(seq 1 400); do
        $PSQL -At -F, -c "select to_char(clock_timestamp(),'HH24:MI:SS.MS'),
            count(*) filter (where wait_event_type = 'Lock'),
            count(*) filter (where state = 'active'),
            count(*) filter (where state like 'idle in transaction%')
          from pg_stat_activity where datname = current_database() and pid <> pg_backend_pid()" 2>/dev/null
        sleep 0.05
      done ) > "$OUT/locks-$mode-r$round.csv" &
    SAMPLER=$!
    K6_RESULTS_DIR="./$OUT" $COMPOSE run --rm \
      -e MODE=$mode -e ROUND=$round -e USERS=$USERS -e CAPACITY=$CAPACITY \
      -e ADMIN_USERNAME="$ADMIN_USERNAME" -e ADMIN_PASSWORD="$ADMIN_PASSWORD" \
      k6 run --quiet --log-format=raw /scripts/contention.js > "$OUT/k6-$mode-r$round.log" 2>&1
    kill $SAMPLER 2>/dev/null || true; wait $SAMPLER 2>/dev/null || true
    # Pool peaks right after the burst (decaying *_max gauges still hold the burst's maxima)
    docker compose exec -T app bash -c 'exec 3<>/dev/tcp/localhost/8081 && printf "GET /actuator/prometheus HTTP/1.0\r\n\r\n" >&3 && cat <&3' | grep -E "^hikaricp_connections_(acquire_seconds_max|usage_seconds_max|pending|active)|^tomcat_threads_busy" > "$OUT/pool-$mode-r$round.txt" || true
  done
done

log "database snapshot for checking"
$PSQL -At -F, -c "select t.id, t.capacity, t.tickets_booked, coalesce(sum(b.quantity),0), count(b.id)
                  from price_tier t left join booking b on b.price_tier_id = t.id group by t.id order by t.id" > "$OUT/db-events.csv"
$PSQL -At -F, -c "select reference, price_tier_id, quantity from booking" > "$OUT/db-bookings.csv"
$PSQL -At < loadtest/data/verify-invariants.sql > "$OUT/invariants.txt"
$COMPOSE stop app > /dev/null

python loadtest/contention_check.py "$OUT" "$ROUNDS" "$CAPACITY"
