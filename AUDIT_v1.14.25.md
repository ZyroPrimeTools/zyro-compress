# AUDIT v1.14.25 (versionCode 105) — HELD, NOT RELEASED

Date: 2026-12-31 PKT. Published Latest stays v1.14.24.
`update.json` untouched (still v1.14.24). No release, no
APK/TXT sent to owner; status only until owner says Release.

## Root cause of "300 selected"
Folder selection expanded to every media file inside the
folder and the header counted those files. Four ticked
folders therefore read "300 selected". Fix: selection is
now entries (`selected` files + `selectedFolders` folders,
folder = 1). Expansion to inner media happens only inside
actions (Compress/Share/Delete/Move/Copy/Details/
Favourites) via `expandedSelectedItems()`, never in the
count. All circle selects/deselects visible entries.

## Changes
1. Count = chosen entries; All circle real select all /
   deselect of visible entries.
2. `Ui.CheckCircleView`: pink disc fills with soft scale,
   tick draws itself in two segments (240 ms emphasized,
   alpha always 1, reverse on clear). Row light pink
   highlight, count pill number soft settle, bottom bar
   soft rise, grid badge soft pop. No ghost/double.
   Drag select: long-press arms, finger drag across
   rows/cells applies range (grid + list + folders),
   edge auto-scroll, scroll view intercepts only while
   dragging.
3. Bottom bar equal: Compress | Move | Copy | Share |
   Delete | More (Open moved into More). Move/Copy real
   via MediaStore: Select folder sheet with list/grid
   toggle, breadcrumb, Create folder (real mkdirs where
   the system allows, honest refusal otherwise), Cancel /
   Move here / Copy here. Folder selection moves/copies
   inner media preserving structure; unique names with
   " (1)"; same-folder move is a no-op (never renames);
   folder cannot go inside itself; copy+delete fallback
   reports "copied, original kept"; refusals counted and
   stated. No fake success.
4. Details Samsung style: Selected entries, Contains
   real files/folders count, Total size, Types, Last
   modified range (oldest to newest).
5. View menu: List / Detailed list / Grid, three real
   views; Detailed adds path/size/dimensions/duration.
6. Rename in More: real file rename (extension kept) and
   folder rename (inner media RELATIVE_PATH), name
   collision refused with a clear message. Favourites
   unchanged.
Dark + light, dedicated Manager/Output scroll, viewer
scope (Manager/Output only), menus beside their button.

## Evidence
- Full suite: 108 test classes passed, failed: none
  (`./run-tests.sh`), including new `Ui11425Test`
  (44 checks: entry count 4 folders = 4, view labels,
  rename validation, contains label, Move/Copy/Rename/
  Detailed/drag wiring, feed still v1.14.24).
- Signed APK built with original key via
  `./build-apk.sh`: `Zyro-Compress-v1.14.25.apk`,
  4,584,078 bytes, SHA-256
  `b9086639022596d02db56506daa3dfc5b2e14953d4bd1444a61afc9dcb1897ae`.
- Changelog line v1.14.25 added; complete-list TXT
  updated to v1.14.25/105 HELD.

## NOT TESTED
- Device: NOT TESTED on owner's Samsung S23 Plus.
  Tick animation feel, drag select, Move/Copy permission
  behaviour on Android 17, Create folder allowance and
  rename of other apps' media need his phone check.
  Nothing is called perfect/fixed before that.
