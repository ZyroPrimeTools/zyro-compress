# Tool 1 ghost + smooth scroll — architecture fix (held, 2027-01-02)

Owner: v85 video, "main masla scrolling main hai jo achay se soft
smooth scroll nahi ho raha"; ghost sirf Tool 1 main, Home nahi.
Scope: Tool 1 only. Home/main Settings/other tools untouched.

## Root causes (CONFIRMED in code)
1. Permission sheet "Select a video" never dismissed: Allow access
   opened picker ON TOP of it; closing picker uncovered it again
   (video main Allow access bar bar). Literal second window layer.
2. Preview setOnDismissListener overwrote sheetOpen clearing;
   later sheets silently dead.
3. Picker dialog WRAP_CONTENT + drag setLayoutParams height AND
   translationY har MOVE: window resize/re-anchor + poora sheet
   relayout har frame = old+new position ek saath (double layer).
   Expanded height par footer window se bahar clip.
4. Picker grid ScrollView + LinearLayout, 45 thumbnail cells, koi
   recycling nahi: scroll har frame sab measure/draw = jank,
   fling physics bhi kamzor. Collections same.
5. opaque() teen full-screen fills (page+column+scroll) overdraw.
6. Grid-top pull handover bina ACTION_CANCEL; tab switch scroll
   position retained = overlap/jump.

## Fix (CompressVideoScreen.java only + test pins)
- One-dialog registry: naya sheet purana dismiss karta hai;
  permission sheet Allow/Choose se pehle dismiss; Preview stacked
  registry (parent restore, sheetOpen sahi).
- Picker fixed full-screen window, scrim + bottom sheet; window
  drag main kabhi resize nahi. Sheet height collapsed 80% /
  expanded 94%, list weight=1, footer hamesha andar visible.
- Tool1-local drag: height+translation fixed window ke andar,
  release par ek ValueAnimator 200ms settle (ek layer), DOWN par
  cancel. List-top pull handover ACTION_CANCEL ke saath.
- Smooth scroll: Videos recycling GridView (3 col), Collections
  recycling ListView, convertView + holders, native fling,
  setScrollingCacheEnabled(false), cacheColorHint transparent,
  overscroll never, fading edge 0, selector transparent. 45 cap
  + Show more khatam: poori library ek smooth list. Design same:
  14dp rounded cells, white circle blue tick, duration pill,
  segmented Videos|Collections, footer 0 selected/Preview/Done.
- Tab/collection switch list top se start. Selection paint sirf
  visible cells ring/check toggle, thumbnail reload nahi.
- opaque(): page ek dafa theme fill, column/scroll transparent.

## Evidence
- Backup pehle: GHOSTARCH-v1.14.85-2027-01-02-0335-PKT.tar.gz
  SHA-256 60a0af5cf2a9f3fe1577179f37d9e699ac5f844c6a38f48d2bc68a904f285044
- Tests 159/159 classes, Tool01A1Test 355 checks (naye pins:
  one-dialog registry, fixed window, weighted footer, recycling
  grid/list, scroll cache off, no Show more).
- Signed held APK build pass (original key fail-closed),
  dist/Zyro-Compress-v1.14.85.apk SHA-256
  bad898b26456a3d6eb2a0446b830d37706561948ab9f87ff798638e38bd48ec4,
  libzyrolame arm64+arm32. Version abhi 1.14.85/165 held.
- Device NOT TESTED (Samsung S23 Plus par owner check baaki):
  picker drag expand/collapse footer, Videos/Collections fling
  smoothness, permission grant/limited/deny, Preview wapas,
  gear sheet scroll, setup scroll/tab/slider, Cancel, complete.
- Helper audit extra fixes: flatten alpha preserve (audio dim
  0.45 erase ho raha tha), exact-target render sheet dismiss ke
  baad (dim ke neeche rebuild nahi), picker drag/settle hardware
  layer. Flagged shared (touch nahi): attachDockScroll Tool1 par
  122dp padding + stale dock listener, Backdrop/contentHost
  overdraw, MainActivity permission callback clear-first.
- Flag (scope bahar, touch nahi kiya): MainActivity
  onRequestPermissionsResult callback clear-first hardening.
- Release owner ke "Release" par, likely v1.14.86/166.
