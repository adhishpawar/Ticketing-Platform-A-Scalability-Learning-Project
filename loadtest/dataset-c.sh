#!/usr/bin/env bash
# Dataset C as a template database, so a run does not wait ~10 minutes for the seed.
#
#   loadtest/dataset-c.sh build     seed dataset C once, then save it as the template database
#   loadtest/dataset-c.sh snapshot  save the database as it is now (already seeded with seed-stage3.sql) as the template
#   loadtest/dataset-c.sh restore   replace the live database with a copy of the template
#   loadtest/dataset-c.sh status    say whether the template exists and still matches the code
#   loadtest/dataset-c.sh comment   print the template's stamp (one line), for the run's environment.txt
#
# Why a template: CREATE DATABASE ... TEMPLATE copies the files, so every run starts from the same
# bytes (same rows, same ids, same statistics, no dead tuples). The seed script is deterministic,
# but a copy removes any doubt and takes about a minute instead of about ten.
#
# The template is stamped (COMMENT ON DATABASE) with a fingerprint of everything that decides what
# is in it: the seed script, the reset script, the Flyway migrations, the scale, the customer count
# and the shared password. If any of them change, `restore` refuses to use it and tells you to
# `build` again. A stale template would silently load-test the wrong data.
#
# The data is dated: the seed places events and bookings relative to the day it ran ("anchor"), and
# the template stores those absolute dates. As the template ages, upcoming events become past ones
# and the 30-day popularity window moves. `restore` therefore refuses a template older than
# DATASET_C_MAX_AGE_DAYS (default 3): rebuild it (about ten minutes) instead of measuring drifted data.
#
# Needs the app stopped while it copies (nothing may be connected to the source database).
# Environment: SEED_SCALE (default 1), SEED_CUSTOMERS (default 500000), LOADTEST_PASSWORD (default
# loadtest-password), POSTGRES_USER / POSTGRES_DB from .env.
set -euo pipefail
export MSYS_NO_PATHCONV=1

cd "$(dirname "$0")/.."
set -a; . ./.env; set +a

SEED_SCALE="${SEED_SCALE:-1}"
SEED_CUSTOMERS="${SEED_CUSTOMERS:-500000}"
LOADTEST_PASSWORD="${LOADTEST_PASSWORD:-loadtest-password}"
MAX_AGE_DAYS="${DATASET_C_MAX_AGE_DAYS:-3}"
TEMPLATE="${POSTGRES_DB}_c_template"
COMPOSE="docker compose --profile loadtest"
# Admin commands run against the maintenance database: nothing can drop the database it is connected to.
ADMIN="docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -q -At -U $POSTGRES_USER -d postgres"
PSQL="docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -q -U $POSTGRES_USER -d $POSTGRES_DB"
log() { echo "[$(date -u +%H:%M:%S)] $*"; }

