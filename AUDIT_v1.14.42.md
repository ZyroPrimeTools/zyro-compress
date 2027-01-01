# AUDIT v1.14.42 — Ghost har jagah jad fix (HELD)

Status: HELD local, release nahi hua (held v1.14.40-41
shaamil). Published Latest v1.14.39, `update.json`
untouched. Owner ko APK/TXT nahi bhejna, sirf status;
"Release" bolne par hi publish + APK/TXT jayega.

## Owner issue
Video ghoor se: har cheez double/ghost — Files title
double, breadcrumb double, Manager/Output segment
double, dock double, queue player par overlap, menu
translucent ghost, scroll par header double.

## Jad (code saboot)
Screen badlav v1.14.39 se instant tha, lekin chhoti
travelling motion har jagah zinda thi, aur har ek
apne text ki doosri offset copy paint karti thi:
- `Ui.pressable` press scale har row/button par,
  scroll ke beech bhi.
- Dock/selection bar 260ms slide, segment pill slide,
  queue panel slide, Output menu panel slide,
  selection bar rise, toast/banner rise/sink,
  segment settle scale.
- Count text 1.12 scale, tick badge 0.4 scale,
  viewer stage 26dp slide, sort value slide.
- Files title har scroll frame par `setTextSize`
  (collapse), breadcrumb back gola GONE->VISIBLE par
  pill resize/shift, selection header margins badalte
  thay.
- Theme mein window animation band nahi thi.

## Kya kiya
- Press answer sirf clipped ripple; pressable sirf
  rest transform guarantee karta hai.
- Dock, selection bar, segment pill, queue, menu
  panel, toast/banner, settle: sab instant rest swap.
- Count/badge/stage/sort: koi scale/slide nahi.
- Files title scroll par size kabhi nahi badalta.
- Breadcrumb back jagah hamesha reserved (INVISIBLE),
  selection header margins dono state constant.
- Chaaron theme variants mein
  `windowAnimationStyle @null` + snapshot preview off.
- Menu/sheet surfaces opaque waisay hi, alpha hamesha
  1, har frame ek screen. Dead `motionAnimator` saaf.
- Poori app mein `.animate()` travel kahin nahi bacha
  (sirf cancel); baaki animator sirf in-place hain:
  tick draw, switch knob, progress, zoom, seek/drag.

## Evidence (CONFIRMED)
- Full suite 125 classes passed, failed none (naya
  Ui11442Test 45 checks; purane motion tests instant
  behaviour par shift), full-source compile PASS.
- Signed APK original key fail-closed, apksigner
  v2+v3 verify, zipalign OK:
  Zyro-Compress-v1.14.42.apk, 4,616,846 bytes,
  SHA-256
  74720498efc59807c9dc2ef6d2844117bf96185ecac989cd3f4349a34e4b63dd,
  versionCode 122, minSdk 24, targetSdk 36.
- Changelog + ZYRO_COMPRESS_COMPLETE_LIST.txt update.

## NOT TESTED
Device par nahi chala — title/breadcrumb/segment/
dock/queue/menu double na hona owner ke Samsung
S23 Plus check ke baad hi confirm hoga. Perfect
claim nahi.
