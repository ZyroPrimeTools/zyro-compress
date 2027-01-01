# AUDIT v1.14.35 — Viewer duplicates gone + black strip fix (HELD)

Owner screenshots (2027-01-01 02:24–02:30 PKT): video + image
viewer had Share/Open/Delete in the bottom bar and again in the
top menu, plus a top info (i) button repeating menu Details.
Duplicate must live in one place only. Audio correction: audio
player design unchanged, bottom Share/Open bar stays; only the
black strip under it (navigation area, not full screen) must go,
background to the very bottom, white in light, dark in dark.
Check the whole app at the bottom of every screen.

## Change
- GalleryViewer (video + image): bottom Share/Open/Delete bar
  removed whole (`actionBar` field, creation, `paintActionBar()`,
  `actionItem()`, call site — no dead code). Top info button
  removed; top bar is back circle left + one round menu circle
  right (`moreButton()`, dots, chrome background). Details,
  Share, Open, Delete and this kind's tools live once, in the
  menu, full names, beside its button (unchanged menu).
  Filmstrip is now the last bottom element; seek/controls
  unchanged; chrome height shrinks, media gets the room back.
- AudioPlayer: design untouched (bottom Share/Open bar, top
  pill, artwork size all as v1.14.34). Only the window is now
  edge-to-edge via new `Ui.edgeToEdgeWindow(window, p.dark)`:
  transparent status/navigation bars, contrast scrim off,
  decorFitsSystemWindows false, short-edges cutout, bar icons
  follow palette, re-asserted after attach. The black
  fullscreen theme had stopped the player above a black
  navigation strip; the palette gradient now runs to the very
  bottom (white light / dark dark), root insets padding keeps
  controls clear of the gesture bar.
- Ui tool fullscreen player: same edge-to-edge window (black
  stage to the very bottom, no strip).
- Whole-app bottom check: MainActivity already edge-to-edge
  (transparent bars, contrast off, palette background, dock
  carries bottom inset); GalleryViewer already immersive
  transparent; sheets/menus inherit the app theme (transparent
  bars) and sit above the inset. No other black strip found.

## Version
- v1.14.35 / versionCode 115 (gradle + manifest).
- Changelog line added on top (Logic.CHANGELOG_LINES[0]).
- `update.json` untouched: still released v1.14.34. HELD, no
  release, APK/TXT not sent to owner; publish only on "Release".

## Evidence (CONFIRMED)
- `./run-tests.sh` exit 0: **118 classes passed, failed: none**
  (new Ui11435Test, 45 checks; older tests version/changelog/
  feed shifted, Ui11434 action-bar checks now assert removal,
  audio bar kept).
- Full-source compile PASS (inside run-tests.sh).
- Signed APK, original key fail-closed (build-apk.sh cert
  check), apksigner verify v2+v3 true, zipalign OK:
  `Zyro-Compress-v1.14.35.apk`, 4,608,654 bytes,
  SHA-256 `829583997bcaf9b90abb013463ceb00454718e4814e2805e79e79559c1e2c5e0`,
  package `com.zyro.compress`, versionCode 115, minSdk 24,
  targetSdk 36.
- ZYRO_COMPRESS_COMPLETE_LIST.txt updated.

## NOT TESTED
- Device check pending on owner Samsung S23 Plus: bottom bar
  and info button gone in video/image, menu-only actions,
  audio background to the very bottom with no black strip in
  light and dark, gesture bar clear of controls, no layout
  jump. No perfect claim.
