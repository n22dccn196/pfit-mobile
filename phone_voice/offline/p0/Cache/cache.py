"""Safe per-session cache primitives for DMA model preparation and projector output."""
from __future__ import annotations
import hashlib
from dataclasses import dataclass
from typing import Callable, Hashable, TypeVar

T = TypeVar('T')

def digest(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()

@dataclass(frozen=True)
class MappingKey:
    model_digest: str
    runtime_version: str
    cpu_features: str

class SessionCache:
    """Memoizes immutable model mapping/repack and exact-image projector output."""
    def __init__(self):
        self._mapped: dict[MappingKey, object] = {}
        self._projected: dict[tuple[str, str, str], object] = {}
        self.mapping_hits = self.projector_hits = 0

    def mapped(self, key: MappingKey, build: Callable[[], T]) -> T:
        if key in self._mapped:
            self.mapping_hits += 1
            return self._mapped[key]  # type: ignore[return-value]
        value = build(); self._mapped[key] = value
        return value

    def projector(self, image: bytes, preprocessing: str, model_digest: str,
                  compute: Callable[[], T]) -> T:
        key = (digest(image), preprocessing, model_digest)
        if key in self._projected:
            self.projector_hits += 1
            return self._projected[key]  # type: ignore[return-value]
        value = compute(); self._projected[key] = value
        return value

    def clear(self) -> None:
        self._mapped.clear(); self._projected.clear()
