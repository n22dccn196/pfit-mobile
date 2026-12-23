#!/usr/bin/env python3
"""Offline operator ledger for voice demo evidence; never controls a device."""
import argparse
import contextlib
import io
import json
from pathlib import Path
import tempfile
import sys
import subprocess
from datetime import datetime, timezone

ROOT = Path(__file__).resolve().parent
LEDGER = ROOT / "ledger.jsonl"
REQUIRED = {
    "D01": ["event"], "D02": ["route"], "D03": ["alarm"], "D04": ["checklist"],
    "D05": ["draft"], "D06": ["event", "route", "alarm"],
    "D07": ["offline", "alarm", "event", "connectivity_restored"],
    "D08": ["event", "alarm", "interruption_recovery"], "D09": ["filters", "route"],
    "D10": ["recurrence"], "D11": ["file_move"],
    "D12": ["connectivity_restored", "note", "alarm"],
    "D13": ["event", "takeover"], "D14": ["route", "alarm", "event", "checklist"],
}

def read_records(path=LEDGER):
    if not path.exists(): return []
    return [json.loads(line) for line in path.read_text(encoding="utf-8").splitlines() if line.strip()]

def append(record, path=LEDGER):
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("a", encoding="utf-8") as f:
        f.write(json.dumps(record, ensure_ascii=False) + "\n")

def fail(message):
    print("ERROR:", message, file=sys.stderr); raise SystemExit(2)

def capture_adb(out, serial=None, runner=subprocess.run):
    """Capture read-only system evidence. Never taps, launches, or changes settings."""
    base = ["adb"]
    if serial: base += ["-s", serial]
    def call(args):
        result = runner(base + args, check=True, capture_output=True, text=True)
        return result.stdout
    state = call(["get-state"]).strip()
    if state != "device": raise RuntimeError("ADB target is not in device state")
    home = call(["shell", "dumpsys", "window"])
    home = "\n".join(line.strip() for line in home.splitlines() if "mCurrentFocus=" in line or "mFocusedApp=" in line)
    if not any(x in home for x in ("mCurrentFocus", "mFocusedApp")):
        raise RuntimeError("cannot establish foreground window; return to Home manually")
    airplane = call(["shell", "settings", "get", "global", "airplane_mode_on"]).strip()
    wifi = call(["shell", "settings", "get", "global", "wifi_on"]).strip()
    out.mkdir(parents=True, exist_ok=True)
    data = {"captured_at":datetime.now(timezone.utc).isoformat(), "adb_state":state,
            "foreground_window_dump":home, "airplane_mode_on":airplane, "wifi_on":wifi,
            "scope":"read-only ADB system evidence; foreground package may need operator confirmation"}
    (out / "adb-evidence.json").write_text(json.dumps(data, ensure_ascii=False, indent=2)+"\n", encoding="utf-8")
    return data

def main(argv=None):
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--ledger", type=Path, default=LEDGER)
    p.add_argument("--self-test", action="store_true")
    sub = p.add_subparsers(dest="cmd")
    s = sub.add_parser("start"); s.add_argument("scenario", choices=REQUIRED); s.add_argument("--home-confirmed", action="store_true")
    c = sub.add_parser("check"); c.add_argument("scenario", choices=REQUIRED); c.add_argument("check"); c.add_argument("--observed", required=True); c.add_argument("--verified", action="store_true")
    e = sub.add_parser("export"); e.add_argument("scenario", choices=REQUIRED); e.add_argument("--out", type=Path, required=True)
    ad = sub.add_parser("adb-capture"); ad.add_argument("--out", type=Path, required=True); ad.add_argument("--serial")
    a = p.parse_args(argv)
    if a.self_test:
        assert set(REQUIRED) == {f"D{i:02}" for i in range(1, 15)}
        assert set(REQUIRED["D07"]) == {"offline", "alarm", "event", "connectivity_restored"}
        with tempfile.TemporaryDirectory() as tmp, contextlib.redirect_stdout(io.StringIO()):
            ledger = Path(tmp) / "ledger"
            for scenario, required in REQUIRED.items():
                export = ["--ledger", str(ledger), "export", scenario, "--out", tmp]
                for missing in required:
                    main(["--ledger", str(ledger), "start", scenario, "--home-confirmed"])
                    for key in required:
                        if key != missing:
                            main(["--ledger", str(ledger), "check", scenario, key, "--verified", "--observed", "fixture"])
                    with contextlib.redirect_stderr(io.StringIO()) as err:
                        try:
                            main(export)
                        except SystemExit as exc:
                            assert exc.code == 2 and missing in err.getvalue()
                        else:
                            raise AssertionError((scenario, missing))
                    main(["--ledger", str(ledger), "check", scenario, missing, "--verified", "--observed", "fixture"])
                    assert main(export) == 0
                    result = json.loads((Path(tmp) / (scenario + ".json")).read_text())
                    assert len(result["checks"]) == len(required)
        print("offline self-test passed: 14 scenarios; each missing evidence gate rejects export"); return 0
    if not a.cmd: p.error("choose start, check, or export")
    if a.cmd == "adb-capture":
        try: capture_adb(a.out, a.serial)
        except (OSError, subprocess.CalledProcessError, RuntimeError) as exc: fail(f"ADB capture failed: {exc}")
        print(a.out / "adb-evidence.json"); return 0
    records = read_records(a.ledger)
    if a.cmd == "start":
        if not a.home_confirmed: fail("confirm Home with --home-confirmed before recording")
        rec = {"type":"start", "scenario":a.scenario, "home_confirmed":True, "time":datetime.now(timezone.utc).isoformat()}
        append(rec, a.ledger); print("recording started; operator must use left marker and Vietnamese text or one-tap ZipFormer"); return 0
    starts = [r for r in records if r.get("scenario")==a.scenario and r.get("type")=="start"]
    if not starts: fail("no recording started; start from Home first")
    records = records[1 + max(i for i, r in enumerate(records) if r == starts[-1]):]
    if a.cmd == "check":
        if a.check not in REQUIRED[a.scenario]: fail("unknown check for scenario")
        if not a.verified: fail("check not exported: provide --verified only after direct device observation")
        append({"type":"check", "scenario":a.scenario, "check":a.check, "verified":True, "observed":a.observed, "time":datetime.now(timezone.utc).isoformat()}, a.ledger)
        print("verified observation recorded"); return 0
    checks = {r["check"] for r in records if r.get("type")=="check" and r.get("scenario")==a.scenario and r.get("verified") is True}
    missing = sorted(set(REQUIRED[a.scenario]) - checks)
    if missing: fail("refusing export; missing verified checks: " + ", ".join(missing))
    a.out.mkdir(parents=True, exist_ok=True)
    target = a.out / f"{a.scenario}.json"
    target.write_text(json.dumps({"scenario":a.scenario,"checks":[r for r in records if r.get("type")=="check" and r.get("scenario")==a.scenario and r.get("verified") is True]}, ensure_ascii=False, indent=2)+"\n", encoding="utf-8")
    print(target); return 0

if __name__ == "__main__": raise SystemExit(main())
