# AUDIT v1.14.6 — Samsung Gallery-grade image + video viewer (HELD)

Owner direction: jo screenshots mein Samsung Gallery ka video + image
dikhaya, usi tarah kar do. New chapter, held locally, no release,
nothing published/pushed, `update.json` untouched (still v1.14.5).

## What changed

- New `GalleryViewer.java`: full-screen pure-black viewer replacing
  the dialog-card previews ONLY where the owner scoped it:
  - Files Manager browse tap (Recent/Videos/Images),
  - Output Folder tap for image/video/GIF outputs.
- Stage: media centred fit; image pinch zoom (to 5x), double-tap
  zoom toggle, pan with clamping; swipe left/right between items
  of the same visible list (fit scale only for images, fling for
  video); tap toggles chrome with the soft fade system.
- Top: circular back button left; dark pill right with Details
  (name + real meta) and More menu (Details/Share/Open/Use in
  tool/Delete). No fake favourite/edit/AI buttons.
- Bottom: name + meta line, filmstrip of neighbouring items
  (52dp cells, current white outline + full opacity, others
  dimmed, tap jumps, auto-centres), dark pill action bar
  Share | Open | Use in tool (picker: Select/Selected) | Delete.
- Video: autoplay, tap play/pause, double-tap ±10s, centre time
  pill (pause/play icon + current/total), seek bar tap/drag,
  filmstrip drag scrub seeks by fraction, mute circle (real
  MediaPlayer volume), rotate circle (real landscape toggle,
  restored on exit), progress ticker 250ms, player stopped and
  ticker removed on exit/switch — no leak.
- Delete: host confirms first (existing confirm dialogs), real
  MediaStore delete, entry removed from viewer, list refreshed;
  viewer closes when the last item is deleted.
- Use in tool is real: video opens the existing tool chooser,
  image opens the existing Image compress flow.
- Audio unchanged: Manager audio player and Output audio sheet
  keep working exactly as before. Tool setup preview player and
  Compare untouched (they are tool previews, not viewers).
- Dock is covered by the full-screen dialog; back returns to the
  exact list/scroll/selection (underlying screen never rebuilt).

## Real actions included

Share (ACTION_SEND + grant), Open (ACTION_VIEW + grant),
Use in tool, Delete (confirm + real delete), Details,
More menu, mute, rotate, seek, scrub. Nothing decorative.

## Evidence

- `./run-tests.sh` exit 0: **89 classes passed**, new
  `Ui1146Test` 36 checks (incl. scope: exactly 2 GalleryViewer call sites), full-source compile PASS.
- Signed APK, original key, build fail-closed (certificate
  verified against expected, zipalign OK):
  `Zyro-Compress-v1.14.6.apk`, 4,530,830 bytes,
  SHA-256 `e5a3be08b0620ab5fca2da70569782a1361255bb8b695de08b6a278fb9cb0ec9`,
  package `com.zyro.compress`, versionCode 86, minSdk 24,
  targetSdk 36.
- Changelog v1.14.6 prepended, complete-list TXT updated.

## NOT TESTED

- Device NOT TESTED (owner Samsung S23 Plus check pending):
  pinch/pan feel, filmstrip scrub seek accuracy on long videos,
  rotate behaviour, large-image load time, swipe thresholds.
- Not claimed perfect; owner device verdict decides.

## Scope correction (owner, same held v1.14.6)

Owner clarified: full Gallery viewer is ONLY for Manager and
Output Folder. Tools use mini player / mini image viewer by
their own need; full image/video is not for tools.

Places checked (every viewer/player use):
- Manager browse tap -> full GalleryViewer. Correct, kept.
- Output Folder image/video/GIF tap -> full GalleryViewer.
  Correct, kept. Output audio -> action sheet/mini, kept.
- Picker long-press preview -> WAS full GalleryViewer, FIXED:
  restored clean premium mini dialog (mini image viewer
  FIT_CENTER 320dp / mini video player 220dp, Select/Close).
- Tool setup / Video Cutter / Speed / Codec -> wide mini
  playerCard (Ui.PlayerView inline). No full viewer.
- Sample preview -> mini sheet player. GIF -> preview card.
  Compare -> inline mini VideoViews. Image tool -> inline
  thumbnail/preview. Audio tools -> mini audio player.
- Verified: exactly 2 GalleryViewer.show call sites in the
  whole app (FileManager browse, Screens Output). No tool
  opens the full viewer. Picker Select branches removed from
  the Gallery host (dead after scope fix).

## Tool path audit (owner, same held v1.14.6)

Owner: har tool jis cheez ke saath kaam hai usi ki
location/path do; audio tool -> audio, video -> video,
ringtone -> ringtone location; koi ghalat path par na jaye.

Checked every tool entry (picker kind, default tab,
default folders, Device MIME, recent filtering, folder
identity). Typed picker was already type-correct; the
location layer was missing and is now added:

