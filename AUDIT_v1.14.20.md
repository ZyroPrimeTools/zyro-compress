# AUDIT v1.14.20 — Output Folder chip finger scroll (HELD)

Owner: "Output Folder ke under surf left or right finger scroll rahko."
Held local build, no release/publish/push. `update.json` untouched
(still released v1.14.19). APK/TXT not sent to owner — status only.

## Check pehle (jo pehle se tha)
- Output tool chips pehle se ek `HorizontalScrollView` strip mein thay
  (hamburger fixed left, chips side-scroll), dedicated
  `outputChipScrollX` position Manager se alag, selected chip reveal,
  snap-to-chip-start at rest, chip tap in-place select.
- Kamiyan mili:
  1. Strip vertical list (`ScrollView`) ke andar hai; sideways drag
     parent intercept kar sakta tha, khaas chip se shuru honay wala
     drag (chip DOWN consume karta hai, strip ka touch listener kabhi
     fire nahi hota).
  2. Chip position sirf Manager/Output switch capture par save hoti
     thi; doosre exit paths par purani position reh sakti thi.
  3. Reveal hamesha chip ko left edge par align karta tha — pehle se
     poora dikhne wala chip tap karne par bhi row jump karti thi.
  4. Snap timer finger neeche hotay hue bhi chal sakta tha (hold par
     row khisak jati).

## Fix (sirf yehi change)
- Axis lock strip ke `dispatchTouchEvent` mein (chip se shuru drag bhi
  dikhta hai, chip ka press effect nahi tootta): `Logic.chipDragAxis`
  — sideways drag par parent ko intercept mana (list nahi hilti),
  vertical drag list ko free (chips nahi hilte), slop se neeche
  undecided. Finger up/cancel par intercept wapas normal.
- `hsv.setNestedScrollingEnabled(false)` — vertical list ko nested
  hand-off nahi.
- Position live save: har scroll change aur finger up par
  `outputChipScrollX` update; switch capture waisa hi.
- Reveal `Logic.chipRevealTarget`: sab se chhoti movement jo chip ko
  poora dikhaye; pehle se poora dikhne wala chip row ko bilkul nahi
  hilata; right-clipped chip right edge tak, left-clipped inset tak;
  kabhi half-clipped rest nahi, overscroll nahi.
- Snap finger neeche honay par nahi chalta; finger uthne ke baad
  clean chip start par ease.
- Manager mein purani chip patti wapas nahi aayi (FileManager mein
  HorizontalScrollView hi nahi, test se verified).

## Files
- `Logic.java` (chipDragAxis, chipRevealTarget, changelog v1.14.20)
- `Screens.java` (strip dispatch axis lock, nested off, live save,
  reveal maths, snap finger guard)
- gradle + manifest 100 / 1.14.20
- `tests/Ui11420Test.java` (34 checks), purane tests version/changelog
  index shift, Ui1139 obsolete reveal assertion naye maths par
- `ZYRO_COMPRESS_COMPLETE_LIST.txt`, `run-tests.sh`

## Evidence
- `./run-tests.sh` exit 0, **103 classes passed, failed none**,
  Ui11420Test 34 checks, full-source compile PASS (script ke andar).
- Signed APK original key (build fail-closed), apksigner v2+v3 verify,
  zipalign OK: `Zyro-Compress-v1.14.20.apk`, 4,563,598 bytes,
  SHA-256 `0eac11552df5ec67f24a1484505a0ae55c5810abaacba6a09806c4f4b72db7c5`,
  package `com.zyro.compress`, versionCode 100, minSdk 24, targetSdk 36.

## NOT TESTED
- Device NOT TESTED — owner Samsung S23 Plus par asal finger drag
  (chip se shuru sideways, diagonal, fling, position restore) confirm
  hoga. Perfect claim nahi.
