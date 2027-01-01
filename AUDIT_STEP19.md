# AUDIT STEP 19 — Cover (held local v1.14.66/146)

Rules check: quality, design, no-break, testing

## Scope / order
- Step 19 Cover only, after Step 18 Fade, before Step 20 Ringtone.
- Backup first: `~/workspace/backups/zyro-compress/STEP18-v1.14.65-2027-01-01-1020-PKT/` SHA-verified before work; untouched.
- Held local only: no release/push, `update.json` still published v1.14.43/123, no APK/TXT to owner, original signing key, device NOT TESTED.
- Team: Product Manager / UX / UI / Brand / Developer / QA / Critic labelled; two read-only helpers (Critic/code audit + UX/UI/QA) rejected the old state first; coordinator integrated.

## Critic reject-first (pre-implementation state)
- No Cover screen existed: Home/player/Manager entry was a blind flow (toast "Now pick a picture", image picker, job ran immediately). No current/new preview, no crop/zoom, no title/artist/album fields, no remove cover, no conversion offer (MP3/FLAC/OGG failed late inside the job), toast-only errors, no retained state, no estimate/free-space/blocked reason, three names (Cover / Cover change).
- Existing M4A `covr` writer in NewTools was a solid core (box parse, stco/co64 shift, re-parse byte-compare) but M4A-only and unreachable behind the blind flow.
- All addressed below; blind flow retired and the now-dead NewTools cover section (~640 lines) removed so no duplicate engine remains.

## Research (official sources)
- MP4/iTunes metadata: `moov/udta/meta/ilst`, `meta` is a FullBox with `hdlr` handler `mdir`; each item holds a `data` box; data type 1=UTF-8, 13=JPEG, 14=PNG; `covr` one data box per picture.
- ID3v2 APIC: encoding byte, MIME + NUL, picture type 3 = front cover, description terminator, raw JPEG/PNG. v2.3 frame sizes plain 32-bit, v2.4 synchsafe.
- Opus/Vorbis cover: `METADATA_BLOCK_PICTURE` comment = base64 FLAC picture block (big-endian fields, type 3, MIME, description, dimensions, image bytes), RFC 4648 padding, no line feeds.

## Engine — CoverTagEngine + CoverTagFormat (ToolEngine)
- Own high-level engine, probe/estimate/run/cancel/verify. Pure `CoverTagFormat` (no Android types) does exact container maths so synthetic files unit-test it.
- Direct, no re-encode: M4A `covr` + ©nam/©ART/©alb/©day/©gen/trkn (creates udta/meta/hdlr/ilst when absent, refuses QuickTime `mdta` layout, fragmented MP4, damaged boxes, moov >64MB; other ilst items preserved byte-for-byte and counted; stco/co64 shifted when moov before mdat); MP3 ID3v2.2/2.3/2.4 read, fresh v2.3 write with APIC type 3, unknown frames preserved where safe, dropped counted and stated, never silent; Ogg Opus/Vorbis comment rewrite with METADATA_BLOCK_PICTURE, vendor/unknown comments preserved, page sequence + CRC rebuilt, chained/multi-serial/CRC-mismatch refused plainly.
- Audio-unchanged proof: SHA-256 of audio payload (M4A mdat payloads, MP3 region after ID3, Ogg audio packets) before vs after must match, plus read-back tags/cover byte-compare and duration drift gate, before any save claim. Failure deletes output, plain message.
- Non-direct formats (WAV/FLAC/AMR/other Ogg): conversion choice on screen, one job converts first via Step 14 AudioConvertEngine then tag-edits; re-encode stated on screen and in result note. Video file refused with Video to Audio route, never silently stripped.
- Remove cover option with undo; empty text field removes that detail; no-op save blocked.
- Queue spec coverTag/coverFormat/coverConvertFormat/coverImagePath/coverRemove/coverTitle/Artist/Album/Year/Genre/Track; persistence s_cover* (null vs empty kept distinct); old records restore non-cover. Passthrough/correction/smaller generic loops guarded so a cover job is never re-encoded by them. Output extension follows real format.
- Save Music/ZyroCompress via shared queue/notification/SaveVerify; 100% only after measured save; Result Play/Share/Details/Use in another tool; Output history canonical "Cover"; free-space gate on estimate; original never overwritten. New output is a new URI/size/date, thumb cache is evicted on every saved job, and embedded-art thumbs decode sampled, so Manager/player/Output cannot serve stale or full-size cover art. Output name carries a short edit hash so two different covers for one file are two queue jobs, never a false duplicate.

