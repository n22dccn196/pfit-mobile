#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
pfit=$(realpath "${PFIT_RUNTIME_DIR:-../../pfit-runtime}")
revision=351ca8422f7b5b54e80a9c1ce03a222e02415b6b
umask 077
source_dir=$(mktemp -d)
trap 'rm -rf -- "$source_dir"' EXIT
package=$(git -C "$pfit" show "$revision:pyproject.toml" | "$pfit/.venv/bin/python" pfit_runtime.py)
export PFIT_RUNTIME_DIR="$source_dir"
git -C "$pfit" archive "$revision" pyproject.toml "$package" third_party | tar -x -C "$source_dir"
export OPENAI_BASE_URL=http://127.0.0.1:18191/v1 OPENAI_API_KEY=EMPTY
export LANGSMITH_TRACING=false LANGCHAIN_TRACING_V2=false
export PYTHONPATH="$PWD:$source_dir"
case ${1:-check} in
    check) target=tests/pro_checks.py ;;
    live) target=tests/pro_live.py ;;
    serve) target=bridge.py ;;
    *) exit 2 ;;
esac
"$pfit/.venv/bin/python" "$target"
