# Step 31 Audit — Manager, Output Folder, Image Viewer

Held local **v1.14.47/versionCode 127**. No release, no push,
`update.json` still published v1.14.43, no APK/TXT to owner.
Backup before step: `STEP30-v1.14.46-2027-01-01-0605-PKT`
(539 files, SHA-verified). Device: Samsung S23 Plus /
Android 17 / One UI 9.0 — **NOT TESTED**.

Team: Product Manager (scope/order), UX Designer (picker,
selection, states), UI Designer (dark+white, 48dp, no ghost),
Brand Designer (one blue accent, logo untouched — owner pick
from Step 28 still pending), Developer (MediaRepository
engine + consent flows), QA Tester (Step31Test + full suite),
Critic (rejected first pass; P0 fixes below are from that
rejection, owner direction 2027-01-01).

Online confirmation (developer.android.com): Android 11+
group modify/delete via `MediaStore.createWriteRequest()` /
`createDeleteRequest()` with user consent; delete request
deletes the items itself on approval (result delivered after
completion), so retry-delete is wrong; Android 14 partial
access via `READ_MEDIA_VISUAL_USER_SELECTED`;
`ContentResolver.loadThumbnail` is the current thumbnail API.

## Engine

- **MediaRepository.java (new, own engine)**: MediaStore
  paged query per external volume, page 500, stable sort
  DATE_MODIFIED+_ID descending, QUERY_ARG_LIMIT/OFFSET on
  API 30+, LIMIT/OFFSET before, legacy unpaged fallback if a
  provider rejects paging (volume never silently empty),
  dedupe across volumes, **no total cap** (old 4000/type cap
  removed). ContentObserver live refresh, registered on
  attach, unregistered on detach, debounced + load coalescing
  (one queued scan max). Disk thumbnail cache (SHA-256 key,
  atomic temp+rename publish, 64MB prune amortised) behind
  the existing 24MB memory cache; decode only on background
  executors. Consent request builders + direct delete.
- **MainActivity**: media-consent queue — one system dialog
  at a time, every callback exactly once in order, callback
  exception cannot stall the queue.
- **Logic**: paging arithmetic, pickerTool registry truth,
  selectionTools (one = full kind menu; many = multi only,
  Compare exactly 2, many images honest empty), consent
  chunking (1500 < system 2000 limit), media access state,
  picker facts (size/duration/dimensions/real bitrate),
  canonical output chips + recorded-label aliases, output
  saved label, fast-scroll fraction/Y.
- **FileManager**: repository load, live refresh preserving
  scroll + rendered count + selection, selection prune
  against fresh library (no ghosts) + restore-slot sync
  (deselect-all never resurrects), delete/move/rename
  consent flows chunked with correct delete semantics,
  More → Use in tool (every matching tool incl. Merger/
  Batch/Batch Audio/Audio Merger/Compare, registry dispatch,
  all selected URIs seeded), picker facts, kind-aware
  limited-access banner, persisted permission-asked flag,
  virtual-range fast scroller (reaches unrendered items,
  grab offset, hidden on non-list screens), auto-append near
  bottom.
- **Screens**: Output chips = canonical filters for every
  file-writing tool incl. Batch, Resize Image, Convert
  Image; recorded internal labels (Speed, Convert,
  Trim Audio, Convert Audio, Compress by extension,
  Batch convert, Fade in/out, Cover change) map to their
  chip, no duplicate chips; cell shows canonical tool name +
  saved percent (two lines, readable at 360dp) + honest
  PASS; sheet **Use in another tool** registry menu;
  Output delete with consent semantics; selection dispatch
  seeds Merger/Batch/Batch Audio/Compare with all files.
- **Image Viewer**: menu Compress, Resize, Convert, Compare
  in that order (registry truth); zoom + original-quality
  full-screen decode preserved unchanged.
- **Store**: persisted `mediaAsked`.

## Critic rejection → fixes (all applied before final)

1. Delete-consent retry returned 0 and lied ("refused",
   ghost viewer) → grant counts system-deleted items.
2. Consent >2000 URIs threw → chunked at 1500 sequentially.
3. Output chips dead for recorded labels → canonical alias
   map + duplicate-chip suppression + recorded-label tests.
4. Fast scroller only covered rendered chunks, jumped on
   grab, floated over home/folders → virtual range, grab
   offset, hidden on non-list renders.
5. Selection resurrect after deselect-all; ghost selection
   after external delete → restore-slot sync + prune.
6. Observer reload storms → load coalescing.
7. Paging provider rejection = empty volume → legacy
   fallback. Thumbnail hash collisions/corrupt interleave →
   SHA-256 key + atomic publish. Consent queue stall →
   finally-pump. Output pill unreadable → two-line canonical.
   Limited banner kind-blind → kind-aware. Output menu
   button 44dp → 48dp. Menu rows stay 42dp: owner-approved
   compact Samsung menu (v1.14.41), not changed silently.

## Evidence

- CONFIRMED: `./run-tests.sh` **130/130 classes pass**,
  Step31Test 10,193 checks (10,000-row paging walk with no
  skip/dup, picker truth for all 27 registry tools,
  selection tools per kind/count, output filters + recorded
  aliases, consent chunk counts, access states, picker
  facts/bitrate, fast-scroll math, source wiring, held
  version/feed).
- CONFIRMED: `./build-apk.sh` signed with original key
  (fail-closed), zipalign OK, versionCode 127 / 1.14.47.
  APK 4,674,272 bytes, SHA-256
  `3046408e2216ec7465dc621e22cabf7e8e7fc606c02c95d3fe9f5e67d2d4eac8`
  (size is information only; quality first).
- LIKELY: 10,000-file smoothness (paged metadata + chunked
  render + background thumbs; no device/emulator here).
- NOT TESTED: owner device — consent dialogs, partial
  access select-more, move/rename/delete of other apps'
  files, fast scroller feel, 360dp + large font on phone,
  dark+white on phone. No screenshots fabricated.
- Known limits (honest): list is chunked ScrollView, not
  RecyclerView recycling (preserved owner-approved layout;
  deep rendered counts cost memory); picker grid cell shows
  name+duration, full facts in list/preview; search/selection
  not in savedInstanceState (process death loses them);
  pre-29 image thumbnail path inherited; date headers on
  browse Newest sort (existing design).

Next: Step 01 Compress Video (backup first). Logo pick and
device verdict still owner-pending. Release only on owner
"Release".
