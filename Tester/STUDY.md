# TTS Study (tester app)

A copy of the TTS app for the user study, with conditions A and B. Its app id is `com.example.tts.study` (name "TTS Study"), so it installs next to the regular app. There are no researcher-only features: participants change everything themselves. **Korean only:** it is always shown in Korean whatever the phone language, and there is no language setting.

## Conditions (participants only see "Mode A" / "Mode B")

| | Mode A (our app) | Mode B (comparison) |
|---|---|---|
| When reminders come | From neck posture (D_n ≥ 20) and sitting time (60 min), as in TTS | Every 60 min, neck and full body in turn |
| Reminder text | "You've kept your neck bent a long time" / "You've been sitting a long time" | "Time for a stretch" (nothing about time or posture) |
| Main screen | Title "Mode A", neck angle, sitting time | Title "Mode B", "Next reminder: n min" and which stretch comes next |
| Personalization (intensity, routines, hard-to-move parts) | Yes | Hidden. Medium intensity, basic routines |
| Do not disturb, "It hurts" skip, camera check of moves, calibration | Yes | Yes (the same) |
| Posture measuring and logging | Yes | Yes (the same) |

When the mode changes, the B timer starts over (first reminder 60 min later, neck first). Turning measuring on also restarts the timer.

## Building the APK

`./gradlew.bat assembleRelease` → `app/build/outputs/apk/release/app-release.apk` (signed with this PC's debug key; about 137 MB). Code shrinking is off: with R8 on, the app crashed at start (WorkManager database). Participants install it from a file, so they must allow "install unknown apps" for the app they open it with. Build later versions on the same PC, or updating over an installed copy fails (different key).

## What participants do (remote)

Everything is under **Settings › Study**. The app never says what the conditions are.
- **Mode:** the `Mode A` / `Mode B` toggle (it asks "Switch to Mode B?" first). The main screen title shows the current mode, so you can check it with a screenshot.
- **Send study record:** shares the log as a CSV file (KakaoTalk, Gmail, Drive, ...). The file name is `TTS_<device code>_<date>.csv`. The device code is a random 4 letters made at install, which tells the phones apart.

Example instructions:
1. Install the app.
2. Settings › Neck angle calibration (steps 1 and 2, about 3 minutes).
3. Settings › Study › Mode: set **Mode A** (or B; switch the order between participants). Turn on posture tracking on the main screen and allow the permissions and the battery exception.
4. Use the phone as usual for 2 days. Then Settings › Study › Send study record, and send the file.
5. Switch Mode to **B** (or A) and use the phone for 2 more days. Then send the record again. The second file holds everything from the start, and each line records its mode.

## Log (`study_log.csv`)

`time,epoch_ms,device,mode,event,kind,detail,dn,ds,neck_deg`

| event | Meaning | detail |
|---|---|---|
| `mode_set` | Mode switched | New mode |
| `tracking_on` / `tracking_off` | Measuring started or stopped | |
| `cycle` | Every 60 s while measuring: D_n, D_s, neck angle (empty when not measured) | `quiet` during do-not-disturb |
| `reminder` | Reminder sent (`reminder_test` = debug test) | |
| `stretch_open` | Stretch screen opened | `reminder`/`app`; the moves (`c02:RIGHT|...`) |
| `stretch_done` | Stretch finished | |
| `stretch_quit` | Closed before the end | The move it stopped at |
| `pain_skip` | "It hurts" skip | Move and side |
