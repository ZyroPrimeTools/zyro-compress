# AUDIT v1.14.17 — Chip rows fit one clean line (HELD)

Status: local HELD, not released/published/pushed. `update.json`
untouched (still v1.14.16, versionCode 96, the published
Latest). APK/TXT not sent to owner.

## Owner issue
Settings > Video & Audio screenshot: Default resolution chips
Original, 2160p, 1440p, 1080p, 720p on one line with 480p
alone underneath (crossed); Default framerate Original, 60,
30, 24, 15fps on one line with 12fps alone underneath
(crossed).

## Root cause
`Ui.FlowLayout` wrapped greedily at natural chip widths, so
the sixth chip dropped alone to a second line. `chipGrid`
could also leave one orphan cell (9 resolution chips in a
4-wide grid = 4+4+1).

## Implemented
- `Logic.chipRowPlan(count, totalNaturalDp, availDp,
  longestLabel)`: natural fit keeps one line; up to six
  short-label chips (label <= 9 chars) fit ONE equal-width
  line; longer rows wrap balanced (counts differ by at most
  one), never a lone orphan last line.
- `Ui.FlowLayout` measures natural widths, applies the plan,
  equal-width cells with 6dp fit gap on fit/balanced rows,
  plan cached from measure for layout. Covers every `flowOf`
  chip row: Settings resolution/framerate/audio bitrate and
  all tool setup chip rows (codec, quality, speed, volume,
  GIF, platform, compare sound, etc.). Long platform labels
  wrap balanced instead of squeezing.
- `Screens.flowOf`: slim 4dp chip side padding + auto-fit
  text 9–12sp (`fitSingleLine`), so labels stay whole,
  never cut, on narrow equal cells.
- `Logic.balancedGridCols` + `Screens.chipGrid`: 9 chips in
  a 4-wide grid become 3+3+3, 6 become 3+3, 5 become 3+2.
- No option removed: resolution keeps Original–480p,
  framerate keeps Original–12fps. Colours/layout/features
  otherwise unchanged.
- Version 1.14.17 / versionCode 97 in `app/build.gradle` and
  `AndroidManifest.xml`; new v1.14.17 changelog entry first.
- `ZYRO_COMPRESS_COMPLETE_LIST.txt` updated to v1.14.17/97
  with new APK SHA and refreshed line counts.

## Evidence
- `./run-tests.sh` exit 0: 100 classes passed, failed none.
  New Ui11417Test 29 checks (one-line plans for both owner
  rows, balanced/no-orphan plans, grid cols, flow wiring,
  options kept, update.json still v1.14.16). Older tests'
  version/changelog assertions shifted to 97/1.14.17.
  Full-source compile PASS.
- Signed APK original key (build fail-closed), apksigner
  verify v2+v3 true, zipalign OK:
  `Zyro-Compress-v1.14.17.apk` (root and `dist/`, identical),
  4,547,214 bytes, SHA-256
  `0185f8ee6eaba051dc1ce0288b16b36dfb7574979b3223d829fda529c9abb3d9`,
  package `com.zyro.compress`, versionCode 97, minSdk 24,
  targetSdk 36.

## NOT TESTED / pending
- Device NOT TESTED (owner Samsung S23 Plus check pending).
  Chip fit at his font scale is NOT TESTED on device.
- Not released: publish only when owner says release.
- Not claimed perfect.
