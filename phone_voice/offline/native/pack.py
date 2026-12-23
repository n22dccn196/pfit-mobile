"""Pack the pinned local DMA weights as ggml Q4_0 plus small FP32 tensors."""

import hashlib
import json
from pathlib import Path

import torch
from safetensors import safe_open

root = Path("out/native")
source = Path("out/dma/model.safetensors")


def q4(w):
    b = w.reshape(-1, 32)
    scale = b.gather(1, b.abs().argmax(1, keepdim=True)) / -8
    q = (b / torch.where(scale == 0, 1, scale) + 8.5).clamp(0, 15).byte()
    return torch.cat(
        [scale.half().contiguous().view(torch.uint8), q[:, :16] | (q[:, 16:] << 4)], 1
    )


if __name__ == "__main__":
    root.mkdir(exist_ok=True)
    with source.open("rb") as f:
        if (
            hashlib.file_digest(f, "sha256").hexdigest()
            != "284229c8a5a56b8a692b7d8b49b2c27097358dfb7748b3097299cd735593f209"
        ):
            raise ValueError("unexpected weights")
    cfg = json.loads(Path("out/dma/config.json").read_text())
    with (
        safe_open(source, framework="pt") as model,
        (root / "weights.bin").open("wb") as out,
        (root / "index").open("w") as index,
    ):
        for k in model.keys():  # noqa: SIM118 - safe_open exposes keys()
            t = model.get_tensor(k)
            packed = t.ndim == 2 and t.shape[0] > 16
            print(
                k.removeprefix("model."),
                out.tell(),
                t.shape[0],
                t.numel() // t.shape[0],
                int(packed),
                file=index,
            )
            for chunk in t.split(1024):
                a = chunk.float()
                (q4(a) if packed else a).numpy().tofile(out)
        for name in ("vision_config", "text_config"):
            print("".join(t[0] for t in cfg[name]["layer_types"]), file=index)
