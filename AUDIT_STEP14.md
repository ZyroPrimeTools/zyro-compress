# AUDIT STEP 14 — To M4A (audio converter)

Rules check: quality, design, no-break, testing

Held local v1.14.61/versionCode 141. No release, no push,
update.json still published v1.14.43, no APK/TXT to owner,
original signing key only, device NOT TESTED.
Backup before work: STEP13-v1.14.60-2027-01-01-0922-PKT
(verified, untouched).

## Team
- Product Manager: scope Step 14 only, spec
  prompts-31/14_To_M4A.txt, tile name To M4A kept.
- UX/UI Designer: Step 11 format cards + Step 13 list/
  sticky bar pattern, dark+white, 48dp, one blue accent.
- Brand Designer: logo change nahi, Step 28 options
  owner pick pending.
- Developer: own AudioConvertEngine + AudioConvertScreen
  + queue routing/persistence.
- QA Tester: Step14Test + full suite.
- Critic: two read-only helpers rejected the old screen
  first (header "Convert Audio" mismatch, M4A-only, stale
  false note, no batch, tags/cover silently dropped, no
  retained state/scroll, no estimate/free-space gate in
  copy mode, trim copy-paste text, second blue on tile).
  All fixed. Self-review then caught: Opus voice-note
  "rate kept" would have been false (Opus saves 48 kHz),
  UI-thread re-probe at Convert, duplicate tags line.
  Code helper P0s then also fixed: encoder-reject
  retry at next lower chip with note, sub-200ms clip
  converts whole-file, hi-res WAV estimate uses real
  output rate (one Logic truth), tag/cover claim only
  after read-back, batch cap 100, decoder asked for
  PCM16 so 24-bit sources never misread.

## Engine (CONFIRMED in code)
- Own AudioConvertEngine implements ToolEngine
  (probe/estimate/run/cancel/verify), toolId "toM4a".
  Encode/copy/tag machinery is Step 11's
  AudioExtractEngine reused, never duplicated.
- Targets: M4A (AAC, Fast copy when source already AAC,
  quality unchanged), MP3 (LAME 3.100 LGPL, 16 KB
  aligned, Step 11 build), WAV (Media3 WavMuxer, no
  bitrate chips), Opus (MediaCodec + Media3 OggMuxer,
  only where an Opus encoder exists; platform Opus
  encode is Android 10/API 29+, card says plainly when
  missing). An AAC file is never named .mp3.
- Inputs probed per file: FLAC, OGG Vorbis/Opus, AMR /
  AMR-WB, WAV/PCM, MP3, AAC (platform decoders; FLAC
  and AMR decode are platform-supported). A decoder
  refusal names the real input codec.
- Tags/cover: title/artist/album read from source and
  carried — M4A ilst ©nam/©ART/©alb + covr, MP3 ID3
  TIT2/TPE1/TALB + APIC, Opus TITLE/ARTIST/ALBUM +
  METADATA_BLOCK_PICTURE (FLAC picture block), WAV
  INFO INAM/IART/IPRD with cover dropped and said
  plainly before starting. Non-JPEG/PNG cover dropped
  with a note. Single file: editable name/title/artist.
- Low sample rate voice notes: default quality matched
  down (8 kHz -> 32k), rate kept except Opus 48 kHz,
  both stated; no fake quality upscale claim.
- Batch: many files, each its own queue job, verified
  output, history entry; partial failure honest
  ("X of N files converted and verified", first error
  named). Same-named files get unique output names.
  Broken file named on its row and blocks the batch.
- Queue + notification, free-space gate on the same
  batch estimate the cards show, Music/ZyroCompress
  SaveVerify, 100% only after measured save, measured
  output codec must match chosen format or the job
  fails before save. Result Play/Share/Details/Use in
  another tool, Output history. Original never
  overwritten. Queue persistence s_convertFormat/
  Title/Artist; null override (keep source tags)
  survives distinctly from empty; old records restore
  as non-convert jobs.

## UI (CONFIRMED in code)
- Header "To M4A" (tile name unchanged), file list with
  codec/rate/channels/kbps/duration/size meta, 48dp
  remove, Add audio multi-picker, empty state.
- Save as 2x2 cards M4A/MP3/WAV/Opus: when-to-use line,
  batch estimate, Selected word (no tick), unavailable
  reason, content descriptions, min height 96dp.
- Mode chips only when M4A + AAC present, batch-aware
  copy count; quality chips per format incl. 64k/32k,
  hidden when every file copies; WAV explanation.
- Tags and cover card with per-format truth; plan line
  with already-format / lossless-to-lossy / voice-note /
  cover-dropped warnings; sticky Convert bar with
  summary and blocked reason on tap.
- Retained list/settings/fields/scroll on back-return;
  settings carry to a new selection (Step 13 semantics).
- Entry: Home tile (multi picker, accent blue), Audio
  Player menu, Manager single + multi-select, share
  single + many (registry multi=true now).

## Verification
- CONFIRMED: tests 144/144 classes pass incl. new
  Step14Test (118 checks: format matrix, copy gate,
  chips/defaults/voice, already-format/lossless,
  tags/cover notes, output names + batch uniqueness,
  measured codec gate, cover mime + FLAC picture block,
  estimate, registry multi/share, wiring, held
  version/feed). Full-source compile PASS.
- CONFIRMED: signed build original key, zipalign OK,
  v1.14.61/141, APK 5,329,830 bytes (size information
  only, quality first), SHA-256
  e2543ec2a4fcc6b01c7034ad307bf66be96e237dbd49adb9289e1b378ecd6c83.
- NOT TESTED (device): every input (FLAC/OGG/AMR/WAV/
  voice note) x every output plays in app + another
  player, cover read-back per format, Opus encoder on
  owner phone, batch scroll/background, white+dark,
  360dp + large font, back-keeps-settings on phone.
  Perfect claim nahi.
- LIKELY: platform FLAC/AMR/WAV decode paths follow
  the Android contract; owner Samsung S23 Plus verdict
  pending.
- BLOCKED: none.

## Known limits (honest)
- Batch result screen shows the last converted file
  with the batch count note; every file is in Output
  Folder with its own history entry (Step 06/12
  pattern).
- 24-bit FLAC/WAV sources decode to PCM16, so WAV out
  is 16-bit; stated here, not hidden.
- WAV tags are INFO; some players ignore them (stated
  in UI). M4A tag write is best-effort: audio stays
  valid if box layout is unusual.
- Surround >2 channels mixes down to stereo (stated
  in result note by the shared engine).

Next: Step 15 Audio Speed.