| Tool(s) | Opens on | Folder tab first | Device MIME |
|---|---|---|---|
| Compress Video, Platform, Custom, Video Cutter, Video Merger, Video Speed, Video Codec, Resize, Video Converter, GIF, Batch, Batch Audio (videos -> audio by design), Compare (both sides), Convert-more, Batch Add-more | All, videos only | Camera, Movies, DCIM, Screen recordings, Download, ZyroCompress | video/* |
| Smart Scan | own scan, videos only | n/a | n/a |
| Audio Cutter, Audio Merger, To M4A, Audio Speed, Compress Audio, Volume, Fade | All, audio only | Music, Audio, Download, Recordings, ZyroCompress | audio/* |
| Image | All, images only | Camera, Pictures, DCIM, Screenshots, Download, ZyroCompress | image/* |
| Cover | step 1 audio only, step 2 images only | audio list, then image list | audio/* then image/* |
| Ringtone | Folder tab, audio only | Ringtones, Notifications, Alarms, Music, Download; All lists every audio file with ringtone locations first | audio/* |
| Reset Tone | no picker, direct reset | n/a | n/a |
| Presets, Activity | no picker | n/a | n/a |

Fixes applied:
- `Logic.preferredFolders(kind)` / `ringtoneFolders()` /
  `folderRank()` / `isRingtoneFolder()`; typed picker
  carries preferred folders, Folder tab sorts them first
  (chosen sort kept inside each group, stable sort).
- Ringtone opens on the Folder tab at the ringtone
  location; All remains one tap away, any audio pickable,
  ringtone-location files first there too.
- Folder identity is now the real relative path, not the
  bucket name: same-name folders on different paths
  (internal vs SD, Music/Download vs Download) no longer
  merge or filter into each other. Folder rows show
  count + real path; search matches name and path.
- Batch Audio picker title is now "Select videos" (its
  input is videos by design), so the path reads correctly.
- Permissions stay per-kind (video/image/audio asked only
  for that tool); Device option kept with per-kind MIME.

Evidence: `./run-tests.sh` exit 0, 89 classes passed,
Ui1146Test 56 checks (20 new path checks), full-source
compile PASS. Signed APK rebuilt below. Device NOT TESTED.

Rebuilt held APK after tool path audit:
`Zyro-Compress-v1.14.6.apk`, 4,534,926 bytes,
SHA-256 `f765dc029bf4f3de73b4e55c7768d09c0d4756ff2e98328698e54b9856aec35c`,
versionCode 86, minSdk 24, targetSdk 36, apksigner verify
OK, zipalign OK. `update.json` untouched (still v1.14.5),
nothing released/published/pushed, APK/TXT not sent.

## Addendum: All | Folder segment slimmer + switch lag fix

Owner screenshot (Select Files, segment circled): upar neeche
se thora chota karo, baaki ok, soft smooth, laggy nahi honi
chahiye jo ab thora lag raha hai.

Segment: halves 34dp -> 30dp, track padding 3dp -> 2dp,
total 40dp -> 34dp. Full width, equal halves, white selected
pill, muted unselected, soft settle unchanged.

Lag audit (picker switch path, main thread):
- CONFIRMED main cost: renderList built a full PAGE=120 heavy
  cells synchronously in one frame on every All <-> Folder
  switch (each cell: column, thumb box, tint drawable, clip
  outline, icon, badge, overlay, ripple/pressable, thumbnail
  cache lookup). Screen shows ~12 picker cells; 120 was 10x
  the visible work before the first frame could draw.
- CONFIRMED: Ui.emphasizedInterpolator() allocated a new
  PathInterpolator on every animation frame (motion lambdas).
- Thumbnail decode requested 240dp for a ~113dp cell.
- Sort comparator lowercased names on every comparison.
- Segment paint allocated a fresh selected drawable per paint.
- Thumbnails themselves already load off-main (thumbExecutor)
  with tag+attach guard; filtering/sorting lists are small.

Fixes:
- Chunked list build: first screenful synchronously (picker
  36, browse 48), rest of the 120 page in 36-cell posted
  chunks starting after the 180ms settle; folder rows chunk
  14 at a time. Generation token cancels stale chunks on any
  re-render, so rapid switching never lands old cells.
  Show-more page behaviour and total counts unchanged.
- Emphasized interpolator cached once (static final).
- Thumbnail request 240dp -> 168dp (cell-sized, still crisp).
- Item lowerName cached; selected segment drawable reused.
- Animation stays transform/alpha only (shared-axis slide +
  sequential fade, settle scale), Reduce motion = instant.

Evidence: full suite below. Device NOT TESTED (switch feel
pending owner Samsung S23 Plus check). Nothing released.

Evidence (segment/lag addendum): `./run-tests.sh` exit 0,
89 classes passed, Ui1146Test 64 checks (8 new), Ui1128Test
thumb-size assertion updated 240 -> 168, full-source compile
PASS. Signed APK rebuilt original key (build fail-closed,
cert verified, zipalign OK): `Zyro-Compress-v1.14.6.apk`,
4,534,926 bytes, SHA-256
`d16e33969a0b44edc658b353c78e2b6c1996882f78ebdbe2f65603a638ec7b5c`,
versionCode 86, minSdk 24, targetSdk 36. `update.json`
untouched (still v1.14.5), nothing released/published/pushed,
APK/TXT not sent. Device NOT TESTED.
