"""Verify a private test calendar after reopening. Never query user calendars."""
import argparse
from xml.etree import ElementTree
from bench import shell


def matches(xml, alternate):
    rows = ElementTree.fromstring(xml).findtext("string[@name='rows']", "").splitlines()
    times = "15:30|16:30" if alternate else "10:30|11:30"
    return rows == ["Board Meeting|2027-01-19|" + times]


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--alternate", action="store_true")
    args = parser.parse_args()
    package = "local.pfit.calendar"
    if package + "/" not in shell("dumpsys window | grep -a mCurrentFocus"):
        raise SystemExit("Open the test calendar first")
    xml = shell("run-as local.pfit.calendar cat shared_prefs/events.xml")
    if not matches(xml, args.alternate):
        raise SystemExit("Wrong record count or fields")
    print("PASS: exactly one matching event")
