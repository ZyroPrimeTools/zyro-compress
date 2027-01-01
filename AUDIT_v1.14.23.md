# AUDIT v1.14.23 — Menu position (HELD)

Owner screenshots: Samsung menu opens beside its three-dot button
(top right); Zyro menu rose from the bottom like a sheet.

## Root cause
`FileManager.showMenuCard` used `Gravity.BOTTOM` window gravity for
every menu (Files three-dot, All filter, Sort, selection More).
Viewer More used a fixed y=70dp. Output hamburger was anchored but
with fixed left margin and no screen clamp.

## Fix
- `Logic.menuPlacement`: below the anchor when it fits, above when
  below does not (selection More), right/left aligned per anchor,
  always clamped inside screen margins. Pure, unit-tested.
- Files three-dot: top-right card under the dots, Select/View/Settings.
- All filter under All (left), Sort under Sort (right).
- Output hamburger: anchored + clamped via same placement.
- Selection More: just above the More button in the bottom bar.
- Viewer More: under its top dots, anchored to the tapped button.
- Outside tap closes; no tick marks; selected tint kept.
- Real sheets stay sheets: sample preview, preset editor, tool
  chooser (shared intent, no anchor), Details/info sheets.

## Evidence
- `./run-tests.sh` exit 0, 106 classes passed, Ui11423Test 23 checks.
- Full-source compile PASS.
- Signed APK original key fail-closed, apksigner verify, zipalign OK:
  Zyro-Compress-v1.14.23.apk, 4,567,694 bytes,
  SHA-256 cf04573aeba13283cfea644f86eb1d287f486a5b0dbc41837014faba394879da,
  package com.zyro.compress, versionCode 103, minSdk 24, targetSdk 36.
- update.json untouched (released v1.14.22). Nothing published.

Device NOT TESTED — owner Samsung S23 Plus check pending.
