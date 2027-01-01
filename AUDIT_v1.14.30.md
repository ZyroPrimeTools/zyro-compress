# AUDIT v1.14.30 / versionCode 110 — HELD local, not released

Owner screenshot: images grid full screen par nahi, sides se
jagah khaali, cells kinaron tak nahi jate, Yesterday wala akela
cell chhota left par.

## Root cause
`renderFolders` browse mein poori list column par 8dp side
padding lagata tha; folder ke direct files usi column mein
grid banate thay, is liye grid dono taraf 8dp andar tha.
Media lists (Recent/Videos/Audio/Images) pehle se edge-to-edge
theen, sirf folder ke andar wala grid kata hua tha. Har cell
par right margin 2dp tha, aakhri column par bhi, is liye right
edge par bhi halki khaali patti thi; Output pads par margin
tha hi nahi.

## Fix
- Browse list column side padding 0 (picker 16dp waisa hi).
  Folder rows, Files head, date headers apna 16dp inset khud
  rakhte hain (pehle row 8 + column 8 = 16 tha, ab row 16),
  folder grid cards 12dp row padding + 4dp cell margin = 16.
- Media grid poori width edge-to-edge Samsung Gallery jaisa:
  4 column barabar square cells (weight 1, height width/4),
  gap sirf cells ke beech 2dp, pehla cell left edge, aakhri
  cell right edge ko chhoota hai (last column margin 0).
  Pad cells par bhi yehi rule, akela cell wahi size.
- Date section header left aligned 16dp saaf.
- Output Folder grid bhi yehi: last column margin 0, pads
  par bhi beech wala gap rule.
- Picker grid check: 14dp dono taraf barabar (14 left,
  6 + 8 right), design ke mutabiq waisa hi rakha.
- Header/breadcrumb/floating pill/selection waisa hi.
- Version 1.14.30/110 gradle+manifest, changelog pehli line,
  TXT update. `update.json` untouched (released v1.14.29).

## Evidence
- `./run-tests.sh` exit 0: **113 classes passed, failed none**
  (naya Ui11430Test 23 checks; purane tests version/changelog/
  feed shift).
- Full-source compile PASS (run-tests.sh ke andar).
- Signed APK original key, apksigner verify + zipalign OK
  (build-apk.sh fail-closed): `Zyro-Compress-v1.14.30.apk`,
  4,588,174 bytes,
  SHA-256 `49ad773214936316c82c31cc13de5eb1962add4d2ccf949ac85388e1068ceda8`,
  package `com.zyro.compress`, versionCode 110, minSdk 24,
  targetSdk 36.
- Kuch publish/push nahi hua, APK/TXT owner ko nahi bheje.

## NOT TESTED
Device par nahi chala: grid kinaron tak pohonchna, akela cell
size, folder rows ka inset aur Output grid owner ke Samsung
S23 Plus check ke baad hi confirm hoga. Perfect claim nahi.
