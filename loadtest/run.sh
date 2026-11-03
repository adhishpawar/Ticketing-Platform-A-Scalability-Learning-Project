#!/usr/bin/env bash
# One load-test run, identical every time (docs/02-stage-1-plan.md §10, docs/05-stage-2-plan.md §7.2):
#   build -> fresh app JVM -> reset + seed + ANALYZE -> reset stats -> k6 (warm-up + steady)
#   -> collect k6, Prometheus, PostgreSQL, container and JVM diagnostics -> verify invariants.
#
# Usage: loadtest/run.sh --scenario stage1|stage2 --dataset A|B [options]
#   --vus N          virtual users (default 50)
#   --ramp S --hold S --steady S   phase lengths in seconds (default 60 / 60 / 600)
#   --smoke          harness check (30 s + 30 s + 60 s); not a measurement
#   --diagnostics    run D: Spring "diagnostics" profile (Hibernate statistics) and JFR "profile"
#                    settings. Never use it for a measurement run.
#   --label NAME     results go to results/<RESULTS_ROOT=stage-2>/NAME/<run id>
#                    (default: <scenario>-<dataset>-<vus>vu)
#
# Examples (see docs/05-stage-2-plan.md §7.2):
#   A1  loadtest/run.sh --scenario stage1 --dataset A --label a1
#   A2  loadtest/run.sh --scenario stage2 --dataset B --label a2
#   S   loadtest/run.sh --scenario stage2 --dataset B --vus 200 --ramp 30 --hold 30 --steady 300 --label step-200vu
#   D   loadtest/run.sh --scenario stage2 --dataset B --vus 400 --ramp 30 --hold 30 --steady 300 --diagnostics --label diag-400vu
set -euo pipefail
export MSYS_NO_PATHCONV=1   # Git Bash on Windows: keep container paths untouched

cd "$(dirname "$0")/.."

SCENARIO="" DATASET="" VUS=50 RAMP_S=60 HOLD_S=60 STEADY_S=600 SMOKE=0 DIAGNOSTICS=0 LABEL=""
while [[ $# -gt 0 ]]; do
  case "$1" in
    --scenario)    SCENARIO="$2"; shift 2 ;;
    --dataset)     DATASET="$2"; shift 2 ;;
    --vus)         VUS="$2"; shift 2 ;;
    --ramp)        RAMP_S="$2"; shift 2 ;;
    --hold)        HOLD_S="$2"; shift 2 ;;
    --steady)      STEADY_S="$2"; shift 2 ;;
    --smoke)       SMOKE=1; shift ;;
    --diagnostics) DIAGNOSTICS=1; shift ;;
    --label)       LABEL="$2"; shift 2 ;;
    *) echo "unknown option: $1" >&2; exit 2 ;;
  esac
done
[[ "$SCENARIO" == stage1 || "$SCENARIO" == stage2 ]] || { echo "--scenario stage1|stage2 is required" >&2; exit 2; }
[[ "$DATASET" == A || "$DATASET" == B ]] || { echo "--dataset A|B is required" >&2; exit 2; }
[[ "$SCENARIO" == stage1 && "$DATASET" == B ]] && { echo "the Stage 1 scenario needs dataset A" >&2; exit 2; }
if [[ $SMOKE == 1 ]]; then RAMP_S=30 HOLD_S=30 STEADY_S=60; fi

case "$SCENARIO" in stage1) K6_SCRIPT=stage1-baseline.js ;; stage2) K6_SCRIPT=stage2.js ;; esac
case "$DATASET" in A) SEED_FILE=loadtest/data/seed-dataset-a.sql ;; B) SEED_FILE=loadtest/data/seed-stage2.sql ;; esac

set -a; . ./.env; set +a
MODE=baseline; SUFFIX=""
if [[ $SMOKE == 1 ]]; then MODE=smoke; SUFFIX="-smoke"; fi
[[ $DIAGNOSTICS == 1 ]] && SUFFIX="${SUFFIX}-diag"
LABEL="${LABEL:-${SCENARIO}-${DATASET}-${VUS}vu}"
RUN_ID="$(date -u +%Y%m%dT%H%M%SZ)-$(git rev-parse --short HEAD)${SUFFIX}"
OUT="results/${RESULTS_ROOT:-stage-2}/${LABEL}/${RUN_ID}"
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

log "starting postgres, a fresh app JVM and prometheus"
$COMPOSE up -d --wait postgres
$COMPOSE up -d --wait --force-recreate app
$COMPOSE up -d --wait prometheus

log "resetting and seeding dataset $DATASET ($SEED_FILE)"
$PSQL < loadtest/data/reset.sql
SEED_T0=$(date -u +%s)
$PSQL < "$SEED_FILE"
if [[ $DATASET == B ]]; then $PSQL -c "vacuum analyze"; else $PSQL -c "analyze"; fi
$PSQL -c "checkpoint"   # flush the seed's dirty buffers so they do not disturb the load
SEED_SECONDS=$(( $(date -u +%s) - SEED_T0 ))
SEED_BOOKINGS=$($PSQL -At -c "select count(*) from booking")
# Observability only (not application schema, so not a Flyway migration).
$PSQL -c "create extension if not exists pg_stat_statements"
$PSQL -c "select pg_stat_statements_reset(); select pg_stat_reset();" > /dev/null

if [[ $SCENARIO == stage2 ]]; then
  log "writing k6 targets (upcoming events with their tiers, all venues)"
  $PSQL -At -c "select json_build_object(
      'events', (select json_agg(json_build_object('id', e.id,
                   'tiers', (select json_agg(t.id order by t.sort_order) from price_tier t where t.event_id = e.id))
                 order by e.id) from event e where e.starts_at > now()),
      'venues', (select json_agg(id order by id) from venue))" > "$OUT/targets.json"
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
  echo "seed_bookings: $SEED_BOOKINGS"
  echo "seed_seconds: $SEED_SECONDS"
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
$COMPOSE run --rm -e SEED_BOOKINGS="$SEED_BOOKINGS" -e VUS="$VUS" -e RAMP_S=$RAMP_S -e HOLD_S=$HOLD_S -e STEADY_S=$STEADY_S \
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
