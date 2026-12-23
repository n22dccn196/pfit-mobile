#!/system/bin/sh
set -eu
probe="${1:-/data/local/tmp/p0-gpu-probe}"
"$probe"
