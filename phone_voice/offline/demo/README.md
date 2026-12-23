# Offline voice demo recorder

This folder contains an operator-driven recording and verification harness for `DEMO_VI.md`. It never issues UI actions. The operator starts every scenario at Home, opens the left edge marker, taps the microphone, and speaks either the listed Vietnamese phrase or uses the one-tap ZipFormer option. Record only evidence that was visibly checked on the device.

## Run offline checks

```sh
python3 offline/demo/verify.py --self-test
```

After manually returning to Home, optional read-only ADB capture records the foreground window and airplane/Wi-Fi settings:

```sh
python3 offline/demo/verify.py adb-capture --out offline/demo/evidence --serial TAB_SERIAL
```

This capture does not prove the app is at Home or inspect app content; inspect the foreground dump and confirm the Home screen yourself. It does not enable airplane mode, disable Wi-Fi, tap, launch, or type.

## Record a verified scenario

```sh
python3 offline/demo/verify.py start D07 --home-confirmed
python3 offline/demo/verify.py check D07 alarm --verified --observed '08:10, Monday through Wednesday, Ôn bài, enabled'
python3 offline/demo/verify.py check D07 offline --verified --observed 'Airplane mode on, Wi-Fi off throughout both actions'
python3 offline/demo/verify.py check D07 event --verified --observed 'Ôn bài tomorrow 09:00–10:00, alert 10 minutes before'
python3 offline/demo/verify.py check D07 connectivity_restored --verified --observed 'Original network settings restored'
python3 offline/demo/verify.py export D07 --out offline/demo/exports
```

Export is refused until the scenario's required checks have been recorded as verified. A check is an operator assertion backed by direct observation; the script does not claim to inspect the device or prove truth independently. D07 connectivity restoration is an explicit operator checklist item. D01, D03, D06 and D08 have required checks listed below.

Each new recording begins with an explicit Home confirmation. Use synthetic demo data only. Do not put account credentials or personal data in observations. For D05 verify a draft only and never send email. For D07 and D12, restore connectivity after the airplane-mode trial.

## Required checks

| Scenario | Checks before export |
|---|---|
| D01 | event |
| D02 | route |
| D03 | alarm |
| D04 | checklist |
| D05 | draft |
| D06 | event, route, alarm |
| D07 | offline, alarm, event, connectivity_restored |
| D08 | event, alarm, interruption_recovery |
| D09 | filters, route |
| D10 | recurrence |
| D11 | file_move |
| D12 | connectivity_restored, note, alarm |
| D13 | event, takeover |
| D14 | route, alarm, event, checklist |

An unknown or failed check must not be marked verified. Keep separate scenario records for separate attempts.
