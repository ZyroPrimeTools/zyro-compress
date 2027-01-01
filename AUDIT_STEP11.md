# AUDIT STEP 11 — Video Converter (video to audio)

Rules check: quality, design, no-break, testing

Held local v1.14.58/versionCode 138. No release, no push,
update.json still published v1.14.43, no APK/TXT to owner,
original signing key only, device NOT TESTED.
Backup before work: STEP10-v1.14.57-2027-01-01-0835-PKT
(verified, untouched).

## Team
- Product Manager: scope Step 11 only, spec
  prompts-31/11_Video_Converter.txt.
- Developer/Critic helper: read-only audit of existing
  converter/queue/save/result traps.
- QA/UX helper: read-only review; P0 list (track-aware
  probe/waveform/cache, format gate, metadata honesty,
  estimate = free-space gate, no-audio gate, retained
  state/scroll, header naming) all addressed below.
- Coordinator: integrated, built LAME, tested, critic
  reject-first pass on own work.

## Engine (CONFIRMED in code)
- Own AudioExtractEngine implements ToolEngine
  (probe/estimate/run/cancel/verify), runs inside the
  shared JobQueue with notification, SaveVerify measured
  save before 100%, Output history, result Play in Audio
  Player (A/B), Share/Open/Use in another tool.
- Track probe lists every audio track (codec, language,
  channels, sample rate, bitrate). Several tracks: user
  chooses; choice drives waveform, copy eligibility,
  estimate and engine. No audio: plain message, action
  blocked before queue.
- Fast copy: AAC source into M4A only, stream copy, no
  re-encode, frame-snap honesty note. An AAC file is
  never named .mp3 (Logic.extractCopyPossible gate,
  tested).
- Encode path decodes chosen track to PCM16, exact trim
  by frames, downmix >2ch to stereo with note, linear
  resample when needed (Opus 48 kHz).
- M4A: AAC MediaCodec + MP4 muxer. WAV: Media3
  WavMuxer. Opus: MediaCodec Opus + Media3 OggMuxer,
  only where an Opus encoder exists, else card says
  "No Opus encoder on this phone" and is not selectable.
- MP3: LAME 3.100 official SourceForge tarball
  (SHA-256 ddfe36cab873794038ae2c1210557ad34857a4b6bdc
  515785d1da9e175b1da1e) built with NDK r28c by
  tools/build_lame.sh, arm64-v8a + armeabi-v7a,
  libzyrolame.so LOAD align 0x4000 (16 KB) both ABIs
  (llvm-readelf), packaged stored uncompressed,
  zipalign -P 16 verified in APK. LGPL notice in
  Settings > Open source licenses (Logic.LICENSE_LINES)
  and native/LAME_LICENSE.txt in repo; JNI wrapper
  native/zyro_lame_jni.c. If library cannot load, MP3
  card is honestly unavailable.
- Metadata real per format: MP3 ID3v2 TIT2/TPE1, Opus
  VorbisComment TITLE/ARTIST, M4A ilst ©nam/©ART
  (stco/co64 shifted when moov before mdat), WAV
  LIST/INFO INAM/IART with RIFF size fixed. Note per
  format shown before starting; WAV note says some
  players ignore INFO tags.
- Save Music/ZyroCompress, mime follows real format
  (Store), result headline/specLine/share mime
  format-aware, temp extension format-aware, durable
  queue persists format/track/title/artist.
- Very long: queue + notification note, WAV large
  warning. Free-space gate uses same estimate as card
  (expectedOutputBytes). Original never overwritten.

## UI (CONFIRMED in code)
- Header "Video Converter" everywhere (was Extract
  Audio mismatch). Preview playerCard kept.
- Source sound card with real track facts.
- Soundtrack waveform: WaveformExtractor track-aware
  (cache key uri|buckets|track), real peaks, loading /
  cannot-read states, never fake bars. Trim handles on
  waveform (48dp+ touch zones, dim outside region via
  muted bars) + exact trim sliders as accessible path.
- Format cards 2x2 M4A/WAV/Opus/MP3: name, extension,
  plain codec line, about-size estimate, Selected word
  (no tick), unavailable reason, content descriptions.
- Bitrate chips preserved and 96k restored: M4A by
  phone AAC cap, Opus to 256k, MP3 to 320k; WAV none
  with explanation; copy mode hides chips (no fake
  rate). Chip tap forces re-encode.
- Name/title/artist fields, labels above, 48dp,
  extension locked to format, sanitize + fallback,
  saved-as line updates live, text saved on change
  without rebuild (focus/cursor kept).
- Retained same-file state: format/track/kbps/copy/
  trim/name/title/artist + scroll; different file fresh.
- Dark+white palette tokens, one blue accent, deep
  blue behind small white text.

## Critic reject-first (fixed before final)
- Encoder chunk PTS identical -> per-chunk PTS by
  frames/rate.
- Opus encoder enumeration on every rebuild -> cached.
- Saved-as line stale while typing -> live update.
- QA P0s above fixed in design, not patched after.

## Verification
- CONFIRMED: tests 141/141 classes pass incl. new
  Step11Test (89 checks: format gate, never AAC .mp3,
  chips/caps, estimate formulas, metadata notes, name
  cleaning, track choice, trim clamp, wiring, held
  version/feed). Full-source compile PASS.
- CONFIRMED: signed build original key, zipalign
  16 KB pages OK, native libs present in APK both
  ABIs, ELF LOAD align 0x4000.
- NOT TESTED (device): each format plays in app +
  another player, Opus encoder presence on owner
  phone, MP3 encode on device, tags read-back in
  players, waveform/trim feel, white+dark, 360dp +
  large font, background during job, back-keeps-
  settings on phone, very long file, multi-track file.
- LIKELY: MediaCodec AAC/Opus paths follow platform
  contract; owner Samsung S23 Plus verdict pending.
- BLOCKED: none. MP3 built properly, not blocked.

## Known limits (honest)
- Player "Extract audio" opens whole file (position
  seed not applied to trim, by design so a song is not
  silently cut); trim handles set the part.
- WAV tags are INFO; some players ignore them (stated
  in UI). M4A tag write is best-effort: audio stays
  valid if box layout is unusual.
- Surround >2 channels mixes down to stereo (stated
  in result note).

Next: Step 12 Audio Cutter.
