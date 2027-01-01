# Zyro Compress v1.14.5 / versionCode 85 — HELD audit

Status: local HELD, nothing released/published/pushed, `update.json` untouched (still v1.14.4), APK/TXT not sent to user.

## Owner evidence
Device screenshot Output Folder v1.14.4: Today section one 121 KB item shown as a huge wide/tall cropped thumbnail (tool-grid screenshot, top cut), unlike uniform Yesterday cells.

## Root cause (CONFIRMED in code)
Output grid cells use `LinearLayout.LayoutParams(0, cellH, 1f)` (weight). Empty spacer cells were only added after the whole loop for the final row. When a date section ended (Today -> Yesterday), `gridRow` was reset without padding the previous row, so a lone Today file stretched across all 4 columns; its portrait thumbnail centre-cropped into a wide cropped strip. Manager grid already padded every row (`padGridRow`), Output did not at section boundaries.

## Fix (only this)
- Previous section's last row is padded with empty weight-1 square spacers BEFORE the new date header is added. Every Output cell is uniform square, same `cellH` formula as Manager/Yesterday.
- Cell clips children to the square; thumbnail centre-crop fills it, no cropped top strip.
- Filename now one small 10sp line on subtle bottom gradient on EVERY Output cell (thumbnail cells previously had none), size badge always 26dp clear above the name bar.
- Converting row checked: full-width card with live percent, unchanged (not a grid cell). No-thumbnail cells checked: same square, icon + name line + size badge clear.
- No layout structure/logic/name changes.

## Files
`Screens.java`, `Logic.java` (changelog v1.14.5 first), `app/build.gradle` + `AndroidManifest.xml` (85/1.14.5), new `tests/Ui1145Test.java`, `run-tests.sh`, version/changelog assertions shifted in older tests, `ZYRO_COMPRESS_COMPLETE_LIST.txt`.

## Evidence
`./run-tests.sh` exit 0, 88 classes passed, Ui1145Test 16 checks, full-source compile PASS. Signed APK original key (build fail-closed): `Zyro-Compress-v1.14.5.apk`, 4,514,446 bytes, SHA-256 `eeb0748b216da079b45babe622c5180c5f330c850455a62f1a4c9dfc18e8a416`, package `com.zyro.compress`, versionCode 85, minSdk 24, targetSdk 36.

Device NOT TESTED.

## Addendum: Select Files All | Folder segment
Owner screenshots: red text + red underline tabs, left-aligned, not premium. Audit app-wide: this was the only underline-tab pattern (other tabs are chips/segment already). Replaced with premium full-width rounded pill track like Manager | Output Folder: equal halves, selected white pill dark text, unselected muted, soft settle on change, both themes. No logic/name changes; swipe All<->Folder unchanged.
