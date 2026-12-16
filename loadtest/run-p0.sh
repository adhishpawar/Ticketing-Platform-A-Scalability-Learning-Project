#!/usr/bin/env bash
# P0: generator and environment ceiling (docs/05-stage-2-plan.md §7.2; rerun for Stage 3, docs/06-stage-3-plan.md §7.5).
#   Fresh app + empty database -> k6 steps 10..800 VUs with no think time against
#   /actuator/health -> per-step throughput, latency and container CPU -> results/<RESULTS_ROOT, default stage-3>/p0/<run id>/p0.md
#   p0.md names the LIMITING container of each step and states the calibration result in one line.
#
# Usage: loadtest/run-p0.sh [step-seconds=30]
# The result answers: how many requests per second can this laptop, Docker VM and k6 deliver
# before k6 itself (CPU > 70 % of its 2 CPUs) or the app container saturates? Stepping the real
# workload beyond that point would measure the environment, not the application.
set -euo pipefail
export MSYS_NO_PATHCONV=1

cd "$(dirname "$0")/.."
STEP_S="${1:-30}"
STEP_VUS="10,25,50,100,200,400,800"

set -a; . ./.env; set +a
RUN_ID="$(date -u +%Y%m%dT%H%M%SZ)-$(git rev-parse --short HEAD)"
OUT="results/${RESULTS_ROOT:-stage-3}/p0/${RUN_ID}"
mkdir -p "$OUT/diagnostics"
export DIAGNOSTICS_DIR="./$OUT/diagnostics" K6_RESULTS_DIR="./$OUT" K6_MEM=1g
COMPOSE="docker compose --profile loadtest"
log() { echo "[$(date -u +%H:%M:%S)] $*"; }

log "P0 run $RUN_ID (steps $STEP_VUS, ${STEP_S}s each)"
./mvnw -B -q -DskipTests package
$COMPOSE build -q app
$COMPOSE up -d --wait postgres
$COMPOSE up -d --wait --force-recreate app

{
  echo "run_id: $RUN_ID"
  echo "git_commit: $(git rev-parse HEAD)"
  echo "git_dirty: $(git status --porcelain | grep -vc '^?? results/' || true)"
  echo "steps: $STEP_VUS (each ${STEP_S}s, 5 s gap)"
  echo "docker: $(docker version --format '{{.Server.Version}}') vm_cpus=$(docker info --format '{{.NCPU}}') vm_mem_bytes=$(docker info --format '{{.MemTotal}}')"
  echo "power: $(powershell.exe -NoProfile -ExecutionPolicy Bypass -File loadtest/power-mode.ps1 2>/dev/null | tr -d '\r' || echo unknown)"
  echo "cpusets: k6=0,1 app=2,3 postgres=4,5"
} > "$OUT/environment.txt"

( while true; do
    docker stats --no-stream --format "$(date -u +%s),{{.Name}},{{.CPUPerc}},{{.MemUsage}}" 2>/dev/null
    sleep 2
  done ) > "$OUT/docker-stats.csv" &
STATS_PID=$!
trap 'kill $STATS_PID 2>/dev/null || true' EXIT

T_START=$(date -u +%s)
$COMPOSE run --rm -e STEP_VUS="$STEP_VUS" -e STEP_S="$STEP_S" k6 run --quiet /scripts/p0.js > "$OUT/k6-stdout.txt" 2>&1 || true
kill $STATS_PID 2>/dev/null || true
echo "k6_started_epoch: $T_START" >> "$OUT/environment.txt"
echo "step_seconds: $STEP_S" >> "$OUT/environment.txt"
$COMPOSE stop app > /dev/null

python loadtest/p0_summary.py "$OUT" "$STEP_VUS" "$STEP_S"
log "done: $OUT/p0.md"
