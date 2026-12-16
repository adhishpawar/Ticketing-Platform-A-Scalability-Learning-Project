"""Builds summary.md and summary.json for one run from the k6 summary, Prometheus and samplers.

Usage: python loadtest/summarize.py <run-dir> <steady-from-epoch> <steady-to-epoch> <prometheus-url>
"""
import csv
import json
import re
from datetime import datetime
import sys
import urllib.parse
import urllib.request
from pathlib import Path

MEAN_THINK_S = 10.0

out, t_from, t_to, prom = Path(sys.argv[1]), int(sys.argv[2]), int(sys.argv[3]), sys.argv[4]
window = t_to - t_from
env = dict(line.split(": ", 1) for line in (out / "environment.txt").read_text().splitlines() if ": " in line)
steady_s = int(env["workload"].split("steady_s=")[1])
VUS = int(env["workload"].split("vus=")[1].split()[0])


def prom_query(expr):
    url = f"{prom}/api/v1/query?" + urllib.parse.urlencode({"query": expr, "time": t_to})
    with urllib.request.urlopen(url, timeout=30) as response:
        result = json.load(response)["data"]["result"]
    return float(result[0]["value"][1]) if result else None


def prom_by(expr, label):
    url = f"{prom}/api/v1/query?" + urllib.parse.urlencode({"query": expr, "time": t_to})
    with urllib.request.urlopen(url, timeout=30) as response:
        return {r["metric"].get(label, "?"): float(r["value"][1]) for r in json.load(response)["data"]["result"]}


W = f"[{window}s]"
# Micrometer *_max gauges are decaying maxima (about 2 minutes), so early in the window they can
# still show events from before it. Maxima are therefore read only from the part of the window
# that starts 120 s after its beginning.
MAX_W = f"[{window - 120}s]" if window > 180 else W
APP = 'uri!~"/actuator.*"'
server = {
    "requests_per_s": prom_query(f"sum(increase(http_server_requests_seconds_count{{{APP}}}{W})) / {window}"),
    "p50_ms": prom_query(f"histogram_quantile(0.50, sum by (le) (increase(http_server_requests_seconds_bucket{{{APP}}}{W}))) * 1000"),
    "p95_ms": prom_query(f"histogram_quantile(0.95, sum by (le) (increase(http_server_requests_seconds_bucket{{{APP}}}{W}))) * 1000"),
    "p99_ms": prom_query(f"histogram_quantile(0.99, sum by (le) (increase(http_server_requests_seconds_bucket{{{APP}}}{W}))) * 1000"),
    "status_counts": prom_by(f"sum by (status) (increase(http_server_requests_seconds_count{{{APP}}}{W}))", "status"),
    "process_cpu_avg_pct": prom_query(f"avg_over_time(process_cpu_usage{W}) * 100"),
    "process_cpu_max_pct": prom_query(f"max_over_time(process_cpu_usage{W}) * 100"),
    "heap_used_max_mb": prom_query(f'max_over_time(sum(jvm_memory_used_bytes{{area="heap"}})[{window}s:5s]) / 1048576'),
    # Little's Law, server side: time-averaged requests in flight = total time spent / window.
    "in_flight_avg": prom_query(f"sum(increase(http_server_requests_seconds_sum{{{APP}}}{W})) / {window}"),
    "threads_live_max": prom_query(f"max_over_time(jvm_threads_live_threads{W})"),
    "thread_states_max": prom_by(f"max_over_time(jvm_threads_states_threads{W})", "state"),
    "tomcat_busy_max": prom_query(f"max_over_time(tomcat_threads_busy_threads{W})"),
    "tomcat_current_max": prom_query(f"max_over_time(tomcat_threads_current_threads{W})"),
    "hikari_active_avg": prom_query(f"avg_over_time(hikaricp_connections_active{W})"),
    "hikari_active_max": prom_query(f"max_over_time(hikaricp_connections_active{W})"),
    "hikari_pending_max": prom_query(f"max_over_time(hikaricp_connections_pending{W})"),
    "hikari_acquire_mean_ms": prom_query(f"increase(hikaricp_connections_acquire_seconds_sum{W}) / increase(hikaricp_connections_acquire_seconds_count{W}) * 1000"),
    "hikari_acquire_p99_ms": prom_query(f"histogram_quantile(0.99, sum by (le) (increase(hikaricp_connections_acquire_seconds_bucket{W}))) * 1000"),
    "hikari_acquire_max_ms": prom_query(f"max_over_time(hikaricp_connections_acquire_seconds_max{MAX_W}) * 1000"),
    "hikari_usage_mean_ms": prom_query(f"increase(hikaricp_connections_usage_seconds_sum{W}) / increase(hikaricp_connections_usage_seconds_count{W}) * 1000"),
    "hikari_usage_p99_ms": prom_query(f"histogram_quantile(0.99, sum by (le) (increase(hikaricp_connections_usage_seconds_bucket{W}))) * 1000"),
    "hikari_usage_max_ms": prom_query(f"max_over_time(hikaricp_connections_usage_seconds_max{MAX_W}) * 1000"),
    # Little's Law for the pool: time-averaged connections in use = total hold time / window.
    "hikari_in_use_avg": prom_query(f"increase(hikaricp_connections_usage_seconds_sum{W}) / {window}"),
    "hikari_timeouts": prom_query(f"increase(hikaricp_connections_timeout_total{W})"),
}

