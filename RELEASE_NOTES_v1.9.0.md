# Zyro Compress v1.9.0

versionName: 1.9.0
versionCode: 38
minSdk: 24
targetSdk: 36

## Cancel, Remove and Back fixed, every tool checked
- Cancel really stops: the cancel flag is reset once per job, never per attempt, a watchdog stops a codec that never answers, and the card shows Cancelling at once. With jobs waiting the button honestly says Cancel this job.
- The same file, tool and output can no longer be queued again and again, so an identical next job never makes Cancel look broken.
- Remove stays in Activity. Queued-job callbacks no longer rebuild a stale setup screen over the screen you are on, and a job that finishes while you are elsewhere shows one toast instead of yanking you to Result. Batch item states still settle.
- Back is one level to where you came from: Home to Setup to Home, Setup to Trim to Setup, never a full-back jump to the Compress hub.
- Setup and tool action areas use a slim one-line job strip, so the platform grid is no longer covered by a full progress card.
- Percent, estimate and result values are visible in dark theme (the old ink shader hid them), the Appearance sample dock matches white and dark, queue and batch lines stay on one line, and platform names fit their tiles (WhatsApp Doc, TG Premium).

## Verification
- Full regression suite passed including Ui190Test 33 checks.
- Signed with the original release key, certificate matched, apksigner verify passed v2+v3, zipalign OK.
- Package com.zyro.compress, version 1.9.0, versionCode 38, Android 7.0 minimum, target API 36.
- APK size 4399679 bytes, SHA-256 f9f9d8805f0fde8236284e85ba64a77198369d619ae9a7b5d6c1e73d2f30e98b.

Physical-device check is still the final word.
