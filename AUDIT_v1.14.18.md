# AUDIT v1.14.18 — Files redesign (HELD)

Status: local HELD, not released/published/pushed. `update.json`
untouched (still v1.14.16, versionCode 96, the published
Latest). APK/TXT not sent to owner. Includes v1.14.17 chip
orphan fix and crash reporting unchanged. Matched against
`previews/files-samsung-preview.png` (owner approved).

## Implemented

1. Files home (Manager landing): big "Files" title once
   (30sp) + pink PRO pill + gear in the Screens shell,
   Manager | Output Folder segment unchanged in place with a
   white selected pill in both themes. Categories card
   Downloads (teal), Images (pink), Audio (violet), Videos
   (coral) with round tint icons; Downloads filters the real
   Download folder (`Logic.isDownloadPath`), the rest open
   their Manager type lists. Folders and Favourites entries
   with real counts beside the categories. Storage card reads
   real internal storage via `StatFs` (used/total GB, percent
   used, pink-coral progress bar); tap opens the folder list.
   Recent files row shows the 4 newest real media thumbnails
   through the existing MediaStore/thumbnail pipeline with
   names under them; tap opens the full GalleryViewer (audio
   keeps its mini player), "See all" opens the Recent list.
   Search and the Recent/Videos/Audio/Images/Folders chips
   live in the lists (breadcrumb search icon reveals search),
   so every list stays reachable; the home replaces the chip
   row with categories as in the preview.
2. Folder list: breadcrumb pill (home icon > coral place
   name, tap returns to Files home) with item count and a
   search icon, All filter dropdown (All/Videos/Audio/Images,
   real type filter for folders and media), Sort menu
   Name/Date/Size/Type/Duration plus a direction arrow
   toggle; sorting really reorders folder rows and media
   grids (Type groups Audio/Images/Videos, folders by main
   type). Folder rows: yellow folder icon, name, date
   ("31 Dec 9:52 am"), item count right, hairline divider;
   tap opens that folder's media list (existing bucket
   filter), Back returns to the folder list, then home.
   Dedicated Manager chip/list scroll positions (v1.14.14)
   survive Manager <-> Output Folder switches, including the
   home/list place, tab, folder, filters and sort direction.
3. Selection (browse): "N selected" count pill (tap selects
   all visible) + Cancel pill, pink circle-check on media
   cells, date sections and folder rows (folder long-press
   or tap in selection mode selects everything inside it),
   bottom floating dark pill in both themes:
   Compress (pink) | Share | Open | Delete | More. More card
   (bottom right, preview style): Details with real
   name/size/date/type/path and dimensions (MediaStore
   WIDTH/HEIGHT now queried) or duration, multi-select
   summary with total size and type counts; Compress sends
   many videos to the real Batch setup, one video to Quick
   Compress setup, audio to Compress Audio setup, image to
   image compress; same-type audio/image multiples and mixed
   selections use the first file with an honest toast;
   Favourites persists media URIs in Store prefs, shows in a
   real Favourites list from the home entry (tap viewer),
   Remove favourite unfavourites, deleted files drop out,
   settings reset keeps favourites. Picker selection bar
   (Clear/Next) and mini preview are unchanged.
4. Dark navy and light palettes both follow the preview;
   no tick marks on ordinary buttons/chips/menus (selection
   circle-check is the approved exception), no orange
   primary, no green theme, English UI, one-name screens,
   tap-only tab switching, full GalleryViewer only in
   Manager + Output Folder, tool path rule untouched, dock
   hide/show on scroll and keyboard/selection suppression
   untouched, chunked list rendering preserved (folder
   circles repaint in one scan, home is light).

## Files changed

- `FileManager.java` — home, breadcrumb, filter/sort menus,
  folder rows/selection, selection header/bar, More/Details/
  Compress/Favourites, downloads/favourites/type filters,
  Type sort + direction, dimensions query.
- `Screens.java` — big Files title, PRO pill, white segment
  pill + track shade.
- `Ui.java` — download/more/phone/imageLine/videoLine/
  folderYellow icons, slim bar label-colour overload.
- `Logic.java` — storage percent/GB, download detection,
  favourites encode/decode/toggle, compress route, sort
  label, v1.14.18 changelog first.
- `Store.java` — favouriteKeys prefs, reset keeps them.
- `app/build.gradle`, `AndroidManifest.xml` — 98 / 1.14.18.
- `tests/Ui11418Test.java` new; `run-tests.sh` runs it.
  Older tests: version/changelog assertions shifted to
  98/1.14.18. Seven assertions superseded by the approved
  preview were updated to the new truth (title 30sp/fixed
  52dp row, sort menu instead of "Sort:" text, yellow folder
  row instead of cover+chevron, white segment pill, "more"
  icon now real and used).
- `ZYRO_COMPRESS_COMPLETE_LIST.txt` — v1.14.18, APK size/SHA,
  Files redesign, refreshed line counts.

## Evidence

- `./run-tests.sh` exit 0: 101 classes passed, failed none.
  New Ui11418Test 77 checks (storage maths, GB format,
  download detection, favourites encode/toggle, compress
  routes, sort labels, home/folder/selection wiring,
  preserved scroll/viewer/picker rules, update.json still
  v1.14.16). Full-source compile PASS inside the suite.
- Signed APK original key via existing `build-apk.sh`
  (fail-closed), apksigner verify v2+v3 true, zipalign OK:
  `Zyro-Compress-v1.14.18.apk` (root and `dist/`, identical),
  4,563,598 bytes, SHA-256
  `b6cbd63550b60fabb2cbed6ab939caa1d2013de3e8620f58c15fc7595307f72b`,
  package `com.zyro.compress`, versionCode 98, minSdk 24,
  targetSdk 36.

## NOT TESTED / pending

- Device NOT TESTED (owner Samsung S23 Plus check pending):
  home layout at his font scale, storage numbers against
  Settings, recent thumbnails, folder dates/counts, sort
  direction feel, selection bar and More card position,
  Compress routes into Batch/Quick/Audio/Image, Favourites
  persistence across restart.
- Not released: publish only when owner says release.
- Not claimed perfect.
