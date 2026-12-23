"""Run the pinned upstream example on CPU, preserving its uncalibrated readout."""

import json
import sys
import time
from pathlib import Path

import torch
from compact import shortlist
from transformers import AutoModel

root = Path("out/dma").resolve()
sys.path.insert(0, str(root))
from example import build_inputs, decode, load_image


def record_inputs(_model, _args, kwargs):
    ids = kwargs.get("input_ids")
    if ids is not None:
        print("tokens", list(ids.shape), flush=True)
        (root / f"ids-{mode}.json").write_text(json.dumps(ids.tolist()))


if __name__ == "__main__":
    case = root / "examples/ac_test_ep27_step1.json"
    ex = json.loads(case.read_text())
    model = AutoModel.from_pretrained(
        str(root), trust_remote_code=True, local_files_only=True, dtype=torch.float32
    ).eval()
    model.engine.calibration = None
    model.model.register_forward_pre_hook(record_inputs, with_kwargs=True)
    compact = "--compact" in sys.argv
    apps = shortlist(ex["apps"], ex["goal"]) if compact else ex["apps"]
    for variant in ("guided", "goal"):
        mode = ("compact-" if compact else "") + variant
        start = time.monotonic()
        state, questions, kept, indices = build_inputs(
            ex["goal"],
            ex["history"],
            ex["elements"],
            ex["width"],
            ex["height"],
            apps,
            ex["instruction"] if variant == "guided" else None,
        )
        with torch.inference_mode():
            ans = model.system_one_batch(
                [
                    (
                        state,
                        questions,
                        [
                            load_image(
                                case.with_suffix(".jpg"), width=352 if compact else 720
                            )
                        ],
                    )
                ]
            )[0]["answers"]
        result = decode(ans, kept, indices, ex["elements"], apps)
        print(mode, time.monotonic() - start, json.dumps(result), flush=True)
        (root / f"{mode}.json").write_text(
            json.dumps({"indices": indices, "result": result})
        )
