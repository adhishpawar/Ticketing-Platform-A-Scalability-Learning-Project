-- Database statistics for the run (counters were reset just before the load started).
\pset footer off

\echo '== dataset'
select (select count(*) from event) as events,
       (select count(*) from booking) as bookings,
       pg_size_pretty(pg_database_size(current_database())) as database_size;

\echo '== pg_stat_database'
select xact_commit, xact_rollback, deadlocks, blks_read, blks_hit,
       round(100.0 * blks_hit / nullif(blks_hit + blks_read, 0), 2) as cache_hit_pct,
       temp_files, conflicts
from pg_stat_database
where datname = current_database();

\echo '== pg_stat_statements (application statements, by total time)'
select calls,
       round(total_exec_time::numeric, 1) as total_ms,
       round(mean_exec_time::numeric, 3) as mean_ms,
       round(max_exec_time::numeric, 3) as max_ms,
       rows,
       left(regexp_replace(query, '\s+', ' ', 'g'), 140) as query
from pg_stat_statements
where dbid = (select oid from pg_database where datname = current_database())
  and query !~* '(pg_stat|pg_locks|pg_database|current_setting|^set |^show |^begin|^commit|^rollback)'
order by total_exec_time desc
limit 25;

\echo '== pg_stat_statements totals'
select sum(calls) as statement_calls,
       round(sum(total_exec_time)::numeric, 1) as total_exec_ms
from pg_stat_statements
where dbid = (select oid from pg_database where datname = current_database())
  and query !~* '(pg_stat|pg_locks|pg_database|current_setting|^set |^show |^begin|^commit|^rollback)';
