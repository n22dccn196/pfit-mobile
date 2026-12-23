"""Fixed-batch FFN probe using the existing Tab A9 BF16 fixture."""

import hashlib
from pathlib import Path

import torch
from torch import nn


class FFN(nn.Module):
    def __init__(self):
        super().__init__()
        self.w1 = nn.Linear(2048, 7680, bias=False)
        self.w3 = nn.Linear(2048, 7680, bias=False)
        self.w2 = nn.Linear(7680, 2048, bias=False)

    def forward(self, x):
        return self.w2(nn.functional.silu(self.w1(x)) * self.w3(x))


def read_input(path):
    data = bytearray(path.read_bytes())
    if (
        hashlib.sha256(data[:8192] + data[16384:]).hexdigest()
        != "4e8f6cecaa882fbda9731fc3c77faacf4dba2754dec2664ce55c8122091d0148"
    ):
        raise ValueError("Unexpected DMA FFN fixture")
    x, ref = torch.frombuffer(data, dtype=torch.float32, count=4096).reshape(2, 1, 2048)
    offset = 4096 * 4
    model = FFN().eval().requires_grad_(False)
    for layer in (model.w1, model.w3, model.w2):
        count = layer.weight.numel()
        w = torch.frombuffer(data, dtype=torch.bfloat16, count=count, offset=offset)
        layer.weight.copy_(w.view_as(layer.weight))
        offset += count * 2
    torch.testing.assert_close(model(x), ref, atol=1e-4, rtol=1e-4)
    return model, x.clone(), ref.clone()


def export(rows):
    from executorch.backends.xnnpack.partition.xnnpack_partitioner import (
        XnnpackPartitioner,
    )
    from executorch.exir import to_edge_transform_and_lower
    from torchao.quantization import Int8DynamicActivationIntxWeightConfig, quantize_
    from torchao.quantization.granularity import PerGroup
    from torchao.utils import unwrap_tensor_subclass

    dst = Path("out/et")
    model, x, ref = read_input(Path("out/offline/ffn16.bin"))
    if rows > 1:
        x = torch.cat(
            (
                x,
                torch.randn(
                    rows - 1, 2048, generator=torch.Generator().manual_seed(43)
                ),
            )
        )
        ref = model(x)
    quantize_(
        model,
        Int8DynamicActivationIntxWeightConfig(
            weight_dtype=torch.int4, weight_granularity=PerGroup(32)
        ),
    )
    y = model(x)
    print("cosine", nn.functional.cosine_similarity(ref, y).min().item())
    model = unwrap_tensor_subclass(model)
    exported = torch.export.export(model, (x,))
    print(exported.graph)
    if (
        sum(n.target == torch.ops.aten.linear.default for n in exported.graph.nodes)
        != 3
    ):
        raise ValueError("Expected three linear projections")
    edge = to_edge_transform_and_lower(exported, partitioner=[XnnpackPartitioner()])
    print(edge.exported_program().graph)
    pte = edge.to_executorch()
    (plan,) = pte.executorch_program.execution_plan
    if [d.id for d in plan.delegates] != ["XnnpackBackend"] or plan.operators:
        raise RuntimeError("Expected one fully delegated XNNPACK graph")
    print(rows, plan.delegates[0].id, len(pte.buffer))
    if not 23_000_000 < len(pte.buffer) < 30_000_000:
        raise RuntimeError("Unexpected packed size")
    (dst / f"ffn{rows}.pte").write_bytes(pte.buffer)
    torch.cat([x, ref, y]).detach().numpy().tofile(dst / f"vectors{rows}.bin")


if __name__ == "__main__":
    for rows in (1, 32):
        export(rows)
