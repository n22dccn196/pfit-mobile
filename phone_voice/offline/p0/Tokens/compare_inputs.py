#!/usr/bin/env python3
"""Inspect existing DMA input fixtures and compare against the compact baseline."""
import json, struct, sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
NATIVE = ROOT / 'out/native'
CPU = ROOT / 'offline/native/cpu.json'

def read_ids(path):
    data=path.read_bytes(); n,=struct.unpack_from('<i',data)
    if n < 0 or len(data) < 16 + 4*n: raise ValueError(f'invalid input: {path}')
    return struct.unpack_from(f'<{n}i',data,16)

base=read_ids(NATIVE/'compact-guided.input')
ref=json.loads(CPU.read_text())['compact-guided']
for mode in ('compact-guided','compact-goal','guided','goal'):
    p=NATIVE/f'{mode}.input'; ids=read_ids(p)
    out=json.loads(CPU.read_text())[mode]
    print(json.dumps({'mode':mode,'tokens':len(ids),'delta_vs_compact_guided':len(ids)-len(base),
      'action':out['action'],'target':out['element']['id'],
      'action_match':out['action']==ref['action'],'target_match':out['element']['id']==ref['element']['id']}))
