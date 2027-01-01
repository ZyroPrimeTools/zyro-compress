# Zyro Compress v1.14.10 / versionCode 90 — HELD audit

Status: local HELD only. Nothing released, published or pushed.
`update.json` untouched (still v1.14.9). APK/TXT not sent to owner.

## Owner light-mode screenshots
1. Picker selection Next bar bakwas (huge white pill, huge
   orange Next blob, 80 selected).
2. Dock taskbar joke: huge white pill in light mode.
3. Pro button colour alag alag: Home/Compress pink, Files
   orange-red. Ek colour karo.
4. Home par "Zyro Compress" title ok hai, par Compress tab
   par sirf "Compress" likho kyunke us mein Compress ke tools
   hain. Baaki theek hai — only these, nothing else touched.

## Root causes (CONFIRMED in code)
1. Pro split: Home/Compress header used solid pink
   `0xFFE84FA3`; Files header used `Ui.gradient` (coral),
   so Files Pro read orange-red. Settings premium Pro pill
   used a violet-coral gradient.
2. One shared header hard-coded "Zyro Compress" for both
   Home and Compress hub.
3. Dock was 72dp tall, 8dp sides, 6dp padding, full-height
   selected oval in pale `#FFECEC`, weak light border
   `#E3E6EF` on the `#F6F7FB` page — in light mode it read
   as a huge blank white taskbar. Dark hid the same size.
4. Selection bar was 62dp, 8dp sides, Next 92x48dp coral
   gradient at 15.5sp — the orange blob in the screenshot.

## Fix (only these four)
- `Ui.proPillSurface`: one pink (`Ui.PINK` #E84FA3) Pro pill
  surface used by Home/Compress header, Files header and
  tile Pro badges; Settings premium Pro pill solid pink.
  Same pink all tabs, both themes.
- `MainActivity.header(title, subtitle, showLogo)` overload;
  Home keeps "Zyro Compress", Compress hub passes
  "Compress" only, Files keeps "Files"/"Output Folder".
- Dock slim premium: 64dp height, 14dp side margins, 12dp
  bottom margin, 5dp padding, 21dp icon, 10.5sp label, 4dp
  dot, selected tint an inset pill (3dp side / 2dp vertical
  margins, light `#FFE3E3`, dark `#2A3050` unchanged),
  floating surface light border deepened to `#D9DEEA`,
  soft shadow elevation 8. Both themes same geometry.
- Picker selection bar slim premium pill: 58dp height, 14dp
  sides, 12dp bottom, 5dp padding, count+total left
  (13sp/10.5sp), Clear 54x48dp, Next refined 82x46dp at
  14.5sp, ink pill in light / white pill in dark (same
  family as Smart Scan "Compress selected"), no orange
  blob. Browse Share/Open/Delete actions 48dp to fit.
  Disabled Next state unchanged.
- Nothing else changed: tools, layout, logic, names,
  viewer, picker paths, swipe rules all untouched.

## Files
- `Ui.java` (proPillSurface, floating border),
  `MainActivity.java` (header title, Pro, slim dock),
  `Screens.java` (Compress title, Files/tile/Settings Pro),
  `FileManager.java` (selection bar), `Logic.java`
  changelog, gradle+manifest 90/1.14.10.
- New `tests/Ui11410Test.java` (32 checks), run-tests.sh;
  older tests' version/changelog assertions shifted and
  obsolete dock/selection dimension assertions updated
  (Ui174/182/184/1121/1127/1128/1132/1133/1135/1136/1139).
- `ZYRO_COMPRESS_COMPLETE_LIST.txt` updated.

## Evidence
- `./run-tests.sh` exit 0, **93 classes passed**, failed:
  none. Ui11410Test 32 checks.
- Full-source compile PASS via build-apk.sh (aapt2, javac,
  d8, zipalign, apksigner verify, cert matches original,
  fail-closed).
- APK: `Zyro-Compress-v1.14.10.apk`, 4,539,022 bytes,
  SHA-256
  `9707fef829b9cbd54149e5477adac3af50a23211cd3f3a4e6a1f16bff8d7357f`,
  package `com.zyro.compress`, versionCode 90,
  versionName 1.14.10, minSdk 24, targetSdk 36.

## NOT TESTED
Device NOT TESTED — dock/selection-bar feel and Pro colour
on owner's Samsung S23 Plus (light and dark) pending.
Not claimed perfect.
