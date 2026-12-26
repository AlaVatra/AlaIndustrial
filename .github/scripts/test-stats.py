#!/usr/bin/env python3
"""Self-test for fetch-stats.py — no network, no clock, no test framework.

It runs as the first step of the Stats workflow, so the rules below are checked on
the same morning they are relied upon. Every case here is a bug that actually
reached the site (MOD-520, 2026-08-27):

  * a row for the current, still-growing day was stored as if it were a closed one.
    A dropped schedule then left that stub as "yesterday" and the chart drew a
    crash to 1 download instead of simply ending a day earlier.
  * the catch-up slot must not re-collect when the night run already succeeded:
    counters read at 06:43 would pour hours of TODAY into yesterday's bar.
  * a midday run must not rewrite yesterday either — until MOD-520 an accident
    prevented it (the stub row sat at the end of the file and took another branch).

The Modrinth slot is frozen: its total is carried forward and no new day adds to it.

Usage:  python .github/scripts/test-stats.py
"""
from __future__ import annotations

import datetime
import importlib.util
import json
import pathlib
import sys
import tempfile

SCRIPT = pathlib.Path(__file__).with_name("fetch-stats.py")
YESTERDAY = "2026-08-26"
DAY_BEFORE = "2026-08-25"

calls = {"curseforge": 0}
FROZEN = {"followers": 8, "version": "0.1.246",
          "loaders": {"fabric": 2350, "neoforge": 2330, "forge": 120}}


def load(hour: int):
    """A fresh copy of the collector with the clock frozen and the network faked."""
    spec = importlib.util.spec_from_file_location("fetch_stats_%d" % hour, SCRIPT)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)

    class FrozenDateTime(datetime.datetime):
        @classmethod
        def now(cls, tz=None):
            return datetime.datetime(2026, 8, 27, hour, 30, tzinfo=tz)

    module.datetime.datetime = FrozenDateTime

    def curseforge():
        calls["curseforge"] += 1
        return 4300, {"11": {"name": "v1 [Fabric]", "downloads": 4000},
                      "12": {"name": "v1 [NeoForge]", "downloads": 300}}, "curseforge-site"

    module.fetch_curseforge = curseforge
    return module


def run(hour, series, extra=(), daily=()):
    module = load(hour)
    target = pathlib.Path(tempfile.mkdtemp()) / "stats.json"
    target.write_text(json.dumps({"generated": "2026-08-26T02:10:50Z",
                                  "totals": {"modrinth": 4568, "curseforge": 4146, **FROZEN},
                                  "series": series, "daily": list(daily)}), encoding="utf-8")
    for key in calls:
        calls[key] = 0
    sys.argv = ["fetch-stats.py", "--out", str(target)] + list(extra)
    code = module.main()
    return code, json.loads(target.read_text(encoding="utf-8")), dict(calls)


FAILURES = []


def check(name, condition, detail=""):
    print(("  ok   " if condition else "  FAIL ") + name + (("  <- " + detail) if not condition else ""))
    if not condition:
        FAILURES.append(name)


