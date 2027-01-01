# AUDIT STEP 12 — Audio Cutter (held local v1.14.59/139)

Rules check: quality, design, no-break, testing

## Scope / order
- Step 12 only, after Step 11, before Step 13 Audio Merger.
- Backup first: `~/workspace/backups/zyro-compress/STEP11-v1.14.58-2027-01-01-0856-PKT/` verified before work, untouched.
- Held local: no release, no push, `update.json` still published v1.14.43, no APK/TXT to owner.
- Team: Product Manager (scope/order), UX Designer (waveform/zoom/boxes flow), UI Designer (dark+white, 48dp, one blue accent), Brand Designer (logo untouched, Step 28 pick pending), Developer (AudioCutEngine + screen + queue), QA Tester (Step12Test + full suite), Critic (two read-only helpers, reject-first; findings fixed below).

## Research (official)
- Android `MediaExtractor.seekTo(SEEK_TO_PREVIOUS_SYNC)`: seeks to a sync sample at or before the requested time; `getSampleTime()` returns that sample's real presentation time. Fast copy therefore starts at the frame before Start, never "nearest", and the real start is probed and shown.
- `MediaMuxer` cannot mux MP3/FLAC, so lossless copy is AAC into M4A only; everything else is exact PCM re-encode, said plainly on screen.

## Critic rejects fixed before final
- Old slider trim had no waveform/zoom/playhead/Length/multi-cut/fade/retained state — rebuilt as own screen.
- Copy honesty: real first/last copied sample times recorded in `AudioExtractEngine.runCopy`, shown pre-save (probed) and in result note; wording "frame at or before", not "nearest".
- Fade forces Exact: selecting fade switches mode, Fast copy tap with fade on explains; engine also refuses copy+fade (`edgeFadeMs <= 0` gate), never copy-and-claim-fade.
- Min selection one rule: 200 ms everywhere (drag clamp, typed error, split), typed values never silently clamped.
- State in long ms, not float seconds.
- Queue persistence: `s_cutMode`/`s_edgeFade` in JobSpec + copy() + jobFields/jobFromFields, old records restore legacy 0/no fade.
- Free space: per-cut `expectedOutputBytes` plus multi-cut total-estimate gate before enqueue.
- Result: Ringtone + Fade offers on cutter result; Use in another tool already present for audio.
- Self-review: playhead invisible on white theme (fixed theme-aware), handle contrast on dark, exact-duplicate cut message.

## Engine
- New `AudioCutEngine implements ToolEngine<Request,Output>`: probe/estimate/run/cancel/verify, registry id `audioCutter`.
- Fast copy: AAC stream copy into M4A, quality unchanged, real frame start probed (`probeRealStartMs`) and real start/end recorded; copy failure falls back to exact PCM with honest note.
- Exact cut: decode to PCM, rational frame-accurate trim (no truncated frameUs drift; VBR MP3 handled by seek-previous-sync + exact sample skip), optional 10/25/50 ms edge fade via holdback writer so the end ramp lands on the real final frame, AAC encode to M4A at chosen bitrate.
- Execution reuses Step 11 PCM pipeline (`AudioExtractEngine`) instead of duplicating decoder/resampler/sink; AudioCutEngine owns probing, planning, frame truth, estimates, verify.
- Verify: output read back as audio, duration within max(300 ms, 5%) of expected (copy: real end-start), else file deleted and job fails honestly.
- Save Music/ZyroCompress M4A via shared queue/notification/SaveVerify/history/Output; 100% only after measured save; original never overwritten.

## Screen
- Header "Audio Cutter" once; player card preview; source line codec/kHz/channels/about kbps/size/duration; very-long note.
- Large 120dp waveform: real peaks (duration-scaled buckets ~2/sec, cap 7200, cached), zoom Fit/10m/5m/2m/1m/30s/10s slicing the same peaks, draggable handles (48dp grab, min gap in ms), playhead polled while playing, loop preview via playRange, loop bounds update on handle release without restart.
- Focus Start/End + steppers -1s/-100ms/+100ms/+1s (48dp); Start/End/Length boxes 54dp, Length-edited-wins, typed errors clear.
- Mode chips Fast copy/Exact cut always visible with reason when copy impossible; real-start line in Fast copy; exact/VBR/fade note in Exact.
- Edge fade chips Off/10/25/50 ms; bitrate chips in Exact only.
- Add cut / Split in two (playhead or midpoint), up to 20 cuts, tap-to-load, Remove, Clear cuts; each cut its own queued job, unique `_cut_partN.m4a` names, own verified output/history; partial failure honest, result says showing last cut.
- Estimate labelled; retained selection/settings/cuts/zoom/scroll on same-file reopen; Cut-from-here seed overrides Start only.
- Dark+white tokens, one blue accent, English UI, credit Zayed Ali.

## Evidence
- `./run-tests.sh`: **142/142 classes pass**, new Step12Test 82 checks (validation, multi, clamp, copy gate, frame maths, honesty notes, buckets, fade gain/PCM, length/typed, zoom, wiring, held version/feed). Full-source compile PASS (suite compiles all sources).
- `./build-apk.sh`: PASS exit 0, original signing key, zipalign OK, v1.14.59/139. APK 5,280,678 bytes (information only, quality first), SHA-256 `4e306a4e738e7171a5ada10431e32ca46f79027c9f8309755e5c9b4265faba73`.

## NOT TESTED / known limits
- Device NOT TESTED (owner Samsung S23 Plus/Android 17/One UI 9.0): cut points match waveform audibly, no click at edges with fade, VBR MP3 boundary accuracy, very long file zoom smoothness, background during job, white/dark 360dp/large-font screenshots. No emulator/adb here; no fake screenshot made.
- Finest zoom window is 10 sec (Step 06 consistency); exact path is boxes + 100 ms steppers.
- AAC encoder priming can shift exact-cut duration by tens of ms; verify tolerance covers it and measured duration is the truth.
- Waveform cache key has no size/mtime (shared Step 30 extractor); a replaced file at the same URI can serve stale peaks until cache eviction.
- Perfect claim nahi; owner device verdict pending.

Next step: **13 Audio Merger**.
