# AUDIT — Step 10 Resize (video) (Zyro Compress)

Rules check: quality, design, no-break, testing
Date: 2027-01-01. Held local only: v1.14.57/versionCode 137.
No release, no GitHub push, update.json stays on published
v1.14.43, no APK/TXT sent to owner. Backup before work:
`~/workspace/backups/zyro-compress/STEP09-v1.14.56-2027-01-01-0824-PKT/`
(SHA-verified, untouched). Quality first: APK size is
information only, never a reason to cut quality.

Team: Product Manager (scope/order), UX Designer (cards/
preview/lock flows), UI Designer (visual cards/dark+white),
Brand Designer (no logo change, Step 28 pick pending),
Developer (VideoResizeEngine + integration), QA Tester
(preset pixel matrix), Critic (audit helpers + coordinator
reject-first: 16-alignment destroying 1080p, silent fallback
shrinking exact size, near-original fake resize, scroll
reset, no estimate/free-space gate — all fixed).

Online confirm before coding: Media3 Presentation official
API (developer.android.com) — createForWidthAndHeight with
LAYOUT_SCALE_TO_FIT (whole frame, letter/pillarbox) and
LAYOUT_SCALE_TO_FIT_WITH_CROP (crop to aspect). Media3
stays 1.11.2 stable, no RC, no new dependency.

## Engine (new file)
- `VideoResizeEngine.java` — CONFIRMED code/test: own
  ToolEngine (probe/estimate/run/cancel/verify), one
  planner truth in Logic Step 10 drives cards, preview,
  estimate, job spec and measured verify.
- Display dimensions truth — CONFIRMED: Store.videoInfo
  swaps coded W/H for 90/270 rotation; source card names
  rotation, cards/preview/verify all display pixels.
- Even exact pixels — CONFIRMED test: standard sizes stay
  standard (1080p = 1920x1080, 720p = 1280x720, 360p =
  640x360). Critic rejected 16-alignment (1080 -> 1072).
- Presets 2160-360p short-side, 75/50/25 percent, custom
  W x H — CONFIRMED test matrix incl. odd 1919x1079,
  portrait, rotated display, small sources. No upscale:
  larger custom clamped with plain note, near-original
  (within alignment) blocked as already-this-size.
- Aspect lock default ON — CONFIRMED code: typing one
  side live-updates the partner, lock toggle 48dp,
  inline will-save-as exact line + errors (not toast-only).
- Fit / Crop / Pad — CONFIRMED code/test: Fit whole frame
  canvas shrinks to aspect (1000x1000 box from 1920x1080
  -> 1000x562), Crop exact canvas edges cut
  (LAYOUT_SCALE_TO_FIT_WITH_CROP), Pad exact canvas black
  bars (LAYOUT_SCALE_TO_FIT). No stretch ever.
- Bitrate scaled to new pixel count — CONFIRMED test:
  source video rate x pixel ratio, never above source
  rate for fewer pixels, unknown rate falls back to
  suggested table at real fps. Codec family/fps/HDR
  preserved as closely as phone allows (HEVC/AV1-HW keep,
  HDR keep or tone-map named), audio AAC chosen rate.
- Exact fallback — CONFIRMED code/test: spec
  exactDimensions persisted in durable queue; encoder
  fallback may change codec/decoder/audio/HDR but never
  the stated pixels, clear-effects cannot clear target.
- Measured verify — CONFIRMED code/test: queue probes
  real output display dimensions before save; mismatch
  or unmeasurable = honest failure, not saved, original
  safe. 100% only after SaveVerify measured save.

## Screen / connections
- Visual size cards — CONFIRMED code: proportional frame
  glyph, preset/percent title, exact pixels, about-size
  estimate on every card, Selected word (no tick),
  gradient selected, glass unselected, >=48dp, content
  descriptions, 2-per-row presets / 3 percent at 360dp.
- Live frame preview — CONFIRMED code, device NOT
  TESTED: real thumbnail frame in output-aspect stage,
  CENTER_CROP for Crop, FIT_CENTER black bars for Pad,
  caption exact output + mode effect, loading line while
  frame reads, never a fake frame.
- Source card, estimate + may-not-get-smaller warning,
  button "Resize to WxH" exact — CONFIRMED code.
- Retained selection/settings/scroll same file, fresh
  default different file, chip tap keeps scroll —
  CONFIRMED code (Step 09 pattern).
- Entry Home tile / Video Player menu / Manager menu
  seeded loaded and probed (Step 09 always-probe),
  save Movies/ZyroCompress MP4 (save-folder setting),
  JobQueue + notification, free-space gate on real
  estimate, Result play/share/details/Use in another
  tool, Output Folder history "Resize" — CONFIRMED
  wiring (shared paths unchanged).
- Image resize stays Image tool — CONFIRMED: imageResize
  Sheet/Store image paths untouched, Step24 will own it.

## Tests / build
- `./run-tests.sh` — CONFIRMED PASS: full-source compile
  PASS, 140/140 test classes, failed none. New
  `Step10Test` 106 checks: preset/percent pixel matrix
  (4K/1080/portrait/odd/rotated/small), even+smaller
  invariant, custom fit/crop/pad, no-upscale, lock maths,
  preview geometry, pixel-scaled bitrate, estimate,
  measured-exact verify, wiring, held version/feed.
  Superseded assertions updated to Step 10 truth (custom
  exact even instead of 16-aligned, version/changelog),
  not weakened.
- Build — CONFIRMED PASS: `./build-apk.sh` exit 0,
  signed original key (1 signer, zipalign OK),
  dist/Zyro-Compress-v1.14.57.apk 4,780,768 bytes
  (information only; v1.14.56 held 4,768,480, +12,288),
  SHA-256 0b220e8a54e81517db4304f95be23f4b4d63f686e05de70d871d07e33701c8e3.
- Screenshots white+dark: NOT TESTED — no emulator/adb
  here. No fabricated screenshots.
- Device: NOT TESTED — owner Samsung S23 Plus /
  Android 17 / One UI 9.0 pending. Each preset exact
  pixels on device, rotated output metadata, preview
  frame orientation/HDR colour, background job, small
  screen/large font: NOT TESTED. Code paths LIKELY.

## Known limits / next
- Even-but-not-16 sizes (e.g. 852x480) may be refused by
  some hardware encoders; fallback keeps exact pixels
  with safer codec/decoder, and measured mismatch fails
  honestly instead of saving a different size. Device
  proof pending.
- Centre crop only; pan belongs to crop/aspect tools.
- Next step: 11 Video Converter.
