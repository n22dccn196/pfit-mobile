"""Static operator probes. Q/K/V are synthetic post-RoPE inputs."""

import hashlib
import json
from pathlib import Path

import torch
from torch import nn
from torch.nn import functional as F

ROOT = Path("out/dma")


class Pointer(nn.Module):
    size = 66 * 2048

    def __init__(self):
        super().__init__()
        self.register_buffer("valid", torch.arange(64) % 3 != 1)

    def forward(self, x):
        keys = x.view(1, 66, 2048)
        logits = torch.bmm(keys[:, :2], keys[:, 2:].transpose(1, 2)) / 2048**0.5
        return torch.softmax(logits.masked_fill(~self.valid, -torch.inf), -1)


SHA = "284229c8a5a56b8a692b7d8b49b2c27097358dfb7748b3097299cd735593f209"


def attention_mask(mode, n):
    pos = torch.arange(n)
    delta = pos[:, None] - pos[None, :]
    if mode == "vision":
        return torch.ones_like(delta, dtype=torch.bool)
    if mode == "full":
        last = pos >= n - 8
        question = pos >= n - 4
        return (
            (~last[:, None])
            | (~last[None, :])
            | (question[:, None] == question[None, :])
        )
    if mode == "sliding":
        return (delta >= 0) & (delta < 256)
    raise ValueError(mode)


class Attention(nn.Module):
    def __init__(self, mode):
        super().__init__()
        self.n, self.d, self.kv = (64, 64, 8) if mode == "vision" else (260, 128, 4)
        self.size = (16 + 2 * self.kv) * self.n * self.d
        self.register_buffer("allowed", attention_mask(mode, self.n))

    def parts(self, x):
        return x.reshape(16 + 2 * self.kv, self.n, self.d).split([16, self.kv, self.kv])

    def reference(self, x):
        q, k, v = self.parts(x)
        return F.scaled_dot_product_attention(
            q, k, v, attn_mask=self.allowed, enable_gqa=True
        )

    def forward(self, x):
        q, k, v = self.parts(x)
        k = k.repeat_interleave(16 // self.kv, 0)
        v = v.repeat_interleave(16 // self.kv, 0)
        scores = q @ k.transpose(1, 2) * self.d**-0.5
        return torch.softmax(scores.masked_fill(~self.allowed, -torch.inf), -1) @ v


class AttentionTile(nn.Module):
    """Final 64 queries in one GQA group. Two synthetic four-token questions."""

    def __init__(self, n):
        super().__init__()
        self.n = n
        self.size = (4 * 64 + 2 * n) * 128
        q = torch.arange(n - 64, n)[:, None]
        k = torch.arange(n)[None, :]
        valid = (q < n - 8) | (k < n - 8) | ((q < n - 4) == (k < n - 4))
        self.register_buffer("allowed", valid)

    def parts(self, x):
        q, k, v = x.split((4 * 64 * 128, self.n * 128, self.n * 128))
        return q.view(4, 64, 128), k.view(1, self.n, 128), v.view(1, self.n, 128)

    def reference(self, x):
        return F.scaled_dot_product_attention(
            *self.parts(x), attn_mask=self.allowed, enable_gqa=True
        )

    def forward(self, x):
        q, k, v = self.parts(x)
        scores = q @ k.transpose(1, 2) * 128**-0.5
        return torch.softmax(scores.masked_fill(~self.allowed, -torch.inf), -1) @ v


class Conv(nn.Module):
    def __init__(self, weight, vision):
        super().__init__()
        self.register_buffer("w", weight)
        self.vision = vision
        self.size = weight.shape[0] * 64

    def forward(self, x):
        channels = self.w.shape[0]
        if self.vision:
            return F.conv2d(
                x.view(1, channels, 8, 8), self.w, padding=1, groups=channels
            )
        return F.conv1d(x.view(1, channels, 64), self.w, padding=6, groups=channels)[
            :, :, :64
        ].contiguous()


def export(name, op):
    from executorch.backends.xnnpack.partition.xnnpack_partitioner import (
        XnnpackPartitioner,
    )
    from executorch.exir import to_edge_transform_and_lower

    x = torch.randn(op.size, generator=torch.Generator().manual_seed(41))
    ref = op.reference(x) if isinstance(op, (Attention, AttentionTile)) else op(x)
    torch.testing.assert_close(op(x), ref, atol=1e-5, rtol=1e-4)
    edge = to_edge_transform_and_lower(
        torch.export.export(op.eval(), (x,)), partitioner=[XnnpackPartitioner()]
    )
    pte = edge.to_executorch()
    (plan,) = pte.executorch_program.execution_plan
    print(
        name,
        [d.id for d in plan.delegates],
        [o.name for o in plan.operators],
        flush=True,
    )
    (ROOT / f"{name}.pte").write_bytes(pte.buffer)
    x.numpy().tofile(ROOT / f"{name}.in")
    ref.contiguous().numpy().tofile(ROOT / f"{name}.ref")


def convolution_probes(path):
    with path.open("rb") as f:
        if hashlib.file_digest(f, "sha256").hexdigest() != SHA:
            raise ValueError("Unexpected DMA-2B weights")
        f.seek(0)
        header = json.loads(f.read(int.from_bytes(f.read(8), "little")))
        base = f.tell()
        for vision, tower, layer in [
            (False, "language_model", "conv"),
            (True, "vision_tower", "spatial_conv"),
        ]:
            item = header[f"model.{tower}.layers.0.conv.{layer}.weight"]
            start, end = item["data_offsets"]
            f.seek(base + start)
            w = (
                torch.frombuffer(bytearray(f.read(end - start)), dtype=torch.bfloat16)
                .float()
                .reshape(item["shape"])
            )
            export(tower, Conv(w, vision))


if __name__ == "__main__":
    import sys

    ROOT.mkdir(exist_ok=True)
    if len(sys.argv) == 2:
        convolution_probes(Path(sys.argv[1]))
    else:
        export("pointer", Pointer())
        export("tile", AttentionTile(5439))
        for mode in ("full", "sliding", "vision"):
            export(mode, Attention(mode))
