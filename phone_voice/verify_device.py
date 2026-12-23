"""Read the destination of a completed E07 run. Does not submit tasks or save UI dumps."""
import argparse
import json
import re
from xml.etree import ElementTree

from bench import adb, destination_evidence, shell


def focus():
    line = shell("dumpsys window | grep mCurrentFocus")
    match = re.search(r" u[0-9]+ ([\w.]+/[\w.$]+)", line)
    if not match:
        raise RuntimeError("No foreground activity")
    return match[1]


def detail_nodes(tree):
    """Keep the right subtree of adjacent tablet panes, not their shared header."""
    def bounds(node):
        values = re.findall(r"-?\d+", node.get("bounds", ""))
        return tuple(map(int, values)) if len(values) == 4 else None

    root = bounds(tree.find("node")) if len(tree) == 1 else None
    for parent in tree.iter():
        children = [(child, bounds(child)) for child in parent]
        for left, a in children:
            if not a or a[0] >= a[2] or a[1] >= a[3]:
                continue
            if root and (a[3] - a[1]) * 2 < root[3] - root[1]:
                continue  # Side-by-side controls are not application panes.
            for right, b in children:
                if (b and left.get("package") == right.get("package")
                        and a[2] == b[0] < b[2] and a[1::2] == b[1::2]):
                    return [n.attrib for n in right.iter("node")]
    return [n.attrib for n in tree.iter("node")]


def collect(kind, answer=None):
    windows = shell("dumpsys window windows | grep -aE 'Window #|ty=ACCESSIBILITY_OVERLAY' || true")
    if (windows.count("ty=ACCESSIBILITY_OVERLAY") > 1 or
            ("ty=ACCESSIBILITY_OVERLAY" in windows and "u0 PFITIdle}" not in windows)):
        raise RuntimeError("Wait for the active run to end before reading UI")
    activity = focus()
    xml = adb("exec-out", "uiautomator", "dump", "/dev/tty")
    end = b"</hierarchy>"
    if end not in xml:
        raise RuntimeError("Missing Android hierarchy")
    tree = ElementTree.fromstring(xml[:xml.rindex(end) + len(end)])
    level = None
    if kind == "battery":
        level = int(shell("dumpsys battery | grep '^  level:'").split()[-1])
    if focus() != activity:
        raise RuntimeError("Destination changed during observation")
    matched = destination_evidence(kind, activity, detail_nodes(tree),
                                   level=level, answer=answer)
    return dict(kind=kind, screen_match=matched, battery_level=level)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("kind", choices=["battery", "display", "calculator"])
    parser.add_argument("--answer", type=int)
    args = parser.parse_args()
    if args.kind == "calculator" and args.answer is None:
        parser.error("Calculator needs an expected integer answer")
    result = collect(args.kind, args.answer)
    print(json.dumps(result))
    raise SystemExit(0 if result["screen_match"] else 1)