## Screen — CoverScreen
- One name "Cover" everywhere (tile, header, premium row, history, job status "Saving cover").
- File identity card; Current / New side by side with honest captions (fallback artwork labelled "This file has no cover", removed state stated); Choose/Change picture and Remove cover equal 48dp tonal actions, Undo remove.
- Square crop stage is the New square: drag pan, pinch zoom, thirds grid, Zoom/Move sliders with steppers + TalkBack descriptions, Reset crop; preview and saved JPEG use the same `Logic.coverCropRect` maths; EXIF rotation applied; transparency flattened white in preview and export; saved square JPEG q90, side ≤1024, never upscaled; small-picture softness stated; huge image sampled on decode, unreadable image inline error with old state safe.
- Details Title/Artist/Album, Year+Track half-half, Genre; inline Year (4 digits) / Track (3 or 3/12) errors live while typing.
- Conversion card only when needed: Convert to M4A / Convert to MP3 chips (no tick), fields stay editable, sticky label "Convert and save".
- Plan line, blocked reason above sticky bar, summary and Save button all refresh live in place while typing (no rebuild, field keeps focus); Save revalidates at tap time, never trusts a stale reason. Sticky bar floatingBarSurface, 52dp ACCENT_DEEP pill, blocked muted + tap reason, "Queue: Save cover" while running.
- Retained state keyed uri+size+date: probe, fields/originals, cover action, picture/crop, conversion choice, scroll. Entry Home tile, Audio Player menu, Manager menu/selection, Output use-in-tool — all seeded into the same probed screen.
- Dark+white palette tokens, one blue accent #2F7CF6 / #1A63D9 behind white text, English UI, credit Zayed Ali one place only (not on tool screen).

## Evidence
- `./run-tests.sh` PASS: 149/149 classes, Step19Test 80 checks — format magic, crop centre/zoom/pan/clamp, output side no-upscale, estimate, output name, year/track errors, Ogg CRC vector, ID3 synchsafe, FLAC picture + base64 roundtrip; synthetic M4A (faststart stco shift verified, unknown ilst preserved, remove+clear, no-metadata-box creation, damaged refusal), MP3 (old ID3 + unknown COMM preserved, no-ID3 prepend), Ogg Opus + Vorbis (picture roundtrip, unknown comment preserved, remove, re-edit validates CRC/sequence) — every format audio-payload hash unchanged; registry/wiring/persistence/guards, held version/feed. Superseded assertions updated to Step 19 truth, not weakened (Ui1146 cover entry, Ui1120 engine presence; changelog indices +1, held version 146/1.14.66).
- `./build-apk.sh` PASS: v1.14.66/versionCode 146 (aapt badging), zipalign OK, apksigner verify PASS, signer CN=Zyro Compress cert SHA-256 `3a78375c...58a9d` (original key). APK 5,428,134 bytes (information only, quality first), SHA-256 `7a58a1df0be63d9d5bf1d0222c0d36436a4fec11fd1c75e5c9a9d2ee600c3d24`.
- `update.json` unchanged: published v1.14.43/versionCode 123.

## NOT TESTED
- Device Samsung S23 Plus/Android 17/One UI 9.0: cover visible in another music app, crop drag/pinch feel, TalkBack sliders, keyboard vs sticky bar, 360dp/large font, white/dark screenshots, huge/damaged/fragmented real files, background during job, Back retained picture/fields/scroll, new cover showing at once in Manager/player/Output. No emulator/adb here; no fake screenshots. Perfect not claimed.
- Retained sampled bitmap (≤~2048px) held in screen state; bounded but real memory.
- GIF picture uses first frame via BitmapFactory; no explicit caption yet.
- Logo A/B/C owner pick still pending; launcher unchanged.

## Next
- Step 20 Ringtone (then 21-27 one by one), backup first. Release/APK/TXT only when owner says so.
