# AUDIT — Step 06 Video Cutter (Zyro Compress)

Rules check: quality, design, no-break, testing
Date: 2027-01-01. Held local only: v1.14.53/versionCode 133.
No release, no GitHub push, update.json stays on published
v1.14.43, no APK/TXT sent to owner. Backup before work:
`~/workspace/backups/zyro-compress/STEP05-v1.14.52-2027-01-01-0721-PKT/`
(SHA-verified, untouched). Quality first: APK size is
information only, never a reason to cut quality.

Team: Product Manager (scope/order), UX Designer (zoom/step/
ranges flow), UI Designer (filmstrip/handles/boxes), Brand
Designer (no logo change; Step 28 options owner pick pending),
Developer (VideoCutEngine + integration), QA Tester (tests),
Critic (audit + design helpers, reject-first review: Exact
quality downgrade, Fast real-start missing, filmstrip min-gap
on long videos, duplicate zoom windows, stale optimization
note — all fixed before final build).

Online confirm (official only): Media3 Transformer clipping
via MediaItem.ClippingConfiguration; trim optimization is
Transformer.Builder.experimentalSetTrimOptimizationEnabled
(developer.android.com Transformer.Builder) — single-asset
MP4 only, no effects guarantee, Media3 discards progress and
falls back to unoptimized export when segments cannot stitch,
ExportResult.optimizationResult reports what happened.
MP4 edit-list trim deliberately NOT used (players may ignore
the edit list and play from the earlier keyframe; trimmed
data would remain in file — dishonest for Fast). HDR keep
needs API 33+ device encoder support, else tone-map fallback
(developer.android.com supported formats).

## Engine (new file)
- `VideoCutEngine.java` — CONFIRMED code/test: own engine on
  ToolEngine contract, toolId videoCutter, probe/estimate/
  run/cancel/verify, multi-range run in one pass.
- Fast copy — CONFIRMED code, device NOT TESTED: stream copy
  (no decode/re-encode, rotation hint, original quality/HDR
  kept), real keyframe start probed before saving via
  MediaExtractor SEEK_TO_PREVIOUS_SYNC (same seek copy uses)
  and shown on screen ("Fast copy real start … nearest
  keyframe"), sparse keyframes (>10s gap) warned with Exact
  recommended, no-audio stated, unsupported codec stated with
  Exact fallback named. Result note repeats measured real
  start (Engine.lastStreamCopyRealStartMs). Copy hardened:
  one track past end no longer drops the other track's
  in-range samples.
- Exact cut — CONFIRMED code, device NOT TESTED: Transformer
  clipping at exact times, trim optimization tried
  (edge-only transcode + transmux rest), Media3 internal
  fallback to full export, result note says which actually
  happened (optimizationResult captured; safer retries drop
  optimization). Source codec family/resolution/fps/bitrate
  preserved (no Balanced downgrade, no pref codec switch),
  VBR quality, HDR keep when source HDR, AAC audio copied
  untouched by job path (sync preserved), no effects added
  on this path. AV1 source re-encodes H.265/H.264, result
  spec line shows real codec.

## Screen / connections
- CONFIRMED code/test: header "Video Cutter" once, meta line
  (size/fps/HDR/rotated/no audio), full-width filmstrip 8
  real frames in zoom window only (2-hour video same cost),
  28dp handles, player follows dragged handle, zoom chips
  Fit/10m/5m/2m/1m/30s/10s (only windows smaller than the
  video), Start/End focus + -1s/-1frame/+1frame/+1s step
  (frame from real fps), Start/End/Length typed boxes with
  clear edge errors (end<=start, <1s, past duration — typed
  values never silently clamped), Play selection loop kept,
  Fast copy / Exact cut modes, estimate labelled, split in
  two (at player position when inside selection, else
  midpoint), Add range up to 20, ranges list tap-to-load +
  Remove + Clear, Save N clips.
- CONFIRMED code: Player "Cut from here" seed kept, Home/
  Manager/player menu entry loads file, each range its own
  queued job (JobQueue + notification, free-space precheck
  in queue, 100% only after SaveVerify measured save),
  Movies/ZyroCompress MP4 via save-folder setting, result
  play/share/details/Use in another tool (existing result
  screen), history/Output entry per clip, partial multi
  failure keeps successes and result note says "X of N clips
  saved and verified" + failure reason. Original never
  overwritten.

## Tests / build
- `./run-tests.sh` — CONFIRMED PASS: full-source compile
  PASS, 136 test classes passed, failed none. New
  `Step06Test`: 86 checks (range errors, multi/split,
  keyframe real-start/sparse, frame step, zoom window 2h,
  estimate, wiring, held version, feed untouched).
  Superseded version/changelog assertions in older tests
  updated to Step 06 truth, not weakened.
- Build: CONFIRMED PASS — `./build-apk.sh` exit 0, signed
  original key (fail-closed), zipalign OK,
  dist/Zyro-Compress-v1.14.53.apk, 4,735,712 bytes
  (information only; v1.14.52 held 4,723,424),
  SHA-256 34758d718759789ee688758b0a577954251ffdcc063ea6df80c9fc710cff9f59.
- Screenshots white+dark: NOT TESTED — no emulator/adb here.
  No fabricated screenshots.
- Device: NOT TESTED — owner Samsung S23 Plus / Android 17 /
  One UI 9.0 pending. Exact first-frame accuracy, Fast real
  start vs displayed, trim-optimization stitch/abandon rate,
  HDR keep vs tone-map, rotation output, A/V sync, sparse
  keyframe file, no-audio file, 2-hour filmstrip smoothness,
  background job, Back keeps selection: NOT TESTED.

## Known limits / next
- Float-second selection state kept from existing screen
  (ms derived); frame step and typed times are exact to the
  millisecond shown, long-video drag precision comes from
  zoom window + step buttons.
- Result headline still generic "COMPRESS COMPLETE" family
  (shared result screen, all tools); clip note carries the
  honest mode/real-start/optimization truth.
- Output names are honest `_cut.mp4` / `_cut_partN.mp4`
  (buildOutputName ignores preset; unique per part so the
  duplicate-job guard cannot block range 2+).
- Queue free-space precheck is still generic (bounded by
  input size); a tiny clip from a huge file may ask for
  more free space than the clip needs. Scroll position on
  rebuild follows the shared tool screen behaviour;
  selection/mode/ranges themselves are retained in state.
- Next step: 07 Video Merger.
