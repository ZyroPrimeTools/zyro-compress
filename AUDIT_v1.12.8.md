# Audit v1.12.8 (versionCode 68)

## Changes
1. Samsung Gallery dock: floating pill over content, no reserved
   row, no background strip, outline shadow only, selected pill
   and dot kept. Scroll down hides (240ms slide), scroll up
   shows, top always shows. Logic.dockScrollDecision pure and
   tested. Every scroll view in a tab screen drives it, including
   dynamically swapped Files Manager/Finished content. Bottom
   clearance 104dp inside scroll range. Reduced motion: instant.
2. Files Manager gallery-grade: date sections
   Today/Yesterday/date (Newest sort), edge-to-edge 4-column
   square thumbnail grid, 2dp gaps, play+duration badge, audio
   tiles with name, compact search/sort, tap preview in browse,
   long-press multi-select, picker tap select / long-press
   preview, numbered badge + coral inset border, selection bar
   above dock and hidden when nothing selected in browse.
   Thumbnail cache 24MB, 240px thumbs, in-place repaint, no blink.
   Picker uses the same grid. Folders stay compact rows.
3. Finished: same gallery grid with date sections, size and PASS
   badges, tap opens Share/Open/Delete sheet. Filter chip now
   stays inside Files Finished instead of replacing the screen.
4. Developer credit: Zayed Ali everywhere in app, README,
   complete TXT list, tools list, privacy and master plan.
   Old credit removed from those surfaces.

## Evidence
- Tests: ./run-tests.sh exit 0, 71 classes passed, failed none.
  New Ui1128Test 25 checks. Full-source compile PASS (17 sources).
- APK: dist/Zyro-Compress-v1.12.8.apk, 4,485,774 bytes,
  SHA-256 56c64ede78e38cfe7cb498d5058d8fcda4e3050dcab7a88437f87df64b720caa
- Signing: original key, cert SHA-256 digest matches v1.12.7
  (3a78375c...58a9d), zipalign OK, minSdk 24, targetSdk 36.
- Device visual/scroll feel: NOT TESTED.

Final status: IMPLEMENTATION COMPLETE — VERIFICATION INCOMPLETE
