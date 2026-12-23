"""Render private benchmark results without embedding screenshots or logs."""
import argparse
import json
import re
from pathlib import Path

TASKS = [
    "Open YouTube",
    "Open YouTube and search for lofi music",
    "Play the first video from the current YouTube search results",
    "Open Calculator and calculate 125 times 36",
    "Open Google Maps and search for Landmark 81",
    "Open Google Maps and show directions to Ben Thanh Market",
    "Open Settings and show battery level",
    "Open Clock and show the alarms",
    "Open YouTube and search for laptop buying guide",
    "Open YouTube and search for piano music and play the second video",
]


def screen_evidence(kind, activity, labels, *, level=None, answer=None, slider=False):
    """Check visible destination labels, excluding system bars and navigation panes."""
    pkg, _, component = activity.partition("/")
    labels = {label.strip().casefold() for label in labels}
    if kind == "battery":
        destination = (activity == "com.samsung.android.lool/com.samsung.android.sm.battery.ui.BatteryActivity"
                       or pkg == "com.android.settings" and any(
                           key in component.casefold() for key in ("battery", "powerusage")))
        return (destination and level is not None and bool(labels & {"pin", "battery"})
                and any(re.fullmatch(rf"{int(level)}\s*%", label) for label in labels))
    if kind == "display":
        return (slider and pkg == "com.android.settings" and bool(component)
                and bool(labels & {"màn hình", "display"})
                and bool(labels & {"độ sáng", "brightness"}))
    if kind == "calculator" and pkg == "com.sec.android.app.popupcalculator" and answer is not None:
        # The QA fixture uses a Vietnamese locale and integer arithmetic.
        for label in labels:
            match = re.fullmatch(r"(-?(?:[0-9]+|[0-9]{1,3}(?:[. ][0-9]{3})+))(?: kết quả tính toán)?", label)
            if match and int(re.sub(r"[. ]", "", match[1])) == answer:
                return True
    return False


def grade(row, result):
    row['screen_result'] = result
    if row['reason'] == 'done' and not row['approvals']:
        row['status'] = result


def observe(row, package):
    # Only the launch task can be verified by foreground package alone.
    row['foreground'] = package
    if row['task'] == 1 and package:
        grade(row, 'PASS' if package == 'com.google.android.youtube' else 'FAIL')


def outcomes(rows):
    counts = dict(passed=0, failed=0, reset=0, blocked=0, intervention=0, unverified=0)
    categories = {"PASS": "passed", "FAIL": "failed", "BLOCKED": "blocked",
                  "APPROVAL": "intervention", "PERMISSION": "intervention"}
    for row in rows:
        category = categories.get(row["status"], "unverified")
        if row.get("reason") == "reset":
            category = "reset"
        counts[category] += 1
        # Count runs requiring intervention even if execution later resumed.
        if category != "intervention" and (row.get("approvals") or row["status"] == "PERMISSION"):
            counts["intervention"] += 1
    return counts


def render(run, baseline=None):
    rows = {r['task']: r for r in run['rows']}
    old = {r['task']: r for r in baseline['rows']} if baseline else {}
    counts = outcomes(rows.values())
    passed = counts["passed"]
    lines = [f"# E07 · {run['version']} · text", f"APK SHA256 `{run['apk']}`",
             f"\nVerified PASS {passed}/{len(TASKS)} · Recorded {len(rows)}/{len(TASKS)}"]
    lines.append(" · ".join(f"{key} {value}" for key, value in counts.items()))
    if baseline:
        lines.append(f"\nBaseline {baseline['version']} · `{baseline['apk']}`")
    lines += ["", "| # | Goal | Outcome | Screen | Seconds | Decisions | Approvals | Rejected | Stale | Previous | Prev decisions | Prev approvals | Δ s |",
              "|---|---|---|---|---:|---:|---:|---:|---:|---|---:|---:|---:|"]
    for i, goal in enumerate(TASKS, 1):
        row, prev = rows.get(i, {}), old.get(i, {})
        delta = '-'
        if (row.get('status') == prev.get('status') == 'PASS' and row['input'] == prev['input']
                and row.get('goal') == prev.get('goal')):
            delta = f"{row['seconds'] - prev['seconds']:+.2f}"
        fields = [i, row.get('goal',goal), row.get('status','NOT_RUN'), row.get('screen_result','-')]
        fields.extend(row.get(k,'-') for k in ('seconds','steps','approvals','failed','stale'))
        fields.extend([prev.get('status','-'),prev.get('steps','-'),prev.get('approvals','-'),delta])
        lines.append('| ' + ' | '.join(map(str,fields)) + ' |')
    return '\n'.join(lines) + '\n'


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('folder', type=Path)
    parser.add_argument('--baseline', type=Path)
    parser.add_argument('--grade', nargs=2, action='append', default=[], metavar=('ID','PASS/FAIL'))
    args = parser.parse_args()
    path = args.folder / 'run.json'
    run = json.loads(path.read_text())
    for number, status in args.grade:
        row = next((r for r in run['rows'] if str(r['task']) == number), None)
        if not row or not (args.folder / row.get('screen','')).is_file():
            parser.error('Need a recorded task with screenshot')
        if status not in ('PASS','FAIL'):
            parser.error('Use PASS or FAIL')
        grade(row, status)
    if args.grade:
        path.write_text(json.dumps(run, ensure_ascii=False, indent=2))
    old = json.loads((args.baseline/'run.json').read_text()) if args.baseline else None
    output = render(run,old)
    (args.folder/'report.md').write_text(output)
    print(output)


if __name__ == '__main__':
    main()
