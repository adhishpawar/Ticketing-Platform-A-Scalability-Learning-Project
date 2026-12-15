#!/usr/bin/env bash
# One load-test run, identical every time (docs/02-stage-1-plan.md §10, docs/05-stage-2-plan.md §7.2):
#   build -> fresh app JVM -> reset data (B: reset + seed + ANALYZE; C: copy the template database)
#   -> reset stats -> k6 (warm-up + steady)
#   -> collect k6, Prometheus, PostgreSQL, container and JVM diagnostics -> verify invariants.
#
# Usage: loadtest/run.sh --scenario stage2 --dataset B [options]     (Stage 2 workload on dataset B, 1,000 customers)
#        loadtest/run.sh --scenario stage3 --dataset C [options]     (Stage 3 workload on dataset C, 500,000 customers)
#   Dataset C is restored from a template database: build it once with loadtest/dataset-c.sh build.
#   (The Stage 1 scenario and dataset A predate customers and categories and are not maintained:
#    use the Stage 1 tag to repeat them.)
#   --vus N          virtual users (default 50)
#   --ramp S --hold S --steady S   phase lengths in seconds (default 60 / 60 / 600)
#   --min-warmup-requests N   lengthen the warm-up hold until at least N requests are expected before
#                    measuring (plan S3 section 7.3: 3000 for the step runs); the summary checks the real count
#   --smoke          harness check (30 s + 30 s + 60 s); not a measurement
#   --diagnostics    run D: Spring "diagnostics" profile (Hibernate statistics) and JFR "profile"
#                    settings. Never use it for a measurement run.
#   --label NAME     results go to results/<RESULTS_ROOT>/NAME/<run id>
#                    (RESULTS_ROOT defaults to stage-2 for stage2, stage-3 for stage3)
#                    (default: <scenario>-<dataset>-<vus>vu)
#
# Examples (docs/06-stage-3-plan.md §7.2):
#   A1  loadtest/run.sh --scenario stage2 --dataset B --label a1
#   A3  loadtest/run.sh --scenario stage3 --dataset C --ramp 60 --hold 60 --label a3
#   S   loadtest/run.sh --scenario stage3 --dataset C --vus 200 --ramp 30 --hold 30 --steady 300 --min-warmup-requests 3000 --label step-200vu
#   D   loadtest/run.sh --scenario stage3 --dataset C --vus 400 --ramp 30 --hold 30 --steady 300 --min-warmup-requests 3000 --diagnostics --label diag-400vu
set -euo pipefail
export MSYS_NO_PATHCONV=1   # Git Bash on Windows: keep container paths untouched

cd "$(dirname "$0")/.."

SCENARIO="" DATASET="" VUS=50 RAMP_S=60 HOLD_S=60 STEADY_S=600 SMOKE=0 DIAGNOSTICS=0 LABEL="" MIN_WARMUP=0
while [[ $# -gt 0 ]]; do
  case "$1" in
    --scenario)    SCENARIO="$2"; shift 2 ;;
    --dataset)     DATASET="$2"; shift 2 ;;
    --vus)         VUS="$2"; shift 2 ;;
    --ramp)        RAMP_S="$2"; shift 2 ;;
    --hold)        HOLD_S="$2"; shift 2 ;;
    --steady)      STEADY_S="$2"; shift 2 ;;
    --min-warmup-requests) MIN_WARMUP="$2"; shift 2 ;;
    --smoke)       SMOKE=1; shift ;;
    --diagnostics) DIAGNOSTICS=1; shift ;;
    --label)       LABEL="$2"; shift 2 ;;
    *) echo "unknown option: $1" >&2; exit 2 ;;
  esac
done
case "$SCENARIO/$DATASET" in
  stage2/B|stage3/C) ;;
  stage1/*|*/A) echo "the Stage 1 scenario and dataset A predate customers: use the Stage 1 tag" >&2; exit 2 ;;
  *) echo "supported: --scenario stage2 --dataset B, or --scenario stage3 --dataset C" >&2; exit 2 ;;
