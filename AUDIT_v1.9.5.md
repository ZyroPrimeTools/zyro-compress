# Zyro Compress v1.9.5 — Final Engineering Report

Standard: Universal Engineering Constitution v4.0.
Design identity, layout, logo, dock and Home structure unchanged;
polish within the approved design. English-only UI, no tick marks
on buttons/chips (toggle knob tick/cross also removed).

## Project / discovery
- Package com.zyro.compress, version 1.9.5, versionCode 43,
  minSdk 24, targetSdk 36, Media3 Transformer 1.11.2.
- Source: FORENSIC_DISCOVERY_v1.9.3.md register D-14..D-44 + P3,
  AUDIT_v1.9.4.md P1 batch. Five independent audit slices
  (tools/engine, UI/theme/animation, navigation/queue/files,
  security/updater/build) plus an independent re-audit slice.

## Per-defect status (D-14..D-44)
| ID | Status | Evidence |
|---|---|---|
| D-14 exact resize align | PASS code+test | customResizeSize encoder-aligned at plan (1000x562 to 992x560), resizeAlignNote; Polish195Test |
| D-15 fallback mutations | PASS code+test | fallbackChangeNoteFull names codec/size/fps/audio/volume/effects, wired in job runner |
| D-16 composite encoder | PASS code | encoderSafeBitrate widest single encoder, capability summary one encoder, no invented AAC floor |
| D-17 stream copy losses | PASS code, device NOT TESTED | rotation hint kept, monotonic PTS per track, extra-track note recorded |
| D-18 Files delete lies | PASS code | delete result checked, honest failure toast, history kept on failure; Result Share guarded |
| D-19 disabled-look controls | PASS code | batch Move ends muted+disabled, single item removable, Compress 0 disabled button, sample busy toast, setup disabled description, volume slider already disabled when muted |
| D-20 duplicate actions | PASS code | Home Quick row duplicate removed, Result second PASS badge and duplicate percent removed |
| D-21 metadata redirects | PASS code+test | Updater.open manual redirects, host pin every hop |
| D-22 privacy text | PASS code | Clear-history claim removed, auto-check cadence + GitHub IP/UA disclosed in-app and PRIVACY.md |
| D-23 legacy path traversal | PASS code+test | Logic.safeDisplayName sanitizes legacy save name |
| D-24 share intake/grants | PASS code | share cap 50, persisted grants pruned above 400 |
| D-25 GIF frames/retry | PASS code | OPTION_CLOSEST frames, retry to separate tmp keeping smallest, actual frame count in result note |
| D-26 saved verify/free space | PASS code+test | saved length verified before IS_PENDING publish, legacy length verified, 3x free-space precheck in enqueueJob |
| D-27 queue persistence | PASS code | apply() not commit, corrupt history entry skipped per-entry, restored jobs wait for Retry, never auto-run |
| D-28 deps/CI pinning | PARTIAL | deps.sha256 manifest verified in fetch_deps.py and build-apk.sh, missing POM and version conflict fail, Gradle pinned 8.13.0; action SHA pinning and dep-hash provenance BLOCKED (needs online resolution, local hashes are trust-on-first-use) |
| D-29 FGS failure | PASS code, device NOT TESTED | foregroundActive tracked, update re-starts service, refused foreground stops service |
| D-30 theme eject | PASS code | onConfigurationChanged rebuilds current screen via currentScreenRebuild, banner palette refreshed |
| D-31 Activity headline/picker | PASS code | headline dynamic (In progress/Needs attention/All clear), empty button opens picker |
| D-32 preset validation | PASS code | sheetDialogValidated keeps sheet and input on error |
| D-33 predictive back ghost | PASS code+test | travel 28dp to 12dp, scale 0.96 to 0.985 |
| D-34 banner/toast overlap | PASS code | banner 116dp above dock, toast above banner, palette refresh on theme switch, Later says keep downloading |
| D-35 touch targets | PASS code | banner buttons 48dp, trim handle 24dp visual with 12% grab, wipe full-area drag |
| D-36 contrast | PASS computed | deep coral C93318: white text 5.29:1, on ivory 4.95:1, WCAG AA small text |
| D-37 content descriptions | PASS code | Files actions name the file, chips announce selected state, wipe labelled, toast live region |
| D-38 exec bits | PASS verified | both scripts executable, run directly |
| D-39 README stale | PASS verified | README v1.9.5/43 everywhere |
| D-40 hardcoded gate | PASS verified | build derives version from manifest, split gate |
| D-41 Gradle wrapper | BLOCKED | no Gradle 8.13 locally, daemon loopback blocked; manual build-apk.sh is documented canonical route, Gradle import-only |
| D-42 API 36 test | PARTIAL | API 36 emulator job added to verify.yml; local run BLOCKED (no emulator/system images), CI NOT TESTED |
| D-43 scan dedupe | PASS code+test | dedupe by name+size+duration across volumes |
| D-44 edge inputs | PASS code+test | NaN/Infinity rejected, trim clamped to EOF, unknown dims get no invented plan |

