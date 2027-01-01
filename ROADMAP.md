# Zyro Compress — Engineering Roadmap

**Repository:** `ZyroPrimeTools/zyro-compress`  
**Baseline inspected:** `main` at `be5c0c0e91d4a2aad2653823ad129274d858c624`  
**Published baseline:** v1.14.81 (versionCode 161)  
**Package:** `com.zyro.compress` · **Min SDK:** 24 · **Target SDK:** 36

This is an engineering roadmap, not a promise that every item is already implemented. Existing code and release claims must be re-verified before work is marked complete.

## Current state

- Main publishes 27 media tools, video/audio players, a Files/Output manager, presets, activity tracking, GitHub updates, and on-device processing.
- The shared tool registry/engine contract, queue, save verification, media repository, and error model are present.
- CI verification workflow is active; the latest inspected push verification for the v1.14.81 feed commit completed successfully.
- The published release and update feed both identify v1.14.81 / versionCode 161.
- Physical-device verification is still explicitly NOT TESTED in the repository's own complete list. The owner's Samsung S23 Plus / Android 17 check and logo A/B/C selection remain owner gates.
- PR #3 is still draft and its head branch is 5 commits ahead but 100 commits behind main. Its description lists several features as unfinished even though main now contains later implementations. Do not merge it as-is; reconcile or supersede it after reviewing its unique MediaLibrary work.

## P0 — Baseline, branch and release integrity

1. Freeze the current main baseline and preserve a known-good backup before changes.
2. Reconcile PR #3 / `work/refined-liquid-glass-ui` against current main. Review the three changed files and port only still-valid MediaLibrary/library-picker work; do not merge the stale branch wholesale.
3. Establish one source of truth for versionName, versionCode, update.json, README, release notes, APK metadata and release tag.
4. Re-check original signing certificate continuity, APK SHA-256, APK size, 16 KB native alignment and update installation compatibility.
5. Keep release publication blocked on any missing original signing credential, certificate mismatch, failed CI, or unverified artifact.

**Exit gate:** clean branch comparison, reproducible signed build, metadata/feed/tag consistency, and successful CI.

## P1 — Full source and architecture audit

1. Audit every production Java class, Android manifest/resource, native JNI file, build script, dependency checksum and workflow.
2. Trace every tool from picker/input through probe, estimate, encode/edit, cancellation, output save, read-back verification, history, player/manager hand-off and cleanup.
3. Review lifecycle/threading, cancellation races, queue persistence/recovery, file-descriptor and temporary-file cleanup, memory pressure, long media, storage permission changes and Android API guards.
4. Review Media3/codec capability probing and fallback behaviour across OEM encoders, HDR, rotation, variable frame rate, multi-track audio, subtitles and malformed inputs.
5. Review privacy boundaries: on-device media processing, crash relay payload minimisation/opt-out, updater trust, file-provider exposure and permissions.
6. Add tests for each confirmed defect; do not treat source-string tests as proof of runtime behaviour.

**Exit gate:** per-file audit register with CONFIRMED / LIKELY / HYPOTHESIS / BLOCKED findings, reproducible tests, and no unresolved P0/P1 defects.

## P2 — Design system and navigation quality

1. Lock one approved brand direction and resolve the current documentation mismatch: blue-only accent in the current app inventory versus the red active-tab instruction in Design v5.
2. Consolidate colour, typography, spacing, radius, elevation, icon and component tokens for light and dark themes.
3. Verify all dialogs/sheets are opaque, backdrop-dimmed, readable and safe against clipping, overlap and transparent-content bleed.
4. Verify compact-width layouts, large font/display scaling, gesture and three-button navigation, keyboard insets, cutouts and landscape.
5. Test rapid repeated taps, back-stack restoration, screen transitions, scroll/selection retention and player-to-tool navigation for ghosting or duplicate views.
6. Keep copy plain English, compact and honest; remove dead rows, fake controls, decorative clutter and unverified claims.

**Exit gate:** screenshot review of every primary screen in both themes and on compact/large layouts, plus automated UI regression tests.

## P3 — Media library and file workflow

