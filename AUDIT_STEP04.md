# Step 04 Audit — Smart Scan

Held local **v1.14.51/versionCode 131**. No release, no push,
`update.json` still published v1.14.43, no APK/TXT to owner.
Backup before step: `STEP03-v1.14.50-2027-01-01-0700-PKT`
(SHA-verified, untouched). Device Samsung S23 Plus /
Android 17 / One UI 9.0 — **NOT TESTED**.

Team: Product Manager (scope/order), UX Designer (tap-play,
sticky bar, states), UI Designer (summary/chips/rows,
dark+white, 48dp), Brand Designer (one blue accent, logo
untouched, owner pick pending), Developer (LibraryScanEngine
+ integration), QA Tester (Step04Test + full suite), Critic
(audit/design helpers + first-pass rejection fixes below).

Online confirmation: MediaStore paging via official
ContentResolver QUERY_ARG_LIMIT/OFFSET (API 30+, Step 31
MediaRepository), Android 14 partial access
READ_MEDIA_VISUAL_USER_SELECTED. Media3 stays 1.11.2.

## Engine
- **LibraryScanEngine.java (new, own engine, ToolEngine)**:
  paged MediaStore scan through MediaRepository.loadKindEx
  (500/page, no total cap, background, cancellable, live
  found-count + stage progress), columns size/duration/
  width/height/date/folder, container bitrate real
  (size x 8 / duration), codec probed lazily for rendered
  rows only, Balanced saving estimate = same estimate Batch
  shows, labelled estimate, never above source, unknown
  stays unknown. Possible duplicates: same size+duration
  candidates only, then real partial hash (SHA-256 over
  size+duration+head/middle/tail 64KB samples); only
  hash-equal groups of 2+ shown, unreadable/deleted
  candidates counted and skipped. Never changes/deletes.
- **MediaRepository**: loadKindEx cancel/progress/honest
  complete flag; old loadKind delegates, Manager unchanged.
- **Logic**: SCAN_FILTERS, filter semantics (Biggest
  >=100MB, Old >=180 days, Long >=10min, High bitrate =
  real bps >1.5x Balanced target for resolution AND saving
  >=10% and >=5MB, Duplicates = hash match only), estimate/
  saving, duplicate key, hash plan, page count. Preserved
  sorts Biggest/Smallest/Longest/Name unchanged.
- **Screens**: summary card total space + possible saving
  (estimate) + incomplete/unreadable notes, partial-access
  banner with Allow all, Filter chips + Sort chips, rows
  thumbnail/name/resolution/duration/codec/date/folder/
  size/estimated saving/duplicate copies, sticky Compress
  selected (N) bar outside scroll (ACCENT_DEEP, selected
  total -> est.), selection to Batch seeded after background re-probe (deleted pruned with message), tap plays in
  Video Player (registry tools, Cut/GIF from here, Make
  smaller, no delete) returning to same scroll/selection,
  retained state on reopen with background refresh and
  selection prune, progress + cancel (partial list kept,
  labelled), empty-filter messages + Show all, long-press
  compress single. Dead unpaged Store.scanAllVideos removed.
- **MainActivity**: isPartialScanAccess().

## Critic rejection -> fixes (before final)
1. Summary invisible (compactHead ignored subtitle) ->
   real summary card.
2. Tap opened Platform setup, not player -> tap plays,
   scan stays underneath, same scroll/selection.
3. Selection bar scrolled away + white on #2F7CF6 ->
   sticky bar, ACCENT_DEEP.
4. Cancel discarded results and jumped away -> partial
   list kept on screen, labelled incomplete/cancelled.
5. Partial access silent -> banner + Allow all.
6. Unknown estimate claimed "Already efficient" ->
   "Estimate unknown".
7. Filter/sort chips unlabelled -> Filter/Sort labels.
8. Refresh scan had no progress/cancel -> summary
   Scanning + Cancel scan.
9. Superseded test assertions (changelog indices, gallery
   call sites 3->4 with scan player, scan headline/meta)
   updated to Step 04 truth, not weakened.

## Evidence
- CONFIRMED: `./run-tests.sh` **134/134 classes pass**,
  Step04Test 14,664 checks (filter boundaries, high-bitrate
  saving floor, estimate matrix/bounds, duplicate key/hash
  plan + hash simulation same/different/duration, paging
  walk 1000/1001/2500/10000 no dup/missing, wiring, held
  version/feed).
- CONFIRMED: `./build-apk.sh` exit 0, signed original key
  (fail-closed), APK 4,711,136 bytes (v1.14.50 held
  4,698,848; size information only, quality first),
  SHA-256
  `cf4c7ce98c6eb997d9e6e1b34276a62df20780e1d0aa34ab3c6802c3bb5d9c03`.
- LIKELY: 1000+ scroll smoothness (paged metadata, 60-row
  render pages, row reuse, background thumbs/codec).
- NOT TESTED: owner device — real 1000+ library, SD volume,
  partial-access flow, hash I/O/cancel on real files,
  deleted mid-scan, sticky bar vs dock/nav, player-return
  scroll, dark+white 360dp/large font screenshots (no
  emulator here, none fabricated).
- Known limits: duplicate hash runs on every refresh for
  candidates (partial samples only); identical path+name
  copies on two volumes are deduped by MediaRepository
  (Step 31 same-file-two-volumes rule), so cross-volume
  duplicates with identical path+name are not listed;
  row cache is per render, refresh rebuilds rows; Old
  uses max(modified, added) date.
- Next: Step 05 Batch.
