# AUDIT FULL v1.14.4 — A to Z audit + safe cleanup (HELD, not released)

Owner direction: full A-Z check, dead code / dead strings / faltu
kachra anywhere, add softness where needed, final report so the
next chapter can start. Only provably dead removed (zero references
in app + tests, grep-verified). No feature, layout, name or logic
change. Nothing released/published/pushed, update.json untouched
(still v1.14.3).

## Checked scope
- All 17 main Java files (30,002 lines after cleanup): Engine,
  FileManager, GifEncoder, JobActionReceiver, JobService, Logic,
  MainActivity, NewTools, Screens, Store, Ui, UpdateActionReceiver,
  UpdateFileProvider, UpdateJobService, UpdateLogic, UpdateTrampoline,
  Updater. Token-frequency scan of every method, field, constant,
  import and class across app + 87 test classes + androidTest.
- Resources: launcher icons (all densities + night + adaptive),
  themes (values, night, v31, night-v31), data_extraction_rules,
  manifest (permissions, activities, services, receivers, provider).
  All referenced, none dead. No strings.xml (UI text in code).
- Prefs: every Store.Prefs key traced (theme, saveFolder, h265,
  height, fps, audioKbps, haptics, reduceMotion, autoSave,
  quickAutoStart, qualityPresets, targetPresets) — all read and
  written by real UI, no dead/fake toggle left.
- Icon keys: 95 switch cases checked against every call site.
- TODO/FIXME: 0. Debug leftovers: none (4 Log.i + 4 Log.e are real
  engine/job diagnostics, kept). Hardcoded colours in
  Screens/FileManager/MainActivity are icon/gradient/photo-surface
  colours, theme text comes from palette (v1.14.1 verified).
- Docs/tests: 57 AUDIT_*.md, 77 RELEASE_NOTES_*.md, 87 test classes.

## Dead removed (38 items, 276 lines, all zero-reference)
Methods (14): Engine.wasCancelled, Engine.encoderCapabilitySummary
(52 lines), FileManager.limitedVideo, FileManager.rowSurface,
Logic.platformNameTextSp, NewTools.hasSavedPreviousRingtone,
NewTools.changeCoverBytes, NewTools.embedCoverInMp4Bytes (50 lines),
Store.scanLargeVideos, Screens.simpleWatcher (+ its TextCallback
interface), Ui.currentPalette, Ui.setSqueeze (+ always-zero squeeze
field, logo maths simplified to the same constants),
Ui.previewSpeed, Updater.isRunning.
Icon artwork (13 cases): videoCompressOld, scanOld, batchOld,
customOld, resizeOld, gifOld, compareOld, sparkOld, shieldOld,
musicOld, imageOld, more, plus — old single-colour icons replaced
in v1.14.0, no call site anywhere.
Constants (6): Ui.BLUE, Ui.VIOLET, Ui.RADIUS_CARD, Ui.RADIUS_CHIP,
Ui.SPACE_SECTION, Updater.AUTO_INTERVAL_MS.
Imports (4): EncoderSelector, HorizontalScrollView,
DecelerateInterpolator (MainActivity + Ui, off-system easing gone).

## Faltu removed
Same list above — it was the faltu. No dead strings found (changelog
history lines are intentional), no duplicate screens, no unreachable
tool, no fake toggle. Settings already cleaned in v1.14.0.

## Softness added (existing motion system only)
- New Ui.fadeVisibility: fade-only show/hide, layout slot never
  moves, emphasized easing, MOTION_SMALL/EXIT durations, Reduce
  motion = instant, no ghost (alpha restored after hide).
- Player control bar now fades in/out softly instead of instant
  VISIBLE/GONE (was the last instant chrome in the player).
- Files search clear (x) button fades in/out while typing; its
  slot was already reserved, so the field never shifts.
- Deliberately kept instant (documented history): dialog exit and
  theme switch (ghost/double-screen), selection header swap
  (layout swap would jump), recycled grid badges (fade would
  smear across reused holders).

## Kept but suspicious (not removed, owner/next-chapter call)
- Screens.java 8,415 lines, MainActivity 4,423, Logic 3,974,
  Ui 3,476 — oversized files; splitting is a refactor chapter,
  not a cleanup, risk without device testing.
- dist/ holds 84 old APKs (332 MB) + previews*/branding (~20 MB)
  + 134 history docs in project root. Repo/local kachra only,
  not in the app; deleting history is owner's call.
- MOTION_BANNER_MS constant defined but banner uses riseIn's
  toast duration (300 vs 240ms) — harmless, kept as token.
- 4 Log.i diagnostics in Engine/NewTools kept for field debugging.

## NOT TESTED (device)
- Everything in this version on Samsung S23 Plus: player controls
  fade, clear-search fade, hero icon, light/dark, animations.
- Compression first-attempt fit/size/speed and gallery save
  (standing pending items from earlier chapters).

## Evidence
./run-tests.sh exit 0, 87 classes passed, Ui1144Test 26 checks
(dead items absent, softness call sites, version/changelog),
full-source compile PASS. Version/changelog assertions in older
tests shifted for the new changelog line.
Signed APK original key (build fail-closed):
Zyro-Compress-v1.14.4.apk 4,514,446 bytes
SHA-256 468cb4e0a882c4c22fb95bca00b70c619631d5760304b23c486490396a19c629
package com.zyro.compress, versionCode 84, minSdk 24, targetSdk 36.
update.json untouched (v1.14.3), nothing published/pushed.
Device NOT TESTED. Not claimed perfect.

## Next chapter readiness
Codebase is clean of provable dead weight; every tool, screen,
pref and icon traces to a real call site. Safe to start the next
chapter on v1.14.4 held. Recommended first step: owner device
check + release decision, then file-split refactor only if wanted.

## Addendum: gallery-clean thumbnails (owner screenshots)
Manager image/audio cells and Output no-thumbnail cells showed the
filename in two bold lines over the picture; Output thumbnail kept a
rounded chip background peeking at corners. Fixed presentation only:
image fills the square cell centre-crop, filename is one small 10sp
white line on a subtle bottom gradient scrim (both themes readable),
duration badge (Manager audio) and size badge (Output no-thumb) sit
clear above the name bar, Output thumb background cleared for a clean
square fill, date headers aligned on one left line in both grids.
Selection circle-check/overlay unchanged. No logic/layout structure
change. Device NOT TESTED.
