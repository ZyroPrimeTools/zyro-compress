# AUDIT STEP 18 — Fade (held local v1.14.65/145)

Rules check: quality, design, no-break, testing

## Scope / order
- Step 18 Fade only, after Step 17 Volume, before Step 19 Cover.
- Backup first: `~/workspace/backups/zyro-compress/STEP17-v1.14.64-2027-01-01-1009-PKT/` SHA-verified before work; untouched.
- Held local only: no release/push, `update.json` still published v1.14.43/123, no APK/TXT to owner, original signing key, device NOT TESTED.

## Critic reject-first (pre-implementation state)
- Old screen was two integer-second SeekBars + Apply button: no file identity/waveform, no curve choice, no preview, no retained state/scroll, no no-audio gate (probe bypassed), blocked reason toast-only, button not sticky, white text on ACCENT instead of ACCENT_DEEP, no content descriptions/steppers, whole-second only, legacy runToolJob path (no queue persistence/notification/SaveVerify pattern), three different names (Fade / Fade in/out / Fade in and out).
- Old engine (NewTools.fadeAudio) linear only, silently clamped each fade to file length (overlap multiplied, short file never reached full volume, no message), decoded whole file to temp PCM16.
- All addressed below; legacy fade screen/job path retired (NewTools.fadeAudio remains only for ringtone trim).

## Research
- Professional fade shapes confirmed online: linear t, exponential t^2 (midpoint -12 dB), S-curve cosine (1-cos(pi t))/2 zero slope at both ends; fade-out is the same curve mirrored. Hearing is logarithmic, so linear sounds abrupt at the quiet end; S-curve suits long fades, exponential musical fade-outs. UI states this in plain words.

## Engine — FadeEngine (ToolEngine)
- Own high-level engine, probe/estimate/run/cancel/verify.
- Streaming 32-bit float decode -> Logic.FadeStream -> AAC encode. Holdback ring is only the fade-out length (max 15 s); a released frame is guaranteed past the fade-out region, held tail gets exact fade-out gains at EOF. Whole file never in memory or temp PCM, however long.
- Curves Linear / Exponential / Smooth (S-curve), one shared curve; drawn curve, preview samples and saved file use the same Logic.fadeGainAt/fadeGainAtMs maths.
- Fade in/out 0-15 s, default 3 s preserved (fresh short file: quarter of length each so a full-volume middle remains); half-second steps.
- No overlap longer than the file: UI sliders/handles stop at the other fade's limit; engine proportionally shrinks as safety and states real lengths on screen and in result note. Middle full-volume length stated; no-middle stated plainly.
- Fade this part seed: result starts at player moment, result length stated, handles map to trimmed length.
- Play start / Play end only: real encoded samples (fade + 2 s windows) with exact plan, stale-safe key, PlaybackGuard focus/noisy, never auto-resume.
- Tags/cover carried into M4A, claimed only after read-back; cover >2 MB / non-JPEG-PNG stated; surround-to-stereo and lossless-source stated.
- Queue spec audioFade/fadeInMs/fadeOutMs/fadeCurve + trimStartMs seed; persistence s_audioFade/s_fadeInMs/s_fadeOutMs/s_fadeCurve; old records restore non-fade. Generic correction/smaller/passthrough loops guarded so a fade job is never re-encoded by them.
- Save Music/ZyroCompress M4A via shared queue/notification/SaveVerify; 100% only after measured save (codec + length read-back); Result Play/Share/Details/Use in another tool; Output history (canonical tool label Fade); free-space gate on estimate; original never overwritten. Output name carries in/out (tenths)/curve/seed so different settings are different jobs.

## Screen — FadeScreen
- One name "Fade" everywhere (tile, header, premium row, history).
- playerCard identity, seed note card, real waveform (cached/async, plain failure caption, fake bars never) with shaded fade zones, exact curve line, envelope-scaled peaks, playhead, two draggable handles (48dp grab zones, only handle zone drags, other tap seeks, in-place drag update no rebuild/ghost, snap 0.1 s, edge-clamped grab).
- Fade in/out rows: value, -0.5s/+0.5s steppers, 48dp slider, dynamic max labels, content descriptions; curve chips equal grid, "Selected" via description, no tick marks, plain one-line description.
- Listen check Play start/Play end, preparing/error/ready status.
- Quality chips source-snapped, save-path/tags note, plan line, lossless note.
- Sticky bottom bar (floatingBarSurface) summary + Save fade 52dp ACCENT_DEEP; blocked reason visible above bar in ERROR, button muted; job strip while running, Queue label.
- Retained state keyed uri+seed: fades/curve/quality/scroll/peaks retained on same-file reopen; curve+quality carry to fresh file.
- Entry: Home tile (pickAudioInfo probe), Audio Player menu + Fade this part seed, Manager menu/selection (registry id 18 fade, probed like other tools), Audio Cutter result "Fade this cut", share/open-with via registry.
- Dark+white palette tokens, one blue accent #2F7CF6 / #1A63D9 behind white text, English UI, credit Zayed Ali one place only (not on tool screen).

## Evidence
- `./run-tests.sh` PASS: full-source compile PASS, 148/148 classes, Step18Test 290 checks (curve endpoints/midpoints/monotonic/clamp, effective proportional clamp asymmetric/exact/one-side/unknown, frame gains first/middle/last/meeting, drawn=heard points, plan errors, names distinct, FadeStream exact vs fadeGainAt chunked all curves + length preserved, registry, wiring routes/persistence/guards, held version/feed). Superseded assertions updated to Step 18 truth, not weakened (Ui186 central scroll count incl. FadeScreen, Ui11413 one-name header, Ui11440 styled sliders via sliderRange; changelog indices +1, held version 145/1.14.65).
- `./build-apk.sh` PASS exit 0: original signing key, zipalign OK, v1.14.65/145. APK 5,395,366 bytes (information only, quality first), SHA-256 `770eed3fb9c7d6cac338f1fbf9dc179a4677fb83c268a6c45fbc47afe17f3ff6`.

## NOT TESTED
- Device Samsung S23 Plus/Android 17/One UI 9.0: heard fade vs drawn curve per curve, handle drag feel, TalkBack slider/stepper adjustment, 4-second file, no-audio file, player-seeded result length, background during job, Back retained settings/scroll, white/dark screenshots, 360dp/large font. No emulator/adb here; no fake screenshots. Perfect not claimed.
- Preview sample total-frames uses probed duration; AAC priming may shift the very first samples slightly on device.
- Logo A/B/C owner pick still pending; launcher unchanged.

## Next
- Step 19 Cover (then 20-27 one by one), backup first. Release/APK/TXT only when owner says so.
