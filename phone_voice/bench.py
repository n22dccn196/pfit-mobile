"""Tab A9 text benchmark. Keep screenshots local and verify outcomes separately."""
import argparse
import json
import os
import re
import subprocess
import time
from pathlib import Path

from report import TASKS, observe, render, screen_evidence


def terminal(message):
    if message.startswith('end reason='):
        return 'REVIEW' if message == 'end reason=done' else 'BLOCKED'
    return {'approval_requested': 'APPROVAL',
            'pause_for_system_permission': 'PERMISSION'}.get(message.partition(' ')[0])


def summarize(events):
    messages = [m for _, m in events]
    reason = next((m[11:] for m in messages if m.startswith('end reason=')), '')
    status = (terminal(messages[-1]) if messages else None) or 'INCOMPLETE'
    return dict(seconds=round(events[-1][0]-events[0][0], 3) if events else None,
                steps=sum(m.startswith('decision=') for m in messages),
                approvals=sum(terminal(m) == 'APPROVAL' for m in messages),
                failed=sum(m.endswith('accepted=false') for m in messages),
                stale=messages.count('stale_context'), reason=reason,
                status=status)


def trace(lines, pid):
    events = []
    session = None
    for line in lines:
        match = re.match(r'\s*([\d.]+)\s+(\d+)\s+\d+ I E07Flow\s*: session=(\d+) step=\d+ (.*)', line)
        if not match or match[2] != pid:
            continue
        if match[4].startswith('auto='):
            if events:
                break
            session = match[3]
        if session == match[3]:
            events.append((float(match[1]), match[4]))
    return events


def adb(*args):
    return subprocess.check_output(['adb', '-s', os.environ['ANDROID_SERIAL'], *args], timeout=12)


def shell(command):
    return adb('shell', command).decode().strip()


def destination_evidence(kind, activity, nodes, **expected):
    """Filter active-window accessibility rows before checking destination evidence."""
    package = activity.partition("/")[0]
    labels = []
    slider = False
    for node in nodes:
        if node.get("package") != package or node.get("pane") == "left":
            continue
        slider |= node.get("class", "").endswith("SeekBar")
        if kind == "calculator":
            resource = node.get("resource-id", "")
            if resource.endswith("/calc_edt_formula"):
                # After equals, Samsung labels the formula field as a result.
                labels.extend(value for value in (node.get("text", ""), node.get("content-desc", ""))
                              if value.strip().casefold().endswith(" kết quả tính toán"))
                continue
            if not resource.endswith("/calc_tv_result"):
                continue
        labels.extend([node.get("text", ""), node.get("content-desc", "")])
    return screen_evidence(kind, activity, labels, slider=slider, **expected)


def check_window():
    state = shell('dumpsys window | grep -aE "mCurrentFocus|cur=1340|ty=ACCESSIBILITY_OVERLAY"')
    if ('u0 PFITComposer}' not in state or 'cur=1340x800' not in state
            or state.count('ty=ACCESSIBILITY_OVERLAY') != 2
            or '(559xwrap) gr=BOTTOM CENTER' not in state):
        raise RuntimeError('Expected the idle PFIT composer on landscape Tab A9')


def marker_position(windows):
    """Read the idle control's own geometry on the landscape Tab A9."""
    for block in windows.split("Window #")[1:]:
        if 'u0 PFITIdle}' not in block.splitlines()[0]:
            continue
        if 'ty=ACCESSIBILITY_OVERLAY' not in block:
            continue
        if '(0,8)(154x53) gr=TOP CENTER' in block:
            return 670, 54
        left = re.search(r'\(0,(\d+)\)\(43x122\) gr=TOP LEFT', block)
        if left and int(left[1]) <= 678:
            return 21, int(left[1]) + 61
    return None


