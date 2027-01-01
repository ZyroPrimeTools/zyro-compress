# Step 01 Compress Video — Audit (held local v1.14.48/128)

Rules check: quality, design, no-break, testing

Date: 2027-01-01. Backup before step verified:
`~/workspace/backups/zyro-compress/STEP31-v1.14.47-2027-01-01-0627-PKT/`
(542 files, v1.14.47/127). No release/push; `update.json` stays
published v1.14.43; no APK/TXT sent to owner. Device NOT TESTED
on owner Samsung S23 Plus. Nothing called perfect.

Team: coordinator + Critic/Developer audit helper + Design/QA
helper (both read-only, reports incorporated). Critic tried to
reject first pass; valid rejects fixed before final (below).

Online confirmation (official): Media3 1.11.2 stable (1.12 RC
only, not used; full CodecDB noted for when 1.12 is stable,
CodecDB Lite stays on); HDR_MODE_KEEP_HDR / tone-map OpenGL
(developer.android.com Media3 HDR); AV1 hardware encoder via
MediaCodecList + isHardwareAccelerated (API 29+); thermal via
PowerManager.getCurrentThermalStatus (API 29+).

## Engine

New `CompressVideoEngine implements ToolEngine<Request, File>`
(toolId `compressVideo`): probe (size/duration/codec/bitrate/
fps/rotation/HDR/audio+subtitle tracks via Store), planner
(`Logic.planEncode`: budget = target - audio - container
overhead reserve, resolution/fps from bits-per-pixel,
encoder-floor clamp), estimate, run (delegates single encode to
proven Engine/Media3 Transformer; calibration, fallback steps,
measured corrections, queue, notification, save-verify driven
by MainActivity job path), cancel, verify (measured bytes only).
Screen planner calls `compressEngine.planTarget`, so the engine
is wired, not decorative.

## Spec items

- Quality VBR / Exact CBR: CONFIRMED (source + tests).
  `Logic.compressUsesVbr`, Engine BITRATE_MODE_VBR/CBR.
  Default stays CBR for other tools (no regression).
- Exact never above limit: CONFIRMED at gate level.
  Calibration + up to 5 measured corrections, then
  `Logic.exactLimitKept` check before save; over limit throws
  honest fail, nothing over limit saved, temp deleted.
  Real-file 10/25/100 MB matrix: NOT TESTED (device).
- H.265 only with encoder: CONFIRMED chip gated
  `Engine.hasH265Encoder()`. AV1 only hardware encoder:
  CONFIRMED `hasAv1HardwareEncoder` + `Logic.av1Offered`
  (API 29 + hardware), chip only then; fallback clears AV1.
- HDR keep / tone-map SDR: CONFIRMED chips only for HDR input
  (probe KEY_COLOR_TRANSFER PQ/HLG), HDR_MODE_KEEP_HDR vs
  tone-map; safest retry forces SDR. Device HDR: NOT TESTED.
- Software decoder fallback: CONFIRMED existing strict
  selector + fallback steps preserved.
- Probe rotation/HDR/tracks: CONFIRMED Store.videoInfo fills
  rotation, hdr, audioTracks, subtitleTracks; unknown stays
  0/false. No-audio: no audio budget reserved, honest note.
- UI tabs Quality / Exact size / For app: CONFIRMED in Quick
  (Compress Video) screen, 48dp tap-only, history labels kept
  (Quick Compress / Platform / Custom). Platform/Custom modes
  keep their screens; their own steps (02/03) unify later.
- Top preview, sticky estimate + big Compress: CONFIRMED
  playerCard top, sticky estimate line (orig -> est, p/fps/
  codec, about time) above button, detailed card in scroll.
- Advanced collapsed: CONFIRMED default closed, Show/Hide 48dp,
  codec/resolution/fps/audio/crop inside; aspect overlay kept
  truthful while collapsed.
- Before/after sample wipe: CONFIRMED inline WipeView, same
  moment (sample window start + 500ms vs sample 500ms), labels
  Before / After sample; stale sample cleared on settings
  change; sample label honest ("Try sample first").
- Estimated size/time/quality warning: CONFIRMED size +
  `estimateEncodeSeconds` labelled "about", quality guard +
  low-bitrate warning + extreme note.
- Target too small: CONFIRMED warning + "Use smallest
  sensible" one-tap sets exact MB; Trim first kept.