# GC pauses inside the window, from the GC log itself (authoritative, unlike decaying gauges).
gc_pauses, gc_collector = [], None
gc_log = out / "diagnostics" / "gc.log"
if gc_log.exists():
    for line in gc_log.read_text(errors="replace").splitlines():
        if gc_collector is None and "] Using " in line:
            gc_collector = line.split("] Using ", 1)[1].strip()
        m = re.match(r"\[([^\]]+)\].*\] GC\(\d+\) (Pause [^0-9]*?) .* ([0-9.]+)ms$", line)
        if m:
            ts = datetime.strptime(m.group(1), "%Y-%m-%dT%H:%M:%S.%f%z").timestamp()
            if t_from <= ts <= t_to:
                gc_pauses.append((m.group(2).strip(), float(m.group(3))))
server["gc_collector"] = gc_collector
server["gc_pause_count"] = len(gc_pauses)
server["gc_pause_total_ms"] = sum(p for _, p in gc_pauses)
server["gc_pause_max_ms"] = max((p for _, p in gc_pauses), default=0.0)
server["gc_full_count"] = sum(1 for kind, _ in gc_pauses if "Full" in kind)

k6 = json.loads((out / "k6-summary.json").read_text())["metrics"]
# Endpoints are whatever the scenario tagged (setup traffic excluded), in a stable order.
ENDPOINTS = sorted({m.group(1) for key in k6
                    if (m := re.fullmatch(r"http_req_duration\{scenario:steady,name:(.+)\}", key)) and m.group(1) != "setup"})


def k6_values(name):
    return k6.get(name, {}).get("values", {})


steady_reqs = k6_values("http_reqs{scenario:steady}").get("count", 0)
duration = k6_values("http_req_duration{scenario:steady}")
# Throughput X is measured server-side over the trimmed steady window: an exact time window.
# (k6's steady count also includes requests from iterations that finish during the graceful stop.)
measured_x = server["requests_per_s"] or 0.0
predicted_x = VUS / (MEAN_THINK_S + duration.get("avg", 0) / 1000)
client = {
    "requests": steady_reqs,
    "measured_x_req_per_s": measured_x,
    "predicted_x_req_per_s": predicted_x,
    "x_ratio": measured_x / predicted_x if predicted_x else None,
    "latency_ms": {k: duration.get(k) for k in ["avg", "med", "p(90)", "p(95)", "p(99)", "max", "count"]},
    "failed_rate": k6_values("http_req_failed{scenario:steady}").get("rate"),
    "checks_rate": k6_values("checks{scenario:steady}").get("rate"),
    "booking_conflicts": k6_values("booking_conflicts{scenario:steady}").get("count", 0),
    "warmup_requests": k6_values("http_reqs{scenario:warmup}").get("count"),
    "endpoints": {e: k6_values(f"http_req_duration{{scenario:steady,name:{e}}}") for e in ENDPOINTS},
}


