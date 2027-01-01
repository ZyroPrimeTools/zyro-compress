# AUDIT v1.14.1 (HELD, not released)

## Owner evidence
v1.14.0 device screenshots (Samsung S23 Plus): Light selected but
background stayed dark navy; surfaces/tiles/segment/search/chips/
dock/Saved white; titles and tool labels dark-on-dark invisible;
Settings row titles invisible; Theme selected state did not match
appearance.

## Root cause (CONFIRMED in code)
`MainActivity.applyTheme()` swapped `palette`, window background
and `backdrop`, and screens rebuilt with the new palette, but
`root` and `contentHost` backgrounds were set once in `onCreate`
from the launch palette and never updated. `contentHost` is opaque
and covers the backdrop, so switching Dark->Light painted white
surfaces + dark text over the stale dark navy page. Same in
reverse Light->Dark. Palette definitions themselves were correct.

## Fix
- `applyTheme()` now updates window, root, contentHost and
  backdrop in the same frame.
- On dark/light change, update banner (built once with old
  palette buttons) is rebuilt via `refreshBannerPalette()` and
  cached player (old-palette controls) is released.
- Compare empty slot: light theme uses light chip surface instead
  of hardcoded dark navy.
- Audit: dialogs/sheets/menus/selection/notifications/premium all
  build from `a.palette` at show time; hardcoded white text only
  on coloured/photo surfaces; WipeView/player dark frame is video
  surface in both themes by design. No layout/logic changes.

## Evidence
- `./run-tests.sh` exit 0, 84 classes passed, Ui1141Test 20 checks
  incl. WCAG contrast assertions light/dark text+muted, theme
  mapping and layer-follow assertions. Full-source compile PASS.
- Signed APK original key (fail-closed cert check in build):
  Zyro-Compress-v1.14.1.apk, 4,514,446 bytes,
  SHA-256 9d2d2150551a8eb887a647b1f16eab0d108cae1502b588a36053df0f583120bd,
  com.zyro.compress, versionCode 81, minSdk 24, targetSdk 36.
- update.json untouched, nothing published/pushed.
- Device NOT TESTED. Owner phone verdict final.

## Sort finger swipe (owner marked screenshot + correction)
Output Folder Choose tool menu Sort row no longer expands a
choice list. Finger swipe left = next sort, swipe right =
previous (Newest/Oldest/Biggest/Most saved, wraps both ends,
Logic.cycleHistorySort). Value follows finger (0.7x, clamped,
fade), settles smooth; drag under 40dp springs back unchanged.
Applies immediately via in-place list re-render behind the
menu; menu stays open, no tickmark, both themes. Horizontal
gesture disallows parent intercept once it wins over vertical,
so menu scroll does not fight it. Small < > hints remain
tappable as an extra only; swipe is the required interaction.
- Evidence: ./run-tests.sh exit 0, 84 classes passed,
  Ui1139Test 72 checks incl. cycle wrap/fallback + swipe
  assertions, Ui1138Test updated. Signed APK original key
  (fail-closed): Zyro-Compress-v1.14.1.apk, 4,514,446 bytes,
  SHA-256 0e881ef93c691d48948bbf68839d3c1ef469b84e1abc6858b9c2eab5260a4fe4,
  versionCode 81. update.json untouched, nothing published.
- Device NOT TESTED.
