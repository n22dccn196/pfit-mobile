"""Prepare upstream tensors or decode device hidden states with the original head."""

import json
import sys
from pathlib import Path

import numpy as np
import torch
from transformers import AutoModel
from transformers.vision_utils import get_vision_position_ids

base = Path("out/native")
root = Path("out/dma").resolve()
sys.path[:0] = [str(root), "offline/et"]
from ac_common import FROM_OPTION
from compact import shortlist
from example import build_inputs, decode, load_image


class Captured(Exception):
    pass


def slots(model, ids, mask, last, state, question, row, pointer=None, **media):
    n = ids.numel()
    assert ids.shape == (1, n) and mask.all()
    grid = media["image_grid_thw"]
    frames, h, w = grid.flatten().tolist()
    assert frames == 1 and grid.numel() == 3
    hidden = base / f"{mode}.hidden"
    if replay:
        from importlib import import_module

        mod = import_module(runner.__package__ + ".slots")
        x = torch.from_numpy(np.fromfile(hidden, dtype="<f4").reshape(1, n, 2048))
        return mod.split(
            x[row, last],
            x[pointer["rows"], : pointer["width"]] if pointer else None,
            pointer,
            mod.output_head(model),
        )
    tower = model.model.vision_tower
    pos = get_vision_position_ids(grid, 2, kwargs={})
    pixels = media["pixel_values"]
    print(mode, n, state.item(), h, w, pixels.shape, flush=True)
    with (base / f"{mode}.input").open("wb") as f:
        for t in [torch.tensor([n, state.item(), h, w]), ids, question]:
            t.int().contiguous().numpy().tofile(f)
        pixels.float().contiguous().numpy().tofile(f)
        pairs = [tower.rotary_pos_emb(pixels, pos)]
        for kind in ("full_attention", "sliding_attention"):
            pairs.append(
                model.model.language_model.rotary_emb(
                    pixels, position_ids=torch.arange(n)[None], layer_type=kind
                )
            )
        for c, s in pairs:
            print(c.shape, flush=True)
            for a in (c, s):
                a.float().contiguous().numpy().tofile(f)
    raise Captured


if __name__ == "__main__":
    replay = "--decode" in sys.argv
    sample = "--sample" in sys.argv
    live = sample or "--sony-home" in sys.argv
    if live:
        base = Path("out/sample" if sample else "out/live")
    case = base / "home.json" if live else root / "examples/ac_test_ep27_step1.json"
    ex = json.loads(case.read_text())
    model = AutoModel.from_pretrained(
        str(root), trust_remote_code=True, local_files_only=True, dtype=torch.float32
    ).eval()
    model.engine.calibration = None
    runner = sys.modules[model.engine._slot_logits.__module__]
    runner.slot_logits = slots
    original = model.engine._slot_logits

    def emit_tables(seqs, batch, entries, pointer):
        from importlib import import_module

        prompt = import_module(runner.__package__ + ".prompt")
        if not replay:
            with (base / f"{mode}.head").open("wb") as f:
                for row, key, q, last in entries[:2]:
                    labels = list(q.criteria)
                    groups = prompt.readout_ids(model.engine.tokenizer, q)
                    assert len(labels) == len(groups)
                    print(key, last, labels[:12], flush=True)
                    np.array([last, len(groups)], dtype="<i4").tofile(f)
                    for label, ids in zip(labels, groups, strict=True):
                        name = (
                            FROM_OPTION.get(label, str(label))
                            if key[1] == 0
                            else str(label)
                        )
                        f.write(name.encode().ljust(32, b"\0"))
                        np.array([len(ids)], dtype="<i4").tofile(f)
                        model.get_output_embeddings().weight[
                            ids
                        ].float().contiguous().numpy().tofile(f)
        return original(seqs, batch, entries, pointer)

    model.engine._slot_logits = emit_tables
    for mode in [s for s in sys.argv[1:] if not s.startswith("--")]:
        compact = mode.startswith("compact-")
        small = mode == "compact-small-guided"
        apps = shortlist(ex["apps"], ex["goal"], cap=8 if small else 32) if compact else ex["apps"]
        state, questions, kept, indices = build_inputs(
            ex["goal"],
            ex["history"],
            ex["elements"],
            ex["width"],
            ex["height"],
            apps,
            ex["instruction"] if mode.endswith("guided") else None,
        )
        with torch.inference_mode():
            try:
                ans = model.system_one_batch(
                    [
                        (
                            state,
                            questions,
                            [
                                load_image(
                                    case.with_suffix(".jpg"),
                                    width=320 if live else 224 if small else 352 if compact else 720,
                                )
                            ],
                        )
                    ]
                )[0]["answers"]
            except Captured:
                continue
        result = decode(ans, kept, indices, ex["elements"], apps)
        print(mode, result, flush=True)
        (base / f"{mode}.json").write_text(json.dumps(result))
