"""Replace only language MLP weights before moving the isolated DMA model to CUDA."""

import os

import bitsandbytes as bnb
import torch


def quantize(model):
    variant = os.environ["DMA_TRIAL"]
    if variant not in ("A", "B"):
        raise ValueError("Select A or B")
    total = 0
    for name, module in list(model.named_modules()):
        if not name.startswith("model.language_model.layers.") or not name.endswith(
            (".feed_forward.w1", ".feed_forward.w2", ".feed_forward.w3")
        ):
            continue
        if not isinstance(module, torch.nn.Linear) or module.bias is not None:
            raise TypeError(name)
        size = module.in_features, module.out_features
        if variant == "A":
            layer = bnb.nn.Linear8bitLt(
                *size, bias=False, has_fp16_weights=False, threshold=6.0
            )
        else:
            layer = bnb.nn.Linear4bit(
                *size,
                bias=False,
                compute_dtype=torch.bfloat16,
                quant_type="nf4",
                compress_statistics=True,
            )
        layer.load_state_dict(module.state_dict())
        layer.requires_grad_(False)
        model.set_submodule(name, layer)
        total += module.weight.numel()
    if total != 1132462080:
        raise RuntimeError(f"Unexpected DMA MLP parameter count: {total}")
    print("DMA trial", variant, total, flush=True)
    return model.eval()
