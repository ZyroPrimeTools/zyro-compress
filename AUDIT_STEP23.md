# Step 23 GIF — Audit

Date: 2027-01-01
Held local: v1.14.70 / versionCode 150
Published feed: v1.14.43 / versionCode 123, untouched
Release/push/APK/TXT to owner: none
Backup before step: `~/workspace/backups/zyro-compress/STEP22-v1.14.69-2027-01-01-1120-PKT/` (parent SHA-verified)
Device: NOT TESTED (Samsung S23 Plus / Android 17 / One UI 9.0 check pending)

## Team

- Product Manager: Step 23 only. GIF gets its own screen and engine; one name "GIF" everywhere, no release.
- UX Designer: trim filmstrip with draggable handles, live animated preview with the same timing/colours/loop/speed/caption as the saved file, presets over preserved controls, blocked reason visible on the sticky bar.
- UI Designer: one blue accent, deep blue `#1A63D9` behind small white text, dark and white surfaces, 48dp targets, no tick marks, wrapping labels.
- Brand Designer: header is exactly "GIF", no logo on the screen, developer credit remains Zayed Ali in changelog/app credit places.
- Developer: `GifEngine` implements `ToolEngine`; our own GIF89a encoder kept, no AGPL encoder added.
- QA Tester: Step23Test plus full suite and signed build below; device behaviour remains NOT TESTED.
- Critic: reject-first review below; valid rejects fixed before completion.

## Critic reject-first findings and fixes

Initial state was rejected by both read-only helpers (UX/UI/QA and Critic/code):

1. No dedicated GIF screen or engine; generic "To GIF" case, second name in header/history/filter.
2. No filmstrip, presets, loop, speed, or caption; preview not live, no stale guard, fixed crop.
3. No duration/frame/free-space/low-memory caps or blocked reasons; retained state missing.
4. Over-target GIF could still save after retries; plan could claim 640px for a 320px source.
5. Job bypassed `SaveVerify.saveGif()`; no dims/frames/loop read-back.
6. Encoder per-frame local palette, no changed-pixels/disposal, loop forever hard-coded, single delay drift, mid-frame null silently truncated, full-frame dither array, new retriever per frame.

Self-review after first implementation also rejected and fixed:

- Delay maths bug: centiseconds were `1000/(fps*speed)` (10x too slow); corrected to `100/(fps*speed)` and locked by timing tests (12fps x 12 frames = 100cs exactly).
- Target attempts raised 8 -> 16 so the smallest plan is always reached from Sharp, plus a final exact gate before rename: an over-target best is deleted and the job fails honestly, never saved.
- Palette samples bounded to about 8192 pixels per sampled frame (16 samples stay near half a megabyte) for low-memory phones.
- Caption text shrinks to 6px floor so a 60-character caption fits a 320px frame instead of clipping.
- Target-plan estimate uses the same height-capped output size the engine writes; global palette counted once in the estimate, not per frame.
- Result Play GIF / Play result merged into one viewer call site, keeping the Manager+Output viewer scope guard true.
- Home tile Pro flag now matches the registry (Pro), and the player row reads "Make GIF (time)".

## Engine

- `GifEngine` implements `ToolEngine<Request, Output>`, tool id `gif`.
- One `MediaMetadataRetriever` per job; frames streamed one at a time, exact output size, caption drawn into the bitmap before pixels (preview uses the same drawing).
- Palette sampled across up to 16 frames across the whole clip, so late colours get table entries; bounded sample memory.
- Dithering Off / Smooth (Floyd-Steinberg, two-row work) / Ordered (Bayer 4x4).
- Changed-pixels only: unchanged pixels (per-channel delta <= 4) written transparent with disposal 1; one global colour table slot reserved for transparency when multi-frame.
- Per-frame delays distribute the remainder so total time matches range and speed; 2cs floor with effective-fps warning on screen when GIF timing distorts.
- Loop forever / play once (no Netscape extension) / repeat 3, written to the file and read back in verify.
- Speed 0.5x / normal / 1.5x / 2.0x through the same delay sequence.
- Target size exact-gated: measured attempts step colours -> width -> fps smaller (max 16 attempts), smallest measured kept, never saved over target; smallest still over fails with the smallest size stated and attempts deleted.
- Unreadable mid frame: retry 500ms earlier, then hold previous pixels counted and stated in the note; first frame unreadable fails.
- Caps stated on screen: max 30s range, max 480 frames, max 1280px height; clear plan errors.
- Verify streams the saved GIF back (`GifEncoder.parse`): dims, frame count, loop, and target pass must match; 100% only after verified save.
- Missing/null frame in the encoder throws; damaged/truncated GIF parse throws. No silent truncation.

