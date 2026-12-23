"""Compare native fixture outputs with the stored DMA references."""

import argparse
import json
import struct
from pathlib import Path

MODES = ("compact-guided", "guided", "compact-goal", "goal")


def load(path):
    return json.loads(path.read_text())


def input_token_ids(path):
    """Read token IDs from fixture .input (four little-endian int32 header)."""
    raw = path.read_bytes()
    if len(raw) < 16:
        raise ValueError(f"short input file: {path}")
    count = struct.unpack_from("<i", raw)[0]
    if count < 0 or len(raw) < 16 + 4 * count:
        raise ValueError(f"invalid token count in {path}")
    return list(struct.unpack_from(f"<{count}i", raw, 16))


def compare(native, reference, ids, native_ids=None):
    """Compare result fields, probabilities, and native input IDs to DMA IDs."""
    nr = native.get("result", native)
    rr = reference.get("result", reference)
    ne, re = nr.get("element", {}), rr.get("element", {})
    nj, rj = nr.get("json_action") or {}, rr.get("json_action") or {}
    fields = {
        "target": (ne.get("id"), re.get("id")),
        "action": (
            nr.get("action", nj.get("action_type")),
            rr.get("action", rj.get("action_type")),
        ),
        "geometry": (
            {k: nj.get(k) for k in ("x", "y", "width", "height") if k in nj},
            {k: rj.get(k) for k in ("x", "y", "width", "height") if k in rj},
        ),
    }
    probs = {
        "target": (ne.get("probability"), re.get("probability")),
        "action": (nr.get("probability"), rr.get("probability")),
        "geometry": (nj.get("probability"), rj.get("probability")),
    }
    ids_flat = ids[0] if len(ids) == 1 and isinstance(ids[0], list) else ids
    return {
        "correct": {
            k: a is not None and a != {} and a == b for k, (a, b) in fields.items()
        },
        "values": fields,
        "probability": probs,
        "input_tokens": {
            "native": len(native_ids) if native_ids is not None else None,
            "dma": len(ids_flat),
            "match": native_ids == ids_flat if native_ids is not None else None,
        },
    }


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument(
        "--root", type=Path, default=Path(__file__).resolve().parents[2] / "out"
    )
    args = parser.parse_args()
    for mode in MODES:
        native_path = args.root / "native" / f"{mode}.json"
        ref_path = args.root / "dma" / f"{mode}.json"
        ids_path = args.root / "dma" / f"ids-{mode}.json"
        input_path = args.root / "native" / f"{mode}.input"
        if not native_path.exists():
            print(f"{mode}: UNTESTED (missing {native_path.name})")
        elif not ref_path.exists() or not ids_path.exists() or not input_path.exists():
            print(f"{mode}: UNTESTED (missing reference, ids, or input)")
        else:
            result = compare(
                load(native_path),
                load(ref_path),
                load(ids_path),
                input_token_ids(input_path),
            )
            print(f"{mode}: {json.dumps(result, sort_keys=True)}")


if __name__ == "__main__":
    main()
