# Zyro Compress v1.14.12 / versionCode 92 — HELD audit

Status: local HELD only. Nothing released, published or pushed.
`update.json` untouched (still v1.14.11). APK/TXT not sent to owner.

## Owner direction
v1.14.11 graphite palette bakwas — pehla wala colour wapas
karo, wo behtar tha. Revert ONLY v1.14.11 colour changes back
to v1.14.10 palette exact. v1.14.10 fixes rakho: Pro ek pink,
Compress title, slim dock, slim selection bar.

## Revert (exact v1.14.10 values, verified against its APK dex)
- Dark navy: page gradient #10142B to #0B0E20, white text,
  muted #B9BED6, card #232842, border #343A5E, chip #2A3050,
  glass gradient #232842 to #1D2240, dock #1D2240.
- Light: #F6F7FB page, white cards, text #14172B,
  muted #6A7086, border #E3E6EF, chip #EEF0F6.
- Pink Pro #E84FA3 everywhere (v1.14.10 fix kept);
  coral accent #C93318, coral text dark #FF8A70.
- Gradient fills back: premium button #D63A1F/CORAL/#B92E14,
  hero #FF3D5A to #FF7A45, premium gradient #7C4DFF to
  #E5482E, sheet/glass/logo gradients, backdrop glow
  (glowShader, exact old strength/positions).
- Selected chips inverse (white dark / ink light), picker
  segment white pill ink text, Files segment #2A3050 dark /
  white light, dock active coral, selected tint #2A3050 dark /
  #FFE3E3 light, Next ink light / white dark (v1.14.10),
  toggle violet #6C5CE7, icon tile slate #25273B / #ECEEF6,
  PASS badge coral family, window bg #F6F7FB / #0B0E20.
- Graphite tokens (#101318/#1B222C/#F5F6F8/#171C24 etc.)
  gone from app code. Layout/functionality unchanged.

## Files
- `Ui.java`, `Screens.java`, `FileManager.java`,
  `MainActivity.java`, `Logic.java` (changelog, toggle),
  themes.xml x4, gradle+manifest 92/1.14.12.
- `tests/Ui11411Test.java` rewritten as revert assertions,
  new `tests/Ui11412Test.java` (25 checks), run-tests.sh;
  older tests version/changelog shifted and palette
  assertions restored to pre-v1.14.11 values.
- `ZYRO_COMPRESS_COMPLETE_LIST.txt` updated.

## Evidence
- `./run-tests.sh` exit 0, **95 classes passed**, failed:
  none. Ui11412Test 25 checks.
- Full-source compile PASS via build-apk.sh (aapt2, javac,
  d8, zipalign, apksigner verify, cert matches original,
  fail-closed).
- APK: `Zyro-Compress-v1.14.12.apk`, 4,539,022 bytes,
  SHA-256
  `eb77f0abe4d2aeac641f5d24e5665ff116a154e97682ed72d9542b535cfda393`,
  package `com.zyro.compress`, versionCode 92,
  versionName 1.14.12, minSdk 24, targetSdk 36.

## NOT TESTED
Device NOT TESTED — restored navy/coral colours on owner's
Samsung S23 Plus (light and dark) pending. Not claimed perfect.
