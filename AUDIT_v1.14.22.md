# AUDIT v1.14.22 — Files ghost/overlap fix + breadcrumb Samsung style

HELD local, no release/publish/push. `update.json` untouched
(still released v1.14.21). APK/TXT not sent to owner.

## Owner evidence
Video frames: har transition par double/ghost text — Files
title dohra, Manager/Output dohra, folder rows dohre,
breadcrumb mein Internal storage/DCIM/Screen recordings ek
doosre par chadhe, categories card ghost, list rows overlap.
Breadcrumb screenshots: full-width round pill, home icon left,
`> Internal storage > Download`, last part coloured, long
path side-scrolled with last part fully visible.

## Root cause
Purani screen/list pehle se usi frame remove hoti thi
(`contentHost.removeAllViews`, `holder.removeAllViews`,
`listCol.removeAllViews`), lekin incoming content slide ke
saath alpha 0 se fade bhi hota tha
(`sharedAxisIn/Y`, `fadeThroughIn`, `riseIn`, `fadeOutThen`,
`fadeVisibility`, dock alpha, selection bar alpha, menu panel
alpha, Output sort value alpha, viewer stage alpha).
Slide+fade ek saath = semi-transparent text moving over the
backdrop = double/ghost text in every frame.
Collapsing Files title mein autosize text bhi scroll
`setTextSize` se har frame lad raha tha aur title row height
badalne se neeche ka content shift/repaint hota tha.
Breadcrumb mein home icon scroll strip ke andar tha (lamba
path par ghar gayab) aur count pill ke andar tha.

## Fix
- Har transition alpha-free: translation/scale only, alpha
  hamesha 1. `Ui.sharedAxisIn/Y`, `fadeThroughIn`, `riseIn`,
  `fadeOutThen`, `fadeVisibility` (instant show/hide), dock
  hide/show, selection bar, side panel + scrim, Output sort
  swipe value, Gallery viewer stage. Poori app grep:
  `setAlpha(0`, `.alpha(0`, `.alpha(1f)`, `sequentialFade`
  kahin nahi. Dead `sequentialFade` aur
  `SHARED_AXIS_FADE_*` constants remove.
  `CONTENT_FADE_START_ALPHA = 1f`.
- Audit class: tab switch, Manager/Output, folder andar/bahar,
  categories, sort/filter menu, search, selection, dock —
  sab ek hi alpha-free system par. Ek waqt mein ek screen,
  purani usi frame gayab.
- Breadcrumb Samsung style: full-width round pill (48dp)
  search/menu gole buttons se pehle khatam (weight 1 + spacer,
  overlap nahi), home icon pill ke andar left fixed (scroll
  nahi hota, tap = Files home), phir `> Internal storage >
  folder > subfolder` side-scroll strip, har hissa tap-to-jump,
  aakhri hissa coral bold, lamba path pre-draw par end scroll
  taake aakhri hissa pehle frame se poora dikhe, count pill ke
  andar nahi (detached sink).
- Collapsing title: autosize hata diya, text size half-sp
  steps mein, title row height fixed 52dp, neeche kuch shift
  nahi hota.

## Files changed
`Ui.java`, `Logic.java` (changelog + constants),
`MainActivity.java` (dock), `Screens.java` (panel, sort value,
collapsing title), `FileManager.java` (breadcrumb, selection
bar), `GalleryViewer.java` (stage), gradle+manifest
102/1.14.22, naya `tests/Ui11422Test.java`, purane tests
version/changelog shift + obsolete alpha/count assertions
absence mein badle, `run-tests.sh`, complete list TXT.

## Evidence
- `./run-tests.sh` exit 0: **105 classes passed, failed none**,
  Ui11422Test 44 checks, full-source compile PASS.
- Signed APK original key (build fail-closed), apksigner
  v2+v3 verify, zipalign OK:
  `Zyro-Compress-v1.14.22.apk`, 4,567,694 bytes,
  SHA-256 `f0250d458d4f580c674555d1077accc745e0f1d371e7eb0997a22e228e525dde`,
  package `com.zyro.compress`, versionCode 102,
  minSdk 24, targetSdk 36.

## NOT TESTED
Device NOT TESTED — owner Samsung S23 Plus par asal
transitions (tab, Manager/Output, folder in/out, breadcrumb
long path) confirm hoga. Perfect claim nahi.
