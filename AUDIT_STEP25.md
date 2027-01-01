# Step 25 — Compare (AUDIT)

Date: 2027-01-01. Held local **v1.14.72 / versionCode 152**.
Published feed untouched: `update.json` still v1.14.43/123.
No release, no push, no APK/TXT to owner. Backup before work:
`~/workspace/backups/zyro-compress/STEP24-v1.14.71-2027-01-01-1152-PKT/`
(verified). Device: **NOT TESTED** (owner Samsung S23 Plus
verdict pending).

## What was there (UX/Critic helper, read-only, REJECT)

Old compare in `Screens.java`: two `VideoView`s, independent
`setLooping(true)`, shared seek as fraction of each duration
(different moments when lengths differed), 350ms drift ticker,
sound Original/Compressed/Mute with rebuild on switch destroying
position, stacked 440dp stages (both videos + controls never
visible together), no modes/frame step/zoom/pan/info table,
truncated chip, silent failure (no error/buffering listener,
probe failure stuck on "Reading file..."), no retained state,
hard-coded Original/Compressed identity false for Manager/
Player/swap, no filenames, empty-state grey boxes, 360dp +
large-font clipping, Restart auto-played, Home tile colour
off-spec `0xFF1B7FD4`, TalkBack gaps.

## Built

- **CompareController**: two Step 29 `VideoPlayerEngine`s
  (Media3 ExoPlayer, exact seek; official Media3 docs checked
  online 2027-01-01, no new dependency), one absolute shared
  clock = longer duration. Shorter side clamps to its own end,
  holds last frame with Ended chip, never loops out of phase.
  Drift: ≤80ms aligned, 80–350ms eased with 0.98/1.02 speed,
  >350ms seek to master. Frame step at faster fps, auto-pause.
  Sound A/B/Mute in place via `Logic.compareSideMuted`, no
  restart. Loop restarts both together or pauses at end with
  Replay. Dead/error side never supplies the clock and is
  never claimed in sync; other side plays alone, poster shown,
  plain error banner (`Logic.compareSideError`), Change =
  pick another recovery. No software-decoder fallback faked.
- **CompareScreen**: retained state (pair, names, subtitles,
  info, errors, mode, sound, loop, clock, zoom/pan, wipe,
  toggle side, scroll). A/B file cards with badge, filename,
  measured meta, Change/Remove; same-file warning. Modes
  Side by side / Wipe / Toggle (selected deep blue), custom
  stage near-black letterbox both themes, portrait stacked
  capped / landscape split capped, wipe divider 48dp handle
  zone + adjustable SeekBar, toggle tap + button. Transport:
  large scrub (live tenths time, absolute seek on release),
  Previous frame / Play both–Pause–Replay / Next frame,
  Restart (paused), Swap (preserves clock/intent), Loop.
  Synced pinch zoom 1–4x + pan + double-tap reset + Zoom −/+
  /Reset buttons, identical transform both sides. Measured
  summary + info table Metric|A|B: Size, Resolution, Bitrate,
  Video codec, Frame rate, Duration, Audio, HDR; unknown =
  "Not known" (HDR "No" only after probe). Probe per side
  generation+URI guarded. PlaybackGuard registered, pauses,
  never auto-resumes; ticker releases players off-route.
  TalkBack headings/descriptions/adjustable wipe.
- **Entries**: Result Compare (Original/Result labels),
  Manager two files, share two videos, Video Player registry
  tool, Home tile (colour fixed to blue token) all open the
  new screen seeded; `Screens.compare()` delegates, old
  VideoView implementation retired. Image Viewer/result
  image still Image Compare tab; audio result A/B same
  position (`AudioPlayer.showAB`, Step 30) preserved.
- **Image compare** (Step 24 tab + `Screens.WipeView`): modes
  Side by side/Wipe/Toggle, synced pinch zoom/pan identical
  transform, Zoom −/+/Reset, wipe SeekBar, toggle button+tap,
  retained mode/zoom/pan/wipe/toggle in ImageScreen state,
  A/B size labels, animated first-frame honesty kept.
- **No new file**: Compare makes nothing, never changes or
  deletes user files (test-asserted: no SaveVerify/JobQueue
  in CompareScreen).

## Critic rejects fixed

Fraction seek, independent looping, rebuild-on-switch,
stacked unreachable controls, silent failure, false identity,
no retained state, off-spec colour, HDR unknown labelled
"No" (now "Not known" until probed), old-test assertions
updated to Step 25 truth without weakening (Ui186/1113/1141/
1147/11427, changelog indices +1, held version 152).

## Evidence

- Tests: **155/155 classes pass** (`./run-tests.sh`),
  Step25Test 80 checks (sync decision/speed, clock/side/
  ended, frame step, zoom/pan clamps, toggle, tenths,
  bitrate/resolution labels, summary cases, side-error
  honesty, mode clamp, wiring: two engines/no VideoView,
  modes, sound, info, entries, image modes/zoom, audio A/B
  preserved, no new file, held version/feed untouched).
- Build: `./build-apk.sh` signed original key,
  `dist/Zyro-Compress-v1.14.72.apk`, 5,542,822 bytes,
  SHA-256 `39379f2918b668054bd880a0b3ffd2a4558f85bba36baae741a0097b1f74e94e`.
- `update.json` still v1.14.43/123. No release/push/APK/TXT.

## NOT TESTED (device)

5-minute sync drift, rotate within a frame, decoder-failure
fallback on real hardware, zoom/pan feel, ended-frame poster,
TalkBack, white/dark screenshots, 360dp/large-font layout,
landscape fit. Owner Samsung S23 Plus verdict pending.

Next: **Step 26 Presets** (then 27 Activity), backup first.