1. Reconcile the first-party MediaLibrary work from PR #3 with the current MediaRepository and FileManager architecture.
2. Complete and verify Recent / Videos / Audio / Folders browsing, folder navigation, metadata, thumbnails, search, sorting and multi-selection.
3. Verify permission explanation, Android 14+ selected-media access, denial/retry and document-picker fallback.
4. Verify delete, move and rename consent flows, partial access, paging, live refresh, duplicate handling and selection restoration.
5. Ensure every produced file is correctly represented in Output Folder, Activity, player/viewer, share and “use in another tool” paths.

**Exit gate:** no missing, duplicated, resurrected or falsely reported media items across permission states and app restarts.

## P4 — Tool engine correctness

1. Run a separate input/output test matrix for all 27 tools, including normal, boundary, malformed, unsupported-codec, low-storage, cancellation and app-killed cases.
2. Verify estimate versus measured output; never show PASS until the actual saved file is read back and measured.
3. Verify exact-size and platform limits, duration constraints, output codec/container truth, metadata preservation and quality-loss warnings.
4. Verify video cutter/merger/speed/codec/resize and audio extraction/cut/merge/convert/speed/compress/volume/fade/cover/ringtone flows independently.
5. Verify GIF and image conversion, EXIF orientation/location removal, AVIF availability gates, memory caps and batch partial-failure reporting.
6. Verify batch resume and retry semantics: completed items must not be repeated; user-cancelled work must not auto-resume.

**Exit gate:** every tool has a recorded test matrix and evidence; no unsupported format or feature is presented as available.

## P5 — Players, Activity, presets and background jobs

1. Verify video/audio playback, seeking, waveform accuracy, playlist behaviour, audio focus and headphone-unplug pause.
2. Verify job queue recovery, foreground-service lifecycle, Android 15+ media-processing timeout handling, notification actions and process-death recovery.
3. Verify Activity as the single source of truth for running, waiting, failed and completed jobs, with measured storage totals.
4. Verify preset migration, validation, import/export, duplicate handling and per-tool application.
5. Verify output deletion and missing-file healing without deleting originals or unrelated files.

**Exit gate:** restart, process death, notification actions and storage changes leave queue/history consistent and recoverable.

## P6 — Premium and licensing (only after owner approval)

1. Define the entitlement model and threat model before UI or code is added.
2. Design signed 7-day, 1-month and 1-year redeem codes with offline verification, expiry, clock rollback resistance, replay protection and key rotation.
3. Keep signing secrets out of the repository and client; define a safe issuer workflow and recovery/revocation policy.
4. Keep all tools open during testing. Do not introduce purchase or lock screens until the owner approves the final policy and legal/privacy copy.

**Exit gate:** security review, test vectors, offline/expiry/replay tests, and explicit owner approval.

## P7 — Device validation and release

1. Run the complete tool matrix on the owner's Samsung S23 Plus / Android 17 device, using real representative files.
2. Also test API 24 launch, a mid-range Android device, current Android, low-storage and low-memory conditions, and at least one device with different codec capabilities.
3. Capture dark/light screenshots and video evidence for compression, batch, media library, editing, result, Activity and update flows.
4. Run full-source compilation, JVM tests, instrumented tests, signed APK build, signature/hash/size checks, 16 KB alignment checks and update-install test.
5. Update the complete feature list and privacy policy to match verified behaviour.
6. Publish only after all release gates pass and the owner explicitly says **Release**.

**Exit gate:** CI PASS, signing PASS, artifact PASS, documentation PASS, device evidence recorded, owner release approval.

## Working rules

- Preserve existing working features and the current brand identity unless the owner approves a change.
- Make changes in small, reviewable commits on a dedicated work branch; never force-push or merge stale work without comparing it to current main.
- For each change: inspect the full diff, run relevant regression tests, run full-source compile/build, inspect CI logs/artifacts and disclose device cases not tested.
- Report findings as **CONFIRMED**, **LIKELY**, **HYPOTHESIS** or **BLOCKED**. Never invent offsets, test results, device validation or completion.
- A feature is complete only when its implementation, failure paths, tests and evidence agree.
