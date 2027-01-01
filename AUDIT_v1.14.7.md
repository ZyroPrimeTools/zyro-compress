# AUDIT v1.14.7 — Viewer true full screen + original quality (HELD)

Owner: ek to full screen mein nahi dikh raha, dusra original
quality mein image/video show nahi ho raha. Owner correction:
screenshot old hai, name cut already fixed hai — sirf image/video
viewer par kaam, Home labels/dock nahi chhede.

Held locally, no release, nothing published/pushed,
`update.json` untouched (still v1.14.6).

## Root causes (CONFIRMED in code)

1. Not full screen: the viewer was only a
   `Theme_Black_NoTitleBar_Fullscreen` dialog. No immersive
   flags, no `setDecorFitsSystemWindows(false)`, no
   WindowInsetsController hide — so the status and navigation
   bars stayed visible and media never used the whole display.
2. Not original quality: both hosts' `loadFull` used
   `ContentResolver.loadThumbnail(uri, 1440dp)`. That is a
   downsampled thumbnail API, soft on the stage and blurry on
   pinch zoom, however large the requested size.

## Fix (viewer only)

- True immersive full screen (`GalleryViewer.applyImmersive`):
  edge-to-edge window, transparent status/navigation bars,
  contrast enforcement off, short-edges display-cutout mode,
  both bars hidden with
  `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE` (API 30+);
  pre-30 fallback `IMMERSIVE_STICKY | FULLSCREEN |
  HIDE_NAVIGATION | LAYOUT_*`. Re-asserted after first frame
  for OEM skins. Chrome (top bar / bottom column) pads around
  the camera cutout in portrait and landscape; media runs
  under it. `cleanup()` restores the activity bars
  (show + default behaviour + `applyTheme()` appearance +
  insets re-request) on exit.
- Original quality image (`GalleryViewer.decodeOriginal`):
  decodes the real file stream full resolution
  (ImageDecoder API 28+, BitmapFactory + EXIF orientation
  fallback). `Logic.originalSampleSize` steps in only when
  huge (over 8192px a side or ~20MP, ~80MB ARGB_8888) so a
  giant image cannot OOM; normal photos are pixel-for-pixel
  original. Thumbnail is now only an instant placeholder that
  the original replaces (zoom/pan kept across the swap), and
  only the final fallback if the original cannot decode.
  Pinch zoom may reach 1:1 original pixels.
- Video: original file URI unchanged (no quality reduction),
  `VIDEO_SCALING_MODE_SCALE_TO_FIT` on prepare, keep-screen-on
  on stage and player.
- Scope unchanged: full viewer only Manager browse + Output
  Folder (exactly 2 `GalleryViewer.show` call sites); tools
  and picker keep mini player/viewer. Home labels and dock
  untouched per owner correction.

## Files

`GalleryViewer.java` (immersive, decodeOriginal, progressive
original, video scaling), `FileManager.java` + `Screens.java`
(loadFull decodes original), `Logic.java`
(originalSampleSize + changelog v1.14.7), gradle+manifest
87/1.14.7, new `tests/Ui1147Test.java`, `run-tests.sh`,
older tests' version/changelog assertions shifted,
`ZYRO_COMPRESS_COMPLETE_LIST.txt` updated.

## Evidence

- `./run-tests.sh` exit 0: **90 classes passed**,
  Ui1147Test 38 checks, full-source compile PASS.
- Signed APK original key (build fail-closed, cert verified,
  apksigner v2+v3, zipalign OK):
  `Zyro-Compress-v1.14.7.apk`, 4,539,022 bytes,
  SHA-256 `c05edcb48ffa4fe6eb8e9da22abd0a0300171b92c8c8f4b4281771a94bd7ed92`,
  package `com.zyro.compress`, versionCode 87, minSdk 24,
  targetSdk 36.

## NOT TESTED

- Device NOT TESTED (owner Samsung S23 Plus check pending):
  bars fully hidden in portrait/landscape, transient swipe
  reveal, bars restored on exit, original sharpness on pinch
  zoom, large-photo load time/memory, HEIC/WebP/GIF decode.
- Not claimed perfect; owner device verdict decides.

## Addendum — folder chip removed + faded fit back button

Owner screenshots (Select Files, Audio x / CompressYourVideo x
chip circled): tool already connected to its path, chip ki
zaroorat nahi. Back button mazeed fade, left side fit jaisa
Device button right side fit hai.

- Folder-filter chip row removed entirely from picker (and
  browse): `filterChip`, `infoRow`, `paintFilterChip`,
  dead `chipSurface` deleted, zero references left. Folder
  selection unchanged via Folder tab (tap folder -> filtered
  All list); Back clears filter and returns to Folder tab;
  empty-state "Clear search and filter" still clears both.
  No layout jump: row was GONE unless a folder was picked.
- Back button: new `Ui.fadedBackAction` — 40dp drawn circle
  in 48dp touch box (same height family/centre line as the
  40dp Device pill), faded fill (dark alpha 0x1A / light
  0x12), faded hairline, faded chevron, both themes.
  Picker header left padding 8dp -> 4dp so the drawn circle
  edge sits at 8dp from the left, exactly matching the
  Device pill's 8dp right margin. Icon centred.
- Consistency audit: tool headers (`Ui.BackButton` via
  `MainActivity.backHeader`, already flush 8dp left) softened
  same family (glass fill and gradient ring alphas lowered,
  chevron faded); Settings/Privacy plain arrow faded in dark
  (light already muted). Manager/Output browse has no back
  button (tab), nothing to align. Gallery viewer back is
  Gallery-style chrome, untouched.
- Changelog v1.14.7 line extended; Ui1147Test +17 checks.

