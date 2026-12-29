# Zyro Compress v1.6.0 Ultimate Audit

Target: v1.6.0, versionCode 19 (v1.5.3/vc18 was already published,
versionCode is never reused). Package com.zyro.compress, same
signing certificate, user data preserved.

## Stages

1. Source inspection: DONE. Every Java file, manifest, resources,
   Gradle files, build/test scripts, deps and tests inspected.
2. Feature verification: DONE by code audit. Tools verified real
   in v1.5.0 fix list, re-checked here; remaining gaps below.
3. Competitor comparison: DONE earlier, see TOOL_COMPARE.md,
   still current for feature gaps.
4. Correctness bugs: DONE, see defects.
5. Smart Scan: DONE. No 100 ceiling, all external volumes,
   dedupe, honest count/total/incomplete, cancel, paged render,
   own executor, limited-access permission on Android 14+.
6. Durable queue: DONE. Waiting/failed persist with exact
   settings (commit, not apply), interrupted job restored as
   failed with diagnostics and Retry, no silent re-run, Batch
   retry never duplicates queued items, queue cap 500.
7. Media3/formats: AUDITED. Media3 1.4.1 modules all one
   version, minSdk 19/21 so API 24 is safe. Only formats the
   phone can truly write are shown. FFmpeg decision below.
8. Compression accuracy: already measured PASS, honest MB,
   bitrate never silently ignored (v1.5.0). No change needed.
9. UI/UX: locked Logo A Liquid Glass kept, no tick buttons,
   chip text inside pill, legacy launcher icons added for
   Android 7-8.
10. Android 7-17+ compatibility: minSdk 24. See
    COMPATIBILITY_v1.6.md.
11. Privacy/security/performance: audited, see below.
12. Regression tests: all preserved plus Ultimate160Test.
13. Clean APK build: build-apk.sh, zipalign, apksigner verify.
14. Independent verification: APK badging, permissions, signing
    fingerprint compared with v1.5.3.

## Confirmed defects fixed in v1.6.0

- CONFIRMED Smart Scan stopped at 100 videos. Root cause:
  scanLargeVideos(a, 100) hard limit. Fixed: full scan.
- CONFIRMED queue lived only in memory; process death lost
  waiting jobs. Fixed: durable persist and restore.
- CONFIRMED Batch over 20 selections failed past the queue cap.
  Fixed: cap 500.
- CONFIRMED Batch retry could re-enqueue already queued items.
  Fixed: queued items never need a re-run.
- CONFIRMED Select shown/Clear used size comparison, not subset.
  Fixed: every shown URI checked.
- CONFIRMED scan shared the encode executor. Fixed: own thread.
- CONFIRMED cursor-null volume reported scan complete. Fixed.
- CONFIRMED empty plus incomplete said "No videos found".
  Fixed: honest incomplete message.
- CONFIRMED minSdk 29 blocked Android 7-9, and storage code
  used API 29 MediaStore unguarded. Fixed: legacy route.
- CONFIRMED no launcher icon below API 26. Fixed: PNG mipmaps.
- CONFIRMED picker grant was session-only, so a restored queue
  could lose video access. Fixed: ACTION_OPEN_DOCUMENT with
  persistable permission.
- CONFIRMED Android 14 limited photo access unhandled. Fixed.

## FFmpeg decision

NOT added in v1.6.0. Genuine benefit: MKV/WebM/AVI output and
software decode fallback. Cost: roughly 15-30 MB APK growth,
LGPL/GPL licensing duties, native code per ABI, maintenance.
That is a size and licensing decision for the owner, not a
silent change. Media3 hardware path stays the engine.

## Known limitations, NOT TESTED

- No physical device or emulator in this environment: Android
  7-9 legacy save, Android 14 limited access, queue restore
  after real process death, and every encode are NOT TESTED on
  device. Owner device verdict pending.
- Android 17 is API 37 and stable (official docs), but no
  API 37 SDK, emulator or device exists here, so it is
  NOT TESTED and not claimed. targetSdk stays 34.
- Media3 stays 1.4.1. Latest stable is 1.11.2, but upgrading
  in this release is high risk: new compileSdk needed, the
  d8-only build lacks R8 out-of-lining that Media3 1.5+
  expects, EditedMediaItemSequence constructors were removed
  in 1.9, and the default muxer changed. Separate release.
- Extra confirmed defects fixed after audit: API 28
  getLongVersionCode/signingInfo, API 26 notification builder
  and autosize text, API 28 ImageDecoder, Resize custom W x H
  overwritten by the job runner, Extract Audio spec claiming
  no audio, metadata-stripped claim on original copies.
- Queue resumes when the app opens; Android does not let a
  killed app restart encodes on its own without a scheduled
  job, and that trade-off is stated, not hidden.
- Extract Audio tags: Android M4A muxer has no tag API.

## Privacy and security

- Permissions: video read (version-scoped), legacy write only
  to API 28, internet only for GitHub updates, notifications,
  foreground service, install packages for the updater.
- No analytics, no tracking, videos never uploaded.
- Update APK verified by package, higher versionCode and
  signing certificate before install.
- Signing keystore stays outside the project and outside every
  zip and report.