## Screen and entries

- Own `GifScreen`; header exactly "GIF". Home/Manager seeded, Video Player "Make GIF" seeds from current position (seed to seed+5s).
- Source card, Trim card with real 8-frame filmstrip and draggable handles, 3/5/10s duration chips, Start/End sliders, caps note.
- Preview card: animated `ImageDecoder` on API 28+, fit-centre aspect height, generation stale guard, running state; API < 28 shows first frame labelled as still. Preview at up to 320px with same timing, colours, loop, speed, caption.
- Preset cards Small (8fps/320/64/Off), Balanced (12/480/256/Smooth, previous default), Sharp (15/640/256/Smooth) with exact output dims and "Selected" word, no ticks; manual change becomes Custom.
- Controls: fps, width chips labelled with exact output width, colours, dithering, target MB, loop, speed. Caption field, one line, max 60 characters, preview invalidated on change.
- Plan card: exact dims/frames/fps, effective-fps warning, colours/dither/loop/speed, labelled estimate, exact-target note, target-plan-smaller-than-chips warning.
- Sticky bottom bar: frames/estimate summary or blocked reason in error colour, 52dp deep-blue Create GIF / Queue GIF; blocked tap explains why. Free-space gate uses the estimate.
- Retained state per URI (range/settings/caption/preview/scroll) survives back/return.

## Queue, save, history, result

- Shared JobQueue with notification; queue persistence for loop, speed, dither mode, caption (old records restore with honest defaults).
- Distinct output name per settings via `gifOutputSuffix`, so different GIFs of one video are different jobs.
- Saves via `SaveVerify.saveGif()` to Pictures/ZyroCompress; history tool "GIF" with measured bytes, pass, and note; old "To GIF" history canonicalizes to "GIF".
- Result: "GIF COMPLETE", animated preview card, Play GIF in the viewer, share/details, Use in another tool with explicit first-frame note for image tools (GIF unchanged).
- Output Folder filter "GIF"; viewer plays GIFs animated (`AnimatedImageDrawable`, same fit/zoom maths), API < 28 still frame.
- Original video never overwritten.

## Evidence

- Step23Test: PASS, 150 checks (encoder bytes/header/loop/delays/trailer, colour table sizes, dither modes differ, changed-pixels smaller on static noisy background, palette late colour, null-frame and damaged-parse errors, delay totals per speed, presets, caps, caption clamp, target decision, suffix distinctness, one-name aliases, wiring guards, held version, feed untouched).
- Full suite: 153/153 classes passed, failed: none.
- Build: signed with original key by `build-apk.sh` (fail-closed expected-cert check in script), zipalign OK (16 KB pages).
- APK: `dist/Zyro-Compress-v1.14.70.apk`
- APK size: 5,477,286 bytes (information only; quality first).
- APK SHA-256: `b18aa7cda08ee82961e736a04e96c45ce3d914beb666cc59e51767637da1693e`
- `update.json`: still v1.14.43 / versionCode 123.

## NOT TESTED / known limits

Device NOT TESTED. Owner-phone checks still needed:

- Real video GIF end to end: filmstrip drag, preview animation, Create, result Play GIF, Output Folder animated playback.
- Smooth gradients banding per dither mode; caption readability at 320/480/640px.
- Target MB exactness on a real clip, including an impossible tiny target honest fail.
- Long range (30s), very tall video height cap, low-memory behaviour, background job and notification.
- Video Player Make GIF seed position; Manager/Home seeded entries; queue restore after kill.
- White/dark, 360dp, large font, TalkBack.

Known limits:

- With changed-pixels transparency, real palette colours are table size minus one (one slot reserved); plan label states the chosen colour count.
- Preview renders at up to 320px wide; timing/colours/loop/speed/caption match, pixel detail is preview-scale.
- API < 28 preview/result/viewer show the first frame labelled still; the saved GIF itself is fully animated.
- Size estimate is labelled an estimate; only the measured saved file is truth.
- Held frames for unreadable moments are counted in the result note, not hidden.

## Next

Step 24 Image, backup first, held local, release only when owner says "Release".