esac
if [[ $SMOKE == 1 ]]; then RAMP_S=30 HOLD_S=30 STEADY_S=60; fi
# Warm-up scaled to the step (Stage 2 observation O3: a short warm-up under-warms low-load steps). A closed
# user issues about one request per 10 s plus its response time, so the warm-up (ramp 0 -> VUS, then hold)
# sends about VUS / 10.5 * (ramp / 2 + hold) requests. 12 s per request leaves a margin; summarize.py
# checks the real count.
if (( MIN_WARMUP > 0 )); then
  NEED_HOLD=$(python -c "import math; print(max(0, math.ceil($MIN_WARMUP * 12 / $VUS - $RAMP_S / 2)))")
  if (( NEED_HOLD > HOLD_S )); then echo "warm-up hold lengthened from ${HOLD_S}s to ${NEED_HOLD}s for at least $MIN_WARMUP requests at $VUS VUs"; HOLD_S=$NEED_HOLD; fi
fi

case "$SCENARIO" in stage2) K6_SCRIPT=stage2.js ;; stage3) K6_SCRIPT=stage3.js ;; esac
case "$DATASET" in B) SEED_FILE=loadtest/data/seed-stage2.sql ;; C) SEED_FILE=loadtest/data/seed-stage3.sql ;; esac
RESULTS_ROOT="${RESULTS_ROOT:-$([[ $SCENARIO == stage3 ]] && echo stage-3 || echo stage-2)}"

set -a; . ./.env; set +a
# One password for every seeded customer (a local, fake value; see .env.example).
LOADTEST_PASSWORD="${LOADTEST_PASSWORD:-loadtest-password}"
export LOADTEST_PASSWORD   # dataset-c.sh fingerprints it
MODE=baseline; SUFFIX=""
if [[ $SMOKE == 1 ]]; then MODE=smoke; SUFFIX="-smoke"; fi
[[ $DIAGNOSTICS == 1 ]] && SUFFIX="${SUFFIX}-diag"
LABEL="${LABEL:-${SCENARIO}-${DATASET}-${VUS}vu}"
RUN_ID="$(date -u +%Y%m%dT%H%M%SZ)-$(git rev-parse --short HEAD)${SUFFIX}"
OUT="results/${RESULTS_ROOT}/${LABEL}/${RUN_ID}"
mkdir -p "$OUT/diagnostics"
export DIAGNOSTICS_DIR="./$OUT/diagnostics" K6_RESULTS_DIR="./$OUT"
if [[ $DIAGNOSTICS == 1 ]]; then export APP_PROFILES=diagnostics JFR_SETTINGS=profile; fi
# k6 holds one connection and one timer set per VU: give it more memory for large steps.
if (( VUS >= 400 )); then export K6_MEM=${K6_MEM:-1g}; fi
COMPOSE="docker compose --profile loadtest"
PSQL="docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -q -U $POSTGRES_USER -d $POSTGRES_DB"
log() { echo "[$(date -u +%H:%M:%S)] $*"; }

log "run $RUN_ID ($SCENARIO, dataset $DATASET, $VUS VUs, $MODE${DIAGNOSTICS:+, diagnostics=$DIAGNOSTICS})"
log "building application jar and image"
./mvnw -B -q -DskipTests package
$COMPOSE build -q app

log "starting postgres"
$COMPOSE up -d --wait postgres
if [[ $DATASET == C ]]; then
  # Dataset C: a copy of the template database (about a minute) instead of the ten-minute seed.
  # The app is stopped while the copy is made and starts afterwards on the restored data.
  log "restoring dataset C from the template database"
  RESTORE_T0=$(date -u +%s)
  loadtest/dataset-c.sh restore
  RESTORE_SECONDS=$(( $(date -u +%s) - RESTORE_T0 ))
  TEMPLATE_STAMP=$(loadtest/dataset-c.sh comment)
fi
log "starting a fresh app JVM and prometheus"
$COMPOSE up -d --wait --force-recreate app
$COMPOSE up -d --wait prometheus

if [[ $DATASET == B ]]; then
  log "resetting and seeding dataset $DATASET ($SEED_FILE)"
  $PSQL < loadtest/data/reset.sql
  SEED_T0=$(date -u +%s)
  $PSQL -v pw="$LOADTEST_PASSWORD" < "$SEED_FILE"
  $PSQL -c "vacuum analyze"
  $PSQL -c "checkpoint"   # flush the seed's dirty buffers so they do not disturb the load
  SEED_SECONDS=$(( $(date -u +%s) - SEED_T0 ))
else
  SEED_SECONDS=$(echo "$TEMPLATE_STAMP" | tr ' ' '\n' | sed -n 's/^seed_seconds=//p')   # what building the template took