- Output not smaller: CONFIRMED never-bigger retries + honest
  note, no savings claim; PASS measured only.
- Save Movies/ZyroCompress or setting, MP4, SaveVerify:
  CONFIRMED main + manual save read back and byte-counted;
  100%/history only after verified save; unverified keeps temp
  file for Save retry without re-encode.
- JobQueue + notification, entry Home/player/Manager seeded:
  CONFIRMED existing paths preserved (registry compressVideo).
- Result play/share/details/Use in another tool: CONFIRMED
  Play/Share/Open/Compare/Home + new Use in another tool
  button; spec line details; history + Output Folder entry.
- Free-space check: CONFIRMED enqueue precheck (3x expected)
  + estimate-card low-space warning.
- Hot phone: CONFIRMED thermal warning in estimate card;
  severe+ blocks new video encode with plain message
  (enqueue gate). Moderate warns, owner choice.
- Cancel leaves no broken file: LIKELY (temp cleanup finally,
  orphan quarantine, cancel message; device NOT TESTED).
- 360dp/large font: LIKELY (estimate meta own line, platform
  chip min-height, exact input 48dp pinned; no device render).
- Dark/white tokens, one blue accent, no orange/green/pink/
  coral, logo one place, English UI, credit Zayed Ali:
  CONFIRMED unchanged tokens + changelog credit.
- Back keeps selection/settings/scroll: LIKELY (SetupState
  survives rebuild incl. tab/advanced; device NOT TESTED).
- Background job: LIKELY existing foreground service path.
- Audio sync / rotation / VFR / very long / 4K HDR / portrait
  real files: NOT TESTED (no encoder/device in this env;
  planner matrix covered in Step01Test).

## Critic rejects -> fixes

1. Exact over-limit file was saved with pass=false -> exact
   gate throws honest fail before save, nothing saved.
2. Save bypassed SaveVerify -> main + manual save verified.
3. No own engine / ToolEngine implementer -> CompressVideoEngine
   created and wired into screen planner + gates.
4. Quality mode CBR -> VBR quality, CBR target, other tools
   unchanged default.
5. AV1 absent / H.265 chip ungated -> hardware AV1 gate + chip,
   H.265 chip gated, fallback clears AV1/HDR-keep.
6. HDR keep absent, probe missing rotation/HDR/tracks ->
   probe fields + Keep/Tone-map chips.
7. Tabs/advanced/sticky estimate/time/smallest-sensible absent
   -> all added; history labels preserved.
8. Sample wipe absent, "4s" label false, stale sample ->
   inline wipe, honest label, settings-key invalidation.
9. Result Use in another tool absent -> button added.
10. No-audio budget waste -> audioBps 0 when probe no audio.
11. Thermal absent -> warning + severe block.
12. Estimate row overflow / platform chip clip / exact input
    height -> meta own line, min-height, 48dp pin.
13. Durable queue would lose new fields -> s_av1/s_hdrKeep/
    s_exact/s_vbr persisted + restored.

Known limits (honest): exact fail discards the over-limit temp
file instead of offering save-anyway (spec: never above limit);
Platform/Custom screens not yet tab-unified (Steps 02/03);
encode-time estimate is a heuristic labelled "about".

## Evidence

- Tests: `./run-tests.sh` 131/131 classes passed, incl. new
  Step01Test (122 checks: budget math, planner matrix
  1080p/4K/portrait x 10/25/100 MB feasible estimate <= target,
  bpp step-down, exact never-above, AV1/HDR/thermal gates,
  VBR/CBR, wiring, held version, feed v1.14.43).
  Superseded assertions updated to new truth (version
  128/1.14.48, changelog indices +1), none weakened.
- Build: `./build-apk.sh` signed original key (fail-closed
  cert check in script), zipalign + apksigner verify.
  APK `dist/Zyro-Compress-v1.14.48.apk`, 4,682,464 bytes
  (size information only, quality first),
  SHA-256 `097d1e1150ef5c7ef1d06703c231311130a434e573ed6763f707f94d9591fb90`.
- NOT TESTED: device encode matrix, HDR keep on phone, AV1
  hardware path, sync, rotation, cancel, back/scroll,
  white/dark render, background job, hot phone.
- Next: Step 02 Platform.
