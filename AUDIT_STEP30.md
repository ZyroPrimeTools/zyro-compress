# AUDIT — Step 30 Audio Player (Zyro Compress)

Rules check: quality, design, no-break, testing
Date: 2027-01-01. Held local only: v1.14.46/versionCode 126.
No release, no GitHub push, update.json stays on published
v1.14.43, no APK/TXT sent to owner. Backup before work:
`~/workspace/backups/zyro-compress/STEP29-v1.14.45-2027-01-01-0542-PKT/`
(SHA-verified, untouched). Quality first: APK size is
information only, never a reason to cut quality.

Team: Product Manager (scope/order), UX Designer (sleep/A-B/
position flows), UI Designer (waveform/queue/touch), Brand
Designer (no logo change this step; Step 28 options still
owner pick), Developer (engine + integration), QA Tester
(tests), Critic (audit subagent + no-break review: buffering
icon, error-status clearing, sleep selection, 360dp top-bar
fit and repeat-one sleep caught and fixed before final
build).

Online confirm before coding: Media3 Player playlist
operations, repeat modes and shuffle in the official
developer.android.com Player reference; setMediaItems
playlist + prepare is the official playback-app method.
Media3 stays 1.11.2 stable, no 1.12 RC. No new dependency:
media3-exoplayer was already declared in Step 29.

## Engine (new files)
- `AudioPlayerEngine.java` — CONFIRMED code/test: own
  high-level engine on ExoPlayer, whole queue as one
  playlist so track changes are gapless, real shuffle
  order, repeat off/all/one as player modes, exact seek,
  pitch-corrected speed, volume, drag-reorder inside the
  live playlist (moveMediaItem, playback uninterrupted),
  plain-language PlaybackException mapping, release
  exactly once on close.
- `WaveformExtractor.java` — CONFIRMED code/test: shared
  real waveform decode (MediaCodec for MP3/M4A/FLAC/OGG/
  Opus, raw PCM path for WAV), loudest real sample per
  bucket, normalised, memory-cached by file, cancellable.
  Undecodable file returns no peaks and the player shows
  a plain progress line, never fake bars. Reusable by the
  audio cutter/fade steps later.
- Audio focus + headphone unplug — CONFIRMED code, device
  NOT TESTED: Ui.PlaybackGuard (Step 28) stays the single
  authority (claim on play intent, pauseAll on call /
  other app / ACTION_AUDIO_BECOMING_NOISY, never
  auto-resume). ExoPlayer handleAudioFocus/
  handleAudioBecomingNoisy are off on purpose, same as
  Step 29: its own handling would resume by itself.
- Playback start rule preserved: starts only on explicit
  user intent (opening a track, play/next/previous/queue
  tap/A-B switch while playing); background, call and
  unplug pause and never restart by themselves. Picker
  mini preview also moved to this engine and still never
  starts by itself.

## Spec items
- Tool menu from ToolRegistry — CONFIRMED test: all 9
  audio tools (Audio Cutter, Audio Merger, To M4A, Audio
  Speed, Compress Audio, Volume, Fade, Cover, Ringtone),
  dispatch by id, file seeded. Audio Merger and To M4A
  present (Step 28 registry truth kept).
- Position hand-over — CONFIRMED code/test: menu rows
  Cut from here (time), Set as ringtone, Fade this part
  (time) above the registry tools. Cutter trim start is
  seeded at the playing moment; Fade this part starts
  the result at that moment and fades in from there
  (NewTools fade startMs, screen says so plainly);
  Set as ringtone from here trims position..+30s to a
  real new M4A first, then sets it (position 0 sets the
  exact file). Originals never touched.
- A/B switch — CONFIRMED code: audio Result screen gains
  Play result opening this player in A/B mode (B Result
  first, A Original second); the A/B chip switches side
  at the same position (clamped inside the shorter
  side) and play state. Hidden when the
  result has no original to compare, never fake.
