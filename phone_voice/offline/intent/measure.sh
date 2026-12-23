#!/bin/sh
# Run only on an explicitly supplied Android serial. Measures launch command wall time.
set -eu
: "${ANDROID_SERIAL:?set ANDROID_SERIAL to the authorized device serial}"
command -v adb >/dev/null
start=$(date +%s%N)
adb -s "$ANDROID_SERIAL" shell am start -W -a android.intent.action.SHOW_ALARMS
end=$(date +%s%N)
awk -v a="$start" -v b="$end" 'BEGIN { printf "intent_command_wall_ms=%.3f (host-side adb round trip; not app readiness)\n", (b-a)/1000000 }'
