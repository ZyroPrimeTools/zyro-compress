# AUDIT v1.14.38 — Player ghost + fit fix (HELD)

Status: HELD local, release nahi hua. Published Latest
v1.14.36, `update.json` untouched. Owner ko APK/TXT nahi
bhejna, sirf status; "Release" bolne par hi publish +
APK/TXT jayega. Held v1.14.37 artwork shaamil hai.

## Owner pics issues
1. Audio player par doosri screen (image viewer filmstrip/
   naam) ghost overlap, double text.
2. Neeche Share/Open patti kati hui, poori nahi dikhti,
   neeche kaali patti kuch screens par.
3. Bina cover audio artwork har jagah confirm.

## Jad (root causes)
- Do full-screen dialog windows stack ho sakte thay aur
  black fullscreen theme ka dim/window-animation band nahi
  tha; kuch jagah `getAttributes().windowAnimations = 0`
  bina `setAttributes` ke tha. Purani screen nayi ke upar
  ek frame ghost karti thi.
- Cover fixed 320dp tha; top bar + 2-line naam + meta +
  count + seek + controls + speed row + queue + Share/Open
  mila kar column phone se lamba tha, is liye bottom patti
  screen edge par kat-ti thi aur neeche kaali strip dikhti
  thi. Queue panel translucent (F2 alpha) aur insets
  padding ke baghair tha.

## Kya kiya
- Ek waqt ek hi full-screen window: `AudioPlayer.show`
  pehle `GalleryViewer.closeAttached()`, `GalleryViewer
  .show` pehle `AudioPlayer.closeAttached()`, dono apna
  purana attached bhi band karte hain.
- Naya `Ui.fullScreenDialogWindow`: PixelFormat.OPAQUE,
  dimAmount 0, FLAG_DIM_BEHIND clear, windowAnimations 0
  setAttributes ke saath show se pehle, opaque background,
  edge-to-edge. Audio player, Gallery viewer aur tool
  fullscreen teeno isi par. Poori app audit: baaki sheets/
  menus pehle se windowAnimations 0 + setAttributes par
  hain (dim sirf asal sheets par, jaan boojh kar).
- Fit: `Logic.playerArtworkDp(widthDp, heightDp,
  fontScale)` pehle saari fixed rows reserve karta hai
  (596dp + font scale), cover bachi jagah se banta hai
  (S23 Plus ~411x891dp par ~295dp, poora player fit).
  Naam minLines=2 reserved, 2 line saaf kata nahi, layout
  jump nahi. Middle column (cover..speed row) sirf chhoti
  screen par scroll, queue + Share/Open pinned poori
  gesture bar se upar insets padding ke saath.
- Queue panel opaque (FF) + system-bar insets padding.
  Kaali patti player/queue/tool fullscreen kahin nahi,
  light mein safed dark mein dark neeche tak.
- Bina cover artwork v1.14.37 wali confirm: grid/list/
  recent/picker/player/queue/Output/filmstrip, asal cover
  jeet-ta hai (Ui11437Test + Ui11438Test checks).

## Evidence
- Full suite 121 classes passed, failed none (naya
  Ui11438Test 42 checks; purane tests version/changelog
  shift), full-source compile PASS.
- Signed APK original key fail-closed, apksigner verify +
  zipalign build script mein: Zyro-Compress-v1.14.38.apk,
  4,616,846 bytes, SHA-256
  7e890551dfd238416fe303b72f8d688618472cd994e61adc948f64e792f68df6,
  versionCode 118, minSdk 24, targetSdk 36.

## NOT TESTED
Device par nahi chala: ghost gayab hona, bottom patti poori
fit, kaali patti na hona light+dark, lamba naam 2 line —
owner ke Samsung S23 Plus check ke baad hi confirm hoga.
Perfect claim nahi.