fi
SEED_BOOKINGS=$($PSQL -At -c "select count(*) from booking")
SEED_CUSTOMERS=$($PSQL -At -c "select count(*) from customer")
# Observability only (not application schema, so not a Flyway migration).
$PSQL -c "create extension if not exists pg_stat_statements"
$PSQL -c "select pg_stat_statements_reset(); select pg_stat_reset();" > /dev/null

UPCOMING_EVENTS="(select json_agg(json_build_object('id', e.id,
                   'tiers', (select json_agg(t.id order by t.sort_order) from price_tier t where t.event_id = e.id))
                 order by e.id) from event e where e.starts_at > now())"
if [[ $SCENARIO == stage2 ]]; then
  log "writing k6 targets (upcoming events with their tiers, all venues)"
  $PSQL -At -c "select json_build_object('events', $UPCOMING_EVENTS, 'venues', (select json_agg(id order by id) from venue))" > "$OUT/targets.json"
else
  # Stage 3 also searches by city, date and category. "today" is the database's UTC date.
  log "writing k6 targets (upcoming events with their tiers, venues, cities, categories, today)"
  $PSQL -At -c "select json_build_object('today', (now() at time zone 'utc')::date, 'events', $UPCOMING_EVENTS,
      'venues', (select json_agg(id order by id) from venue),
      'cities', (select json_agg(city order by city) from (select distinct city from venue) c),
      'categories', (select json_agg(id order by id) from category))" > "$OUT/targets.json"
fi

log "recording environment"
{
  echo "run_id: $RUN_ID"
  echo "mode: $MODE"
  echo "scenario: $SCENARIO"
  echo "dataset: $DATASET"
  echo "diagnostics: $DIAGNOSTICS"
  echo "git_commit: $(git rev-parse HEAD)"
  echo "git_dirty: $(git status --porcelain | grep -vc '^?? results/' || true)"
  echo "workload: vus=$VUS mean_think_s=10 ramp_s=$RAMP_S hold_s=$HOLD_S steady_s=$STEADY_S"
  echo "min_warmup_requests: $MIN_WARMUP"
  echo "seed_bookings: $SEED_BOOKINGS"
  echo "seed_customers: $SEED_CUSTOMERS"
  echo "seed_seconds: $SEED_SECONDS"
  if [[ $DATASET == C ]]; then
    echo "dataset_restore_seconds: $RESTORE_SECONDS"
    echo "dataset_template: $TEMPLATE_STAMP"
  fi
  echo "database_size: $($PSQL -At -c 'select pg_size_pretty(pg_database_size(current_database()))')"
  echo "docker: $(docker version --format '{{.Server.Version}}') vm_cpus=$(docker info --format '{{.NCPU}}') vm_mem_bytes=$(docker info --format '{{.MemTotal}}')"
  for img in postgres:18.6 prom/prometheus:v3.13.4 grafana/k6:2.3.0 eclipse-temurin:21.0.12.1_1-jre; do
    echo "image: $img $(docker image inspect --format '{{index .RepoDigests 0}}' "$img" 2>/dev/null || echo unknown)"
  done
  echo "app_image: $(docker image inspect --format '{{.Id}}' ticketing-app:local)"
  echo "app_java_opts: $(docker inspect --format '{{range .Config.Env}}{{println .}}{{end}}' "$($COMPOSE ps -q app)" | grep '^JAVA_OPTS=' | cut -d= -f2-)"
  echo "app_java_version: $($COMPOSE exec -T app java -version 2>&1 | head -1)"
  echo "postgres_version: $($PSQL -At -c 'show server_version')"
  echo "postgres_shared_buffers: $($PSQL -At -c 'show shared_buffers')"
  echo "power: $(powershell.exe -NoProfile -ExecutionPolicy Bypass -File loadtest/power-mode.ps1 2>/dev/null | tr -d '\r' || echo unknown)"   # plan S3 section 7.5 (tests Stage 2 hypothesis H4)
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
log "running k6 $K6_SCRIPT (warm-up ${RAMP_S}s + ${HOLD_S}s, steady ${STEADY_S}s, ${VUS} VUs)"
$COMPOSE run --rm -e SEED_BOOKINGS="$SEED_BOOKINGS" -e CUSTOMERS="$SEED_CUSTOMERS" -e LOADTEST_PASSWORD="$LOADTEST_PASSWORD" -e VUS="$VUS" -e RAMP_S=$RAMP_S -e HOLD_S=$HOLD_S -e STEADY_S=$STEADY_S \
  k6 run --quiet "/scripts/$K6_SCRIPT" | tee "$OUT/k6-stdout.txt"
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
