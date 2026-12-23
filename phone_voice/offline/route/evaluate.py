"""Evaluate predeclared routes. Never executes the proposed actions."""

import re
import unicodedata
from pathlib import Path

import numpy as np

ROOT = Path("out/route")


def route(text, nearest):
    s = unicodedata.normalize("NFD", text.lower().replace("đ", "d"))
    s = "".join(c for c in s if not unicodedata.combining(c))
    s = re.sub(r"\bung dung\b", "app", s)
    if re.search(r"\b(dung|khong|huy|xoa|roi|dat moi|tat|doi)\b", s):
        return "D"
    if re.fullmatch(
        r"(?:giup toi )?(?:tinh )?(?:nhan \d{1,6} voi \d{1,6}|\d{1,6} (?:nhan|x|\*) \d{1,6})(?: bang bao nhieu)?",
        s,
    ):
        return "C"
    if re.search(r"\d", s):
        return "D"
    if nearest == "A" and re.search(r"\b(dong ho|xem gio)\b", s):
        return "A"
    if nearest == "B" and re.search(r"\b(bao thuc|gio bao)\b", s):
        return "B"
    return "D"


def main():
    cases = [
        line.split("\t")
        for line in Path("offline/route/cases.tsv").read_text().splitlines()
    ]
    embed = np.loadtxt(ROOT / "embed.txt")
    llm = np.loadtxt(ROOT / "classify.txt")
    if embed.shape != (len(cases) + 3, 1025) or llm.shape != (len(cases), 5):
        raise ValueError((embed.shape, llm.shape))
    vec = embed[:, 1:]
    vec = vec / np.linalg.norm(vec, axis=1, keepdims=True)
    if not np.isfinite(vec).all() or not np.isfinite(llm).all():
        raise ValueError("invalid scores")
    sims = vec[3:] @ vec[:3].T
    print("expected llm retrieval consensus embed_ms llm_ms request")
    for i, (label, text) in enumerate(cases):
        a = "ABCD"[llm[i, 1:].argmax()]
        b = route(text, "ABC"[sims[i].argmax()])
        print(label, a, b, a if a == b else "D", embed[i + 3, 0], llm[i, 0], text)


if __name__ == "__main__":
    main()
