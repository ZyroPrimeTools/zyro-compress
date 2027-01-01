# Audit v1.13.9 (local HELD, not released)

Owner marked screenshot (Files, dark): empty left/right gaps beside
the Manager | Output Folder segment; asked to make it full.
Root cause: Screens.files() head padding 8dp on both sides contained
the segment. Fix: head side padding 0, titleRow side padding 8dp
(title/Pro/gear alignment unchanged, fixed 40dp row, no header jump),
segment LayoutParams MATCH_PARENT. Both Manager and Output Folder
states, both themes (palette.card unchanged). Search/chips/grid
untouched. Same-class check: only one segment bar in the app
(filesSegment), no other instance to apply.
Version 1.13.9/versionCode 79 (installs over published 1.13.8/78),
changelog entry added, ZYRO_COMPRESS_COMPLETE_LIST.txt updated.
update.json untouched; nothing published or pushed.
Tests: ./run-tests.sh exit 0, 82 classes passed, Ui1139Test 59 checks,
full-source compile PASS. Old assertions on the removed head padding
(Ui1134/35/36) and changelog index (Ui1126) updated to the new design.
APK Zyro-Compress-v1.13.9.apk: 4,514,446 bytes, SHA-256
301373c58003901072581198d2917d806068c3b3c6e8116f178e7fc1799adab1,
package com.zyro.compress, minSdk 24, targetSdk 36, original signing
v2/v3 verified (build fail-closed on expected cert), zipalign OK.
Second owner screenshot (Files search, keyboard open): floating dock
stayed visible mid-screen above the keyboard overlapping the grid.
Root cause: IME bottom inset padded contentHost, lifting the dock
with the content, and nothing hid floating bars for the keyboard.
Fix: one insets path for the whole app. API 30+ uses
WindowInsets.Type.ime() visibility; API 24-29 fallback tracks a large
bottom system inset. Effective hidden state = scroll-hidden OR
keyboard-visible, so scroll hide/show, selection bars and back are
unchanged; keyboard close clears scroll-hidden and always restores
the dock (never stuck). New docks/bars registered while the keyboard
is up start hidden. Both themes (state only, no colour change).

Third owner screenshots (Output Folder): selected chip
"Quick Compress" rested clipped behind the hamburger showing
only "Compress"; hamburger circled, left column outlined.
Root cause: centring scroll could rest with the selected chip
half cut at the left edge, and manual flings could settle
mid-chip. Fix: hamburger in a fixed opaque 44dp slot, chips
scroll only after it; reveal aligns the selected chip fully
after the slot on entering Output, sheet selection, chip tap
and swipe; snap-at-rest eases the row to the nearest chip
start (far end left reachable). Same-class check: only one
chip row with a leading fixed button; FileManager tab chips
have no leading button.
Owner correction, preview confirmed exactly: hamburger must
not open the big full-screen Choose tool sheet nor a
full-height mini sidebar. Fix: small 252dp rounded menu card
anchored below the hamburger on the same left side, soft
slide-in from left, own internal scroll (252dp cap) for the
tool list, simple name + count rows, selected subtle
highlight + bold only, no tickmark anywhere in the menu,
Sort row separated at bottom expanding to real sort choices,
outside tap/Back/selection closes, rest of screen visible,
both themes. Chip-not-clipped fix kept.
Fourth owner screenshot (Files Videos, 6 selected): huge 72dp
selection bar stacked above equally big dock; owner called both
bakwas, asked online top-tier pattern. Research: Material 3
contextual action bar replaces normal bar in multi-select;
Samsung Gallery slim bottom actions, navigation gone.
Root cause: browse bar offset 100dp above dock, giant Clear oval
and coloured icon circles. Fix: one slim 62dp bar at dock
position/footprint, dock suppressed via setSelectionMode,
compact count+total, x Clear, equal icon+label Share/Open/Delete
(delete red icon only, no circles), picker Next slim 48dp,
Smart Scan actions 48dp, soft rise-in, back/clear restores dock,
scroll/IME hide consistent, both themes, targets >=48dp.
Owner reference (Samsung Gallery selection, "iss tarah zabardast
hai"): adapted in Zyro style, no copied assets. Slim contextual
header (All circle select-all-visible, N selected + total, Cancel)
replaces search/chips/sort during Files selection; date section
headers get a circle selecting that whole section; thumbnails
clean circle check top-left, empty ring in selection mode, heavy
red numbered badges removed; bottom one slim pill Share/Open/
Delete equal icon+label, dock hidden, never stacked. Cancel/back
exits, header/dock return. Picker keeps slim Clear/Next.
Device NOT TESTED. Owner phone verdict final.
