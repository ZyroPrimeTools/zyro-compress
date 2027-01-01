# Step 24 — Image (AUDIT)

Date: 2027-01-01. Held local **v1.14.71 / versionCode 151**.
Published feed untouched: `update.json` still v1.14.43/123.
No release, no push, no APK/TXT to owner. Backup before work:
`~/workspace/backups/zyro-compress/STEP23-v1.14.70-2027-01-01-1135-PKT/`
(verified by parent). Device: **NOT TESTED** (owner Samsung
S23 Plus verdict pending).

## What was there (Critic + UX helpers, read-only, REJECT)

No Image screen or engine. Home/Compress tile ran blind
compress on tap (silent 1920px cap, JPEG q82→42, toast only);
viewer Resize/Convert were one-tap sheets (resize always JPEG,
convert fixed q92, "WEBP" shouting); Compare was stacked cards,
no wipe, pre-rotation dims, possible "0 B". No batch (registry
`image.multi=false`, share-many dead end), no target size, EXIF
silently dropped, alpha silently flattened on white, animated
silently first frame, rotation ignored flip/transpose, no
JobQueue/notification/result/free-space/retained state, near
full-res decode (50MP OOM risk), result path would mislabel
image as video.

## Built

- **ImageEngine** (`ToolEngine`): Compress/Resize/Convert parts.
  Probe bounds/orientation/EXIF location+details/alpha scan/
  animated (GIF, WebP ANIM, APNG acTL) + GIF frame count label.
  Sampled decode (36MP pixel cap; 50MP decodes sampled, note
  states it when output shrinks), all 8 EXIF orientations baked
  upright once (BitmapFactory never auto-rotates, so no
  double-rotate), exact planned pixels (long-edge/percent/
  custom+lock, never upscale).
- **Compress**: presets High quality q90 Original size /
  Balanced q82 up to 2560px / Smallest q68 up to 1600px (cap
  always labelled, no silent cap), format Auto/JPEG/WebP/PNG/
  AVIF, quality slider 40–100, max-size chips. Target size
  (KB/MB, each file in batch): measured binary quality search,
  then one smaller-pixels attempt, exact-gated never above,
  smallest possible stated on honest fail, nothing saved.
  Quality mode steps down while not smaller; output never
  ≥ original (re-checked after EXIF write), already-small
  offers Share unchanged / Save a copy.
- **Formats**: JPEG, PNG lossless, WebP lossy/lossless explicit
  API 30+ (legacy q100=lossless below), **AVIF only Android 14+
  with a real AV1 encoder** (AndroidX HeifWriter 1.1.0
  AvifWriter, Apache-2.0, in deps+gradle+license lines),
  probe + encode + bounds read-back verify; unavailable card
  stays visible with reason, never fake-enabled.
- **EXIF**: Keep details / Remove location (default) / Remove
  all details. Safe tags copied to JPEG/PNG/WebP output,
  orientation NORMAL + real pixel size written, GPS only on
  Keep; read-back verified — location surviving a remove
  choice fails the job and saves nothing. AVIF saved without
  details and says so (AvifWriter EXIF not claimed).
- **Transparency/animated**: alpha kept PNG/WebP; JPEG/AVIF
  flatten on chosen White/Black/Blue/Grey with count stated,
  wipe updates. Animated inputs warn first-frame only
  (frames counted for GIF), original unchanged.
- **ImageScreen**: one screen, tabs Compress/Resize/Convert/
  Compare (48dp segments, no ticks, selected in
  contentDescription), before/after wipe fit-mode (no
  cover-crop lie) with real preview encode measured (About
  labelled), exact bytes line in Plan, batch list to 100 with
  dedupe/cap/per-row plan+status/focus/remove, Add images,
  retained selection/settings/scroll/tab, sticky bar with
  blocked reason visible, free-space gate, Compare A/B slots
  Change/Remove + wipe + difference line, no fake CTA.
- **Wiring**: Home + Compress tiles multi-picker into screen;
  viewer Compress/Resize/Convert/Compare seeded correct tab
  (Step 31 order preserved); Manager selection many images
  batch + Compress route seeds all; share many images Image +
  share 2 Compare; registry `image.multi=true`; queue jobs
  persisted (image fields, old records restore non-image),
  notification, cancel, SaveVerify to Pictures/ZyroCompress,
  history Compress/Resize/Convert Image (Output filters
  already canonical; Compare writes nothing, no fake output),
  result IMAGE COMPLETE + exact line + image wipe + View/
  Share image (real mime)/Compare tab/Use in another tool.
  Blind compress/resize/convert sheets retired; old entry
  points delegate to the screen. Tile colour to blue token.
- **jpegli/MozJPEG evaluated, not adopted**: permissive
  licences (BSD-3 / IJG-BSD-zlib) and smaller files, but each
  needs a native arm64+arm32 build with 16KB alignment and its
  own licence pack; platform JPEG + measured quality search is
  the clean verified path this step. Documented in engine.

## Critic rejects fixed during build

ResultData fields first landed in QueuedJob (compile caught,
moved); changelog index shift updated across suite without
weakening; stale assertions (blind sheets, many-images-empty,
image picker route, scroll count) updated to new truth;
PNG/lossless target-over message now names format + remedy;
batch summary verb ("resized" not "resizeed"); suffix words
(`_nolocation`) instead of `_e1_b0`.

## Evidence

- Tests: **154/154 classes pass** (`./run-tests.sh`), new
  Step24Test **126 checks**: tabs/labels, AVIF gate, Auto
  format, presets, all-8 orientation display sizes, exact
  long-edge/percent/custom pixels, 50MP sampling cap, quality
  search convergence, target decision, never-bigger, estimate
  ordering, EXIF tag policy, animated notes, suffix distinct,
  exact bytes line, registry multi/selection, Output
  filters/files-match, viewer order, source wiring, deps/
  licence, held version + feed untouched.
- Build: `build-apk.sh` signed original key (fail-closed cert
  check), `dist/Zyro-Compress-v1.14.71.apk` 5,526,438 bytes,
  SHA-256 `594ecf1adb9ab87d9657d2666bcc82959e283b4aed60d1954a4c3b9788fcd302`.
  APK size information only (quality first).

## NOT TESTED / limits (honest)

- Device NOT TESTED: real encode/EXIF read-back per format,
  AVIF encode on owner phone (Android 17; encoder presence
  probed at runtime), PNG/WebP EXIF saveAttributes behaviour,
  50MP memory, wipe feel, dark/white screenshots, TalkBack.
- Preview size is a measured preview encode scaled by pixel
  ratio for large plans, labelled About; saved file measured.
  Target-mode preview uses slider quality, not the search.
- XMP packets are not rewritten; EXIF GPS removal is verified,
  no claim beyond EXIF tags. Transparency preview has no
  checkerboard (dark stage). Compare slots show sizes/dims,
  not file names. HEIC/AVIF input depends on platform decode,
  honest error when unreadable.
