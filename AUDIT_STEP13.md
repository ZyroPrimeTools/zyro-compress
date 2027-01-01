# Step 13 — Audio Merger — Audit

Rules check: quality, design, no-break, testing

**Held local v1.14.60/versionCode 140.** No release/push,
`update.json` still published v1.14.43, no APK/TXT sent.
Backup before work: `STEP12-v1.14.59-2027-01-01-0907-PKT`
(verified, untouched). Device NOT TESTED (Samsung S23
Plus/Android 17/One UI 9.0 owner check pending); no
emulator/adb here, no fake screenshots.

## Critic reject-first (helpers + self-review)

Old screen rejected: fake non-clickable play icon, arrows
under 48dp with no disabled state, no drag/remove/add, no
waveform/total/estimate, no gap/crossfade/loudness/
bitrate/rate/channels controls (AudioOptions existed but
screen always sent defaults, so a mono first track
silently made the whole merge mono), probe on UI thread,
broken file had no state and failed late, no retained
state/scroll, header was not the tool name, merge button
inside scroll on low-contrast accent, no result screen,
history inputBytes was faked equal to output, job bypassed
the queue/notification/SaveVerify flow, no free-space
check, seeded entry dead-ended in the picker. All fixed
below; old `NewTools.mergeAudio/mergeAudioAsync` dead
path removed.

Self-review fixes before final: loudness preview label
only claims loudness when measured gains exist; measure
failure on screen is stated plainly (merge still measures
in the engine); merge inputs now persist in the durable
queue (same-class fix for Step 07 Video Merger too, whose
restored job would have fallen into the single-file path).

## Engine — own `AudioMergeEngine` (ToolEngine)

- Probe all tracks in background (name, codec, rate,
  channels, duration, size). Broken track named on its
  card and in plan error; merge blocked until removed,
  never silently skipped.
- Streaming PCM mixer: decode -> resample/channel-match
  -> mixer -> one AAC encode. Memory bounded by one
  crossfade holdback ring (max 10 s) + one output chunk;
  no whole file in RAM, 30+ tracks fine (cap 100 named).
- Common rate = highest track rate snapped to AAC rates
  (ceiling 48 kHz) or user Auto/44.1/48; common channels
  = stereo if any track is stereo, else mono, or user
  Auto/Stereo/Mono. Mono duplicated into both ears,
  stated; surround mixed to front L/R by the shared
  channel converter; resampling stated, pitch unchanged.
- Joins: Clean, silence Gap, or equal-power Crossfade
  (cos/sin, squared gains sum to 1), 0-10 s in offered
  steps, effective fade capped at half of each neighbour
  so a middle track never overlaps itself; join row and
  result note show the real length when capped. Total
  length = sum + gaps - overlaps, one Logic source for
  screen, estimate, join points and verify.
- Loudness match: streaming measure pass (RMS + peak per
  track), gains toward median RMS capped +/-12 dB and
  peak-safe at -1 dBFS ceiling, shown per track in dB;
  result note gives the measured gain range. Silent
  tracks keep unity. Progress stages name the phase.
- Output M4A AAC 96-320k chips (encoder cap honoured),
  Music/ZyroCompress via shared queue: notification,
  cancel, free-space gate on the estimate, SaveVerify,
  100% only after measured save, Result Play/Share/
  Details/Use in another tool, Output history with real
  summed input bytes. Verify reads output back and
  compares duration with the planned total.
- Queue persistence: merge inputs (ordered URIs), join
  mode/ms, loudness, rate, channels, bitrate, estimate;
  restored job merges exactly as chosen.
- Join preview renders the real transition (outgoing
  tail + actual gap/crossfade + incoming head, measured
  gains when available) to PCM and plays it via
  AudioTrack under PlaybackGuard; track waveform tap
  plays the real track. Preview stops on navigation,
  focus loss and headphone unplug; never auto-resumes.

## Screen — own `AudioMergeScreen`

Step 07 skeleton: header "Audio Merger", track cards
(drag handle, name, codec/rate/channels/size meta, real
48-bucket mini waveform or flat line, duration, 48dp
arrows with disabled alpha, remove), join rows with real
join time + effective fade/gap + Preview join, Add audio,
Join card (Clean/Gap/Crossfade chips, length slider,
Match loudness toggle with measured state), Output card
(quality/rate/channels chips, plan line total + labelled
estimate, mono/resample notes, save folder), sticky
bottom bar summary + Merge audio on ACCENT_DEEP, blocked
reason on tap. Retained order/settings/gains/scroll for
the same list; settings carry to a new selection. Seeded
Audio Player/Manager/share entry opens the screen with
the seed first. Dark+white tokens, one blue accent,
English UI, credit Zayed Ali, logo untouched (owner
pick pending).

## Evidence

- `./run-tests.sh` PASS: full-source compile PASS,
  **143/143 test classes**, Step13Test 97 checks (total
  length clean/gap/crossfade, fade clamp incl. short
  middle track, join points, equal-power gains, loudness
  median/caps/peak-safety/no-clip, rate/channels incl.
  mono+stereo, 35 tracks ok, wiring, held version/feed).
  Older tests' superseded version/changelog-index
  assertions updated to Step 13 truth, not weakened.
- `./build-apk.sh` PASS: original signing key, zipalign
  16 KB OK, v1.14.60/140. APK 5,313,446 bytes (size is
  information only, quality first), SHA-256
  `c5460005ba21128023263653bb586ab850349737ea8ca94d64323e35f0fdda45`.
- Online confirm: equal-power crossfade cos/sin law
  (squared gains sum to 1, midpoint 0.707) for unrelated
  tracks; MediaExtractor/MediaCodec/MediaMuxer official
  Android pipeline already in the shared PCM core.

## NOT TESTED / limits

Device: MP3+M4A+WAV merge length/pitch, gap silence and
crossfade overlap measured on device, loudness RMS
difference before/after, join preview sound, mono+stereo,
30+ track scroll/merge, broken track flow, background
job + notification, white/dark + 360dp/large-font
screenshots. Shared resampler is linear interpolation
(no anti-alias filter) — the known quality weak link for
48->44.1 kHz style conversions, same as Fade/Batch Audio;
a windowed-sinc resampler is a shared-base upgrade, not
hidden. Screen is a ScrollView of cards (like Step
07), not a recycling list; waveform decode is cached and
bounded to 3 background threads but 100 tracks will take
a while to fill in. Crossfade of two copies of the same
recording can bump +3 dB (equal-power property); loudness
is RMS-based, not LUFS. Output format is M4A only in this
step (no fake format chips).

Next: Step 14 To M4A.
