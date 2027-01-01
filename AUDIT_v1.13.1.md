# Audit v1.13.1 (LOCAL HELD)

Status: IMPLEMENTATION COMPLETE — VERIFICATION INCOMPLETE.
Publish/release: NOT DONE by user direction. update.json remains
published v1.13.0/vc70. More user fixes are pending before release.

## Fixes
- Header Pro/bell/gear compact equal with 8dp gaps, straight 20dp
  edges, app name autoshrink/no ellipsize.
- Tool label root cause: vertical column CENTER_HORIZONTAL shrank
  MATCH_PARENT label; box now centred by layout gravity, label keeps
  full cell width + autoshrink (Compress Video full).
- Files tab/sort chips equal weights fit screen width, no scroll cut.
- Grid short rows padded before date sections and at page end;
  pads reclaimed on next page. Consistent 4-col browse / 3-col picker.
- Picker All/Folder fixed 76dp tab columns, full text.
- Icon actions 40dp drawn circle in 48dp touch; Device pill 40dp.
- Selection badge/ring 22dp.
- Fade: new screen alpha 0.35 -> 1.0 + 6dp travel, 180ms;
  Manager/Finished fade; reduced motion instant; end/cancel opaque.

## Evidence
- Tests exit 0, 74 classes passed, Ui1131Test 27 checks.
- Full-source compile PASS (17 sources).
- Local APK dist/Zyro-Compress-v1.13.1.apk, 4498062 bytes,
  SHA-256 e7e923574a2a479d61564d1ee6585ff805c09c921c4aa3af5c4ac6317376f9f6,
  original key, zipalign OK, minSdk 24, targetSdk 36, vc71.
- Device visual/smooth NOT TESTED.
