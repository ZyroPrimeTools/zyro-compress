# AUDIT STEP 15 — Audio Speed

Rules check: quality, design, no-break, testing

Held local v1.14.62/versionCode 142. No release, no push,
update.json still published v1.14.43, no APK/TXT to owner,
original signing key only, device NOT TESTED.
Backup before work: STEP14-v1.14.61-2027-01-01-0934-PKT
(verified, untouched).

## Team
- Product Manager: scope Step 15 only, spec
  prompts-31/15_Audio_Speed.txt, order 15 then 16.
- UX/UI Designer: Step 08 big value/presets/steppers +
  Step 12 waveform + Step 13/14 sticky bar pattern,
  dark+white, 48dp, one blue accent, no tick marks.
- Brand Designer: logo change nahi, Step 28 options
  owner pick pending.
- Developer: own AudioSpeedEngine + AudioSpeedScreen +
  queue routing/persistence + preview pitch.
- QA Tester: Step15Test + full suite.
- Critic: two read-only helpers rejected the old generic
  screen first (no own engine, no pitch, estimate not
  the free-space gate, tags/cover silently dropped, no
  measured verify, default 1.5x + 1x no-op allowed, no
  waveform/big value/retained state, preview pitch
  hardcoded, output name without speed/pitch, no
  extreme/long honesty, job error buried in scroll).
  All fixed. Self-review then caught: shared-engine
  cancel must reach the Transformer without beginJob
  clearing a queued Cancel, pitch must reset on leaving
  so it never leaks into another tool, plan line must
  update live on drag, no-audio and free-space must
  block in the sticky bar with a plain reason, cover
  over 2 MB dropped with a note, measured output
  rate/channels stated instead of assumed.

## Engine (CONFIRMED in code)
- Own AudioSpeedEngine implements ToolEngine
  (probe/estimate/run/cancel/verify), toolId
  "audioSpeed". Streaming Sonic in the Media3
  Transformer pipeline (Engine): decode, time-stretch /
  pitch-shift and AAC encode in chunks, never whole
  file in memory, so a very long audiobook streams.
  Transformer route chosen over a hand-rolled PCM Sonic
  drain: it is the proven existing speed path, keeps
  Media3 rate/channel handling, and avoids a new
  tail-flush/resampler quality risk; tags/cover, gate
  and measured verify are added around it for real.
- Speed 0.1x-4x, pitch kept natural at pitch 0.
  Optional voice pitch -12..+12 semitones, factor
  2^(n/12) in Sonic setPitch and in preview
  PlaybackParams, so preview = export values. Pitch
  does not change speed or length, said plainly.
