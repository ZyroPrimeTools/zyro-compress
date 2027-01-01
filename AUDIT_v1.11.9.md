# AUDIT v1.11.9 — save fix + fast path (2026-12-30)

## Research (checked 2026-12-30, observed vs inference)
OBSERVED:
- Official Android Developers Media3 Transformer performance
  post: transmuxing (stream copy) is preferred where possible,
  far faster than transcoding; effects require transcode.
  https://android-developers.googleblog.com/2025/03/media-processing-performance-jetpack-media3-transformer.html
- MediaStore scoped-storage pattern: IS_PENDING=1 while writing,
  RELATIVE_PATH folder, publish IS_PENDING=0; no permission to
  add own media on Android 10+. (multiple current guides)
- Top compressor apps publicly state: hardware MediaCodec/
  Media3 pipeline, H.264 default fast + plays everywhere,
  H.265 smaller but slower/compat cost, resolution lowered only
  when target needs it. e.g. Convertit Pro guide, Compressor
  (Media3 native), Video Compressor listings.
INFERENCE (labelled): Media3 has no two-pass stats; calibration
sample is our analysis pass. SIZE-column staleness under
IS_PENDING is the save-failure mechanism matching code + device
symptom; not directly observed on user phone logs (none available).

## Root causes CONFIRMED in code
1. saveModern compared MediaStore SIZE before publishing and
   deleted the copied file on mismatch -> "Could not save to
   gallery" after a full encode; caller then threw and finally
   deleted tmp, losing the encoded file. Retry meant re-encode.
2. Slowness: Presentation GL effect added even same-size;
   FrameDropEffect added even when fps not reduced; AAC mime
   forced every job (audio always re-encoded); H.265 default;
   calibration 4s sample on every limit job >8s; result kept by
   full file copy; 64KB copy buffers.
3. Duplicate FAILED: interrupted current + persisted failed same
   job both restored; settle could re-add same job.
4. Bundled Media3 1.11.2 has no trim-optimization setter
   (checked classes.jar strings) — not used, not claimed.

## Fixes
- Save verify by written bytes + ParcelFileDescriptor stat;
  publish update failure keeps Uri; sanitized + unique-name
  retry x3; Movies/ZyroCompress fallback; 256KB buffers.
- Save failure keeps encoded file (rename, no copy), honest
  note, Save retries saving only via existing saveResultNow.
- Fast path: needsPresentation gate, frame-drop only when
  reducing (sourceFps), audioPassthrough transmux when AAC +
  no edit + no tight squeeze, H.264 default pref (existing
  user choice untouched), calibration only projected >82% of
  limit, sample 2.5s.
- Dedupe failed on settle + restore by uri|tool|output key.
- Progress 99% Saving, 100 only saved+measured (existing cap).

## Evidence
- ./run-tests.sh exit 0, 62 classes passed (Ui1119Test 27 checks;
  run-tests now also includes Ui1118Test which was missing).
- APK dist/Zyro-Compress-v1.11.9.apk 4424334 bytes
  SHA-256 8653bd5cf57e5840fbeef90c40f93b95961289d8aa1ff915e612e8782601821b, versionCode 59, original key (build script).
- Device speed/save NOT TESTED. No speed numbers claimed.

FINAL STATUS: IMPLEMENTATION COMPLETE — VERIFICATION INCOMPLETE
