"""Checks a contention run: API outcomes vs database, overbooking, and latency same vs spread.

Stage 3: the unit of inventory is the price tier. The RESULT lines and db-events.csv are keyed by tier id
(the "event" names below are tiers).

Usage: python loadtest/contention_check.py <out-dir> <rounds> <capacity>
Writes summary.md in <out-dir>; exits 1 if any correctness check fails.
"""
import csv
import json
import statistics
import sys
from pathlib import Path

out, rounds, capacity = Path(sys.argv[1]), int(sys.argv[2]), int(sys.argv[3])

results = []
for log in sorted(out.glob("k6-*-r*.log")):
    for line in log.read_text(errors="replace").splitlines():
        if line.startswith("RESULT,"):
            _, mode, rnd, event, vu, qty, status, code, ref, ms = line.split(",")
            results.append(dict(mode=mode, round=int(rnd), event=int(event), vu=int(vu), qty=int(qty),
                                status=int(status), code=code, ref=ref, ms=float(ms)))

db_events = {int(r[0]): dict(capacity=int(r[1]), booked=int(r[2]), rows_sum=int(r[3]), rows=int(r[4]))
             for r in csv.reader((out / "db-events.csv").read_text().splitlines()) if r}
db_refs = {r[0]: (int(r[1]), int(r[2])) for r in csv.reader((out / "db-bookings.csv").read_text().splitlines()) if r}
invariant_violations = int((out / "invariants.txt").read_text().strip() or -1)


def pct(values, p):
    if not values:
        return None
    values = sorted(values)
    k = (len(values) - 1) * p
    lo, hi = int(k), min(int(k) + 1, len(values) - 1)
    return values[lo] + (values[hi] - values[lo]) * (k - lo)


def peak_locks(mode, rnd):
    path = out / f"locks-{mode}-r{rnd}.csv"
    rows = [r for r in csv.reader(path.read_text().splitlines()) if len(r) == 4] if path.exists() else []
    return max((int(r[1]) for r in rows), default=0), len(rows)


def pool(mode, rnd):
    path = out / f"pool-{mode}-r{rnd}.txt"
    values = {}
    if path.exists():
        for line in path.read_text().splitlines():
            name, _, value = line.rpartition(" ")
            values[name.split("{")[0]] = max(values.get(name.split("{")[0], 0.0), float(value))
    return values


failures, rows = [], []
for mode in ["same", "spread"]:
    for rnd in range(1, rounds + 1):
        rs = [r for r in results if r["mode"] == mode and r["round"] == rnd]
        if not rs:
            failures.append(f"{mode} r{rnd}: no results")
            continue
        acc = [r for r in rs if r["status"] == 201]
        rej = [r for r in rs if r["status"] == 409]
        other = [r for r in rs if r["status"] not in (201, 409)]
        events = sorted({r["event"] for r in rs})
        booked = sum(db_events[e]["booked"] for e in events)
        rows_sum = sum(db_events[e]["rows_sum"] for e in events)
        acc_qty = sum(r["qty"] for r in acc)
        over = [e for e in events if db_events[e]["booked"] > db_events[e]["capacity"]]
        refs_ok = all(r["ref"] in db_refs and db_refs[r["ref"]] == (r["event"], r["qty"]) for r in acc)
        rej_codes_ok = all(r["code"] == "TICKETS_UNAVAILABLE" for r in rej)
        rows_match = sum(db_events[e]["rows"] for e in events) == len(acc)
        if mode == "same":
            # Sold out: a request is rejected only if it no longer fits
            fully_used = db_events[events[0]]["booked"] >= capacity - 3
        else:
            fully_used = True
        checks = {
            "no_5xx_or_other": not other,
            "no_overbooking": not over,
            "db_counter_equals_accepted_qty": booked == acc_qty,
            "db_rows_equal_counter": rows_sum == booked,
            "every_accepted_ref_in_db": refs_ok,
            "rejected_created_no_rows": rows_match,
            "rejections_are_capacity": rej_codes_ok,
            "capacity_used_before_rejecting": fully_used,
        }
        for name, ok in checks.items():
            if not ok:
                failures.append(f"{mode} r{rnd}: {name}")
        lat = [r["ms"] for r in rs]
        locks, samples = peak_locks(mode, rnd)
        p = pool(mode, rnd)
        rows.append(dict(mode=mode, round=rnd, requests=len(rs), accepted=len(acc), rejected=len(rej), other=len(other),
                         booked=booked, capacity_total=capacity * len(events), p50=pct(lat, .5), p95=pct(lat, .95),
                         p99=pct(lat, .99), max=max(lat), peak_lock_waits=locks, lock_samples=samples,
                         acquire_max_ms=p.get("hikaricp_connections_acquire_seconds_max", 0) * 1000,
                         hold_max_ms=p.get("hikaricp_connections_usage_seconds_max", 0) * 1000,
                         checks=checks))

if invariant_violations != 0:
    failures.append(f"verify-invariants.sql: {invariant_violations} violations")


def agg(mode, key):
    vals = [r[key] for r in rows if r["mode"] == mode]
    return statistics.median(vals) if vals else None


def f(v, d=1):
    return "n/a" if v is None else f"{v:.{d}f}"


lines = [f"# Contention check: {out.name}", "",
         f"Verdict: **{'PASS: no concurrency bug detected' if not failures else 'FAIL'}**", ""]
if failures:
    lines += ["Failures:", *[f"- {x}" for x in failures], ""]
lines += ["| Mode | Round | Requests | Accepted | Rejected | Other | Booked / capacity | p50 | p95 | p99 | Max (ms) | Peak lock waits | Pool acquire max (ms) | Conn hold max (ms) |",
          "|---|---|---|---|---|---|---|---|---|---|---|---|---|---|"]
for r in rows:
    lines.append(f"| {r['mode']} | {r['round']} | {r['requests']} | {r['accepted']} | {r['rejected']} | {r['other']} | "
                 f"{r['booked']} / {r['capacity_total']} | {f(r['p50'])} | {f(r['p95'])} | {f(r['p99'])} | {f(r['max'])} | "
                 f"{r['peak_lock_waits']} | {f(r['acquire_max_ms'])} | {f(r['hold_max_ms'])} |")
lines += ["", "Median over rounds:", "",
          "| Mode | p50 | p95 | p99 | Max | Peak lock waits |", "|---|---|---|---|---|---|",
          *[f"| {m} | {f(agg(m, 'p50'))} | {f(agg(m, 'p95'))} | {f(agg(m, 'p99'))} | {f(agg(m, 'max'))} | {agg(m, 'peak_lock_waits')} |"
            for m in ["same", "spread"]],
          "", f"Invariant violations (whole database): {invariant_violations}", ""]
(out / "summary.md").write_text("\n".join(lines), encoding="utf-8")
(out / "summary.json").write_text(json.dumps(dict(rows=rows, failures=failures), indent=2))
print("\n".join(lines))
sys.exit(1 if failures else 0)
