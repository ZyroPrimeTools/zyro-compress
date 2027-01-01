# Zyro Compress v1.14.8 / versionCode 88 — HELD audit

Status: local HELD only. Nothing released, published or pushed.
`update.json` untouched (still v1.14.7). APK/TXT not sent to owner.

## Owner video (Files Manager chips)
Recent / Videos / Audio / Images / Folders switch karne par
ghost/overlap double screens, double text (Today/Yesterday,
folder names), "No matches" empty state grid ke upar, counts
beech mein ghalat, chips dono white/faded. Frames extracted
from the owner video and checked (55.8s, transitions around
13–23s and 28–54s).

## Root causes (CONFIRMED)
1. Folder filter survived chip taps. Opening a folder from
   Folders set `bucketFilter` and jumped to Recent; tapping
   Audio/Videos kept that filter, so the chip showed a false
   "No matches in Camera/Screenshots" empty state and a wrong
   0 count (visible repeatedly in the video). The empty state
   itself replaced the list, but it should never have shown.
2. Whole-column 16dp slide on the edge-to-edge browse grid
   left a blank strip and read as a ghost/double screen;
   first screenful of 24 heavy browse cells delayed the tap
   frame, so the old count/chip state sat under the new chip.
3. `paintChip` never cleared the tapped chip's press state,
   so a press scale/ripple beside the white selected chip
   read as two white/faded chips.
4. Stale `sectionCircles` entries survived renders.
5. Output audit, same class: Output label switch and the
   Manager <-> Output Folder switch still used
   `Ui.sharedAxisIn` alpha fade over the whole grid/content,
   forcing a giant offscreen layer (the v1.14.7 picker ghost
   class, still present here).

## Fix
- Chip tap always means that whole type clean: folder filter
  cleared before render (Manager chips; picker All too).
  Empty state only when the tapped chip is truly empty, and
  it replaces the list in the same frame (old rows removed
  first), never an overlay.
- Count painted in the same frame as the chip
  (`paintCountNow`), so no old-tab count under a new chip.
- Browse slide shortened to 8dp (`BROWSE_LIST_SLIDE_DP`),
  translation only, alpha always 1; first browse screenful
  lightened 24 -> 16 cells; chunks join only after the
  slide (`LIST_CHUNK_DELAY_MS` > `LIST_SLIDE_MS`),
  generation-guarded, stale chunk/search callbacks cancelled
  on every switch, so rapid repeated switching cannot land
  stale cells or double rows.
- `paintChip` resets press state (`resetView` +
  `setPressed(false)`): selected chip instant and clear.
- `sectionCircles` cleared per render.
- Output chips and Manager <-> Output Folder now use the
  same clean `listSlideIn` at alpha 1; no alpha fade remains
  on either grid/content. Output chips still restyle in
  place (scroll position never jumps).

## Files
`FileManager.java`, `Ui.java` (slide dp overload, chip press
reset), `Screens.java` (Output/Files clean slide),
`Logic.java` (token + changelog), gradle + manifest
88/1.14.8, new `tests/Ui1148Test.java`, `run-tests.sh`,
older tests' version/changelog/shared-axis assertions
shifted, `ZYRO_COMPRESS_COMPLETE_LIST.txt`.

## Evidence
- `./run-tests.sh` exit 0, **91 classes passed**,
  Ui1148Test 33 checks, full-source compile PASS.
- Signed APK original key (build fail-closed, apksigner
  v2+v3 verify, zipalign OK):
  `Zyro-Compress-v1.14.8.apk`, 4,539,022 bytes,
  SHA-256 `acdd76a12711fba114303d0cb78ffe10ba8784efdfa2b39cc517614e2e45023b`,
  package `com.zyro.compress`, versionCode 88,
  minSdk 24, targetSdk 36.

## NOT TESTED
Device NOT TESTED — chip switch feel, rapid switching and
empty-state behaviour pending owner Samsung S23 Plus check.
Not claimed perfect.

## Finger-swipe transition audit (owner follow-up)
Owner: finger se transition har jagah nahi hona chahiye, ab
bhi hai, jahan nahi hona chahiye tha wahan bhi hai; fix karo
aur batao kahan nahi hona chahiye tha par tha.

### Kahan tha, hataya (tap only now)
1. Dock tabs Home <-> Compress <-> Files: content par
   sideways finger swipe page badal deta tha (global
   `dispatchTouchEvent` interceptor in MainActivity).
2. Files Manager <-> Output Folder segment: content swipe
   segment switch karta tha.
3. Output Folder labels: content swipe labels walk karta
   tha, All se right swipe Manager wapas le jata tha.
4. Picker All <-> Folder: content swipe tab badalta tha.
5. Tool setup Target size <-> Quality presets tabs:
   content swipe tab badalta tha.
Poora mechanism removed: global swipe interceptor,
`setLocalSwipeHandler` registry, `Logic.swipeDirection`,
`SWIPE_THRESHOLD_DP`, `adjacentIndex`, Output swipe
plumbing. Ab scroll/selection ke doran finger sideways
jaye to koi tab/segment/chip accident se nahi badalta;
switch sirf tap se, wahi soft slide animation ke saath.

### Kahan rakha, kyun
- Gallery viewer: swipe agli/pichli file (Gallery natural).
- Before/after wipe divider drag.
- Seek/scrub bars, trim handles, crop frame drag/pinch.
- Output Sort row finger swipe (owner ne khud manga tha).
- Chip rows ka apna horizontal scroll (row scroll hoti
  hai, selection tap se; content swipe selection nahi
  badalta).
- Mini player double-tap skip, viewer pinch/pan/zoom.
Selection, vertical scroll, dock hide/show unchanged.

Device NOT TESTED.
