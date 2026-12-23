#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
pfit=${PFIT_RUNTIME_DIR:-../../pfit-runtime}
python3 -m unittest discover -v
bash pro.sh check
bash dma.sh check
mkdir -p out/test
javac -d out/test offline/guides/GuideCatalog{,Test}.java AutoPolicy.java PermissionWait.java TaskProgress.java RouteGuard.java Pane.java VoiceDraft.java AlarmRequest.java LocalPlan.java AgentSession.java offline/compound/CompoundPlan.java tests/{AutoPolicy,PermissionWait,TaskProgress,Pane,VoiceDraft,AlarmRequest,LocalPlan,AgentSession}Test.java tests/CompoundPlanTest.java
for test in GuideCatalogTest AutoPolicyTest PermissionWaitTest TaskProgressTest PaneTest VoiceDraftTest AlarmRequestTest LocalPlanTest AgentSessionTest CompoundPlanTest; do
    java -ea -cp out/test "vn.e07.voice.$test"
done
PYTHONPATH=".:$pfit" "$pfit/.venv/bin/python" tests/replay_completion.py
PYTHONPATH=".:$pfit" "$pfit/.venv/bin/python" -m unittest discover -s tests -p plan_checks.py -v
for stage in "$@"; do
    case $stage in
        live) bash dma.sh probe ;;
        decoder) bash device_test.sh ;;
        device) python3 bench.py "${RUN_DIR:?Set RUN_DIR to a private output folder}" ;;
        *) echo "Expected live, decoder or device" >&2; exit 2 ;;
    esac
done
