"""Summarize the four CPU fixtures without overwriting upstream measurements."""

import json
from pathlib import Path

from compare import MODES, input_token_ids, load


def collect(root):
    reference = load(root / "dma/guided.json")["indices"]
    results = {}
    for mode in MODES:
        case = load(root / f"dma/{mode}.json")
        (ids,) = load(root / f"dma/ids-{mode}.json")
        if (
            input_token_ids(root / f"native/{mode}.input") != ids
            or case["indices"] != reference
        ):
            raise ValueError(f"Fixture drift in {mode}")
        results[mode] = {
            "tokens": len(ids),
            "elements": len(reference),
            **case["result"],
        }
    return results


if __name__ == "__main__":
    print(json.dumps(collect(Path("out")), indent=2))