def sampled(path, columns):
    rows = []
    if path.exists():
        for row in csv.reader(path.read_text().splitlines()):
            if len(row) >= len(columns) and row[0].isdigit() and t_from <= int(row[0]) <= t_to:
                rows.append(dict(zip(columns, row)))
    return rows


containers = {}
for row in sampled(out / "docker-stats.csv", ["ts", "name", "cpu", "mem"]):
    cpu = float(row["cpu"].rstrip("%") or 0)
    containers.setdefault(row["name"], []).append((cpu, row["mem"].split(" / ")[0]))
container_cpu = {name: {"avg_pct": sum(c for c, _ in v) / len(v), "max_pct": max(c for c, _ in v),
                        "mem_last": v[-1][1], "samples": len(v)} for name, v in containers.items()}

pg_rows = sampled(out / "pg-activity.csv", ["ts", "active", "idle", "idle_in_tx", "waiting_locks", "total"])
pg = {key: max((int(r[key]) for r in pg_rows), default=None)
      for key in ["active", "idle", "idle_in_tx", "waiting_locks", "total"]}
pg["samples"] = len(pg_rows)

invariant_violations = int((out / "invariants.txt").read_text().strip() or -1)
k6_container = next((v for n, v in container_cpu.items() if "k6" in n), None)
validity = {
    "unexpected_statuses_zero": client["failed_rate"] == 0,
    "checks_all_passed": client["checks_rate"] == 1,
    "throughput_matches_model_within_10pct": client["x_ratio"] is not None and abs(client["x_ratio"] - 1) <= 0.10,
    "k6_cpu_max_below_70pct_of_2_cpus": k6_container is not None and k6_container["max_pct"] < 140,
    "invariants_hold": invariant_violations == 0,
}
# Stage 3: a step run may ask for a minimum number of warm-up requests (Stage 2 observation O3).
min_warmup = int(env.get("min_warmup_requests", 0) or 0)
if min_warmup:
    validity[f"warmup_at_least_{min_warmup}_requests"] = (client["warmup_requests"] or 0) >= min_warmup

summary = {"run": env.get("run_id"), "window_s": window, "client": client, "server": server,
           "containers": container_cpu, "postgres_activity_max": pg, "invariant_violations": invariant_violations,
           "validity": validity}
(out / "summary.json").write_text(json.dumps(summary, indent=2))


def fmt(value, digits=1):
    return "n/a" if value is None else f"{value:.{digits}f}"