def submit(goal):
    if not re.fullmatch(r'[A-Za-z0-9 ]+', goal):
        raise ValueError('Only plain benchmark requests are supported')
    windows = shell('dumpsys window windows | grep -aE "Window #|ty=ACCESSIBILITY_OVERLAY"')
    marker = marker_position(windows)
    if marker and 'cur=1340x800' in shell('dumpsys window | grep -a cur='):
        shell(f'input tap {marker[0]} {marker[1]}; sleep .7')
    check_window()
    pid = shell('pidof vn.e07.voice')
    shell('input tap 526 736; sleep .8')
    check_window()
    shell('input keycombination 113 29; input text ' + goal.replace(' ', '%s') +
          '; sleep .5; input keyevent BACK; sleep .7')
    check_window()
    since = shell('date +%s.%3N')
    shell('input tap 905 741')
    return pid, since


def run(task, folder):
    goal = TASKS[task-1]
    print(task, goal, flush=True)
    initial = shell("dumpsys window | grep -a mCurrentFocus")
    pid, since = submit(goal)
    start = time.monotonic()
    while True:
        time.sleep(1)
        lines = shell('logcat -d -v epoch -T ' + since + ' -s E07Flow:I').splitlines()
        events = trace(lines, pid)
        elapsed = time.monotonic() - start
        if events and terminal(events[-1][1]):
            break
        if elapsed > (90 if events else 8):
            break
    row = summarize(events)
    package = re.search(r' u[0-9]+ ([A-Za-z0-9_.]+)/', initial)
    row.update(initial_package=package[1] if package else None,
               replans=sum(m == 'replan' for _, m in events), task=task, goal=goal, input='text', events=events)
    if events:
        focus = shell('dumpsys window | grep mCurrentFocus || true')
        match = re.search(r' u[0-9]+ ([A-Za-z0-9_.]+)/', focus)
        observe(row, match[1] if match else None)
        row['screen'] = f'{task}.png'
        (folder / row['screen']).write_bytes(adb('exec-out','screencap','-p'))
    print(task, row['status'], row['reason'], row['seconds'], flush=True)
    return row


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('folder', type=Path)
    parser.add_argument('tasks', type=int, nargs='*')
    parser.add_argument('--results-ready', action='store_true',
                        help='Confirm YouTube is displaying the lofi results for task 3')
    args = parser.parse_args()
    folder = args.folder
    folder.mkdir(parents=True, exist_ok=True)
    path = folder / 'run.json'
    version = shell('dumpsys package vn.e07.voice | grep versionName')
    if not version:
        parser.error('Install E07 first')
    apk = shell('sha256sum $(pm path vn.e07.voice | cut -d: -f2)').split()[0]
    if not re.fullmatch('[a-f0-9]{64}', apk):
        parser.error('APK fingerprint missing')
    report = json.loads(path.read_text()) if path.exists() else dict(version=version, apk=apk, rows=[])
    if report['apk'] != apk:
        parser.error('Use separate folders for different APK builds')
    for task in args.tasks or range(1, len(TASKS) + 1):
        if task not in range(1, len(TASKS) + 1):
            parser.error(f'Task must be 1..{len(TASKS)}')
        if any(r['task']==task for r in report['rows']):
            continue
        if task == 3:
            if not args.results_ready or args.tasks != [3]:
                print('Deferred task 3. Verify lofi results then run separately with 3 --results-ready.')
                continue
            if 'com.google.android.youtube/' not in shell('dumpsys window | grep mCurrentFocus'):
                parser.error('Show YouTube results first')
            (folder / 'before3.png').write_bytes(adb('exec-out', 'screencap', '-p'))
        row = run(task, folder)
        report['rows'].append(row)
        path.write_text(json.dumps(report, ensure_ascii=False, indent=2))
        (folder/'report.md').write_text(render(report))
        if row['status'] in ('INCOMPLETE','APPROVAL','PERMISSION'):
            raise SystemExit('Paused. Resolve the outstanding session before resuming.')


if __name__ == '__main__':
    os.umask(0o077)
    main()
