# AUDIT v1.14.19 / versionCode 99 — HELD local, not released

Owner screenshots (2026-12-31 19:51 PKT): nayi Files ke andar
purani chip patti Recent | Videos | Audio | Images | Folders
neelay ghayray mein. "Old remove krdo acha sy clean tahke nex
or old mix naho."

## Removed (code bhi saaf)
- Browse chip row view (`managerChipScroll` HorizontalScrollView)
  aur us ka builder `chipRow` + `ChipTap` interface.
- Fields: `tabChips`, `sortChips` (dead empty), `browseChipRow`,
  `chipScroll`, `chipRestorePending`, `visibleTabs`.
- Dedicated chip position slot `browseChipScrollX` aur capture/
  restore code; `paintTabChips`/`paintChips` painters (picker
  painting `paintPickerTabs` se waisi hi).
- `HorizontalScrollView` import (sirf chip row use karta tha).
- Stale comments: FileManager header, Screens files() doc,
  video-only picker doc, paintCountNow comment.

## New system barqarar, koi raasta band nahi
- Categories card: Downloads (TAB_RECENT+downloadsOnly),
  Images, Audio, Videos — `openBrowseList` callers verified.
- Folders + Favourites entries, Recent files + See all
  (TAB_RECENT), empty-state "Go to Recent" bhi.
- List chrome: breadcrumb pill + count, search icon/field,
  All filter, Sort menu + direction — waisa hi.
- Dedicated scroll: Manager list `browseListScrollY` +
  place/tab/sort/folder slots; Output chips+list alag slots
  Screens mein, ek doosray ko nahi hilatay.
- Selection (count pill, Cancel, pink circle-check, dark bar
  Compress/Share/Open/Delete/More), full viewer sirf
  Manager+Output, picker mini preview + Clear/Next barqarar.

## Poori app old+new mix audit
- Tool picker All | Folder segment: ye picker ka apna system
  hai (tool path rule), browse duplicate nahi — rakha.
- Output Folder tool chips: Output filter ka naya system hai,
  Manager chip patti se alag — rakha, dedicated scroll ke saath.
- All filter vs categories: filter list ke andar type chhanta
  hai, categories list kholti hain — duplicate raasta nahi.
- Duplicate title: Files/Output Folder title ek dafa, segment
  alag naam; one-name rule (v1.14.13) barqarar, koi naya
  dohra title nahi mila.
- Aur kahin purani patti/duplicate route nahi mila.

## Evidence
- `./run-tests.sh` exit 0, 102 classes passed, failed none,
  Ui11419Test 34 checks, full-source compile PASS.
- Signed APK original key fail-closed, apksigner verify,
  zipalign OK: Zyro-Compress-v1.14.19.apk, 4,559,502 bytes,
  SHA-256 9a9d68e2a617704cfa71c58c78a552851afd6eca3efb921b53dc061ea9eb6f63,
  package com.zyro.compress, versionCode 99, minSdk 24,
  targetSdk 36.
- update.json untouched (released v1.14.18). No release/push.
  APK/TXT owner ko nahi bheje — status only.
- Device NOT TESTED — owner Samsung S23 Plus check pending,
  perfect claim nahi.
