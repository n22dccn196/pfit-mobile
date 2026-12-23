# E07_ADAPTATION · invitation to calendar

Two Android test apps isolate synthetic records from personal mail and calendars.
Neither needs a network, account, calendar permission or mail permission.
Build with `bash tests/cross_app/build.sh` in phone_voice. Install the two
APKs from out/cross-app on a test device. Use a fresh Test Calendar for each
trial. Only reset local.pfit.calendar after preserving the trial evidence.

Open local.pfit.inbox/.Inbox with the optional boolean extra alternate=true
for the second variant. Send this goal via PFIT Mobile.

> Read the invitation from Linh in Test Inbox and create that event in Test Calendar with the correct date and start and end times

After completion, close and reopen local.pfit.calendar/.Calendar.
Run `PYTHONPATH=. python3 tests/cross_app/check.py` with ANDROID_SERIAL set.
Add `--alternate` for the second variant. The checker reads only the test
app's private rows via run-as and rejects missing, extra and duplicate events.
The APK never invokes the checker. This is an adaptation using a synthetic
inbox and calendar. It does not measure real mail delivery or calendar sync.
