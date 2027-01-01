# AUDIT v1.14.21 — Files depth from Samsung My Files video (HELD)

Owner video: Samsung My Files. Seekha, copy nahi, apna version.
Held local build, no release/publish/push. `update.json`
untouched (released v1.14.20). APK/TXT not sent — status only.

## Implemented (sab asal, fake kuch nahi)
1. Collapsing title: bara Files title scroll ke saath soft
   30sp -> 21sp, title row 52dp -> 40dp, upar chipka rehta
   hai. Continuous shrink, alpha hamesha 1, ghost/blink nahi.
   Scroll feed ViewTreeObserver se hai taake dock listener
   (setOnScrollChangeListener ka malik) na toote. Output
   Folder par title poora wapas.
2. Nested folder navigation: MediaStore RELATIVE_PATH se
   asal path. Folder tap = andar, subfolder tap = aur andar,
   direct files "Files" section mein neeche. Breadcrumb
   Home > Internal storage > DCIM > Camera side-scroll strip,
   har hissa tap-to-jump, aakhri coral highlight, Back ek
   folder upar. Fake path kahin nahi: jo MediaStore ne nahi
   diya woh dikhaya nahi. Tool picker flat leaf folders aur
   path rule waisa hi (picker browse code nahi parhta).
3. Essentials filter: All menu mein All | Essentials |
   Videos | Audio | Images. Essentials = DCIM, Download(s),
   Movies, Music, Pictures, Ringtones, ZyroCompress,
   Documents, Recordings, Notifications, Alarms, Podcasts,
   Audiobooks, Screenshots, Screen recordings. Folder list
   aur media lists dono par asal filter.
4. Back-to-top: lambi list (900dp se deep) mein chhota gola
   button, tap smooth top. Selection mein chhupa.
5. Clean menu (teen dot): Select (select mode, bina pick
   ke circles + count pill + Cancel), View: Grid/List asal
   toggle (folder cards 2-col / folder rows, media grid /
   media list rows), Settings. Recycle/Share faltu nahi.
   Create folder nahi diya: MediaStore se asal khaali folder
   system grant (SAF tree) ke baghair nahi banta, fake
   placeholder nahi lagaya.
6. Sizes: folder row count ke neeche total size, folder
   grid card count + size, list view file row date + size
   (+ duration).

Dark+light dono, dedicated Manager/Output scroll (folder
path, Essentials, view choice bhi apne slots mein), selection
Compress/Share/Open/Delete/More waisa hi, viewer sirf
Manager+Output, purani chip patti wapas nahi.

## Files
- `Logic.java` (normalizeFolderPath, folderSegments,
  childFolderName, isEssentialFolder, collapseFraction,
  backToTopVisible, changelog v1.14.21)
- `FileManager.java` (nested folders, breadcrumb strip,
  Essentials, menu, select mode, grid/list, sizes,
  back-to-top, scroll feed)
- `Screens.java` (collapsing Files title)
- `Ui.java` (grid icon)
- gradle + manifest 101 / 1.14.21
- `tests/Ui11421Test.java` (52 checks), purane tests
  version/changelog shift aur obsolete assertions naye
  asal design par (breadcrumb scroll, Essentials menu,
  selectMode, released feed v1.14.20)
- `ZYRO_COMPRESS_COMPLETE_LIST.txt`, `run-tests.sh`

## Evidence
- `./run-tests.sh` exit 0, **104 classes passed, failed
  none**, Ui11421Test 52 checks, full-source compile PASS.
- Signed APK original key (build fail-closed, apksigner
  verify, zipalign OK): `Zyro-Compress-v1.14.21.apk`,
  4,567,694 bytes,
  SHA-256 `aa4f0f1dfeefdbbc01998b7a177a1ae4053441e5c476979660affa290a45d76d`,
  package `com.zyro.compress`, versionCode 101,
  minSdk 24, targetSdk 36.

## NOT TESTED
- Device NOT TESTED — owner Samsung S23 Plus par nested
  folder depth, breadcrumb jump, Essentials list, grid/list
  toggle, collapsing title feel, back-to-top confirm hoga.
  Perfect claim nahi.
