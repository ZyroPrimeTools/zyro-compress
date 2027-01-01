# AUDIT STEP 17 — Volume (held local v1.14.64/144)

Rules check: quality, design, no-break, testing

## Scope
Step 17 Volume only, owner order (28-31, 01-16 done held; next 18 Fade).
Backup first: `~/workspace/backups/zyro-compress/STEP16-v1.14.63-2027-01-01-0956-PKT/` SHA-verified, untouched.
No release/push, `update.json` still published v1.14.43/123, no APK/TXT to owner, original signing key.

## Critic reject-first
Two read-only helpers (Critic audit + UX/QA) rejected the old Volume:
generic slider screen, hard-clipping VolumeProcessor, no own engine, no
LUFS measure, no Normalize, no limiter, no waveform/peak meter/A-B,
no retained state, tags/cover dropped silently, no measured verify.
All addressed below. UX spec followed (layout order, predicted meter
never fake-live, normalize beyond manual 200% shown truthfully,
silent blocked, clipped warning not block).

## Online confirm
ITU-R BS.1770 integrated loudness: K-weighting two biquads (shelf
f0 1681.97 Hz G +3.9998 dB Q 0.70718; RLB high-pass 38.135 Hz
Q 0.50033), coefficients derived parametrically per sample rate
matching published 48 kHz table, 400 ms blocks 75% overlap,
weights 1.0 L/R/C + 1.41 surround, LFE excluded, absolute gate
-70 LUFS, relative gate -10 LU, L = -0.691 + 10log10(power).
Vectors: 0 dBFS 997 Hz mono = -3.01 LUFS; -23 dBFS stereo = -23 LUFS.

## Implemented
- Own `LoudnessEngine` (ToolEngine probe/estimate/run/cancel/verify)
  + `VolumeScreen`; generic slider volume retired via audioTool route.
- `Logic.LoudnessMeter`: streaming BS.1770 (one energy per 100 ms hop,
  long files bounded memory), sample peak, flat-top clipped detection
  (full-scale runs >= 8; clean 0 dBFS sine not flagged), silent = -inf.
- Gain 10-200% preserved + dB display, presets 50/100/150/200,
  steppers, neutral fresh file, 100% no-op blocked plainly.
- Normalize -14 Streaming / -16 Podcast / -23 Broadcast LUFS;
  gain from measured LUFS, boost capped +24 dB; limiter on reaches
  target with ceiling held, limiter off stops at -1 dB sample-peak
  ceiling and states reachable LUFS. Already-at-target toast.
- `Logic.Limiter`: 32-bit float streaming, 5 ms lookahead ring,
  gain envelope + soft-knee ceiling at -1 dB sample peak (stated
  sample peak, not true peak), tail flush preserves length exactly.
  Limiter default on; off is owner choice, clipping risk labelled.
- Encode: stream decode -> gain/limiter float -> AAC M4A
  Music/ZyroCompress, surround saved stereo (stated), tags/cover
  carried, claimed only after read-back, cover >2 MB dropped stated.
- Saved file re-measured; result note states measured before/after
  LUFS + peak, limiter/clipping/clipped-source honesty. Verify gates
  codec, duration, peak <= full scale; fail deletes output.
- Screen: playerCard, gain-scaled real waveform (normalized peaks x
  measured peak x gain) with -1 dB ceiling lines + red over-ceiling
  tips, predicted peak meter (static from measurement), loudness
  card original vs about-after, volume card, normalize card, A/B
  10 s real encoded sample same position (stale sample never plays,
  PlaybackGuard), quality chips, sticky bar + visible blocked reason.
- Queue route `spec.audioVolume`, persistence
  s_audioVolume/s_volumeMode/s_volumeTargetLufs/s_volumeLimiter;
  old records restore non-volume; restored job re-measures.
  Generic correction/never-bigger loops guarded against volume jobs.
- Silent file blocked plainly; already-clipped named, never claimed
  repaired; short file loudness labelled approximate.
- English UI, blue #2F7CF6/#1A63D9, dark+white, 48dp, no ticks,
  credit Zayed Ali, logo untouched (Step 28 pick pending).

## Evidence
- `./run-tests.sh` PASS: full-source compile PASS (55 main sources),
  147/147 classes, Step17Test 83 checks (BS.1770 coefficients vs
  published 48 kHz table, -3.01/-23 LUFS vectors at 48k + 44.1k,
  chunked=whole, silence/gating/relative gate, clipped flat-top,
  normalize limiter/ceiling/cap, limiter 200% ceiling + length +
  quiet unchanged, plan errors, names, wiring, held version/feed).
  Superseded held-version/changelog-index assertions updated, not weakened.
- `./build-apk.sh` PASS original signing key, v1.14.64/144,
  APK 5,378,982 bytes (information only, quality first),
  SHA-256 f862b9d008379635add7caca4de786ed5ce0f4d9c79d01bf256e644b0f10016c.

## NOT TESTED (device, owner Samsung S23 Plus/Android 17/One UI 9.0)
200% limiter listening (no harsh clipping), AAC overshoot after
encode, LUFS vs reference file, A/B same-position audibly, back
retained state/rotation/process death, white+dark 360dp/large-font
screenshots, background job, surround/voice-note inputs, measure
time on very long audiobook. No emulator/adb here; no fake screenshot.
Known limits: sample peak not true peak (labelled); surround channel
weights assume L/R/C/Ls/Rs order and output is stereo; limiter
envelope attack lands inside the 5 ms lookahead, pumping on extreme
material is a device listening check.

Next: Step 18 Fade.
