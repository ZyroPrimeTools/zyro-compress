# AUDIT — Step 08 Video Speed (Zyro Compress)

Rules check: quality, design, no-break, testing
Date: 2027-01-01. Held local only: v1.14.55/versionCode 135.
No release, no GitHub push, update.json stays published
v1.14.43, no APK/TXT sent to owner. Backup before work:
`~/workspace/backups/zyro-compress/STEP07-v1.14.54-2027-01-01-0748-PKT/`
(verified, untouched). Quality first: MB matter nahi,
quality matter karti hai.

Team: Product Manager (scope/order), UX Designer (ramp/
preview flows), UI Designer (big value/chips/touch),
Brand Designer (no logo change; Step 28 pick pending),
Developer (engine + integration), QA Tester (tests),
Critic (audit + UX helpers; reject-first findings fixed:
preview pitch explicit 1.0, player chip locked to tool
value, mute mirrors preview, 1x no-op blocked, neutral
1x default, header Video Speed, slider description,
tenths duration, free-space estimate gate).

Online confirm: official Media3 1.11 speed API —
`EditedMediaItem.Builder.setSpeed(SpeedParameters)` with
`SpeedProvider` + `shouldMaintainPitch` (developer.
android.com SpeedParameters / Effects references;
createExperimentalSpeedChangingEffect deprecated in
favour of setSpeed). Media3 stays 1.11.2 stable, no RC.

## Engine
- `VideoSpeedEngine.java` — CONFIRMED: own engine on
  ToolEngine (probe/estimate/run/cancel/verify), whole
  0.1–4x or ramp selected part only. Real segments
  before=1x / part=chosen / after=1x (Logic.speedSegments,
  merged/clamped) ride one SpeedProvider in Engine, so
  audio/video stay in sync across boundaries, pitch kept
  (Sonic underneath), no concat join gaps.
- Source codec/resolution/fps/bitrate/HDR preserved as
  closely as encoder allows, VBR quality mode. Estimate
  from bitrates × new duration; queue free-space gate
  uses it (0.1x ≈ 10x longer). Audio passthrough off
  for speed jobs. Result note states ramp range, new
  length, mute/no-audio/pitch and fps honesty.
- Save path shared: JobQueue + notification, Movies/
  ZyroCompress (or setting) MP4, SaveVerify read-back,
  100% only after measured save, Result play/share/
  details/Use in another tool, Output history entry
  (canonical Video Speed). Original never overwritten.

## Screen
- CONFIRMED code: big speed value + Slower/Normal/Faster,
  presets 0.25/0.5/1/1.5/2/4, fine slider 0.1–4 snap
  0.05 with −/+ 0.05x 48dp steppers, Whole video |
  Selected part chips, part start/end sliders, Play
  selected part loops range at chosen speed, preview
  pitch explicit 1.0 and chip locked to tool value,
  mute Sound on/Muted mirrors preview, no-audio plain
  text instead of fake toggle, length before→after with
  tenths under 10s, estimate, fps line.
- FPS honesty — CONFIRMED logic/test: source fps +
  effective unique motion fps; 30fps@0.5x=15 frames
  repeat, 240fps@0.25x=60 smooth, 120fps@0.1x=12
  stepped, unknown fps said unknown, >1x frames dropped.
- Edge — CONFIRMED logic/test: <0.3s clip blocked clear,
  part <0.2s blocked, ramp 1x blocked, whole 1x unmuted
  blocked (1x+mute = silent copy allowed), no audio
  honest, player-menu seed sets ramp part start.
- Retained: same-file reopen restores speed/ramp/part/
  mute; rebuild closure keeps state. Scroll restore on
  Back is app-wide existing behaviour — NOT TESTED.

## Tests / build
- `./run-tests.sh` — CONFIRMED PASS: 138 classes passed,
  failed none. New Step08Test 84 checks (presets, whole/
  ramp duration math, segment boundaries/next-change,
  clamp/merge, validation, fps honesty, tenths, estimate
  mute, engine/API/preview/mute wiring, held version,
  feed untouched). Superseded version/changelog-index
  assertions updated, not weakened.
- Build — CONFIRMED PASS: `./build-apk.sh` signed
  original key, zipalign OK, v1.14.55/135,
  dist/Zyro-Compress-v1.14.55.apk 4,760,288 bytes
  (information only), SHA-256
  ef5c018c5d932d4060d70922be732853e3b28601e1c5e56e1e15a729c83bf054.
- Screenshots white/dark: NOT TESTED (no emulator/adb).
- Device: NOT TESTED — owner Samsung S23 Plus /
  Android 17 / One UI 9.0 pending. 0.1x/4x real duration
  + natural pitch, ramp sync at boundaries, 120/240fps,
  no-audio, very short, background during job, small
  screen/large font: NOT TESTED on device.

## Known limits / next
- Preview whole-video play in ramp mode plays at chosen
  speed; labelled part preview loops the part. Boundary
  speed-switching in preview not claimed.
- Output fps keeps source fps, capped at 60 when
  speeding up would demand more (240fps at 4x); result
  note says so. Output name carries speed/ramp so
  different speeds are different queue jobs; segments,
  estimate and note persist in the durable queue.
- Next step: 09 Video Codec.
