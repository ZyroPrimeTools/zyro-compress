# Zyro Compress v1.14.14 / versionCode 94 — HELD audit

Status: local HELD only. Nothing released, published or pushed.
`update.json` untouched (still v1.14.13). APK/TXT not sent to owner.

## Owner direction
Manager chips row left-right scroll apna dedicated, Output
Folder tool chips row scroll apna dedicated. Ek ghumao to
doosri na ghume, tab switch par har ek apni scroll position
yaad rakhe wahi ruke jahan chhodi thi. Dono lock/shared nahi.
Sirf yehi change.

## Root cause (CONFIRMED in code)
- Manager chips were equal-weight fit-to-width, no horizontal
  scroll at all (`chipRow` in FileManager).
- Manager <-> Output Folder switch emptied the holder and
  rebuilt the incoming side fresh: Manager tab reset to
  Recent, both list positions reset to top, Output chip row
  re-revealed the selected chip instead of resting where it
  was left. No dedicated remembered position existed.

## Fix
- Manager chips: own HorizontalScrollView (`managerChipScroll`),
  natural-width chips like Output, position in
  `FileManager.browseChipScrollX`, restored on rebuild.
- Manager list: `browseListScrollY` + tab/sort/folder ride
  along so the position lands on the same list; restore
  applied after chunked rows complete (`applyPendingRestore`)
  so a deep position is not clamped by the first screenful.
  Explicit new list (chip tap, search, sort, folder open)
  still starts at top and drops the pending restore.
- Output chips: separate `Screens.outputChipScrollX`
  (-1 = never scrolled, first entry still reveals the
  selected chip fully; after that the row rests exactly
  where left). Output list: separate `outputListScrollY`,
  tagged `outputListScroll`, restored on rebuild.
- Capture: `captureFilesScroll(holder)` runs before the
  holder empties on segment switch and on Files page detach
  (leaving the tab), writing each side into its own slot.
- Audit baaki horizontal rows: picker All/Folder is a tap
  segment (no scroll), tool setup chips wrap (no scroll),
  Gallery filmstrip is its own viewer row. No other shared
  scroll position exists; nothing else changed.

## Evidence
- `./run-tests.sh` exit 0, 97 classes passed, failed none,
  Ui11414Test 22 checks, full-source compile PASS.
  Obsolete equal-fit chip assertions in Ui1131/Ui1134/Ui1135
  updated to the dedicated-scroll design.
- Signed APK original key (build fail-closed, apksigner
  verify, zipalign OK): Zyro-Compress-v1.14.14.apk,
  4,543,118 bytes,
  SHA-256 85f8ee2365acb071ac9d99c3a0d51233d3df33d897c3741f224a4bd1926e9c00,
  package com.zyro.compress, versionCode 94, minSdk 24,
  targetSdk 36.

## Device
NOT TESTED — dedicated chip/list positions pending owner
Samsung S23 Plus check. Not claimed perfect.
