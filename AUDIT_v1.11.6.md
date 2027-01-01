# Audit v1.11.6 — Crop/Blur/Matte full control

Requirement: user device screenshots 2026-12-30 — aspect frame
dragged left/right a little, up/down not at all; dragger must be
in full user control, place it anywhere, select and continue.

## Root cause (CONFIRMED)
1920x800 to 16:9: largest crop window is 1422x800, it fills the
source height, so vertical travel is mathematically zero. The
old editor had no way to shrink the window.

## Implementation
- Logic.cropRect(..., cropScale): scale 0.35..1 shrinks the
  aspect window (16-aligned size when zoomed), pan -1..1 both
  axes, bounds-clamped. Preview and Engine consume the exact
  same rectangle; output size stays encoder-safe.
- Ui.AspectOverlay: drag both axes, pinch zoom
  (cropScaleAfterPinch), corner handles with aspect locked
  (cropScaleAfterCornerDrag), parent scroll intercept blocked
  on every ancestor while dragging, pinch-lift re-anchor (no
  jump), tap toggles play. Player controls hidden in aspect
  edit (aspectEdit) so drag never fights seek/play.
- Blur/Matte preview accurate: target canvas border, sharp
  whole frame inside, Matte solid bars, Blur light fill scrim;
  Crop dims cut-away area. Small clean label.
- Screens: Frame size slider 35-100% with live overlay update,
  Centre and Reset chips; opts.cropScale carried into sample
  spec, job spec, Engine crop rect and durable queue record
  (s_cropScale, restored clamped). Aspect change resets frame.
- Version 1.11.6 / versionCode 56 manifest + Gradle, changelog
  first, README synced.

## Evidence
- ./run-tests.sh exit 0: 59 classes passed, failed none; new
  Ui1116Test 31 checks (1920x800 root cause, zoomed frame to
  all four edges, both-axis travel, 16-aligned zoomed size,
  bounds at every scale, pinch/corner maths, wiring guards).
  Full-source compile 15/15 PASS.
- APK dist/Zyro-Compress-v1.11.6.apk: 4,420,238 bytes,
  SHA-256
  8b2beafa40d8c78278b6a4bbd277fd4d6e4e176c89b3076e4d35c076c8c782c4.
  Badging com.zyro.compress versionCode 56 / 1.11.6, minSdk 24,
  targetSdk 36, 11 permissions; apksigner v2+v3 PASS, 1 signer
  original key; zipalign OK.
- update.json synced tag v1.11.6, versionCode 56, size/SHA above.

## Not tested
- Device drag/pinch feel and encode of a placed zoomed frame
  NOT TESTED; user verdict pending. No perfection claim.

FINAL STATUS: IMPLEMENTATION COMPLETE — VERIFICATION INCOMPLETE
