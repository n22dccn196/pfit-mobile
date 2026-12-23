#!/usr/bin/env python3
"""Structural checks for offline Vietnamese voice trial cases."""
import json
import sys
from pathlib import Path

path = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).with_name("cases.jsonl")
seen = set()
errors = []
count = 0
for line_no, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
    if not line.strip():
        errors.append(f"line {line_no}: blank line")
        continue
    try:
        case = json.loads(line)
    except json.JSONDecodeError as exc:
        errors.append(f"line {line_no}: invalid JSON: {exc}")
        continue
    count += 1
    cid = case.get("id")
    if not isinstance(cid, str) or not cid or cid in seen:
        errors.append(f"line {line_no}: missing or duplicate id {cid!r}")
    seen.add(cid)
    if not isinstance(case.get("speech"), str) or not case["speech"].strip():
        errors.append(f"line {line_no}: missing speech")
    expected = case.get("expected", {})
    if not isinstance(expected.get("actions"), list):
        errors.append(f"line {line_no}: expected.actions must be a list")
    for action in expected.get("actions", []):
        if not isinstance(action, dict) or not isinstance(action.get("type"), str):
            errors.append(f"line {line_no}: each action needs a type")
        elif not isinstance(action.get("verification"), str) or not action["verification"].strip():
            errors.append(f"line {line_no}: action {action['type']} needs verification")
    if not expected.get("actions") and not expected.get("verification"):
        errors.append(f"line {line_no}: empty action list needs no-op verification")
if errors:
    print("FAIL\n" + "\n".join(errors))
    sys.exit(1)
print(f"PASS: {count} cases; unique IDs, valid JSON, expected actions and verification present")
