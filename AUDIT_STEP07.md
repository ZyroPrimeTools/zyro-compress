# AUDIT — Step 07 Video Merger (Zyro Compress)

Rules check: quality, design, no-break, testing
Date: 2027-01-01. Held local only: v1.14.54/versionCode 134.
No release, no GitHub push, update.json stays on published
v1.14.43, no APK/TXT sent to owner. Backup before work:
`~/workspace/backups/zyro-compress/STEP06-v1.14.53-2027-01-01-0731-PKT/`
(SHA-verified, untouched). Quality first: MB matter nahi,
quality matter karti hai.

Team: Product Manager (scope/order), UX Designer (timeline/
join preview), UI Designer (cards/chips/48dp dark+white),
Brand Designer (no logo change, Step 28 pick pending),
Developer (VideoMergeEngine + queue integration), QA Tester
(Step07Test), Critic (audit + UX helpers rejected the old
shell first: no engine, silent crop path, queue bypass,
fake history bytes, sub-48dp arrows — all fixed below).

Online confirm: Media3 Composition + EditedMediaItemSequence
(official developer.android.com), transmuxVideo/transmuxAudio
+ ExportResult.videoConversionProcess in shipped 1.11.2 AAR
(javap verified), Presentation fit/blur effects, FrameDrop.
Media3 stays 1.11.2 stable, no RC.

## Engine (new file VideoMergeEngine.java)
- CONFIRMED code/test: own engine on ToolEngine contract
  (probe/estimate/run/cancel/verify), toolId videoMerger.
- Probe all clips off-thread: codec, display size with
  rotation, fps, HDR (color transfer), audio mime/rate/
  channels, codec-config (csd) hash, duration/size/name.
  Unreadable/no-video/zero clip named by position before
  starting, merge blocked until removed.
- Normalize plan in pure Logic: canvas Auto (largest,
  cap 3840) / First clip / 16:9 / 9:16 / 1:1 / 720p, even
  dims; whole clip fitted, Bars (SCALE_TO_FIT) or Blurred
  fill (GaussianBlurWithFrameOverlaid + fit), never crop;
  one fps (highest, cap 60, FrameDrop above it); one AAC
  track 48 kHz; quality bitrate from clips' own average,
  bpp-bounded; labelled estimate.
- Silence: video and audio as two sequences; a no-audio
  clip gets generated 48 kHz silence of exactly its length
  (mono WAV, channel-mixed to stereo) in the audio
  sequence, so joins stay in sync. All-silent stays silent.
- Fast join ONLY when Logic.mergeFastJoinBlocker proves
  identical codec/size/fps/rotation/HDR/audio format AND
  codec-config bytes, and canvas needs no normalize:
  Media3 transmux, and ExportResult conversion process is
  checked — note says fast only when truly transmuxed,
  otherwise plainly re-encoded with the blocker reason.
- HDR+SDR tone-maps to SDR and says so on screen + result;
  all-HDR keeps HDR. H.265 kept when every clip is H.265.
- Crossfade NOT offered, stated on screen: clean joins
  keep every frame and audio in sync. No fake toggle.
- Verify reads merged file back: readable, duration within
  tolerance of clip total, else deleted, nothing saved.

## Screen (new file VideoMergeScreen.java)
- CONFIRMED code/test: timeline cards, real thumbnail +
  duration badge, name, WxH/fps/codec/size/HDR/No-audio/
  duplicate meta, async probe + thumbnails.
- Drag handle live reorder (multi-swap in one drag) plus
  stacked 48dp arrows with clip-named descriptions, remove
  48dp, Add videos (duplicates allowed, badged).
- Join rows with cumulative join time; Preview join shows
  real end frame + start frame of the two clips.
- Output size chips + fit chips, plan card (output, fps,
  AAC rate, total length, About estimate, fast/re-encode
  reason, silence/HDR notes), sticky bottom bar with
  total/estimate + Merge, disabled reason named.
- Retained state: order, canvas, fit, scroll restored on
  back/rebuild/theme; route stable. Dark+white spec
  tokens, one blue accent, deep blue behind white text.
- Audio Merger screen untouched (Screens.mergeList audio).

## Connections / job path
- CONFIRMED code: Home tile, Manager multi-select Merge,
  player Merge with... preselect, share-many — all land on
  the new screen with files loaded (existing routes kept).
- Job goes through MainActivity queue (JobSpec.mergeInputs
  branch): thermal/free-space/duplicate gates, foreground
  notification, cancel, SaveVerify read-back, 100% only
  after measured save, Result screen Play/Share/Details/
  Use in another tool, Output history with real input sum
  vs measured output, save folder setting honoured.
- Free-space check on screen before starting + queue gate.
  Originals never overwritten.

## Tests / build
- `./run-tests.sh` — CONFIRMED PASS 137/137 classes.
  New Step07Test 81 checks: canvas/fit/blur math, fps/rate/
  silence, totals/joins/estimate, fast-join gate every
  mismatch named, clip errors named, order, wiring,
  held version, feed untouched. Changelog indices in
  older tests shifted for the new head line, not weakened.
- Build: CONFIRMED PASS `./build-apk.sh` exit 0, signed
  original key (fail-closed cert check in script),
  dist/Zyro-Compress-v1.14.54.apk 4,748,000 bytes
  (information only), SHA-256
  ea828b4c76d49b2bafcd1735e3cd8104e222b9378dd16b747c8da3cc8a3c3bf6.
  Old NewTools.mergeVideo dead path removed after routing
  to the new engine; tests re-run 137/137, rebuild pass.
- Screenshots white+dark: NOT TESTED, no emulator/adb
  here. No fabricated screenshots.
- Device: NOT TESTED owner Samsung S23 Plus/Android 17/
  One UI 9.0. 3 different clips frozen-frame/audio sync,
  mixed portrait/landscape/codecs/HDR+SDR, 20+ clips,
  background job, drag feel: device proof pending.

## Known limits / next
- Audio sequence items are clipped to each clip's video
  length; a clip whose audio track is much shorter than
  its video could drift later joins — device sync test
  must confirm (LIKELY fine, tracks normally match).
- Drag translation resets after each slot swap; arrows
  are the precise fallback. Device feel NOT TESTED.
- Next step: 08 Video Speed.
