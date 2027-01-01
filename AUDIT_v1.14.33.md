# AUDIT v1.14.33 / versionCode 113 — HELD local, not released

Owner video (2026-12-31 23:15 PKT): Manager main screen par
upar-neeche scroll nahi, Manager ke andar folder/category
mein bhi nahi, pehle version mein ho raha tha. Output Folder
mein kuch cheezein ghayab. Includes held v1.14.32 players.
Published Latest stays v1.14.31; `update.json` untouched.
No release, APK/TXT not sent, status only.

## Video evidence (frames checked)
- Manager home: content ends above dock, swipe does nothing,
  storage card only shows press ripple.
- Folder list (7 folders): My Folder cut behind the dock,
  swipe does nothing.
- Output: list ends mid-screen, no vertical movement;
  hamburger slot at left of chips is EMPTY (tap opens the
  Choose tool menu from invisible space, sort inside it).
- Images/Audio long grids DO scroll deep (back-to-top shows).
  So touch/intercept is fine; short lists have no range.

## Root cause
v1.14.31 audit moved the dock clearance out of the list
column (was 110dp inside) onto ScrollView bottom padding
(104dp in attachDockScroll) and cut the column to 18dp.
On the owner phone that padding does not give a short list
a usable scroll range: content shorter than the viewport
cannot move, last row stays behind the dock. Long grids
scroll because their content alone exceeds the viewport.

## Fix
1. Clearance inside content everywhere: attachDockScroll
   now pads the scroll child column to 122dp bottom
   (104 dock + 18) instead of the ScrollView. Covers
   Manager, Output, Home, Compress, tool screens, Settings
   and picker. Menu CappedScrollView excluded.
2. Manager browse list column minimum height = viewport +
   120dp (layout listener), so Manager home, folder list
   and short category lists always scroll, title collapses,
   dock hides/shows. Extra is the clearance zone.
3. Output list column same minimum height rule.
4. Output hamburger icon was created but never added
   (`menuBtn.addView(menuIcon, menuLp)` missing) — added.
5. Output chips + hamburger moved out of the scrolling
   column to fixed chrome above the list, so they never
   scroll away / look ghayab. Sort stays in the menu,
   converting row, empty state "No finished task.",
   dedicated chip X and list Y positions unchanged.
6. Players (v1.14.32) unchanged.

## Evidence
- `./run-tests.sh` exit 0: **116 classes passed, failed
  none** (new Ui11433Test 29 checks; old tests version +
  changelog index shift).
- Full-source compile PASS (inside run-tests).
- `./build-apk.sh` signed original key fail-closed:
  `Zyro-Compress-v1.14.33.apk`, 4,604,558 bytes,
  SHA-256 `b8126ba3fb0c5ab9f59d1c1a1fc0f4ff135b766f36f4014f867226de92e6f3a5`,
  package com.zyro.compress, versionCode 113, minSdk 24,
  targetSdk 36.
- Changelog prepended; complete-list TXT updated.

## NOT TESTED
Device NOT TESTED: short-list scroll feel, title collapse,
dock hide/show on Manager home/folders/Output, fixed chips,
hamburger visibility — owner Samsung S23 Plus check pending.
Perfect claim nahi. Release only when owner says Release.
