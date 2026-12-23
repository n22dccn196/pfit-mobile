#!/usr/bin/env bash
# CPU owner: run from phone_voice with a connected SM-X110. This script does not
# change the APK/JNI; it runs the existing offline native fixture only.
set -euo pipefail
cd "$(dirname "$0")/../../.."
: "${ANDROID_SERIAL:?Set ANDROID_SERIAL to the authorized test device}"
export OMP_NUM_THREADS="${OMP_NUM_THREADS:-4}"
bash offline/native/run.sh compact-guided stream
"${PYTHON:-out/et/env/bin/python}" offline/native/compare.py
