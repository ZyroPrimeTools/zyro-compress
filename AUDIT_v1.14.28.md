# AUDIT v1.14.28 / versionCode 108 — HELD local, not released

Owner: Samsung selection vs Zyro selection side by side. Hamari pink
row fill, pill header aur moti kaali bottom bar bakwas; Samsung halka
liquid, pro level. Correction: pink acha nahi lag raha, Samsung wala
colour do — selection tick, Compress highlight, Files selection
accents sab Samsung blue (#2F7CF6), pink selection mein bilkul nahi;
PRO pill bhi blue taake mix na ho.

## Changes
- `Ui.SELECTION_BLUE = 0xFF2F7CF6` naya constant. CheckCircleView
  tick disc, `proPillSurface` (Home/Compress/Files/tile badges),
  Settings Pro pill — sab blue.
- FileManager: Compress bar action, grid selected overlay stroke
  (3 jagah), browse badge, menu selected-row tint — sab blue.
  Category/icon artwork ke rang (Images pink icon waghera) selection
  accent nahi, waisay hi rakhe.
- Row pink fill khatam: `paintRowHighlight` ab folder/file row ka
  background hamesha saaf rakhta hai, grid folder cell apni card
  surface rakhta hai (pehle pink ke baad card wapas nahi aata tha).
  Sirf tick gola rang mein hai.
- Selection header Samsung jaisa: left All gola + neeche "All",
  bara 22sp "N selected", right plain 17sp Cancel text. Count pill
  aur Cancel pill dono gaye.
- Screens: selection ke doran Files title/PRO/segment (`head`)
  GONE, selection header un ki jagah; Manager switch par head
  hamesha wapas VISIBLE. FileManager `paintChrome` ab selection
  mein bhi breadcrumb aur All/Sort dikhata hai (pehle chhup jate
  thay), aur selection state Screens ko feed karta hai.
- Bottom bar patli liquid pill: 54dp (picker 58dp waisa hi),
  dark `0xFF2B3049` gehra soft grey, light safed, 12dp sides,
  10dp bottom; actions text colour, Compress blue. Moti kaali
  `0xFF14172B` patti dono themes se gayi.
- Folder icon/tareekh/items alignment waisi hi saaf (divider
  hairline), dark soft, light safed.
- Behaviour unchanged: count sahi (folder = 1), drag select,
  Move/Copy/Share/Delete/More, soft tick animation, dedicated
  scroll, viewer scope, menu button ke paas.

## Evidence
- `./run-tests.sh` exit 0: **111 classes passed, failed none**
  (naya Ui11428Test 30 checks; purane tests version/changelog
  shift, obsolete pink/bar assertions naye design par update,
  stale feed assertions released v1.14.27 par theek).
- Full-source compile PASS.
- Signed APK original key, build fail-closed, apksigner verify +
  zipalign OK (build-apk.sh): `Zyro-Compress-v1.14.28.apk`,
  4,588,174 bytes,
  SHA-256 `395cef52f6791d3866d07be279258851288d6683fece55e19727360cac018770`,
  package `com.zyro.compress`, versionCode 108, minSdk 24,
  targetSdk 36.
- `update.json` untouched (released v1.14.27). Kuch publish/push
  nahi hua, APK/TXT owner ko nahi bheje.

## NOT TESTED
Device par nahi chala: header layout, head hide/show par list jump
na hona, blue tick/bar feel dark+light owner ke Samsung S23 Plus
check ke baad hi confirm hoga. Perfect claim nahi.
