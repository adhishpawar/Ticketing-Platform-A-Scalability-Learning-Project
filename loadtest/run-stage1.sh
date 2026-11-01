#!/usr/bin/env bash
# One Stage 1 baseline run, identical every time (docs/02-stage-1-plan.md §10):
#   build -> fresh app JVM -> reset + seed + ANALYZE -> reset stats -> k6 (warm-up + steady)
#   -> collect k6, Prometheus, PostgreSQL, container and JVM diagnostics -> verify invariants.
#
# Usage:  loadtest/run-stage1.sh            full baseline (2 min warm-up + 10 min steady)
#         loadtest/run-stage1.sh --smoke    harness check (30 s + 30 s + 60 s); not a baseline
# Stage 2 run A1 (Stage 1 workload on the Stage 2 code, dataset A):
#         RESULTS_DIR=stage-2/a1 SEED_FILE=loadtest/data/seed-dataset-a.sql loadtest/run-stage1.sh
set -euo pipefail
export MSYS_NO_PATHCONV=1   # Git Bash on Windows: keep container paths untouched

cd "$(dirname "$0")/.."
MODE=baseline
RAMP_S=60 HOLD_S=60 STEADY_S=600
if [[ "${1:-}" == "--smoke" ]]; then MODE=smoke RAMP_S=30 HOLD_S=30 STEADY_S=60; fi

set -a; . ./.env; set +a
SUFFIX=""; [[ $MODE == smoke ]] && SUFFIX="-smoke"
RUN_ID="$(date -u +%Y%m%dT%H%M%SZ)-$(git rev-parse --short HEAD)${SUFFIX}"
OUT="results/${RESULTS_DIR:-stage-1}/${RUN_ID}"
mkdir -p "$OUT/diagnostics"
export DIAGNOSTICS_DIR="./$OUT/diagnostics" K6_RESULTS_DIR="./$OUT"
COMPOSE="docker compose --profile loadtest"
PSQL="docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -q -U $POSTGRES_USER -d $POSTGRES_DB"
log() { echo "[$(date -u +%H:%M:%S)] $*"; }

log "run $RUN_ID ($MODE)"
log "building application jar and image"
./mvnw -B -q -DskipTests package
$COMPOSE build -q app

log "starting postgres, a fresh app JVM and prometheus"
$COMPOSE up -d --wait postgres
$COMPOSE up -d --wait --force-recreate app
$COMPOSE up -d --wait prometheus

log "resetting and seeding ${SEED_FILE:-loadtest/data/seed-stage1.sql}"
$PSQL < loadtest/data/reset.sql
$PSQL < "${SEED_FILE:-loadtest/data/seed-stage1.sql}"
$PSQL -c "analyze"
SEED_BOOKINGS=$($PSQL -At -c "select count(*) from booking")
# Observability only (not application schema, so not a Flyway migration).
$PSQL -c "create extension if not exists pg_stat_statements"
$PSQL -c "select pg_stat_statements_reset(); select pg_stat_reset();" > /dev/null

log "recording environment"
{
  echo "run_id: $RUN_ID"
  echo "mode: $MODE"
  echo "git_commit: $(git rev-parse HEAD)"
  echo "git_dirty: $(git status --porcelain | grep -vc '^?? results/' || true)"
  echo "workload: vus=50 mean_think_s=10 ramp_s=$RAMP_S hold_s=$HOLD_S steady_s=$STEADY_S"
  echo "seed_bookings: $SEED_BOOKINGS"
  echo "docker: $(docker version --format '{{.Server.Version}}') vm_cpus=$(docker info --format '{{.NCPU}}') vm_mem_bytes=$(docker info --format '{{.MemTotal}}')"
  for img in postgres:18.6 prom/prometheus:v3.13.4 grafana/k6:2.3.0 eclipse-temurin:21.0.12.1_1-jre; do
    echo "image: $img $(docker image inspect --format '{{index .RepoDigests 0}}' "$img" 2>/dev/null || echo unknown)"
  done
  echo "app_image: $(docker image inspect --format '{{.Id}}' ticketing-app:local)"
  echo "app_java_opts: $(docker inspect --format '{{range .Config.Env}}{{println .}}{{end}}' "$($COMPOSE ps -q app)" | grep '^JAVA_OPTS=' | cut -d= -f2-)"
  echo "app_java_version: $($COMPOSE exec -T app java -version 2>&1 | head -1)"
  echo "postgres_version: $($PSQL -At -c 'show server_version')"
  echo "postgres_shared_buffers: $($PSQL -At -c 'show shared_buffers')"
  echo "cpusets: k6=0,1 app=2,3 postgres=4,5 prometheus=6"
} > "$OUT/environment.txt"

log "starting samplers (docker stats, pg_stat_activity, pg_locks every 5 s)"
( while true; do
    docker stats --no-stream --format "$(date -u +%s),{{.Name}},{{.CPUPerc}},{{.MemUsage}}" 2>/dev/null
    sleep 5
  done ) > "$OUT/docker-stats.csv" &
STATS_PID=$!
( while true; do
    $PSQL -At -F, -c "select extract(epoch from now())::bigint,
        count(*) filter (where state = 'active'), count(*) filter (where state = 'idle'),
        count(*) filter (where state like 'idle in transaction%'),
        (select count(*) from pg_locks where not granted), count(*)
      from pg_stat_activity where datname = current_database() and pid <> pg_backend_pid()" 2>/dev/null
    sleep 5
  done ) > "$OUT/pg-activity.csv" &
PG_PID=$!
trap 'kill $STATS_PID $PG_PID 2>/dev/null || true' EXIT

T_START=$(date -u +%s)
log "running k6 (warm-up ${RAMP_S}s + ${HOLD_S}s, steady ${STEADY_S}s)"
$COMPOSE run --rm -e SEED_BOOKINGS="$SEED_BOOKINGS" -e RAMP_S=$RAMP_S -e HOLD_S=$HOLD_S -e STEADY_S=$STEADY_S \
  k6 run --quiet /scripts/stage1-baseline.js | tee "$OUT/k6-stdout.txt"
T_END=$(date -u +%s)
kill $STATS_PID $PG_PID 2>/dev/null || true

# Analysis window = steady scenario, trimmed by 15 s at the start and 5 s at the end for
# container start-up jitter and scrape alignment.
STEADY_FROM=$((T_START + RAMP_S + HOLD_S + 15))
STEADY_TO=$((T_START + RAMP_S + HOLD_S + STEADY_S - 5))
echo "k6_started_epoch: $T_START" >> "$OUT/environment.txt"
echo "k6_finished_epoch: $T_END" >> "$OUT/environment.txt"
echo "analysis_window_epoch: $STEADY_FROM-$STEADY_TO" >> "$OUT/environment.txt"

log "collecting database statistics and checking invariants"
$PSQL < loadtest/sql/db-stats.sql > "$OUT/db-stats.txt"
VIOLATIONS=$($PSQL -At < loadtest/data/verify-invariants.sql)
echo "$VIOLATIONS" > "$OUT/invariants.txt"

log "stopping the app (flushes the JFR recording) and saving its log"
$COMPOSE logs --no-color app > "$OUT/app.log" 2>&1
$COMPOSE stop app > /dev/null

log "summarising"
python loadtest/summarize.py "$OUT" "$STEADY_FROM" "$STEADY_TO" "http://localhost:${PROMETHEUS_PORT:-9090}"

if [[ "$VIOLATIONS" != "0" ]]; then
  log "INVARIANT VIOLATIONS: $VIOLATIONS (see $OUT/invariants.txt)"
  exit 1
fi
log "done: $OUT/summary.md"
