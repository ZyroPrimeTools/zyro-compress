# AUDIT STEP 16 — Compress Audio

Rules check: quality, design, no-break, testing

Held local v1.14.63/versionCode 143. No release, no push,
update.json still published v1.14.43, no APK/TXT to owner,
original signing key only, device NOT TESTED.
Backup before work: STEP15-v1.14.62-2027-01-01-0945-PKT
(verified, untouched).

## Team
- Product Manager: scope Step 16 only, spec
  prompts-31/16_Compress_Audio.txt, order 16 then 17.
- UX/UI Designer: own screen, preset cards + target mode,
  sticky bar with visible blocked reason, dark+white,
  48dp, one blue accent #2F7CF6 / #1A63D9 behind small
  white text, Selected word, no tick marks.
- Brand Designer: logo change nahi, Step 28 options
  owner pick pending.
- Developer: own AudioCompressEngine + AudioCompressScreen
  + Engine mono/profile support + queue routing/persistence.
- QA Tester: Step16Test (89 checks) + full suite.
- Critic: read-only UX/QA helper rejected the old generic
  screen first (generic bitrate chips only, header
  "Compress", no presets/target/HE-AAC/A-B/batch, registry
  multi=false, no retained state, and the honesty bug:
  "cannot shrink" text while the button stayed active and
  neverBigger silently retried lower). All fixed.
  Self-review then caught and fixed: generic queue
  correction/retry loops must not re-encode compress jobs
  losing mono/profile/tags (skipped for spec.audioCompress,
  engine corrects measured internally, exact-limit final
  check kept as second guard); audio passthrough guard;
  large cover written after encoding must not push a
  target result over its limit (cover over target/4 dropped
  with plain note); HE-AAC refusal never retried in the
  same job and noted once; A/B offset clamped inside the
  10s window so auto-stop is always armed.

## Research (official, checked 2027-01-01)
- Media3 1.11.2 AudioEncoderSettings profile + bitrate
  verified in deps AAR classes.
- Android MediaCodecInfo.CodecProfileLevel: AACObjectLC=2,
  AACObjectHE=5 (SBR); encoder support via MediaCodecList
  CodecCapabilities.profileLevels.
- Media3 ChannelMixingAudioProcessor +
  ChannelMixingMatrix.createForConstantPower for mono
  downmix, verified in deps AAR.

## Engine (CONFIRMED in code)
- Own AudioCompressEngine implements ToolEngine
  (probe/estimate/run/cancel/verify), toolId
  "audioCompress". AAC-LC; HE-AAC only kbps<=48, never
  Music, only when Engine.hasHeAacEncoder() lists the HE
  profile; compatibility note shown; saved profile read
  back via KEY_AAC_PROFILE before any HE-AAC claim,
  otherwise note says AAC-LC was saved.
- Presets Voice mono 64k / Music stereo-keeping 128k /
  Smallest mono 32k; target-MB mode decimal truth,
  kbps from target with 3% margin + overhead out, mono
  under 64k, 16k honest floor with smallest-possible
  size; custom old chips 32-256k + Stereo/Mono kept
  under More control (no feature removed).
- Never-bigger / never-above-target measured gate:
  bounded measured corrections (down up to 3, one bounded
  up for quality keeping best-under), encoder HE refusal
  retries AAC-LC same kbps, other refusal retries 3/4
  kbps, all noted; still over/not smaller = honest fail,
  nothing saved. Already-low file: plain message +
  Share unchanged / Save copy, no silent retry-lower.
- Tags title/artist/album + cover carried into M4A,
  claimed only after read-back; cover over 2MB or over
  target/4 dropped with note. Lossless/voice-note/
  stereo-to-mono/measured rate+channels stated.
- Verify: read-back AAC codec, duration tolerance,
  never-bigger/above-target gate; pass=true only target
  mode. Save Music/ZyroCompress M4A via shared
  SaveVerify/queue/notification/result/Output; 100%
  only after verified save; original never overwritten;
  free-space gate uses the same estimate cards show.

## Screen / connections (CONFIRMED in code)
- Own AudioCompressScreen: per-file current size/about
  kbps/duration/channels/kHz/codec, preset cards with
  labelled estimate+saving and skipped count, target
  card with exact byte label + live plan + smallest-
  possible button, More control chips, plan line,
  sticky bar choice/runnable/skipped/about total/saving
  with visible blocked reason above the bar.
- 10-second before/after listen: real encoded compressed
  sample at chosen kbps/mono/profile, Original/Compressed
  switch at same offset/play state, stale sample never
  plays after setting/file change, PlaybackGuard pause on
  focus loss/unplug, never auto-resume, sample never
  double-books codecs with a running job.
- Batch many files: registry multi=true, Home/Compress
  multi-picker, Manager multi-select + Files Compress
  route batchAudioCompress, share-many, player menu
  seeded with position; each runnable file own queue
  job/history/unique name, already-small skipped plainly
  and counted, unreadable blocks until removed, cap 100,
  partial failure reported with counts.
- Retained state: same list reopen exact; new selection
  settings carry, target revalidated on screen.
- Queue persistence s_audioCompress/s_compressPreset/
  s_compressTarget/s_aacProfile/s_monoDownmix; old
  records restore non-compress.

## Evidence
- Full suite: 146/146 classes pass (Step16Test 89
  checks: preset/target maths, HE gate matrix,
  never-bigger, default preset, correction, sample
  window, manager route, registry multi, wiring, held
  version, feed untouched). Full-source compile PASS
  (53 main sources).
- Build: ./build-apk.sh exit 0, signed original key,
  dist/Zyro-Compress-v1.14.63.apk 5,362,598 bytes,
  SHA-256 d890f11da03595c028b329f53f6dbd9651f5aed3c367d7672e8596c07b38e946
- update.json untouched v1.14.43/versionCode 123.
  No release, no push, no APK/TXT to owner.

## NOT TESTED (device)
- Samsung S23 Plus HE-AAC encoder support + saved
  profile read-back on device.
- A/B sample sound/switch feel, unplug/focus behaviour.
- Batch background/kill restore, notification actions.
- Target measured size on device, already-small flows.
- White/dark screenshots, 360dp + large font, TalkBack.
- Target input cursor/focus after debounce rebuild.

Next: Step 17 Volume (then 18-27 one by one), backup
first, held local, release only on owner word.
