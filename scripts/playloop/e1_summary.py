#!/usr/bin/env python3
"""Turn the E1 bot's RPG_E1_BOT_RUN lines in a play loop log into a summary table (experiment E1, decision 0009).

Usage: e1_summary.py <client.log> <out.md>
Checks the pass criteria the log can measure, per style: every run a kill in 2 to 5 minutes, no basic-attack-only
stretch over 20 seconds, every hit named by its pattern, run 3 faster than run 1. The bot plays by a fixed rule and
does not learn, so "run 3 faster" says little here, and it cannot judge fun or whether a person wants one more run.
Exits 0 even when a criterion fails: it reports, a person decides. Exits 1 only when there is nothing to report.
"""
import re
import sys

RUN = re.compile(r"RPG_E1_BOT_RUN (.*)")
FIELD = re.compile(r"(\w+)=(\S+)")
MIN_S, MAX_S, BASIC_ONLY_MAX_S = 120.0, 300.0, 20.0


def parse(log_path):
    runs = []
    with open(log_path, encoding="utf-8", errors="replace") as log:
        for line in log:
            if m := RUN.search(line):
                runs.append(dict(FIELD.findall(m.group(1))))
    return runs


def checks(runs):
    """Per style: list of (criterion, ok, detail)."""
    by_style = {}
    for r in runs:
        by_style.setdefault(r["style"], []).append(r)
    result = {}
    for style, rs in by_style.items():
        rs.sort(key=lambda r: int(r["run"]))
        rows = []
        times = [float(r["fight_s"]) for r in rs]
        kills = all(r["outcome"] == "KILL" for r in rs)
        in_range = all(MIN_S <= t <= MAX_S for t in times)
        rows.append(("kill in 2-5 min", kills and in_range,
                     ", ".join(f"{r['outcome'].lower()} {float(r['fight_s']):.0f}s" for r in rs)))
        longest = max(float(r["longest_basic_only_s"]) for r in rs)
        rows.append(("no basic-only stretch over 20 s", longest <= BASIC_ONLY_MAX_S, f"longest {longest:.1f}s"))
        named = all(r["hits"] == "-" or all(":" in h for h in r["hits"].split(",")) for r in rs)
        rows.append(("every hit named by its pattern", named, "; ".join(f"run {r['run']}: {r['hits']}" for r in rs)))
        if len(rs) >= 3:
            rows.append(("run 3 faster than run 1 (bot does not learn)", times[2] < times[0],
                         f"{times[0]:.0f}s -> {times[2]:.0f}s"))
        rows.append(("wants one more run", None, "the bot cannot judge this"))
        result[style] = rows
    return result


def write(out, runs):
    with open(out, "w", encoding="utf-8") as f:
        f.write("# E1 bot runs\n\n")
        f.write("| style | run | seed | outcome | fight s | longest basic-only s | hits taken | parries | perfect dodges "
                "| counters | groggies | skills | damage taken |\n")
        f.write("|---|---|---|---|---|---|---|---|---|---|---|---|---|\n")
        for r in runs:
            f.write(f"| {r['style']} | {r['run']} | {r['seed']} | {r['outcome']} | {r['fight_s']} | "
                    f"{r['longest_basic_only_s']} | {r['hits']} | {r['parries']} | {r['perfect_dodges']} | "
                    f"{r['counters']} | {r['groggies']} | {r['skills']} | {r['damage_taken']} |\n")
        for style, rows in checks(runs).items():
            f.write(f"\n## {style}\n\n| criterion | result | detail |\n|---|---|---|\n")
            for name, ok, detail in rows:
                mark = "n/a" if ok is None else ("pass" if ok else "fail")
                f.write(f"| {name} | {mark} | {detail} |\n")
        f.write("\nThe bot defends on time on about 70% of telegraphs, too early on 12% and not at all on the rest, "
                "the same for every run. It cannot judge fun or whether a person wants one more run.\n")


def main(argv):
    if len(argv) != 3:
        sys.exit(__doc__)
    runs = parse(argv[1])
    write(argv[2], runs)
    print(f"E1 bot runs: {len(runs)}")
    return 0 if runs else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
