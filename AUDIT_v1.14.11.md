# Zyro Compress v1.14.11 / versionCode 91 — HELD audit

Status: local HELD only. Nothing released, published or pushed.
`update.json` untouched (still v1.14.9). APK/TXT not sent to owner.
Includes held v1.14.10 fixes (slim dock/selection bar, one pink
Pro, Compress tab title).

## Owner direction
ChatGPT palette approved by owner, accent Pro pink identity rakho
(cyan nahi): Dark graphite + Light soft white, proper Premium
Adaptive Color System, dono themes visual match. Sirf background
nahi, cards, buttons, borders, text, navigation sab coordinated.
No gradients everywhere, no glow, subtle shadows, layered
surfaces. Layout/functionality bilkul waisi, sirf colors.

## Palette applied (exact)
- Dark: bg #101318, secondary #151A21, cards #1B222C,
  elevated #222B36, borders #2B3440, text #F4F6F8,
  secondary text #A1AAB6.
- Light: bg #F5F6F8, secondary #EEF1F5, cards #FFFFFF,
  elevated #FFFFFF, borders #E3E7ED, text #171C24,
  secondary text #687385.
- Accent single pink #E84FA3: Pro pill, selected chips,
  Manager/Output and All/Folder segments, primary buttons,
  premium Compress button, Get Premium, hero, Next, dock
  active icon/label/dot, checkboxes, toggle on, sliders,
  seek/progress, logo bars, crop handles.
- Accent text variants for small-text contrast only:
  light #C2187A, dark #FF9CCB. Fills stay #E84FA3.
- Success #16A36A (PASS badge), warning #E9A23B,
  error #E05252 (job errors, remove/delete), info #3989E8.
- Navy dark khatam, coral/orange-red khatam, backdrop glow
  removed, gradient fills removed (primary, premium button,
  hero, Get Premium, toggle, sheets, cards, dock, back ring).
- Icon tile artwork colours kept; tile surface now elevated
  graphite (dark) / secondary soft white (light).
- Window/splash background: light #F5F6F8, night #101318.
- Palette class gained secondary/elevated layers; every screen
  (Home, Compress, Files, picker, dialogs, sheets, Settings,
  tools) reads the same tokens. No layout/logic change.

## Contrast notes (computed)
- Dark text on bg ~15.9:1, dark muted on bg 7.92:1.
- Light text on bg >14:1, light muted on bg 4.43:1
  (owner palette exact value kept).
- Accent text light 5.24:1, dark 8.29:1 on card.

## Files
- `Ui.java` (tokens, palettes, surfaces, chips, toggle, seek,
  pass badge, backdrop, logo, hero, back button),
  `Screens.java`, `FileManager.java`, `MainActivity.java`
  (dock), `Logic.java` (changelog, toggle track),
  themes.xml x4, gradle+manifest 91/1.14.11.
- New `tests/Ui11411Test.java` (28 checks), run-tests.sh;
  older tests' version/changelog assertions shifted and
  obsolete navy/coral/gradient colour assertions updated to
  the new exact palette.
- `ZYRO_COMPRESS_COMPLETE_LIST.txt` updated.

## Evidence
- `./run-tests.sh` exit 0, **94 classes passed**, failed:
  none. Ui11411Test 28 checks.
- Full-source compile PASS via build-apk.sh (aapt2, javac,
  d8, zipalign, apksigner verify, cert matches original,
  fail-closed).
- APK: `Zyro-Compress-v1.14.11.apk`, 4,539,022 bytes,
  SHA-256
  `1d1e48b629842f94f0d7767d06a603670f1a616d81a2d988e131df5945d776c9`,
  package `com.zyro.compress`, versionCode 91,
  versionName 1.14.11, minSdk 24, targetSdk 36.

## NOT TESTED
Device NOT TESTED — graphite/soft-white feel, pink selected
states and dock on owner's Samsung S23 Plus (light and dark)
pending. Not claimed perfect.