- Info panel — CONFIRMED code: Audio info with real
  codec, bitrate, sample rate, channels, size and
  duration probed from the file; unknown stays
  "Unknown". MP3/WAV codec labels added honestly.
- UI — CONFIRMED code: waveform seek bar (tap/drag, times
  follow finger), large cover with soft blurred colour
  backdrop kept, queue is a recycling ListView (only
  visible rows decode artwork) with drag-handle reorder,
  sleep timer (Off/5/10/15/30/60 min/End of track, chip
  shows real remaining minutes), buffering status, plain
  error with tap-to-try-again, 48dp touch on top bar,
  second row, sleep/A-B chips and queue close/drag.
  Dark and white palettes already match the spec tokens
  exactly; one blue accent, no pink/coral/orange/green.
- Preserved — CONFIRMED tests: cover art + embedded
  title/artist, queue peek/panel, shuffle/repeat/speed/
  volume/mute, favourites real save, Share/Open bar,
  back closes queue first, opaque fullscreen window, no
  ghost/double screens, haptics/toasts, theme-aware.

## Tests / build
- `./run-tests.sh` — CONFIRMED PASS: full-source compile
  PASS, 129 test classes passed, failed none. New
  `Step30Test`: 97 checks (audio error text, sleep
  labels, waveform buckets/peaks, reorder index, info
  labels, registry menu, engine/waveform/player/screens/
  manager wiring, held version, feed untouched, no
  Media3 RC). Superseded assertions updated to Step 30
  truth (held version 126/1.14.46, changelog indices,
  Details -> Audio info, queue advance -> engine.next,
  shuffle -> engine shuffle order, 44dp -> 48dp second
  row, fade seeded call), not weakened.
- Build: CONFIRMED PASS — `./build-apk.sh` exit 0, signed
  with the original key (fail-closed cert check passed,
  APK Signature Scheme v2+v3 verified, zipalign OK),
  dist/Zyro-Compress-v1.14.46.apk, 4,657,888 bytes
  (information only; v1.14.45 held was 4,637,326,
  +20,562 for engine + waveform + queue/sleep/A-B;
  exoplayer library was already shipped),
  SHA-256 32e1431489dced76029c63dac3f55305e7daa0d6180faf9c17405497ef10373a.
- Screenshots white+dark: NOT TESTED — no emulator/adb
  in this environment. No fabricated screenshots.
- Device: NOT TESTED — owner Samsung S23 Plus /
  Android 17 / One UI 9.0 check pending.

## Test list status
- MP3/M4A/WAV/FLAC/OGG: NOT TESTED on device (no
  emulator/device here). Code paths: ExoPlayer
  progressive extractors for all five, waveform decode
  via device MediaCodec + raw PCM for WAV — LIKELY,
  needs device. FLAC waveform depends on the phone
  having a FLAC decoder; without one the plain progress
  line shows and playback is unaffected.
- Queue of 500 files: CONFIRMED code (recycling list,
  artwork only for bound rows, playlist of MediaItems);
  device scroll smoothness NOT TESTED.
- Call, unplug, open tool and return: CONFIRMED code
  (PlaybackGuard claim/pauseAll, position seeded to
  cutter/fade, player closes on tool open as before);
  device NOT TESTED.

## Known limits / next
- Compare pair players (Screens) and Ui.PlayerView tool
  mini player still use their existing surfaces;
  migrating them belongs to their tool steps (25
  Compare / 01-27), not a risky big-bang in Step 30.
  LIKELY safe: unchanged, PlaybackGuard still pauses
  them.
- Waveform decode of a very long file runs in the
  background and is cancellable on track change/close;
  bars appear when ready, progress line until then.
- Sleep "End of track" with repeat-one pauses at the
  repeat point; with repeat-all it pauses at the next
  track's start. Both say so with a toast.
- Next step: 31 Manager, Output Folder, Image Viewer.