## P3 cleanup batch
Done: dead heroCard/videoCard/emptyState/bigVideoCard/WaveView/
iconTile removed, changelog 60fps claim removed, ACCESS_NETWORK_STATE
and file:// filter removed, dataExtractionRules added, lock-screen
notification private with generic public version, single-signer cert
enforced, exact apkSize + apkSha256 enforced when feed provides them,
FileProvider canonical-path assert, LICENSE lines completed, suite
runs all classes with summary, banner Later wording, stale CI names
cleaned, ci-fix left untouched in repo history. Not done: R8/minify
(cannot verify without Gradle route + device), annotation duplicate
dexing (compile-verified harmless, removal risks closure break),
Gradle WAKE_LOCK merge divergence documented (manual APK has no
WAKE_LOCK; 11 permissions verified in badging).

## UI/UX and animation verification
Code-level PASS: one content screen alive, scroll-safe press scale
0.97 on small controls only (large surfaces ripple only), toggle
animation plain knob, theme rebuild in place, banner/toast clear of
dock, both themes deep-coral contrast. Device visual/smooth feel:
NOT TESTED. User verdict pending; not claimed perfect.

## Security
No ads/tracking/secrets. Host-pinned update metadata and download,
exact size/hash, single signer, canonical provider path, private
notifications, extraction rules exclude all. Dependency checksums
verified against local manifest (provenance BLOCKED, see D-28).

## Performance
No invented benchmarks. Cost removals: dead code, press scale
scroll-safe with slop cancel, banner/toast no extra layers.
Measured device performance: BLOCKED, no device access.

## Testing
- ./run-tests.sh exit 0: 46 classes passed, failed none,
  approx 1,405 checks (1,350 previous + 55 Polish195Test).
- Full-source compile: 15/15 main sources PASS.
- Adversarial: NaN, trim past EOF, unknown dims, traversal,
  free-space, dedupe, host-pin rejection in Polish195Test.
- Instrumented/device/API36 local: NOT TESTED / BLOCKED.

## Build and CI
- dist/Zyro-Compress-v1.9.5.apk, 4,403,854 bytes.
- SHA-256 6a66939aee179c2cda432c33647a9d84e0d8ea1d6f7666698ba33cd5fb4f6495
- Badging com.zyro.compress 43/1.9.5, min 24, target 36,
  11 permissions, no WAKE_LOCK, no ACCESS_NETWORK_STATE.
- apksigner PASS v2+v3, 1 signer, original cert fail-closed gate.
  zipalign OK. update.json synced with apkSize + apkSha256.
- CI: NOT TESTED this run (parent publish route).

## Known limitations
Device visual, smooth feel, real encode, cancel latency,
notification flow, platform acceptance: NOT TESTED.
D-28 action SHA pinning, D-41 wrapper, D-42 local API36: BLOCKED
as documented. Publish not done here (parent browser route).

## Independent re-audit addendum (F-1..F-10)
An independent re-audit of the first v1.9.5 build returned NOT
READY. All findings were fixed and rebuilt before publish:
F-1 updater headers now set before connect (all three metadata
sources); F-2 suite pins updated, 46/46 classes pass; F-3
JobService foreground flag reset in onTimeout/onDestroy; F-4
encoder ceiling = lowest upper bound, no invented AAC cap,
perf flag per-encoder; F-5 resize align note wired to the Apply
action, help text honest; F-6 stream-copy extra-track note shown
in result, audio samples required, muxer finalized before
accept; F-7 privacy hash claim qualified to feed-provided hash;
F-8 delete-already-gone removes history, share errors distinct,
GIF closest frame, scan dedupe includes folder, save verify
strict with orphan cleanup, restore/share truncation disclosed,
fallback note de-duplicated, free-space overflow-safe, preset
clamp disclosed; F-9 dark-theme coral text lightened for AA;
F-10 update.json + release notes synced to final APK.
Also fixed from navigation slice: Batch remove settles its item
(G-1), duplicate enqueue settles callback (G-2). Regression
checks for these are in Polish195Test (55 checks).

FINAL STATUS: IMPLEMENTATION COMPLETE — VERIFICATION INCOMPLETE
