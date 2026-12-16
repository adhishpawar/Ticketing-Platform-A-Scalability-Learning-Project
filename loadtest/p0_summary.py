"""Builds p0.md for a P0 run: per-step throughput, latency and container CPU, and what limits the ceiling.

Stage 2 observation O6: the first version labelled a step "valid" from k6's CPU alone, while the real
ceiling was the app container. This version names the LIMITING CONTAINER of every step (the one using the
largest share of its own CPUs) and states the calibration result in one line.

Usage: python loadtest/p0_summary.py <run-dir> <comma-separated-steps> <step-seconds>
Each step's CPU is taken from the docker-stats samples inside that step's time window
(first 5 s of a step ignored while the VUs spin up).
"""
import csv
import json
import statistics
import sys
from pathlib import Path

out, steps, step_s = Path(sys.argv[1]), [int(v) for v in sys.argv[2].split(",")], int(sys.argv[3])
env = dict(line.split(": ", 1) for line in (out / "environment.txt").read_text().splitlines() if ": " in line)
start = int(env["k6_started_epoch"])
k6 = json.loads((out / "k6-summary.json").read_text())["metrics"]


def values(name):
    return k6.get(name, {}).get("values", {})


samples = []   # (epoch, container, cpu%)
path = out / "docker-stats.csv"
for row in csv.reader(path.read_text(errors="replace").splitlines()) if path.exists() else []:
    if len(row) >= 3:
        try:
            samples.append((int(row[0]), row[1], float(row[2].rstrip("%"))))
        except ValueError:
            pass


def cpu(container_part, t0, t1):
    vals = [c for (t, name, c) in samples if container_part in name and t0 <= t <= t1]
    return (statistics.mean(vals), max(vals)) if vals else (None, None)


def f(v, d=1):
    return "n/a" if v is None else f"{v:.{d}f}"


rows, valid_up_to, steps_data = [], None, []
for i, vus in enumerate(steps):
    t0 = start + i * (step_s + 5) + 5
    t1 = start + i * (step_s + 5) + step_s
    reqs = values(f"http_reqs{{step:{vus}}}").get("count", 0)
    lat = values(f"http_req_duration{{step:{vus}}}")
    failed = values(f"http_req_failed{{step:{vus}}}").get("rate", 0)
    k6_avg, k6_max = cpu("k6", t0, t1)
    app_avg, app_max = cpu("app", t0, t1)
    pg_avg, pg_max = cpu("postgres", t0, t1)
    # Every container has 2 CPUs (cpuset), i.e. 200 % in docker's unit. Share of its own CPUs, per container.
    shares = {name: avg / 200 * 100 for name, avg in (("k6", k6_avg), ("app", app_avg), ("postgres", pg_avg)) if avg is not None}
    limiting, limiting_pct = max(shares.items(), key=lambda kv: kv[1]) if shares else (None, None)
    # k6 has 2 CPUs: 70 % of them is 140 % in docker's "100 % = one CPU" unit.
    valid = k6_avg is not None and k6_avg <= 140 and failed == 0
    if valid:
        valid_up_to = vus
    steps_data.append(dict(vus=vus, rps=reqs / step_s, valid=valid, limiting=limiting, limiting_pct=limiting_pct,
                           k6_pct=shares.get("k6"), app_pct=shares.get("app"), postgres_pct=shares.get("postgres")))
    rows.append(f"| {vus} | {reqs / step_s:.0f} | {f(lat.get('avg'))} | {f(lat.get('p(95)'))} | {f(lat.get('p(99)'))} | "
                f"{f(lat.get('max'))} | {failed * 100:.2f} % | {f(k6_avg, 0)} / {f(k6_max, 0)} | "
                f"{f(app_avg, 0)} / {f(app_max, 0)} | {f(pg_avg, 0)} / {f(pg_max, 0)} | "
                f"{limiting or 'n/a'} ({f(limiting_pct, 0)} %) | {'yes' if valid else 'NO'} |")

# Calibration result: the step with the highest throughput among the k6-valid steps, and what limited it.
valid_steps = [d for d in steps_data if d["valid"]]
best = max(valid_steps, key=lambda d: d["rps"]) if valid_steps else None
if best is None:
    calibration = "No step was valid: the load generator itself was the limit at every step."
elif best["limiting_pct"] is not None and best["limiting_pct"] >= 85:
    calibration = (f"**Calibration: ceiling about {best['rps']:.0f} req/s at {best['vus']} VUs, limited by the "
                   f"`{best['limiting']}` container ({best['limiting_pct']:.0f} % of its 2 CPUs).**")
else:
    calibration = (f"**Calibration: highest valid throughput {best['rps']:.0f} req/s at {best['vus']} VUs, but no container "
                   f"was saturated (highest: `{best['limiting']}` at {best['limiting_pct']:.0f} % of its 2 CPUs): "
                   "the limit is elsewhere (Docker VM, network, or k6 internals). NOT VERIFIED which.**")
(out / "p0.json").write_text(json.dumps(dict(steps=steps_data, highest_valid_vus=valid_up_to, calibration=calibration), indent=2))

lines = [
    f"# P0: generator and environment ceiling ({out.name})", "",
    "k6 with no think time against `GET /actuator/health` (no business logic). "
    "CPU in docker's unit: 100 % = one CPU (k6 and the app each have 2 CPUs).", "",
    "| VUs | Requests/s | Mean (ms) | p95 | p99 | Max | Failed | k6 CPU avg / max | App CPU avg / max | PostgreSQL CPU avg / max | Limiting container (share of its 2 CPUs) | k6 valid (k6 CPU <= 70 % of its 2 CPUs, no errors) |",
    "|---|---|---|---|---|---|---|---|---|---|---|---|",
    *rows, "",
    calibration, "",
    f"Highest step where k6 stayed within its limits: {valid_up_to if valid_up_to is not None else 'none'} VUs. "
    "Stepping the workload beyond the point where k6 CPU exceeds 70 % would measure the load generator, "
    "not the application (plan §7.4 validity rule).", "",
]
(out / "p0.md").write_text("\n".join(lines), encoding="utf-8")
print("\n".join(lines))
