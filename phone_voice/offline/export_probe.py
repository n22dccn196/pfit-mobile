"""Export one real DMA-2B language FFN and a deterministic numerical reference."""
import sys
from pathlib import Path

import torch
from safetensors import safe_open

torch.set_num_threads(3)
out = Path(sys.argv[2])
out.mkdir(exist_ok=True)
with safe_open(sys.argv[1], framework="pt") as f:
    weights = [f.get_tensor(f"model.language_model.layers.0.feed_forward.w{i}.weight").float()
               for i in (1,3,2)]
x = torch.randn(2048, generator=torch.Generator().manual_seed(42))

def forward(matrices):
    w1, w3, w2 = matrices
    return w2 @ (torch.nn.functional.silu(w1 @ x) * (w3 @ x))

ref = forward(weights)
for bits in (16, 8, 4):
    restored = []
    with (out / f"ffn{bits}.bin").open("wb") as stream:
        x.numpy().tofile(stream)
        ref.numpy().tofile(stream)
        for w in weights:
            if bits == 16:
                w.bfloat16().view(torch.int16).numpy().tofile(stream)
                restored.append(w)
                continue
            limit = (1 << (bits - 1)) - 1
            groups = w.reshape(-1,64)
            scale = groups.abs().amax(dim=1, keepdim=True).clamp_min(1e-12) / limit
            q = (groups / scale).round().clamp(-limit,limit).to(torch.int8)
            restored.append((q.float()*scale).reshape_as(w))
            scale.numpy().tofile(stream)
            if bits == 4:
                q = ((q[:,::2] & 15) | (q[:,1::2] << 4))
            q.numpy().tofile(stream)
        expected=forward(restored)
        expected.numpy().tofile(stream)
        print(bits,torch.nn.functional.cosine_similarity(expected,ref,dim=0).item())
