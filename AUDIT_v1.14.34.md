# AUDIT v1.14.34 — Viewer tool strip removed (HELD)

Owner screenshots (2026-12-31 23:25 PKT): top menu way ticked
correct (Details, Share, Open, all video tools with full names,
Delete). Bottom tool strip crossed: cut-off labels Com / Video /
Resiz, duplicate of the menu.

## Change
- GalleryViewer (video + image): bottom tool strip removed whole
  (`toolScroll`, `toolRow`, `paintToolStrip()` and its call deleted,
  no dead code). Tools remain only in the top More menu, full
  labels, per kind via `host.tools(e)`, menu opens beside its
  button (`Logic.menuPlacement`, unchanged).
- AudioPlayer: bottom tool strip removed whole (`buildToolStrip`,
  `paintToolStrip`, `toolRow`, layout row + spacer deleted; the
  flex spacer absorbs the space, no layout jump). Audio had no top
  menu, so it now has the same one: top pill is a More button,
  menu = Details (real name/meta/duration dialog), Share, Open,
  then only audio tools with full names, anchored at its button,
  theme-aware card (dark navy / light white).
- Filmstrip and bottom Share/Open/Delete bar unchanged.
- Tool dispatch unchanged: same `ToolItem` actions, same per-kind
  lists from FileManager/Screens (`playerTools`).

## Version
- v1.14.34 / versionCode 114 (gradle + manifest).
- Changelog line added on top (Logic.CHANGELOG_LINES[0]).
- `update.json` untouched: still released v1.14.33. HELD, no
  release, APK/TXT not sent to owner; publish only on "Release".

## Evidence (CONFIRMED)
- `./run-tests.sh` exit 0: **117 classes passed, failed: none**
  (new Ui11434Test, 35 checks; older tests version/changelog/feed
  shifted, Ui11432 strip checks now assert menu tools).
- Full-source compile PASS (inside run-tests.sh).
- Signed APK, original key fail-closed (build-apk.sh cert check),
  apksigner verify v2+v3 true, zipalign OK:
  `Zyro-Compress-v1.14.34.apk`, 4,608,654 bytes,
  SHA-256 `3ad599c6bcf4f0fe40033346e083e9e2aa06c14302d722832e9ac134d1704aa3`,
  package `com.zyro.compress`, versionCode 114, minSdk 24,
  targetSdk 36.
- ZYRO_COMPRESS_COMPLETE_LIST.txt updated.

## NOT TESTED
- Device check pending on owner Samsung S23 Plus: strip gone in
  video/image/audio, menu fit and full names, audio Details
  dialog, no layout jump where the strip was. No perfect claim.
