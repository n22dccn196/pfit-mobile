# PFIT Mobile · E07 Voice · Android 14+, arm64-v8a

This private Tab A9 build uses only on-device ZipFormer for speech recognition. A nonempty voice result starts a task automatically. Typed requests still require Send. It sends the goal, launcher names/packages, recent actions, a
JPEG of the active window and any adjacent same-app pane, plus a page of up to 180 visible accessibility nodes with local parent indices per
step over pinned HTTPS.
Run only with data authorized for the internal GPU. The screen and tree can contain private data even
when no password field is detected. Avoid sensitive apps.

## DMA Plan deployment · 0.3.34

Continuous mode routes single Vietnamese weekday alarms with an explicit day range and label through Android AlarmClock. Vibration is optional. The next alarm time check cannot verify the label or the full repeat schedule, so inspect the opened alarm list. The SM-X110 test device has no vibrator.

Android owns dispatch and Take Over. The pinned HTTPS bridge accepts only
`mode=dma` when started with serve.sh. The reference DMAgent and its planner
come from E07_DATN_release/source/decision-model-research/integrations/mobile-use.
dma.sh copies the source into a private temporary package with a minimal
lifecycle base to avoid importing desktop drivers. The planner sees text
from the tree. DMA sees the image and tree. Structured decoding constrains
JSON responses. Continuous mode disables DMA sensitivity and confidence gates and fixed step and time budgets for this phone task only.
Manual mode retains the approval dialog. Both paths verify the screen and receipt. Stop cancels locally. Questions require a new request.
Android uses READ_CALENDAR locally to compare event IDs for the exact title before and after Samsung Calendar saves a new event. A new ID verifies insertion only, not the time or reminders. Without permission, the client cannot confirm the insertion and will not repeat the save.
See [trial setup and findings](dma_trial/README.md).

## Setup

1. Forward localhost ports 18701 and 18192 over SSH to the same ports
   on Ubuntu. Set VOICE_IP to the bridge's private IPv4. Run from phone_voice.
2. Run `bash build.sh` with javac 8, Java 21 runtime, Android 34 android.jar,
   aapt, zipalign, apksigner, curl, unzip and OpenSSL 3. Override ANDROID_JAR
   if needed. The build verifies pinned downloads in dependencies.sh.
3. Run `bash serve.sh` with the reference Python environment available
   at ../../pfit-runtime/.venv and the private DMA configuration in place.
4. Install out/E07.apk, enable PFIT Mobile in the device accessibility settings,
   then return to the app. ADB is optional for setup and tests only. Disable
   the service after testing. Keep private/ and out/ local. This APK contains
   a recoverable demo token. Remove private/token and rebuild to rotate it.
   Restart the bridge and reinstall after rotation, IP change or certificate
   renewal (90 days). The signing password is for local debug use only.
5. Open PFIT Mobile or tap the floating control. Enter a request or use the
   microphone to listen immediately. Silero VAD detects speech locally. After 1.2 seconds of silence, ZipFormer transcribes and submits the command. Back cancels. No speech for 8 seconds or a 30-second capture timeout discards the recording.
   With DMA running automatically, touch the screen to cancel and take
   control. Tap the marker to open an empty draft. A new Send starts a new
   DMA task. When approval is requested use the panel to approve or stop.
   Tap the star in the composer for continuous mode and marker settings.
   The accessibility service owns the overlay. Disable the standalone
   preview before using this build.
   Stop invalidates pending results locally. Requests already received by the
   GPU can finish. Stop cannot undo a completed action.
6. Test a benign goal such as “Mở YouTube và tìm nhạc Sơn Tùng”. Review each
   prompt before approval. Verify the final on-screen state, not only the model
   report. Apps may omit nodes or reject actions. No raw coordinate fallback.
   The phone sends the latest 32 history entries. The adapter supports
   single taps, replacing text, vertical scroll, Back and exact app launches.
   Unsupported actions return failure. Pending writes require human verification.
   A long inference can span multiple 35-second polls, up to 180 seconds per response.
   A disconnected worker waiting for a phone observation exits after 90 seconds.
   Timeout or an invalid receipt stops the task. DMA completion is model-based.

## Tests

Run `bash check.sh` offline. Run `bash dma.sh probe` for one synthetic
screen through the current Plan and `DMA_COMPARE=1 bash dma.sh probe`
for ten concurrent inference pairs without phone dispatch. Before enabling accessibility, with the device unlocked,
`ANDROID_SERIAL=<serial> bash device_test.sh` installs a temporary test package,
decodes public audio twice, checks UI readiness and uninstalls the test package.

