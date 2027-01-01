# Zyro Compress v1.13.2 (vc72) — LOCAL HELD, NO release

Owner rule: release only when Zayed Ali says release. Published remains v1.13.1.

## Fixes
1. Settings premium modern redesign: gradient profile/version header card
   (Zyro Compress, Version, Developer Zayed Ali, PRO OPEN pill), search,
   grouped sections YOUR APP / MEDIA / PERSONALISE / MORE, one card per
   group, compact 56dp rows, 38dp duotone icons, one-line summaries,
   hairline dividers, both themes.
2. Dock auto hide/show on EVERY scroll surface (Home, Compress, Files
   Manager/Finished grid, picker, Settings, tool setups).
   Root cause CONFIRMED: Files content and its ScrollView are built and
   tagged before mainShell creates the new dock; the scroll listener
   captured the stale dock and returned early on every event, so the
   dock never hid in Files. Fix: listener drives the live dockView;
   attachDockScroll also runs in setScreen + post for dynamic content.
3. Tool labels: two-line centred 12sp, 2 lines reserved on every tile.
   One-line autoshrink still clipped Compress Video/Audio at its 9sp
   floor on the owner's phone (circled screenshots).

## Evidence
- Tests: ./run-tests.sh exit 0, 75 classes passed, Ui1132Test 22 checks,
  full-source compile PASS (17 sources).
- APK: dist/Zyro-Compress-v1.13.2.apk, 4,498,062 bytes,
  SHA-256 6c2c4e445bca004314cba237ba792bb4745dd6f89461cd9264e9d17cf21d79eb,
  original signing key verified by build script, zipalign OK,
  minSdk 24, targetSdk 36.
- Complete TXT updated (held state noted).
- Device visual/scroll: NOT TESTED.

Final status: IMPLEMENTATION COMPLETE — VERIFICATION INCOMPLETE, HELD LOCAL.
