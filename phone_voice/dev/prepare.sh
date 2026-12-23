#!/usr/bin/env bash
# Optional CPU conversion toolchain. Does not launch a server or contact a phone.
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p out
bash offline/et/fetch_dma.sh
python=out/convert/bin/python
test -x "$python" || uv venv --python 3.12 out/convert
uv pip install --python "$python" torch==2.12.1 torchvision==0.27.1 --index-url https://download.pytorch.org/whl/cpu
uv pip install --python "$python" transformers==5.19.0 pillow safetensors numpy
export HF_HUB_OFFLINE=1 OMP_NUM_THREADS=4
case ${1:-} in
    pack)
        "$python" offline/native/pack.py
        (cd out/native && head -2 ../../offline/native/input.sha256 | sha256sum -c -)
        ;;
    sample)
        "$python" offline/live/sample.py
        "$python" offline/native/fixture.py --sample compact-guided
        "$python" export_assets.py --sample
        ;;
    *) echo "usage: bash dev/prepare.sh pack|sample" >&2; exit 2 ;;
esac