lines = [
    f"# Run {env.get('run_id')}",
    "",
    f"Mode: {env.get('mode')} · commit `{env.get('git_commit', '')[:10]}` · analysis window {window} s of steady state",
    "",
    "## Validity checks (not performance targets)",
    "",
    *[f"- {'PASS' if ok else 'FAIL'}: {name}" for name, ok in validity.items()],
    "",
    "## Client side (k6, steady scenario)",
    "",
    "X = server-side requests/s inside the analysis window; prediction uses k6's mean response time R.",
    "",
    "| k6 requests | Measured X (req/s) | Predicted N/(Z+R) | Ratio | Mean | p50 | p90 | p95 | p99 | Max (ms) | 409s |",
    "|---|---|---|---|---|---|---|---|---|---|---|",
    f"| {steady_reqs} | {fmt(measured_x, 2)} | {fmt(predicted_x, 2)} | {fmt(client['x_ratio'], 3)} | "
    f"{fmt(duration.get('avg'))} | {fmt(duration.get('med'))} | {fmt(duration.get('p(90)'))} | "
    f"{fmt(duration.get('p(95)'))} | {fmt(duration.get('p(99)'))} | {fmt(duration.get('max'))} | {client['booking_conflicts']} |",
    "",
    "| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |",
    "|---|---|---|---|---|---|---|",
    *[f"| `{e}` | {int(v.get('count', 0))} | {fmt(v.get('avg'))} | {fmt(v.get('med'))} | {fmt(v.get('p(95)'))} | "
      f"{fmt(v.get('p(99)'))} | {fmt(v.get('max'))} |" for e, v in client["endpoints"].items()],
    "",
    "## Server side (Prometheus, same window)",
    "",
    "| Metric | Value |",
    "|---|---|",
    f"| Requests/s (server) | {fmt(server['requests_per_s'], 2)} |",
    f"| Server latency p50 / p95 / p99 (ms, histogram buckets) | {fmt(server['p50_ms'])} / {fmt(server['p95_ms'])} / {fmt(server['p99_ms'])} |",
    f"| HTTP statuses | {', '.join(f'{k}: {int(round(v))}' for k, v in sorted(server['status_counts'].items()))} |",
    f"| Process CPU avg / max (% of the container's CPUs) | {fmt(server['process_cpu_avg_pct'])} / {fmt(server['process_cpu_max_pct'])} |",
    f"| Requests in flight, time-averaged (Little's Law) | {fmt(server['in_flight_avg'], 3)} |",
    f"| Heap used max (MB, of 512) | {fmt(server['heap_used_max_mb'])} |",
    f"| GC ({server['gc_collector']}, from gc.log): pauses / total / max (ms) / full GCs | {server['gc_pause_count']} / {fmt(server['gc_pause_total_ms'])} / {fmt(server['gc_pause_max_ms'])} / {server['gc_full_count']} |",
    f"| JVM live threads max | {fmt(server['threads_live_max'], 0)} |",
    f"| Thread states max | {', '.join(f'{k}: {int(v)}' for k, v in sorted(server['thread_states_max'].items()))} |",
    f"| Tomcat threads busy max, 5 s samples / current max (of 200) | {fmt(server['tomcat_busy_max'], 0)} / {fmt(server['tomcat_current_max'], 0)} |",
    f"| Hikari connections in use, time-averaged (Little's Law, of 10) | {fmt(server['hikari_in_use_avg'], 3)} |",
    f"| Hikari active, 5 s samples: avg / max | {fmt(server['hikari_active_avg'], 2)} / {fmt(server['hikari_active_max'], 0)} |",
    f"| Hikari pending max | {fmt(server['hikari_pending_max'], 0)} |",
    f"| Hikari acquire mean / p99 / max (ms) | {fmt(server['hikari_acquire_mean_ms'], 3)} / {fmt(server['hikari_acquire_p99_ms'], 2)} / {fmt(server['hikari_acquire_max_ms'], 2)} |",
    f"| Hikari connection hold mean / p99 / max (ms) | {fmt(server['hikari_usage_mean_ms'], 2)} / {fmt(server['hikari_usage_p99_ms'], 2)} / {fmt(server['hikari_usage_max_ms'], 1)} |",
    f"| Hikari timeouts | {fmt(server['hikari_timeouts'], 0)} |",
    "",
    "## Containers (docker stats, 5 s samples; 100 % = one CPU)",
    "",
    "| Container | CPU avg % | CPU max % | Memory (last) | Samples |",
    "|---|---|---|---|---|",
    *[f"| {n} | {fmt(v['avg_pct'])} | {fmt(v['max_pct'])} | {v['mem_last']} | {v['samples']} |"
      for n, v in sorted(container_cpu.items())],
    "",
    "## PostgreSQL (5 s samples, max in window)",
    "",
    f"Connections active {pg['active']} · idle {pg['idle']} · idle in transaction {pg['idle_in_tx']} · "
    f"waiting locks {pg['waiting_locks']} · total {pg['total']} ({pg['samples']} samples). "
    f"Invariant violations: {invariant_violations}. Statement statistics: `db-stats.txt`.",
    "",
]
(out / "summary.md").write_text("\n".join(lines), encoding="utf-8")
print("\n".join(lines))
