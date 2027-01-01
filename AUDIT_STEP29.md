# AUDIT — Step 29 Video Player (Zyro Compress)

Rules check: quality, design, no-break, testing
Date: 2027-01-01. Held local only: v1.14.45/versionCode 125.
No release, no GitHub push, update.json stays on published
v1.14.43, no APK/TXT sent to owner. Backup before work:
`~/workspace/backups/zyro-compress/STEP28-v1.14.44-2027-01-01-0524-PKT/`
(SHA-verified, untouched). Quality first: APK size is
information only, never a reason to cut quality.

Team: Product Manager (scope/order), UX Designer (gestures/
flows, read-only review), UI Designer (chrome/fit/touch),
Brand Designer (no logo change this step; Step 28 options
still owner pick), Developer (engine + integration),
QA Tester (tests), Critic (audit subagent + no-break review:
resume-uri order and 360dp bottom-row overflow caught and
fixed before final build).

Online confirm before coding: Media3 ExoPlayer builder
options setAudioAttributes / setHandleAudioBecomingNoisy /
setTrackSelector (developer.android.com playback guide);
track selection via TrackSelectionParameters overrides on
currentTracks. Media3 stays 1.11.2 stable, no 1.12 RC.
media3-ui deliberately not added: existing custom chrome is
the design, hand-built SurfaceView + cue overlay keeps it
identical; exoplayer AAR was already vendored for
Transformer, now declared directly in build.gradle and
tools/fetch_deps.py seeds.

## Engine (new file)
- `VideoPlayerEngine.java` — CONFIRMED code/test: own
  high-level engine on ExoPlayer, one instance per viewer
  reused across filmstrip entries, exact seek parameters,
  pitch-corrected speed, mute, frame-step, audio/subtitle
  track list + real TrackSelectionOverride selection,
  subtitle cue delivery, plain-language PlaybackException
  mapping, release exactly once in viewer cleanup.
- Audio focus + headphone unplug — CONFIRMED code, device
  NOT TESTED: Ui.PlaybackGuard (Step 28) stays the single
  authority (claim on play intent, pauseAll on call / other
  app / ACTION_AUDIO_BECOMING_NOISY, never auto-resume).
  ExoPlayer handleAudioFocus/handleAudioBecomingNoisy are
  off on purpose: its own handling would resume by itself
  after a transient loss, breaking the owner rule.
- Playback start rule preserved: starts only on explicit
  user intent (open / swipe / filmstrip tap to a video, as
  before); background, call and unplug pause and never
  restart by themselves. Completion clears resume; play at
  the end restarts from 0.

## Spec items
- Tool menu from ToolRegistry — CONFIRMED test: all 13
  video tools (Compress Video, Platform, Custom, Batch,
  Video Cutter, Video Merger, Video Speed, Video Codec,
  Resize, Video Converter, Batch Audio, GIF, Compare),
  dispatch by id, position handed over.
- Cut from here / GIF from here — CONFIRMED code/test:
  menu rows with the exact time; Cutter trim start and GIF
  range start seeded from player position (Screens.tool
  seed overload). Registry Cutter/GIF rows seed the same.
- Info panel — CONFIRMED code: Video info with real codec,
  resolution, fps, bitrate, size, duration, HDR
  (PQ/HLG/BT.2020 from MediaFormat), audio + subtitle track
  names, probed from the file; unknown stays "Unknown".
  Make smaller opens Compress Video seeded. Image Details
  unchanged.
- Result play + compare — CONFIRMED code: Result screen
  gains one-tap Play result in this player (registry tools,
  position tools, Make smaller work on the result); Compare
  (original + result together) already existed and stays.
- UI — CONFIRMED code: minimal floating chrome kept,
  large centre play, seek thumbnail preview (real frame at
  scrub time) + time pill, frame-step buttons flanking
  centre, fit/fill/zoom (top bar, 360dp-safe), rotation
  lock in menu, resume position with "Resumed at" pill,
  subtitles overlay + audio/subtitle track picker when the
  file has them, buffering spinner, error card with plain
  reason + Try again, 48dp touch on top/bottom controls.
- Gestures — CONFIRMED code, device NOT TESTED: tap chrome,
  double-tap +-10s, horizontal fling next/previous,
  vertical drag brightness left / volume right with % pill,
  long-press hold 2x restoring prior speed on release.
  One touch handler decides by movement direction.
- Preserved — CONFIRMED tests: tap controls, double-tap
  skip, seek pill, speed 0.5x-2x, mute, rotate, filmstrip
  window + tap, next/previous, top menu, poster until
  first frame, immersive bars, one fullscreen window,
  image zoom path untouched, no ghost/double screens.
- Output seeding defect fixed — CONFIRMED code: player
  tools from Output Folder (duration/size 0) now probe the
  real file before seeding, instead of Trim end = 1s.

## Tests / build
- `./run-tests.sh` — CONFIRMED PASS: full-source compile
  PASS (28 main sources), 128 test classes passed, failed
  none. New `Step29Test`: 100 checks (frame-step, resume,
  fit surface math, gesture level, error text, codec/HDR/
  track labels, registry menu, engine/viewer/screens
  wiring, held version, feed untouched, no Media3 RC).
  Superseded assertions updated to Step 29 truth (changelog
  indices, VideoView -> engine, third GalleryViewer call
  site = Result Play, Details -> Video info), not weakened.
- Build: CONFIRMED PASS — `./build-apk.sh` exit 0, signed
  with the original key (fail-closed cert check passed,
  zipalign OK), dist/Zyro-Compress-v1.14.45.apk,
  4,637,326 bytes (information only; v1.14.44 held was
  4,625,038, +12,288 for the engine; exoplayer library was
  already shipped for Transformer),
  SHA-256 a56f917d8c0e68600751f6713c48788af560955606226e7674956ef15c86c741.
- Screenshots white+dark: NOT TESTED — no emulator/adb in
  this environment. Player stage is black in both themes
  by design (Gallery style); chrome unchanged colours.
  No fabricated screenshots.
- Device: NOT TESTED — owner Samsung S23 Plus / Android 17
  / One UI 9.0 check pending.

## Test list status
- H.264/H.265/HDR/portrait/4K/long/broken files: NOT
  TESTED on device (no emulator/device here). Code paths:
  ExoPlayer decode, HDR info probe, portrait surface
  sizing, broken-file error card — LIKELY, needs device.
- Open tool from menu, go back, same position: CONFIRMED
  code path (position seeded to Cutter/GIF; resume saved
  on menu action, reopening resumes at same place);
  device NOT TESTED.
- Call + headphone unplug: CONFIRMED code (PlaybackGuard),
  device NOT TESTED.

## Known limits / next
- Ui.PlayerView (tool mini player/fullscreen) and Compare
  pair still use VideoView: separate surfaces, migrating
  them belongs to their tool steps (01-27 / 25 Compare),
  not a risky big-bang in Step 29. LIKELY safe: unchanged.
- Resume store is per-URI hash in prefs, capped 200
  entries, cleared near the end / on completion.
- Next step: 30 Audio Player (Media3 ExoPlayer).