- Fresh file neutral 1x + pitch 0; 1x + pitch 0 save
  blocked ("Choose a speed or pitch different from the
  original"), 1x + pitch change allowed. Under 0.3s
  blocked with a clear message. No-audio track blocked
  on screen and again in the engine by name.
- Estimate = free-space gate, one Logic truth
  (audioEstimateBytes at the new length; 0.1x is about
  ten times longer), spec.expectedOutputBytes carries
  it into the queue gate, screen checks the same number
  before starting and blocks in the sticky bar.
- Tags/cover: title/artist/album + cover read at job
  time (Step 14 shared reader) and written into the
  M4A ilst/covr (Step 11 writer); claimed only after
  read-back. Cover over 2 MB or non-JPEG/PNG dropped
  with a note. Lossless source and voice-note source
  stated plainly; measured output kHz/channels stated.
- Verify: saved file read back, codec must be AAC
  (M4A) and measured duration must match the speed
  maths within max(1.5s, 5%) tolerance, else the file
  is deleted and the job fails honestly. Encoder
  reject at an extreme bitrate retries the next lower
  chip with a note, speed/pitch unchanged.
- Queue + notification, Music/ZyroCompress M4A,
  SaveVerify, 100% only after measured save, Result
  Play/Share/Details/Use in another tool, Output
  history, original never overwritten. Queue
  persistence s_audioSpeed/s_pitchSemitones (+ existing
  s_speed/s_expected); old records restore false/0.
  Cancel reaches the shared Transformer; a Cancel
  pressed before run is never cleared by beginJob.

## Screen (CONFIRMED in code)
- Header "Audio Speed" once. Preview player with chip
  locked to the tool speed; pitch reset on leaving via
  header back, and setPreviewSpeed always resets pitch
  to natural for other tools. Player position seed:
  preview starts where the owner was listening.
- Real waveform (WaveformExtractor cached/background,
  cancellable when the screen state is replaced):
  played part deep blue, playhead white-edged deep blue
  visible in both themes, tap/drag seek. Loading and
  cannot-read states plain; no fake bars.
- Big speed value + Slower/Normal/Faster, presets
  0.5/0.75/1/1.25/1.5/2 equal 3+3 grid exact-match
  selected, fine slider + -/+ 0.05x 48dp steppers,
  0.1x/4x end labels, content descriptions. Extremes
  stay on slider/steppers (UX helper choice; linear
  slider compromise noted, steppers/presets cover the
  audiobook range).
- Voice pitch card: plain value (0 Original / + Higher
  / - Lower / octave at +-12), slider -12..+12 step 1,
  -1/+1 steppers, Reset pitch, helper line. Preview
  drag updates speed+pitch and the plan line live;
  preview apply failure toasts honestly instead of
  claiming preview at that speed/pitch.
- Plan line: length before to after (tenths under
  10s), saves/adds, labelled estimate, preview values;
  extreme-speed and pitch warnings, long-audiobook
  streaming note, lossless note, plan error in text.
- Quality chips source-matched default; save place and
  tags/cover line. Sticky bar summary speed/pitch/new
  length/estimate + Save, blocked reason on tap, job
  error/strip above the bar. Same-file reopen retains
  speed/pitch/quality/scroll; fresh file neutral.
- Entry: Home tile, Audio Player menu, Manager menu and
  share registry, file loaded. Generic renderAudioTool
  Audio Speed case retired, no dead duplicate.

## Evidence
- Tests: full suite 145/145 classes PASS, Step15Test
  77 checks (presets/range, duration maths, pitch
  clamp/factor/labels, plan errors, warnings, estimate
  gate, output names, verify tolerance, registry,
  wiring, held version/feed). Superseded version and
  changelog-index assertions in older tests updated to
  Step 15 truth, never weakened; Step 08 preview-pitch
  assertion updated to the explicit-pitch truth.
- Build: ./build-apk.sh PASS, original signing key,
  zipalign 16 KB OK, v1.14.62/142.
  APK 5,329,830 bytes (size information only, quality
  first), SHA-256
  52926c596bb012d226ba0f382c49d566fa7821e34a22a3e05601646fb367485f.

## NOT TESTED / known limits
- Device NOT TESTED (Samsung S23 Plus/Android 17/
  One UI 9.0): 1.5x voice natural, 0.1x/4x real
  duration and preview truly at that speed, +-12 pitch
  preview vs export same, long audiobook waveform/
  background job/notification, tags/cover read-back in
  another player, FLAC/OGG/AMR/WAV/voice-note inputs,
  white/dark screenshots, 360dp/large font, Back
  retained state/scroll. No emulator/adb here, no fake
  screenshot. Perfect claim nahi.
- Preview (MediaPlayer PlaybackParams) and export
  (Media3 Sonic) are different engines with the same
  speed/pitch values; exact sound match is device
  NOT TESTED, and a preview apply failure is now
  reported instead of silently claimed.
- System-back leaving the screen does not run the
  header-back pitch reset; the next tool preview that
  sets a speed resets pitch to natural, but a plain
  player preview could still carry pitch until then.
  Device check pending.

Next step: 16 Compress Audio.
