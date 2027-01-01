# AUDIT — Step 09 Video Codec (Zyro Compress)

Rules check: quality, design, no-break, testing
Date: 2027-01-01. Held local only: v1.14.56/versionCode 136.
No release, no GitHub push, update.json stays published
v1.14.43, no APK/TXT sent to owner. Backup before work:
`~/workspace/backups/zyro-compress/STEP08-v1.14.55-2027-01-01-0806-PKT/`
verified, untouched. Quality first: MB matter nahi,
quality matter karti hai.

Team: Product Manager (scope/order), UX Designer
(choices/warnings), UI Designer (large cards/source card),
Brand Designer (no logo change, Step 28 pick pending),
Developer (CodecConvertEngine + integration), QA Tester
(Step09Test), Critic (audit helper rejected first pass:
seeded zero-probe, unnamed AV1 fallback, filename codec,
output-codec mismatch — all fixed; AV1 bitrate maths and
same-codec-copy encoder gate caught in self-review).

Online official confirm: MediaCodecList +
isHardwareAccelerated for hardware AV1/H.265 encoding
(developer.android.com media-sharing guide); Media3
Transformer setVideoMimeType H.264/H.265/AV1, HDR edit
API 33+ / tone-map API 29+ (supported-formats page).
Media3 stays 1.11.2 stable, no RC, no new dependency.

## Engine
- `CodecConvertEngine.java` — CONFIRMED code/test: own
  ToolEngine (probe/estimate/run/cancel/verify),
  probeSource reads profile/10-bit/HDR/audio bitrate/
  channels/sample-rate/track counts via MediaExtractor.
- Remux gate — CONFIRMED test matrix: same codec +
  original size + Original quality/auto bitrate + AAC-or-
  no audio + HDR choice matches source. Copy, no quality
  loss, fast stream copy; failure re-encodes with note.
- AV1 only hardware encoder, H.265 only real encoder —
  CONFIRMED gate/test; unavailable choice shown honest
  with reason, never fake. Same-codec copy needs no
  encoder and stays available.
- HDR keep/tone-map chips for HDR input; H.264 tone-maps
  honestly. 10-bit probed from profile, named on source
  card, H.264 8-bit warning. Non-AAC audio named and
  converted to AAC. Extra audio/subtitle tracks warned
  before start, not only after.
- Estimate labelled size + about time; expectedOutputBytes
  feeds queue free-space gate. Result note names chosen
  codec, copy/transcode, audio conversion, HDR, 10-bit,
  dropped extra tracks. AV1 fallback and chosen-vs-actual
  output codec mismatch are named in result note
  (measured probe), never silent.

## Screen / connections
- Source info card: codec (+10-bit), resolution, fps,
  bitrate, size, duration, HDR, audio — real probe.
- Three large choices Compatible H.264 / Smaller H.265 /
  Smallest AV1 with plain compatibility words; quality,
  bitrate slider, resolution controls preserved; header
  "Video Codec"; default same-codec copy when possible.
- Seeded entry fix — CONFIRMED code: Player/Manager/
  Output video tools always probe the real file first
  (was zeros for codec/size/fps/HDR/audio).
- Retained same-file settings + scroll on back/reopen.
- Home/Player/Manager seeded, JobQueue + notification,
  SaveVerify Movies MP4 (save-folder setting), 100% only
  after measured save, Result Play/Share/Details(spec
  line)/Use in another tool, Output history "Video
  Codec", original never overwritten, batch convert
  preserved with chosen codec in filename (AV1 named).

## Tests / build
- `./run-tests.sh` — CONFIRMED PASS: full-source compile
  PASS, 139 test classes passed, failed none. New
  Step09Test 71 checks: choice gates, remux matrix,
  AV1/HDR/10-bit, unsupported audio, no-H.265-encoder,
  estimate, warnings, wiring, held version/feed.
  Changelog indices + held-version assertions updated to
  Step 09 truth, not weakened.
- Build: CONFIRMED PASS — `./build-apk.sh` exit 0, signed
  original key (fail-closed cert check + zipalign in
  script passed), dist/Zyro-Compress-v1.14.56.apk
  4,768,480 bytes (information only),
  SHA-256 b152002ab2a9ae3138fe0e9a3dd36a40fd19646d2ff43d6335d1c375654a270b.
  update.json still v1.14.43.
- Screenshots white+dark: NOT TESTED, no emulator/adb
  here, no fabricated screenshots.
- Device: NOT TESTED owner Samsung S23 Plus/Android 17/
  One UI 9.0. Old-phone H.264 playback, remux speed/
  identity, HDR keep, AV1 hardware phone, background
  job, small screen/large font: NOT TESTED.

## Known limits / next
- Video-copy + audio-only transcode middle path not
  offered: non-AAC audio re-encodes video too, said
  plainly before start. LIKELY safe, honest.
- Encoder capability at 4K60 not pre-checked per
  profile; fallback ladder retries safer and names
  every change including AV1 refusal.
- Next step: 10 Resize.