Evidence: `./run-tests.sh` exit 0, 90 classes passed,
Ui1147Test 55 checks, full-source compile PASS. Signed APK
original key (apksigner v2+v3 verify, zipalign OK):
`Zyro-Compress-v1.14.7.apk`, 4,539,022 bytes, SHA-256
`c4bc060ef859bba27b1539e3eeecfc3a58158d1dab7146b500171a10a23597ce`,
package `com.zyro.compress`, versionCode 87, minSdk 24,
targetSdk 36. update.json untouched (v1.14.6), nothing
released/published/pushed. Device NOT TESTED.

## Addendum — Compare + Done wipe real aspect

Owner screenshots (Compare portrait 1080x2340 tiny at left,
huge empty space, Change floating mid-right; Done wipe frame
cropped in a wide box): "yae b daklo or fix krdo".

Root cause (CONFIRMED): both stages were hard-coded 16:9
(`playerBoxDp(..., 16, 9)`). The Compare box was full width
but landscape height, and the VideoView measured itself to
the portrait aspect inside it with default top-left gravity,
so the clip sat tiny at the left. Change was a bottom-end
overlay over the empty area. The wipe cover-cropped portrait
frames into its 16:9 box.

Fix:
- New `Logic.compareBoxDp(availDp, w, h)`: landscape/square
  fill the column width, portrait grows tall bounded at
  `COMPARE_MAX_HEIGHT_DP` 440 then width shrinks with the cap,
  aspect always preserved, unknown size assumes 16:9.
- Compare: real dimensions stored from VideoInfo
  (rotation-corrected), player dimensions only as fallback;
  stage fills column width, VideoView exact-aspect centred
  (`Gravity.CENTER`), both themes. Size pill and Change sit
  in one aligned row under the stage (pill left, Change
  right), no floating overlay. Swap/pick keep dimensions in
  sync. Sync/seek/sound logic untouched.
- Done wipe: box sized from the real input frame aspect once
  info/frames load (centred, bounded), same timestamp frame
  both sides, no cover crop, negative-margin hack removed.

Evidence: `./run-tests.sh` exit 0, 90 classes passed,
Ui1147Test 73 checks (portrait 1080x2340 at 374dp avail =
203x440 centred aspect kept, landscape/square/ultrawide fill
width), full-source compile PASS. Signed APK original key
(build fail-closed, cert verified, zipalign OK):
`Zyro-Compress-v1.14.7.apk`, 4,539,022 bytes, SHA-256
`d808389816fdbbd7a730f3c611d1ea5d055209b82d16affb4f98de48374d066e`, package `com.zyro.compress`, versionCode 87,
minSdk 24, targetSdk 36. update.json untouched (v1.14.6),
nothing released/published/pushed. Device NOT TESTED.

## Addendum — All <-> Folder clean transition (owner video)

Owner video (49s screen recording): All/Folder switching showed
ghost/overlap double screens, segment pill both sides white/faded,
folder rows text overlapping (Camera/ZyroCompress double),
grid/folder crossfade mess, laggy switch. Frames extracted and
checked: after tapping Folder the list stayed blank/faded ~0.45s,
then rows landed over the fading list; folder list could start
mid-scroll with the first row cut.

Root causes (CONFIRMED in code):
1. `renderList` ran Material shared-axis on the whole list
   column: alpha 0 -> 1 over 300ms on a multi-screen view.
   Alpha < 1 on a huge group forces a giant offscreen layer;
   on device that is the blank/faded ghost and double rows.
2. Chunked cell adding interleaved with that fade: folder
   chunks every 16ms and grid chunks at 180ms landed while the
   list was still translucent/sliding, so new rows drew over
   the ghost. First screenful was also heavy (36 grid cells /
   14 folder rows built before the first frame), so the tap
   itself froze, then everything arrived at once.
3. Segment pill was a background swap + scale settle on the
   label (plus press scale), so mid-switch both halves could
   look white/faded; no real sliding pill existed.
4. A debounced search repaint could land mid-switch, rebuild
   the list and restart the transition. Scroll reset ran only
   on the just-emptied column, so Folder could open cut.

Fix:
- New `Ui.listSlideIn`: translation-only 16dp slide, 220ms,
  alpha stays 1, tracked animator (rapid re-switch cancels
  cleanly). Old rows removed in the same frame as before.
- Real sliding pill: one white pill view behind the All/Folder
  labels translates between halves (`Logic.segmentPillX`),
  labels only change text colour; no background swap, no
  settle/press scale. Rapid taps cancel and reverse from the
  pill's current x, selected state always clear.
- Chunks never interleave with the slide: light first
  screenful (18 picker / 24 browse cells, 8 folder rows) so
  the tap paints immediately; remaining chunks start at
  240ms, after the 220ms slide, generation-guarded as before.
  Show-more still fills immediately.
- Stale debounced search repaint cancelled on every render;
  scroll-to-top repeated after layout, generation-checked.
- Chip removal, faded back, Compare and viewer fixes kept.

Evidence: `./run-tests.sh` exit 0, 90 classes passed,
Ui1147Test 97 checks (incl. rapid-switch pill maths: 50/51
alternating switches end at the exact half, no offset drift),
full-source compile PASS. Signed APK original key (build
fail-closed, apksigner verify, zipalign OK):
`Zyro-Compress-v1.14.7.apk`, 4,539,022 bytes, SHA-256
`9f8e639dce729fa1955c6b0603279e5e6a1bbfb01aa3fc37961117637f7893ad`,
package `com.zyro.compress`, versionCode 87, minSdk 24,
targetSdk 36. update.json untouched (v1.14.6), nothing
released/published/pushed. Device NOT TESTED — switch feel
on owner Samsung S23 Plus decides, not claimed perfect.
