# AUDIT v1.14.36 — Audio player Samsung Music level (HELD)

Status: HELD local, release nahi hua. Published Latest v1.14.34,
`update.json` untouched. Owner ko APK/TXT nahi bhejna, sirf status;
"Release" bolne par hi publish + APK/TXT jayega. Includes held
v1.14.35.

## Owner ask
Samsung audio player video dikhaya: hamare liye kitna perfect ban
sakta hai dekho aur banao, apni pehchan ke saath, copy nahi.

## Kya kiya
- **Blurred cover backdrop:** palette gradient ke upar cover art
  ka tiny downscaled (32px) bitmap poori screen CENTER_CROP,
  filtering se soft blur; upar palette scrim gradient
  (`Logic.audioBackdropAlpha` dark 150 / light 96,
  `Logic.audioScrimAlpha` dark 168 / light 196) taake har
  naam/button dark+light saaf parha jaye. Art na ho to backdrop
  GONE, saaf palette gradient + music tile waisa hi.
- **Queue:** Share/Open patti ke upar queue peek bar ("Up next:
  …", shuffle/repeat/last ke hisaab se asal text). Tap ya pull-up
  par full queue sheet (handle, "Queue · N tracks", close),
  visible-audio list scrollable, chalti track blue tint highlight
  + play nishan, tap se wahi track chal jata hai (sheet khuli
  rehti hai, highlight badal jata hai), header pull-down / close /
  back se wapas player. Open par playing row view mein scroll.
  Transition sirf translation, alpha hamesha 1 (ghost rule).
- **Shuffle:** controls row ab shuffle | previous | play | next |
  repeat (Samsung tarteeb, apni pehchan). Shuffle completion aur
  manual next dono par doosri track (`Logic.shuffleNextIndex`,
  kabhi wahi nahi jab doosri ho), repeat-one shuffle par jeet-ta
  hai, repeat-off mein sab chal jayein to ruk jata hai. Pichla
  shuffle mein asal play history se wapas jata hai.
- **Repeat:** icon button, on = Samsung blue, repeat-one par "1"
  badge, toast mein asal label.
- **Favourite heart:** speed ke saath heart, asal save wahi
  `Store.Prefs.favouriteKeys` list jo Files Favourites use karta
  hai, key = media URI string (Item.key() jaisi). Bhara blue heart
  = favourite, khaali = nahi. Toast Added/Removed.
- **Title/artist:** retriever se `METADATA_KEY_TITLE/ARTIST` asal;
  ho to wahi naam + artist meta mein, na ho ya `<unknown>` ho to
  imaandaar file naam, artist kabhi invent nahi
  (`Logic.trackDisplayTitle/Meta`). Queue/peek naam bhi update.
- **Waisa hi rakha:** seek, speed, volume/mute, agla/pichla,
  top menu sirf audio tools poore naam button ke paas, neeche
  Share/Open patti (owner ne theek kahi thi), PlaybackGuard
  (background pause, khud start kabhi nahi), edge-to-edge koi
  kaali patti nahi, pink kahin nahi.
- **Icons:** Ui mein naye shuffle, repeat, heart, heartFill,
  queue (apne draw kiye hue, copy nahi).

## Evidence (CONFIRMED)
- `./run-tests.sh` exit 0: **119 classes passed, failed none**
  (naya Ui11436Test 165 checks; purane tests version/changelog
  index shift, Ui11435 layout-bar check rootCol par update),
  full-source compile PASS.
- Signed APK original key fail-closed (build script cert SHA
  verify + zipalign): `Zyro-Compress-v1.14.36.apk`,
  4,612,750 bytes, SHA-256
  `f4bd5549f3f403bfb62cc54024123b7160e9aaa9b43fcd53a55405395805f71c`,
  package `com.zyro.compress`, versionCode 116, minSdk 24,
  targetSdk 36.
- Changelog (Logic first line v1.14.36, Zayed Ali credit),
  ZYRO_COMPRESS_COMPLETE_LIST.txt update.

## NOT TESTED
Device par nahi chala: backdrop blur/readability dark+light,
queue pull-up/pull-down feel, lambi queue scroll, shuffle/
favourite asal phone par, title/artist asal files par — owner ke
Samsung S23 Plus check ke baad hi confirm hoga. Perfect claim nahi.
