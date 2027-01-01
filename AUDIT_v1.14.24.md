# AUDIT v1.14.24 — Settings chip Samsung card style

Status: HELD local, no release/publish/push. update.json untouched (released v1.14.23). APK/TXT not sent to owner.

## Owner screenshot issue
Video & Audio chips were small circles, text spilling out, empty space on the right.

## Root cause
Ui.FlowLayout used natural chip widths when a row "fit", so chips hugged the left at text width instead of filling the row as equal pills. Chip visual height 36dp with radius 20 also read round at narrow widths.

## Fix
- Settings Video & Audio: each section in one soft rounded Samsung-style card (Ui.card glass surface, radius 22), heading inside card: Default codec (note inside), Default resolution, Default framerate, Default audio bitrate. Page side padding 16dp, card padding 16/14dp, straight spacing.
- FlowLayout: natural-fit path removed; every row equal-width pills filling full width (cellW from plan), 6 chips one line, 5 chips one line, longer rows balanced wrap, never one orphan underneath (chipRowPlan unchanged).
- Chip visual height 36 -> 40dp, radius 20 (true pill), fit gap 5dp, fit side padding 2dp, auto-fit text 9-12sp whole.
- chipGrid: last row chips stretch full width, empty spacer cells removed.
- Selected ink pill white text (light) / white pill ink text (dark), unselected soft chip surface, both themes.

## Whole-app chip audit
All flowOf rows (Settings + tool setup) and chipGrid rows follow equal pill fill. Output Folder side-scroll chips unchanged (dedicated finger scroll). No tick marks added.

## Files
Logic.java (constants + changelog), Ui.java (FlowLayout), Screens.java (settingsChipCard, chipGrid), gradle+manifest 104/1.14.24, tests/Ui11424Test.java (24 checks), older tests version/changelog/feed shift + obsolete inset/padding assertions, run-tests.sh, ZYRO_COMPRESS_COMPLETE_LIST.txt.

## Evidence
./run-tests.sh exit 0, 107 classes passed, failed none, Ui11424Test 24 checks, full-source compile PASS.
Signed APK original key fail-closed, apksigner v2+v3 verify, zipalign OK: Zyro-Compress-v1.14.24.apk, 4,567,694 bytes, SHA-256 a85672616cba821d0fc3fad617cf07003cc68d5f1c01d19651dcea0b00c57e96, package com.zyro.compress, versionCode 104, minSdk 24, targetSdk 36.

Device NOT TESTED — owner Samsung S23 Plus check pending, no perfect claim.