fingerprint() {
  {
    cat loadtest/data/seed-stage3.sql loadtest/data/reset.sql src/main/resources/db/migration/*.sql
    echo "scale=$SEED_SCALE customers=$SEED_CUSTOMERS"
    echo "password=$LOADTEST_PASSWORD"
  } | sha256sum | cut -c1-16
}

template_comment() { $ADMIN -c "select coalesce(shobj_description(oid, 'pg_database'), '') from pg_database where datname = '$TEMPLATE'"; }
template_exists()  { [[ -n "$($ADMIN -c "select 1 from pg_database where datname = '$TEMPLATE'")" ]]; }

# Value of key=value in the template's stamp.
stamp_value() { template_comment | tr ' ' '\n' | sed -n "s/^$1=//p"; }
age_days() {
  local anchor; anchor=$(stamp_value anchor)
  echo $(( ( $(date -u +%s) - $(date -u -d "$anchor" +%s) ) / 86400 ))
}

stop_app() { $COMPOSE stop app >/dev/null 2>&1 || true; }

# Save the current database as the template. Needs SEED_SECONDS and ANCHOR_DAY (the UTC day the seed ran) in the environment.
save_template() {
  local fp bookings size c0
  fp=$(fingerprint)
  $PSQL -c "create extension if not exists pg_stat_statements"
  $PSQL -c "checkpoint"
  bookings=$($PSQL -At -c "select count(*) from booking")
  size=$($PSQL -At -c "select pg_size_pretty(pg_database_size(current_database()))")
  log "database: $bookings bookings, $size, seed ${SEED_SECONDS}s (fingerprint $fp)"
  if template_exists; then
    $ADMIN -c "alter database $TEMPLATE with is_template false allow_connections true"
    $ADMIN -c "drop database $TEMPLATE"
  fi
  c0=$(date -u +%s)
  # FILE_COPY copies the files; the default strategy would write the whole database to the WAL again.
  $ADMIN -c "create database $TEMPLATE template $POSTGRES_DB strategy file_copy"
  $ADMIN -c "alter database $TEMPLATE with is_template true allow_connections false"
  $ADMIN -c "comment on database $TEMPLATE is 'dataset=C fingerprint=$fp anchor=$ANCHOR_DAY scale=$SEED_SCALE customers=$SEED_CUSTOMERS bookings=$bookings size=$size seed_seconds=$SEED_SECONDS built=$(date -u +%Y-%m-%dT%H:%M:%SZ)'"
  log "template $TEMPLATE saved in $(( $(date -u +%s) - c0 ))s"
}

case "${1:-}" in
  build)
    log "building the dataset C template (scale=$SEED_SCALE customers=$SEED_CUSTOMERS)"
    $COMPOSE up -d --wait postgres
    # The app creates the schema through Flyway: start it once so the migrations have run, then stop it.
    $COMPOSE up -d --wait app
    stop_app
    $PSQL < loadtest/data/reset.sql
    T0=$(date -u +%s); ANCHOR_DAY=$(date -u +%F)
    $PSQL -v pw="$LOADTEST_PASSWORD" -v scale="$SEED_SCALE" -v customers="$SEED_CUSTOMERS" < loadtest/data/seed-stage3.sql
    $PSQL -c "vacuum analyze"      # hint bits and statistics are part of what the template stores
    SEED_SECONDS=$(( $(date -u +%s) - T0 )) ANCHOR_DAY=$ANCHOR_DAY save_template
    ;;

  snapshot)
    # For a database that was just seeded by seed-stage3.sql with the same scale and customers.
    # Pass the seed time with SEED_SECONDS if you measured it.
    $COMPOSE up -d --wait postgres
    stop_app
    $PSQL -c "vacuum analyze"
    # ANCHOR_DAY: the UTC day the seed ran (default: today).
    SEED_SECONDS="${SEED_SECONDS:-unknown}" ANCHOR_DAY="${ANCHOR_DAY:-$(date -u +%F)}" save_template
    ;;

  restore)
    FP=$(fingerprint)
    $COMPOSE up -d --wait postgres
    template_exists || { echo "no template database: run loadtest/dataset-c.sh build" >&2; exit 3; }
    COMMENT=$(template_comment)
    [[ "$COMMENT" == *"fingerprint=$FP "* ]] || {
      echo "the template is stale (it does not match the seed, migrations, scale, customers or password)." >&2
      echo "  template: $COMMENT" >&2
      echo "  now:      fingerprint=$FP scale=$SEED_SCALE customers=$SEED_CUSTOMERS" >&2
      echo "run loadtest/dataset-c.sh build" >&2
      exit 3
    }
    AGE=$(age_days)
    (( AGE <= MAX_AGE_DAYS )) || {
      echo "the template is $AGE days old (limit $MAX_AGE_DAYS): its dates have drifted from 'today'." >&2
      echo "run loadtest/dataset-c.sh build, or set DATASET_C_MAX_AGE_DAYS to accept it knowingly" >&2
      exit 3
    }
    stop_app
    log "restoring $POSTGRES_DB from $TEMPLATE"
    R0=$(date -u +%s)
    $ADMIN -c "drop database if exists $POSTGRES_DB with (force)"
    $ADMIN -c "create database $POSTGRES_DB template $TEMPLATE strategy file_copy"
    $ADMIN -c "checkpoint"   # make the copy durable before the load starts
    log "restored in $(( $(date -u +%s) - R0 ))s: $COMMENT"
    ;;

  comment)
    template_exists || { echo "no template database" >&2; exit 3; }
    template_comment
    ;;

  status)
    $COMPOSE up -d --wait postgres
    if template_exists; then
      echo "template: $(template_comment)"
      echo "age: $(age_days) days (limit $MAX_AGE_DAYS)"
      [[ "$(template_comment)" == *"fingerprint=$(fingerprint) "* ]] && echo "matches the current code" || echo "STALE: does not match the current code"
    else
      echo "no template database"
    fi
    ;;

  *) echo "usage: $0 build | snapshot | restore | status | comment" >&2; exit 2 ;;
esac