[ZipFormer 30M by hynt](https://huggingface.co/hynt/Zipformer-30M-RNNT-6000h)
is marked CC BY-NC-ND 4.0. The [sherpa-onnx archive](https://github.com/k2-fsa/sherpa-onnx/releases/tag/asr-models)
supplies the INT8 assets. Review redistribution terms before any release.

Use Send for typed commands. Spoken commands start automatically. In continuous mode, opening apps, observing their screens, tapping, typing,
submitting and going back do not require E07 approval. This applies across
launcher apps, including apps opened indirectly. Each new foreground screen
can be sent to the GPU bridge without another prompt. Turn continuous mode
off for per-session app consent and manual review of other actions.
The service rejects windows with password/sensitive nodes.
Instrumentation restarts the process and can disconnect accessibility. Do not
run device_test.sh while the service is enabled.

### Android permissions

Android permission dialogs pause observation
until dismissed. The user controls the OS dialog. Never auto-grant it.
Logcat tag E07Flow reports operations, approval and permission events without
the transcript or node contents. Test with
`javac -d out/test AutoPolicy.java tests/AutoPolicyTest.java && java -ea -cp out/test vn.e07.voice.AutoPolicyTest`.

Normal Samsung calculator keys, including clearing the current expression,
run without approval. A calculation can be one part of a longer task. History
deletion is not a normal calculator key.

## Historical behavior

These older adapter notes describe regression fixtures. Pro uses the deployment and write handling above.

### 0.3.12 · Side-by-side navigation

On a tablet, two horizontally adjacent application windows from the same
package and display can form one observation. E07 captures each window
separately, rechecks both trees and sends one composite image. It keeps the
focused window identity for stale checks. A scroll can target a nested list
instead of a scrolling header. The bridge can resolve a non-clickable
navigation label to its clickable row. It asks for a new route when a second
Back follows an accepted open, Back and relaunch of the same package.

Run `bash check.sh` for the geometry, scroll selection and planner replays.
For device QA, inspect the destination activity and visible content. A section
can open in a different package. A navigation label alone cannot verify it.

### 0.3.11 · Internal app access

Continuous mode lists exported launcher apps visible to the current Android user,
including E07 itself. Each task refreshes package IDs and available Vietnamese, English and device labels. Direct launch requests require a unique match and a foreground package check. A task can read visible content across apps through the
active window. The GPU receives the request, app list, current window image,
UI nodes and recent actions. No per-app approval is required in continuous mode.
Locked screens, credential fields, protected windows and Android permission
dialogs still require the device user. There is no direct read of private app storage.
The launcher_packages trace reports the number of distinct packages, without labels.

### 0.3.5 · Continuous mode

“Tự chạy liên tục” controls action approvals for typed and spoken requests.
The toggle persists across restarts. Stop ends the current task. Each new voice request still requires a mic tap. The service can launch any available user app. It never selects Android permission options. A permission
dialog observed during capture, model inference or execution invalidates
the pending action. Plan stops and hands control back to the user.

### 0.3.4 · Window transitions

When Maps prompts for location, Android may keep the previous app root while
another window has focus. E07 discards the pending action and observes again
after focus returns. E07Flow reports waiting_for_focus for this fallback.
A permission event invalidates in-flight callbacks and previous approvals.
Permission dialogs end the task. Start a new request after deciding.
Locked devices and protected screens may retry observation. The service does not choose a location permission on the user's behalf.

### 0.3.7 · Completion checks

While a write is pending, verification takes priority over planning and goal
completion. A missing acknowledgement alone never permits another write.
Repeated unknown results pause model calls until the visible screen changes.
Other steps, including cancelled actions, trigger a goal check. The planner
can supply a record identity and a rolling task summary. Recognition of write
actions and visual verdicts are heuristic, not transactional guarantees.
State belongs to the current task and is cleared on stop. Run the offline replay from phone_voice with
`PYTHONPATH=.:../../pfit-runtime ../../pfit-runtime/.venv/bin/python tests/replay_completion.py`.
It mocks the verifier and planner to test control flow, not model accuracy.

## Text benchmark on Tab A9

Run `bash check.sh` for Python, Java policy/permission checks and the offline
completion replay. Add `live` with VOICE_IP set for TLS, voice classification and model smoke tests.
The separate `decoder` stage requires the test APK prerequisites above and
accessibility disabled. Never run it during a live agent session.

For physical tests, use the unlocked 1340×800 landscape Tab A9 with default
display scaling, PFIT ready with the left marker, continuous mode on and the bridge running. The
runner sends English text via fixed coordinates to the floating composer. Keep
other windows and keyboards out of the way. Use a dedicated test device.
Screenshots can contain private information. Keep run folders in ignored out/.

```sh
export ANDROID_SERIAL=YOUR_SERIAL
export RUN_DIR=out/run-01
bash check.sh device
python3 report.py "$RUN_DIR" --grade 1 PASS --grade 2 FAIL
python3 report.py "$RUN_DIR" --baseline out/previous
```

Use `python3 bench.py "$RUN_DIR" 4 7` for selected tasks. Runs resume by
skipping recorded IDs. Stop the current task after a prompt or timeout before
resuming. Use a new directory to repeat a task. Task 3 requires YouTube
results from task 2. It is deferred in batch mode. With lofi results visible,
run `python3 bench.py "$RUN_DIR" 3 --results-ready` to capture its starting
screen and run it separately. Record deviations in starting state separately.
The foreground package automatically checks the launch-only goal. For other
goals, --grade labels screen evidence independently of the autonomous result.

Review each final screenshot against the requested outcome. Check 4500 for
the calculation, actual route for directions, matching title and playback
for video tasks, and no unwanted playback for search-only tasks. If evidence
is insufficient leave REVIEW. PASS requires independent verification, agent
completion and no approvals. Time spans first auto event to last observed
event. Decisions include done, wait and cancelled actions. Rejected counts
operations Android declined. Deltas compare matching verified text passes
only. This does not measure microphone or speech recognition performance.

### Native routing and Vietnamese acceptance scripts

[DEMO_VI.md](DEMO_VI.md) contains the spoken scenarios and outcome checks.
Continuous mode resolves explicit app launches from current Android labels before contacting
the bridge. A unique match uses the same open command as DMA, then checks the foreground package.
Single directions requests with both endpoints and a transport mode use a Maps directions link.
For unfamiliar route wording, the existing bridge may call the planner with a two-field JSON
schema. Android checks the literal spans against the request and derives the mode locally.
One verified phrasing is retained in private preferences with the endpoints removed.
The screen check looks for both places, duration and distance. Verify the selected transport
mode visually. A Maps network request may still occur on a local template hit.
The bridge re-observes once for an unsupported, undispatched target in continuous mode,
excluding pending writes. Other tasks still depend on the server DMA worker.
