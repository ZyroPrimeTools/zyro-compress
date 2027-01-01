# Zyro Compress v1.13.3 (vc73) — LOCAL HELD, NO release

Owner rule: release only when Zayed Ali says release. Published remains v1.13.1.
Device context: Samsung S23+, Android 17, One UI 9.

## Fixes
1. Selection bar = main taskbar style. Shared Ui.floatingBarSurface,
   72dp pill, 28dp side inset, Clear 64x52dp, Next 104x52dp aligned.
   File Manager root is now a FrameLayout overlay, so the bar floats
   over the grid. MainActivity floating-bar registry hides/shows dock
   + selection bars together on scroll down/up/top, including picker
   screens with no main dock. Fresh selection re-shows the bar.
   Audit of similar bars: Smart Scan selection actions restyled to the
   same surface/52dp pills (in-list, scrolls away naturally); toast and
   update banner are messages and intentionally do not hide.
2. Full-screen edge-to-edge. Content host pads only top/side safe
   insets + IME; bottom navigation inset is carried by floating-bar
   margins instead of reserving a bottom strip under scrolling
   content. Themes use transparent status/navigation bars both modes.
3. Images permission (Android 14-17 partial access). Root causes:
   Allow-all upgraded only READ_MEDIA_VIDEO, which could drop
   selected-image access; limited state was video-worded; returning
   from system Settings did not reload the manager. Fix: full or
   READ_MEDIA_VISUAL_USER_SELECTED both count as access (no false
   prompt), Allow all/select-more requests READ_MEDIA_IMAGES +
   READ_MEDIA_VIDEO + READ_MEDIA_VISUAL_USER_SELECTED together,
   audio requested in a separate batch, limited banner/empty state,
   onResume permission-signature reload.

## Evidence
- Tests: ./run-tests.sh exit 0, 76 classes passed, Ui1133Test 29 checks,
  full-source compile PASS (17 sources).
- APK: dist/Zyro-Compress-v1.13.3.apk, 4,498,062 bytes,
  SHA-256 bc2960736ad09b248d64bc18060b44b203f9f4abf767a4bbf07e0971b27cee7e,
  original signing verified by build script, zipalign OK,
  minSdk 24, targetSdk 36, Developer Zayed Ali.
- Complete TXT updated with held state. update.json untouched.
- Device visual/scroll/permission on S23+: NOT TESTED.

Final status: IMPLEMENTATION COMPLETE — VERIFICATION INCOMPLETE, HELD LOCAL.
