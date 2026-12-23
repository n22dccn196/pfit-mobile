"""Produce a stable index followed by unlabelled probe utterances."""
import json
from pathlib import Path

base = Path(__file__).parent
for guide in json.loads((base / "starter_vi.json").read_text())["guides"]:
    print("guide", guide["id"], guide["title"] + ". " + guide["utterances"][0], sep="\t")
for row in (base.parent / "trials/cases.jsonl").read_text().splitlines():
    case = json.loads(row)
    print("query", case["id"], case["speech"], sep="\t")
