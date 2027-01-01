# AUDIT v1.11.8 — calibration, CBR, smooth progress

## Research (checked 2026-12-30, user correction: no guessing)

Observed publicly:
- Target-size tools work backwards: usable bits = target minus
  ~2% and container overhead, total bitrate = usable/duration,
  audio 128/96/64/48/32k at most ~20% of total, resolution
  lowered when video bitrate too thin; two-pass H.264, measured
  result compared with target, corrective pass if overshoot.
  https://videocompressor.usefulweb.app/
- Same tarteeb: ~7% margin for container overhead, audio
  reserved first (48/64k low budgets, 96/128k larger), rest is
  video, automatic resolution by bits-per-pixel, two passes,
  aim just under ceiling.
  https://abackvideo.com/tools/compress-video-to-custom-size/
- Exact-size apps: compute bitrate, two-pass, hardware encoder
  when available with automatic fallback.
  https://www.easy-tools.net/en/video-compressor
- FFmpeg target-size guidance: video bitrate = target*8/duration
  - audio, reserve ~5% container/variation, two-pass for size
  targets, measure completed file.
  https://linuxize.com/post/how-to-compress-video-files-with-ffmpeg/
  https://transloadit.com/devtips/reducing-video-file-size-with-ffmpeg-for-web-optimization/
- Official Media3: VideoEncoderSettings bitrateMode values are
  VBR (default) and CBR.
  https://developer.android.com/reference/androidx/media3/transformer/VideoEncoderSettings.BitrateMode.md
- Compressor (open source) publicly documented: Media3
  Transformer hardware encoding, target bitrate from file size
  minus audio/overhead, minimum by resolution/codec, never above
  original bitrate.
  https://deepwiki.com/JoshAtticus/Compressor/3.7-media3-transformer-integration

Inference (labelled, not observed): Media3 hardware encoder has
no libx264-style two-pass stats log, so our analysis pass is a
short calibration sample with exact plan settings measuring this
encoder's real bytes/sec, then correcting bitrate before the
full encode. This adapts the observed analysis-then-encode
tarteeb; it is not claimed as any app's internal method.

## Applied
- Reserve 5% short / 7% long (0.95 / 0.93 margin), audio cap
  20% of budget, resolution/fps step-down kept.
- Preparing calibration sample (limit jobs, >8s), corrected
  bitrate never above shown plan; failure falls back to plan +
  measured correction loop.
- CBR bitrate mode; bundled Media3 has no iFrame setter
  (compile-verified), default keyframe interval kept.
- Progress display caps 99%, 100% only when done.
- Hardware-first encoder + fallback unchanged; stream-copy
  paths unchanged. No speed numbers claimed (NOT TESTED).

## Evidence
- Tests: ./run-tests.sh exit 0, 60 classes passed, Ui1118Test
  calibration/margin/progress/CBR checks.
- APK 4,424,334 bytes SHA-256 3be69d5b09db01efdc20552b4098337102508b94998cc5fa1292e93ccfcc113f
- versionCode 58 / 1.11.8, minSdk 24 targetSdk 36, original key.
- Device first-attempt fit + speed NOT TESTED, user verdict pending.

FINAL STATUS: IMPLEMENTATION COMPLETE — VERIFICATION INCOMPLETE
