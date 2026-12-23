#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
umask 077
src=../mobile_use
dir=$(mktemp -d)
trap 'rm -rf -- "$dir"' EXIT
dest=$dir/mobile_use
mkdir -p "$dest/agents/dma" "$dest/schema"
cp "$src/agents/dma_agent.py" "$dest/agents/"
cp "$src/agents/dma/"*.py "$dest/agents/dma/"
cp "$src/schema/schema.py" "$dest/schema/"
cp dma_base.py "$dest/agents/base.py"
export PYTHONPATH="$PWD:$dir" PHONE_MODE=dma
export NO_PROXY=127.0.0.1
python=${PFIT_RUNTIME_DIR:-../../pfit-runtime}/.venv/bin/python
case ${1:-check} in
  check) "$python" -c 'from mobile_use.agents.dma_agent import DMAgent'; "$python" -m unittest test_dma_phone ;;
  probe) source private/dma.env; export DMA_PLANNER DMA_API_TOKEN; "$python" tests/dma_probe.py ;;
  serve) source private/dma.env; export DMA_PLANNER DMA_API_TOKEN; "$python" bridge.py ;;
  *) exit 2 ;;
esac
