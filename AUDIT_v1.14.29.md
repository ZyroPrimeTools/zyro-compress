# AUDIT v1.14.29 / versionCode 109 — HELD local, not released

Owner Samsung video confirm: bara title + free space, scroll par
header tairti gole pill (back left gola, search+menu right pill),
breadcrumb upar sticky, selection scroll par All/count aur Cancel
tairti pill, selected ke neeche total size, drag select, nested
folder breadcrumb side scroll.

## Confirm — pehle se tha
- Breadcrumb sticky tha (scroll list se bahar, page column mein),
  nested path side-scroll, aakhri hissa poora dikhta hai.
- Bara title scroll par soft chhota hota tha, drag select,
  Move/Copy, Samsung blue selection — sab waisay hi.

## Missing tha, lagaya
- Free space: Screens Files head mein bara title ke neeche asal
  free space line, `StatFs.getAvailableBytes()` live,
  `Logic.freeSpaceLabel` ("119 GB free" style). Jagah dono
  segment states mein reserved (Output mein INVISIBLE), header
  jump nahi karta.
- Floating pill header: `FileManager.paintFloatingChrome(scrollY)`,
  threshold 160dp (`Logic.floatingHeaderVisible`). Scrolled deep
  par back gola circle left par aata hai (asal `handleBack`),
  search+menu ek holder (`crumbActions`) mein hain jo ek
  floating round pill ban jata hai, breadcrumb beech mein sticky
  saaf. Ek surface swap alpha 1 par, doosri copy kabhi nahi,
  double/ghost nahi. Top par wapas saaf purani shakal.
- Selection floating pill: scroll par selection header round
  liquid surface + shadow + margins le leta hai (All+count left,
  Cancel right), top par transparent.
- Selected total size: count ke neeche `selHeaderSize`, asal
  `Logic.formatBytes(total)` expanded selection se, 0 par khaali.
- Version 1.14.29/109 gradle+manifest, changelog pehli line,
  TXT update. `update.json` untouched (released v1.14.27).

## Evidence
- `./run-tests.sh` exit 0: **112 classes passed, failed none**
  (naya Ui11429Test 32 checks; purane tests version/changelog
  shift).
- Full-source compile PASS (run-tests.sh ke andar).
- Signed APK original key, apksigner v2+v3 verify, zipalign OK:
  `Zyro-Compress-v1.14.29.apk`, 4,588,174 bytes,
  SHA-256 `c7a9f6e12d89b84b23ea9fbf22946b2617802dc2b69e9ee4d21e2f4c06e302b1`,
  package `com.zyro.compress`, versionCode 109, minSdk 24,
  targetSdk 36.
- Kuch publish/push nahi hua, APK/TXT owner ko nahi bheje.

## NOT TESTED
Device par nahi chala: floating pill morph feel, back circle
aane par breadcrumb width shift, selection pill margins par list
jump na hona, free-space number owner ke Samsung S23 Plus check
ke baad hi confirm hoga. Perfect claim nahi.
