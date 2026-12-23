#!/usr/bin/env python3
"""Export the tokenizer and fixed rotary tables needed by the phone DMA input builder."""
from pathlib import Path
import shutil
import sys
import struct

ROOT = Path(__file__).resolve().parent
OUT = ROOT / "out"
DEST = OUT / "assets" / "dma"


def ints(path, count, offset=0):
    with path.open("rb") as f:
        f.seek(offset)
        return struct.unpack("<" + "i" * count, f.read(count * 4))


def main():
    DEST.mkdir(parents=True, exist_ok=True)
    shutil.copy2(OUT / "dma" / "tokenizer.json", DEST / "tokenizer.json")
    # The three rotary pairs follow the n-token ids, n-token mask-group ids,
    # and h*w*1536 patch floats in the fixture input format.
    source = OUT / ("sample" if "--sample" in sys.argv else "live")
    src = source / "compact-guided.input"
    n, state, h, w = ints(src, 4)
    if (h, w) != (46, 20) or n <= 0:
        raise ValueError(f"expected 46x20 patches and positive token count, got {h}x{w}, {n}")
    header = 16 + 8 * n + 4 * h * w * 1536
    with src.open("rb") as f:
        f.seek(header)
        for name, count in (("vision_rotary.bin", 2 * 64 * h * w),
                            ("text_full_rotary.bin", 2 * 128 * n),
                            ("text_sliding_rotary.bin", 2 * 128 * n)):
            data = f.read(count * 4)
            if len(data) != count * 4:
                raise ValueError(f"truncated rotary table: {name}")
            (DEST / name).write_bytes(data)
    # Keep the two-question candidate layout for the current output head.
    shutil.copy2(source / "compact-guided.head", DEST / "candidate-head.bin")
    print("exported", ", ".join(sorted(p.name for p in DEST.iterdir())))


if __name__ == "__main__":
    main()
