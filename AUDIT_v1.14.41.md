# AUDIT v1.14.41 — Compact Samsung menu (HELD)

Status: HELD local, release nahi hua (held v1.14.40
shaamil). Published Latest v1.14.39, `update.json`
untouched. Owner ko APK/TXT nahi bhejna, sirf status;
"Release" bolne par hi publish + APK/TXT jayega.

## Owner issue
3-dot menu bara khul jata hai, Samsung jaisa nahi.
Audio, video, image teeno mein jitna ho sake perfect
chhota Samsung style karo, baaki sab menu bhi dekho,
kahin aur error create mat karo.

## Jad
Har popup menu 252dp chaura card tha. Viewer/audio row
12dp top+bottom padding + 21dp icon (~48dp), Files row
52dp + 22dp icon + 15.5sp naam, card padding 10dp,
corner 22-26dp. Height screen-24dp tak ja sakti thi,
is liye 12 items wala video menu takreeban poori screen
gher leta tha aur right side khaali jagah rehti thi.

## Kya kiya
- Ek compact size system `Logic.MENU_*`: row 42dp,
  icon 19dp, naam 14sp ek line, card padding 6dp,
  gol kone 20dp.
- Width naam ke mutabiq: `Ui.menuWidthPx` sab se lambe
  label ko asal measure karta hai, 176-228dp clamp,
  screen se bahar nahi. Khaali right jagah khatam.
- Height cap screen ka takreeban 62%
  (`Logic.menuMaxHeightDp`), zyada items par menu ke
  andar scroll, poori screen nahi gherta. Files menu
  mein pehle scroll tha hi nahi, ab hai.
- Sab menu par yehi: video/image viewer, audio player,
  Files menu, Show, Sort by, selection More, Output
  Folder choose-tool (216dp, list cap 210dp, sort row
  44dp). Dark+light saaf, tick nahi, selected sirf
  highlight, button ke paas khulta hai waisa hi.
- Baaki kuch nahi toda: Details, Share, Open, Delete
  aur har tool waisay hi, menu band karke action chalta
  hai jaisa pehle tha.

## Evidence (CONFIRMED)
- Full suite 124 classes passed, failed none (naya
  Ui11441Test 51 checks; purane tests version/changelog
  shift), full-source compile PASS.
- Signed APK original key fail-closed, apksigner verify
  + zipalign OK: Zyro-Compress-v1.14.41.apk,
  4,616,846 bytes, SHA-256
  f5a8d069124fa4eff415b99af644c553dfa3f53cbb90c4c7b1e603deef946fd6,
  versionCode 121, minSdk 24, targetSdk 36.
- Changelog + ZYRO_COMPRESS_COMPLETE_LIST.txt update.

## NOT TESTED
Device par nahi chala — menu ka asal size/feel, lamba
naam fit, andar scroll aur button ke paas khulna owner
ke Samsung S23 Plus check ke baad hi confirm hoga.
Perfect claim nahi.