def main() -> int:
    full = [[DAY_BEFORE, 4568, 4146], [YESTERDAY, 4725, 4229]]
    only_before = [[DAY_BEFORE, 4568, 4146]]

    print("a normal night: yesterday appended, Modrinth frozen, no row for today")
    kept = [["2026-08-24", 70, 40, ""], [DAY_BEFORE, 61, 45, "g"]]
    code, data, _ = run(2, [["2026-08-23", 4430, 4060], ["2026-08-24", 4500, 4100]] + only_before, daily=kept)
    check("exit 0", code == 0)
    check("series ends on yesterday, Modrinth carried",
          data["series"][-1] == [YESTERDAY, 4568, 4300], str(data["series"][-1]))
    check("totals: Modrinth frozen, CurseForge new",
          (data["totals"]["modrinth"], data["totals"]["curseforge"]) == (4568, 4300), str(data["totals"]))
    check("totals keep followers and version",
          {k: data["totals"].get(k) for k in ("followers", "version")} == {"followers": 8, "version": "0.1.246"},
          str(data["totals"]))
    check("the format is unchanged", list(data) == ["generated", "totals", "series", "daily"], str(list(data)))
    check("recorded Modrinth days and their flag are kept",
          [(r[1], "g" in r[3]) for r in data["daily"][:2]] == [(70, False), (61, True)], str(data["daily"]))
    check("the new day has no Modrinth downloads", data["daily"][-1][:3] == [YESTERDAY, 0, 154],
          str(data["daily"][-1]))

    print("the loader split is counted on CurseForge files, or not at all")
    check("split and its source are written",
          (data["totals"]["loaders"], data["totals"]["loaders_source"])
          == ({"fabric": 4000, "neoforge": 300}, "curseforge"), str(data["totals"]))
    split = load(6).loader_split
    check("Forge is not read as NeoForge",
          split({"1": {"name": "v1 [Forge]", "downloads": 5}, "2": {"name": "v1 [NeoForge]", "downloads": 7}})
          == {"forge": 5, "neoforge": 7})
    check("a file with no loader drops the split", split({"1": {"name": "v1", "downloads": 5}}) is None)
    check("no per-file counters, no split", split(None) is None)

    print("--skip-if-current: yesterday complete -> no work at all")
    code, data, net = run(6, list(full), ["--skip-if-current"])
    check("exit 0", code == 0)
    check("series untouched", data["series"] == full, str(data["series"]))
    check("no HTTP request made", net == {"curseforge": 0}, str(net))

    print("--skip-if-current: yesterday missing -> collects")
    code, data, net = run(6, list(only_before), ["--skip-if-current"])
    check("row appended", data["series"][-1] == [YESTERDAY, 4568, 4300], str(data["series"][-1]))
    check("source queried", net == {"curseforge": 1}, str(net))

    print("--skip-if-current: yesterday has no CurseForge figure -> not 'in full'")
    _, data, _ = run(6, [[DAY_BEFORE, 4568, 4146], [YESTERDAY, 4700, None]], ["--skip-if-current"])
    check("row completed", data["series"][-1] == [YESTERDAY, 4700, 4300], str(data["series"][-1]))

    print("--skip-if-current: a stray row dated today does not hide yesterday")
    _, _, net = run(6, full + [["2026-08-27", 4725, None]], ["--skip-if-current"])
    check("still a no-op", net == {"curseforge": 0}, str(net))

    print("rewriting yesterday is allowed in the morning window only")
    _, data, _ = run(0, list(full))
    check("00:30 rewrites", data["series"][-1] == [YESTERDAY, 4725, 4300], str(data["series"][-1]))
    _, data, _ = run(6, list(full))
    check("06:30 rewrites", data["series"][-1] == [YESTERDAY, 4725, 4300], str(data["series"][-1]))
    _, data, _ = run(15, list(full))
    check("15:30 leaves history alone", data["series"][-1] == [YESTERDAY, 4725, 4229],
          str(data["series"][-1]))
    check("15:30 still refreshes the totals", data["totals"]["curseforge"] == 4300,
          str(data["totals"]))
    _, data, _ = run(15, list(full), ["--force"])
    check("--force rewrites at any hour", data["series"][-1] == [YESTERDAY, 4725, 4300],
          str(data["series"][-1]))

    print("a source that stalls past the timeout records nothing and fails the run (2026-09-14, MOD-1063)")
    module = load(2)

    def stalled():
        raise TimeoutError("The read operation timed out")

    module.fetch_curseforge = stalled
    target = pathlib.Path(tempfile.mkdtemp()) / "stats.json"
    target.write_text(json.dumps({"generated": "2026-08-26T02:10:50Z",
                                  "totals": {"modrinth": 4568, "curseforge": 4146},
                                  "series": list(only_before)}), encoding="utf-8")
    sys.argv = ["fetch-stats.py", "--out", str(target)]
    try:
        code = module.main()
    except Exception as exc:  # the regression itself: the error escaped main()
        code = repr(exc)
    check("exit 1", code == 1, str(code))
    data = json.loads(target.read_text(encoding="utf-8"))
    check("no row invented for yesterday", data["series"] == only_before, str(data["series"]))
    healthy = load(6)
    sys.argv = ["fetch-stats.py", "--out", str(target), "--skip-if-current"]
    check("the catch-up run then collects the day",
          healthy.main() == 0 and json.loads(target.read_text(encoding="utf-8"))["series"][-1]
          == [YESTERDAY, 4568, 4300])
    print("a total without per-file counters drops the old loader split")
    fallback = load(2)
    fallback.fetch_curseforge = lambda: (4400, None, "cfwidget")
    sys.argv = ["fetch-stats.py", "--out", str(target)]
    fallback.main()
    totals = json.loads(target.read_text(encoding="utf-8"))["totals"]
    check("no stale split next to a new total",
          totals["curseforge"] == 4400 and "loaders" not in totals and "loaders_source" not in totals, str(totals))
    target.write_text("{}", encoding="utf-8")
    check("a failed first run records nothing",
          module.main() == 1 and target.read_text(encoding="utf-8") == "{}")

    print("CurseForge batches are smoothed, the sum is kept (MOD-749, 2026-10-04)")
    module = load(2)
    # The real fortnight before the +514: three stalled days, then the catch-up.
    raw = [83, 86, 84, 57, 102, 66, 40, 91, 43, 114, 89, 105, 107, 118,
           81, 39, 115, 64, 38, 31, 514]
    smooth, moved = module.smooth_batches([float(v) for v in raw])
    check("sum preserved", abs(sum(smooth) - sum(raw)) < 1e-6, f"{sum(smooth)} vs {sum(raw)}")
    check("catch-up day no longer a spike", smooth[-1] < 2 * 85, f"{smooth[-1]:.0f}")
    check("stalled days lifted", min(smooth[-4:-1]) > 64, str([round(v) for v in smooth[-4:-1]]))
    check("days before the week untouched", smooth[:13] == [float(v) for v in raw[:13]])
    check("moved days flagged", moved[-1] and moved[-2] and not moved[0])
    check("unknown days stay unknown",
          module.smooth_batches([None, None, 50.0])[0][:2] == [None, None])

    print("daily rows: recorded Modrinth days, flags, no unclosed day")
    series = [["2026-10-01", 100, 1000], ["2026-10-02", 160, 1050],
              ["2026-10-04", 260, 1150], ["2026-10-05", 300, None]]
    daily = module.build_daily(series, [["2026-10-02", 58, 50, ""]], "2026-10-05")
    dates = [row[0] for row in daily]
    check("dates", dates == ["2026-10-02", "2026-10-03", "2026-10-04"], str(dates))
    check("the recorded Modrinth day wins", daily[0][1] == 58, str(daily[0]))
    check("gap shared for both", daily[1][1] == 50 and daily[1][2] == 50 and daily[1][3] == "eg",
          str(daily[1]))
    check("today never drawn", "2026-10-05" not in dates)
    daily = module.build_daily(series, [], "2026-10-06")
    check("unknown CurseForge stays null", daily[-1][2] is None and daily[-1][3] == "", str(daily[-1]))

    frozen = [["2026-12-24", 900, 1000], ["2026-12-27", 900, 1090]]
    daily = module.build_daily(frozen, [], "2026-12-28")
    check("a gap in frozen days: Modrinth 0, only CurseForge is an estimate",
          [row[1:] for row in daily] == [[0, 30, "e"]] * 3, str(daily))

    print("the CurseForge site source refuses a paging loop")
    import json as _json

    def fake_get(url, headers=None):
        return {"pagination": {"totalCount": 3},
                "data": [{"id": 1, "displayName": "a", "totalDownloads": 5},
                         {"id": 2, "displayName": "b", "totalDownloads": 7}]}
    module.get_json = fake_get
    try:
        module.fetch_curseforge_files()
        check("repeated page raises", False, "no error")
    except ValueError:
        check("repeated page raises", True)

    print("per-file counters are filed with the row and pruned")
    module = load(2)
    folder = pathlib.Path(tempfile.mkdtemp())
    for i in range(35):
        module.write_curseforge_files(folder / "cf.json", f"2026-09-{i + 1:02d}" if i < 30 else f"2026-10-{i - 29:02d}",
                                      {"7": {"name": "v [Fabric]", "downloads": i}}, "t")
    kept = _json.loads((folder / "cf.json").read_text(encoding="utf-8"))
    check("keeps the last days only", len(kept["days"]) == module.CF_FILES_KEEP_DAYS, str(len(kept["days"])))
    check("names kept", kept["names"] == {"7": "v [Fabric]"}, str(kept["names"]))
    code, data, _ = run(2, list(only_before))
    check("stats.json carries daily", isinstance(data.get("daily"), list) and data["daily"], str(data.get("daily")))
    check("source recorded", data["totals"].get("curseforge_source") == "curseforge-site",
          str(data["totals"]))

    print()
    if FAILURES:
        print("FAILED: " + ", ".join(FAILURES))
        return 1
    print("all checks passed")
    return 0


if __name__ == "__main__":
    sys.exit(main())
