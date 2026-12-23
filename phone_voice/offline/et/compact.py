"""Reduce the application vocabulary without changing screen element IDs."""

import re


def shortlist(apps, goal, cap=32):
    words = set(re.findall(r"\w+", goal.casefold()))

    def score(i):
        name = apps[i].casefold()
        return name in goal.casefold(), len(
            words.intersection(re.findall(r"\w+", name))
        )

    chosen = sorted(range(len(apps)), key=score, reverse=True)[:cap]
    return [apps[i] for i in sorted(chosen)]
