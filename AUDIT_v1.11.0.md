# Audit v1.11.0 (versionCode 50)

Scope: user 7 screenshots — clean simple premium, straight
aligned text/chips, strong real target compress (200 MB to
5 MB), Appearance Preview + Design System cards removed.

## Strong target maths (CONFIRMED by Ui1110Test)
- User case 210 MB / 45:04 (1280x720) to 5 MB: total budget
  about 14.2 kbps. Old floors (80k video + 32k audio) made it
  impossible before encoding. Strong plan: audio 8k, video
  about 6.2k, 256x144, 8fps, H.265 preferred, estimate inside
  5 MB, extreme quality warning shown before encoding.
- Floors: STRONG_MIN_VIDEO_BITRATE 6000,
  STRONG_MIN_AUDIO_BITRATE 8000; clamp floors follow, normal
  targets unchanged (WhatsApp 64 MB/1 min keeps 128k audio,
  30fps, not extreme).
- Resolution ladder reaches 144p; fps steps 24/15/12/8 by
  video bitrate; audio steps to 16k/8k before mute.
- Measured corrections: up to 5, each from the previous
  measured file, bitrate corrected, resolution stepped down,
  fps stepped down, audio stepped down to 8k/mute. Smallest
  measured file kept. PASS only from measured bytes.
- Exact target UI shared by Quick (Quality/1/5/10/25/50/100
  MB chips), Custom and Platform exact mode: chips, 1-100 MB
  slider, exact decimal MB typing. Batch uses the same plan
  fps/bitrate per item.
- Honest limit: some phone encoders may refuse 6k video / 8k
  audio or overshoot; fallback + measured corrections then
  keep the smallest real file and the result says still over
  limit. No fake PASS, no fake estimate. Device encode of the
  extreme case NOT TESTED.

## Clean premium UI (CONFIRMED by tests, device NOT TESTED)
- compactHead one-line heads: Smart Scan "Large videos",
  setup "Ready to shrink" / "Send it anywhere".
- chipGrid equal straight grids: Smart Scan sort (4),
  Smart Best suggestions (3), resolution (4), frame rate (4),
  audio (3), aspect (4), fit (3), advanced bitrate (3).
  Resolution gains 240p/144p, frame rate gains 15/12fps.
- Smart Scan rows: meta single line, size right-aligned in a
  fixed column, row centre-aligned.
- Appearance: Preview card and Design System card removed
  completely; Theme/Haptic/Reduce motion remain.

## Evidence
- ./run-tests.sh exit 0, 53 classes passed, failed none;
  Ui1110Test 52 checks; full-source compile 15/15 PASS.
- APK dist/Zyro-Compress-v1.11.0.apk, 4,416,142 bytes,
  SHA-256 1ed5687ad0b590239e45f6aedae8340c15e6215d4047eb4bd6753a6dfc7cda1a
- Badging com.zyro.compress versionCode 50 / 1.11.0,
  minSdk 24, targetSdk 36, 11 permissions; apksigner v2+v3
  PASS, 1 signer, original-cert gate in build pipeline;
  zipalign OK.
- Synced README, update.json, RELEASE_NOTES_v1.11.0.md,
  in-app changelog v1.11.0 first.
- Device visual, scroll feel and extreme encode NOT TESTED.

FINAL STATUS: IMPLEMENTATION COMPLETE — VERIFICATION INCOMPLETE
