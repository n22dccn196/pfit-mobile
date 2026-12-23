#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"
export TMPDIR=$PWD XDG_CACHE_HOME=$PWD/cache HF_HOME=$PWD/hf HF_HUB_OFFLINE=1 PYTHONDONTWRITEBYTECODE=1
base=/srv/mobile-agent/releases/dma2b-stock-20261211-r1
export D1_MODEL=/srv/mobile-agent/cache/models/DMA-2B_7f86675c93237388ca070d0d2b73cc78e3f5d12b
export D1_APPS=$base/private/app_list.json D1_DEVICE=cuda D1_DTYPE=bfloat16
export PYTHONPATH=$PWD/lib:$base/repo/benchmarks/train
export DMA_TRIAL=${1:?A or B}
case $DMA_TRIAL in A) n=2 ;; B) n=4 ;; *) exit 2 ;; esac
case ${2:?check, dma or llm} in
check|dma)
    test "$(grep -c '^MODEL = MODEL.cuda()' "$base/repo/serving/d1_api.py")" = 1
    sed '/^MODEL = MODEL.cuda()/i from quant import quantize\nMODEL = quantize(MODEL)' "$base/repo/serving/d1_api.py" >trial_api.py
    if [[ $2 == check ]]; then
        sed -i '/^MODEL = MODEL.cuda()/,$d' trial_api.py
        exec "$base/venv/bin/python" trial_api.py
    fi
    export D1_API_TOKEN=$(cat token)
    test -n "$D1_API_TOKEN"
    exec "$base/venv/bin/python" -m uvicorn trial_api:app --host 127.0.0.1 --port 18701 --no-access-log ;;
llm)
    export LD_LIBRARY_PATH=$PWD/llama
    exec llama/llama-server --host 127.0.0.1 --port 18192 --no-webui -np 1 -c 4096 -b 256 -ub 128 --fit off -ngl 99 --no-mmproj --jinja --reasoning off -m Qwen3VL-${n}B-Instruct-Q4_K_M.gguf -a dma-plan-${n}b ;;
*) exit 2 ;;
esac
