# AUDIT v1.14.16 — Crash relay endpoint live (HELD)

Status: local HELD, not released/published/pushed. `update.json`
untouched (still v1.14.13, versionCode 93). APK/TXT not sent to
owner. Includes held v1.14.15 crash reporter and held v1.14.14
dedicated scroll.

## Relay live (verified by parent before this build)
- Relay: https://zyro-crash-relay.zyroprimetools.workers.dev/report
- Private repo: ZyroPrimeTools/zyro-compress-crashes
- Test issue #6 created, dedupe verified, test issue closed.

## Implemented
- `CrashReporter.RELAY_ENDPOINT` placeholder replaced with the
  live relay URL above, still one constant in one place.
- Placeholder guard removed from `uploadPending()` (the
  `REPLACE-WITH-RELAY` early return); queued old pending + new
  reports now upload on app open and on connectivity return,
  each file deleted only after HTTP 2xx. No other behaviour
  change: scrubbing, queue cap, breadcrumbs, non-fatal rate
  limit, Privacy Policy wording and toggle all unchanged.
- No GitHub token and no api.github.com in the app; token lives
  only on the relay.
- Version 1.14.16 / versionCode 96 in `app/build.gradle` and
  `AndroidManifest.xml`; new v1.14.16 entry at the top of
  `Logic.CHANGELOG_LINES` (v1.14.15 and v1.14.14 entries kept).
- `ZYRO_COMPRESS_COMPLETE_LIST.txt` updated to v1.14.16/96 with
  new APK SHA, relay-live paragraph, and refreshed file line
  counts (wc -l).

## Evidence
- `./run-tests.sh` exit 0: 99 classes passed, failed none.
  New Ui11416Test 18 checks (live endpoint exact, one place
  only, placeholder gone, version/changelog, update.json still
  v1.14.13). Older tests' version/changelog assertions shifted
  to 96/1.14.16. One stale assertion fixed: relay dedupe now
  lists open issues (`issues?state=open`) instead of search,
  matching the deployed worker. Full-source compile PASS.
- Signed APK original key (build fail-closed on missing key or
  certificate mismatch), apksigner verify v2+v3 true,
  zipalign OK: `Zyro-Compress-v1.14.16.apk` (root and `dist/`,
  identical), 4,547,214 bytes, SHA-256
  `6e6a9c785249faedb0ebf864b546a8f6e4b467d5841f0310a3524fc81ad41e0d`,
  package `com.zyro.compress`, versionCode 96, minSdk 24,
  targetSdk 36.
- Dex check: live endpoint string present in APK dex,
  `REPLACE-WITH-RELAY` absent.
- `update.json` SHA-256 unchanged:
  `2cd4e0c8d9b6806fb5f98ba1fd53fb80310c8e6b869a27607206caa118e27c3f`.

## NOT TESTED / pending
- Device NOT TESTED (owner Samsung S23 Plus check pending).
  End-to-end crash upload from a real phone is NOT TESTED;
  relay create+dedupe was verified by parent with a test
  report, not from this APK on a device.
- Not released: publish only when owner says release.
- Not claimed perfect.
