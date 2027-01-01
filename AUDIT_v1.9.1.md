# Zyro Compress v1.9.1 — Full Code-Read Report (Home stuck)

User said Home still stuck after v1.8.6/v1.8.7/v1.8.8/v1.8.9 and asked for every
code/string read bit by bit with proof, not fake fixes. This report is that
read, the root cause it found, and exactly what changed. Device feel is
NOT TESTED here; only the user's phone can confirm it.

## What was read

All 15 Java files, 19,481 lines: MainActivity 3501, Screens 6404 (now
edited), Ui 2543, Logic 3079, Engine 844, GifEncoder 335, Store 654,
Updater 1208, UpdateLogic 504, JobService 232, receivers/provider 132.
Scroll-relevant paths read end to end: onCreate root/backdrop/contentHost,
edge-to-edge insets, setScreen swap + scroll restore, showMain tab scroll
save/restore, mainShell dock overlay + 104dp clearance, tabBar, header,
scroll() factory, Screens.home + quickActionRow, Ui.pressable/resetView,
Ui.Backdrop hardware layer. Grep proof: 18 screens use the shared
a.scroll(col) factory; only Ui.pressable and the player install touch
listeners; no TODO/FIXME placeholder strings in main sources.

## Root cause (why previous fixes did not land on device)

Home content height vs viewport, measured from the layout code:
header 76dp + body about 651dp = about 727dp, plus 104dp dock clearance
in scroll padding = about 831dp extent. A typical phone viewport after
status/nav insets is about 778dp, so the scroll range was only about
53dp. With overscroll mode NEVER there was no edge feedback: a drag
moved a few dozen dp, hit the end, and stopped dead. That reads as
"stuck", and flings died instantly. v1.8.9 making the header scroll
only added the header height to a still-tiny range. Extra layers made
it worse, not better: a hardware layer on the scrolling column, a
wrapper page around the ScrollView, and a press-scale OnTouchListener
on the primary button.

## Fix (Home only, architecture rebuilt simple)

- Screen IS one plain ScrollView returned directly; wrapper page gone.
- Hardware layer on scrolling Home content removed.
- Primary button touch listener removed (ripple + click only); Home rows
  already had no press-scale.
- Vertical rhythm tightened (header padding, headline 42 to 40sp,
  spacers, rows 64 to 60dp) so Home fits fully above the floating dock
  on a normal phone: content about 636dp + 104dp clearance = about
  740dp extent, under a about 778dp viewport. Batch fully visible,
  nothing cut, no scroll needed.
- Smaller screen / larger fonts: same plain ScrollView scrolls freely;
  overscroll IF_CONTENT_SCROLLS gives edge feedback only when there is
  somewhere to scroll.
- Untouched: shared scroll() factory (other 17 screens), mainShell dock
  overlay and 104dp clearance, dock, theme, logo, every tool.

## Audit

- Home architecture: PASS code (Ui191Test 13 checks)
- Other screens scroll factory unchanged: PASS code
- Dock/theme/logo untouched: PASS code
- Full regression suite: PASS exit 0, Ui191Test 13, Ui190Test 33
- APK: 4,399,679 bytes, SHA-256
  87597df582dcddffefe0c782aa1e63d0b062900a2dd00218cea97c6a5f12edd5
- versionCode 39, versionName 1.9.1, minSdk 24, targetSdk 36
- Original cert 3a78375cc00b6018686ee809e4194e0bf8df6510afb65c990e56d9402cf58a9d,
  apksigner PASS (build script fail-closed cert check), zipalign OK
- Device Home feel: NOT TESTED — user device verdict is the proof.
- FAIL: none in code/tests.
