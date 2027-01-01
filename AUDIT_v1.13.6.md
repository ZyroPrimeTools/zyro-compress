# Zyro Compress v1.13.6 audit (HELD, not released)

Final status: IMPLEMENTATION COMPLETE — VERIFICATION INCOMPLETE

## Evidence from owner video
- Screen transitions ghosted: previous screen visible over/through
  the new one (Files -> Compress, Files -> Output Folder, menu sheet).
- Output Folder chips side-scroll text overlap/jank.
- Side fit still not covering left/right.

## Root causes (CONFIRMED in code)
1. Ghost: setScreen and Manager/Output swap animated the NEW screen
   from alpha 0.35 to 1.0 over 180ms with 6dp travel. A translucent
   first frame lets the previous frame/backdrop show through.
   Window background was also dropped after launch.
   Sheet dialogs used the default window fade/scale animation.
2. Chips: every chip tap called refreshScreen rebuilding the whole
   Files screen, resetting chip scrollX to 0 (jump) and overlapping
   text during the rebuild frame. No explicit clip/fading-edge setup.
3. Side fit: 12dp page edge everywhere read as empty sides on device.

## Fixes
- Alpha fade + travel removed entirely. screenMotionMs always 0,
  CONTENT_FADE_START_ALPHA = 1, NAV/BACK travel 0. setScreen removes
  old tree synchronously, adds new content opaque, resetTree.
  Root and contentHost opaque bgBottom; window background stays.
  Manager/Output swap instant opaque, one layer.
  Sheet dialog windowAnimations = 0, opaque card, dim behind.
- Chips: HorizontalScrollView clipChildren + clipToPadding,
  fadingEdgeLength 0, smooth scrolling/fling, over-scroll never.
  Chip tap restyles chips in place (Ui.styleChip), re-renders only
  the list, preserves scrollX, smooth-scrolls selected chip into
  view. Remembered selection positioned pre-draw, no jump.
- Side fit: Ui.SPACE_PAGE 12 -> 8. Dock 8dp, selection bar 8dp,
  Files head/search/type chips/sort/info/limited rows 8dp,
  gallery grid edge-to-edge unchanged.

## Verification
- ./run-tests.sh exit 0, 79 classes passed, Ui1136Test 50 checks,
  full-source compile PASS (17 sources). Superseded assertions
  (180ms fade, 6dp travel, 12dp edge, window bg null, vc75) updated.
- APK dist/Zyro-Compress-v1.13.6.apk, 4,506,254 bytes,
  SHA-256 6c615737db795684c5525904909dab1f2c60daf231ecc2f9f0eca73b78705fdd
- Original signing v2/v3 verified, zipalign OK, package
  com.zyro.compress, versionCode 76, versionName 1.13.6,
  minSdk 24, targetSdk 36, Developer Zayed Ali.
- update.json untouched (local copy still vc70; published feed is
  v1.13.5/vc75). No release, no publish.
- Device visual/scroll/ghost behaviour NOT TESTED. Owner phone
  verdict on Samsung S23 Plus is final. Do not call perfect.

## Owner phone test
Files -> Compress -> Files -> Output Folder rapid taps (no ghost),
menu sheet open/close, chips fast side-scroll + far chip tap
(no overlap/jump, selected in view), left/right side fit both themes.

## Reference-video softness rebuild (held)
- Home/Compress/Files directional horizontal pager slide on tap
  and swipe, 220ms decelerate, alpha 1, dock still, opaque theme
  background, no ghost in white or dark.
- Manager/Output Folder slide + swipe; picker All/Folder slide +
  swipe; browse media-tab content slide; Output label chip tap,
  content swipe and Select Label sheet share one selection path
  with directional content slide.
- Setup Target size / Quality presets tool tabs slide on tap and
  swipe, scroll preserved.
- Output Folder background converting row with live percent,
  progress bar, Cancel and waiting rows; converted row only on a
  real new output. Foreground notification progress refreshes
  throttled at 500ms from real job progress.
- Swipe guard: 72dp clearly-sideways threshold, vertical scroll
  wins, chip rows/sliders/search/dock excluded, no wrap at ends.
- Tests exit 0, 79 classes, Ui1136Test 50 checks. APK 4,506,254
  bytes, SHA-256 above. Held local, update.json untouched,
  device soft feel NOT TESTED.
