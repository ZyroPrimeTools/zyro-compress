# AUDIT v1.14.15 — Crash reporting (HELD)

Status: local HELD, not released/published/pushed. `update.json`
untouched (still v1.14.13). APK/TXT not sent to owner.
Includes held v1.14.14 dedicated scroll.

## Owner direction
No notice/popup on screen (people get scared). Written only in
Settings > Privacy Policy, readable if someone wants. Old + new
crashes all keep reaching GitHub so fixing is easy.

## Implemented
- `CrashReporter.java`: uncaught crash catcher installed first in
  `MainActivity.onCreate`; previous handler always called, real
  crash never masked. Report: kind, tool, screen, last actions
  (breadcrumbs, max 20), error type, scrubbed message, stack trace
  with function/line, app version, device model, Android version,
  time, dedupe hash (SHA-256 of error + top frames + tool).
- Scrubbing: content/file URIs, paths, media file names, emails,
  long numbers removed before saving. No media, no identifiers.
- Offline queue `files/crash_queue/*.json`, max 30 (oldest out).
  Upload tries on app open and on connectivity return
  (NetworkCallback); each file deleted only after HTTP 2xx, so
  old pending + new all go, nothing lost offline.
- Upload POST JSON to `CrashReporter.RELAY_ENDPOINT` — one
  placeholder constant. While placeholder, upload is skipped and
  reports queue safely. No GitHub token or api.github.com in app.
- Non-fatal tool failures: `onJobSettled` queues scrubbed
  tool + error type, rate-limited same hash once per day.
- Privacy: new "Crash reports" section in Settings Privacy Policy
  (plain English), Internet/third-party lines updated to match,
  `PRIVACY.md` mirrored, date 31 December 2026. Small
  "Crash reports" toggle at the bottom of the Privacy page,
  default on, stored `crashReports` pref. No popup anywhere.
- Relay ready in `crash-relay/` (worker.js, wrangler.toml,
  README): validation, 32 KB limit, per-IP rate limit, dedupe by
  hash search, repeat = "Seen again" comment, labels. Token only
  as Worker secret. NOT deployed.

## Evidence
- `./run-tests.sh` exit 0, 98 classes passed, failed none.
  Ui11415Test 39 checks. Full-source compile PASS.
- Older tests' version/changelog assertions shifted to 95/1.14.15.
- Signed APK original key (build fail-closed), apksigner v2+v3
  verify, zipalign OK: `Zyro-Compress-v1.14.15.apk`,
  4,547,214 bytes, SHA-256
  `fb83f9ce56deed9de713792c5651b9afeb33a76964b49c82295a68ef7dd33c89`,
  package `com.zyro.compress`, versionCode 95, minSdk 24,
  targetSdk 36.

## NOT TESTED / pending
- Device NOT TESTED (owner Samsung S23 Plus check pending).
- Relay not deployed: needs private repo + token secret +
  wrangler deploy + endpoint URL in one constant, owner approval
  first. Until then reports queue on phone only.
- Not claimed perfect.
