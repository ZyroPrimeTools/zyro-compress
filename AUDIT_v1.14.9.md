# Zyro Compress v1.14.9 / versionCode 89 — HELD audit

Status: local HELD only. Nothing released, published or pushed.
`update.json` untouched (still v1.14.8). APK/TXT not sent to owner.

## Owner screenshots
1. Output Folder thumbnails blank dark cells for image/video
   outputs (294 KB, 121 KB, 10.3 MB etc); only some audio
   cover/icon cells showed.
2. Gallery viewer image black, image not showing, filmstrip
   blank boxes.
3. Gallery viewer video black screen while playing (time
   advancing), video frame not showing.
Audio output sheet was OK. Manager filmstrip thumbs did load
in the video-viewer screenshots, which split the fault:
Manager `loadBitmap` (square loadThumbnail) worked, the
Output/viewer path (`Store.thumbnail`) did not.

## Root causes (CONFIRMED in code)
1. One-chance thumbnails: `Store.thumbnail` tried
   `loadThumbnail(640x360)` once, then fell back to a
   `MediaMetadataRetriever.getFrameAtTime` — which can never
   decode a still image. Any loadThumbnail refusal (size,
   pending MediaStore row, OEM thumbnailer) meant a blank
   Output cell and blank filmstrip forever. Manager grid
   used square 168dp loadThumbnail and loaded fine.
2. Black viewer video: `showVideo` called
   `view.setBackgroundColor(Color.BLACK)` on the VideoView.
   A SurfaceView surface lives behind the window; the view
   background paints opaque over its hole, so playback ran
   (time advanced) behind a black rectangle. A full-screen
   transparent touch overlay sibling also sat over the
   surface. The working mini/fullscreen players in Ui.java
   set no VideoView background and no overlay.
3. Viewer stage starvation: image preview + original decode
   queued on the shared 3-thread `thumbExecutor` behind
   grid/filmstrip thumbnail work, so a busy/stuck thumbnail
   queue could leave the stage black.
4. No honest fallback: Output cells had nothing behind a
   failed thumbnail (blank dark cell), and
   `decodeOriginal` returned null when full decode was
   refused instead of a sampled direct decode.

## Fix
- `Store.thumbnail`: square 512x512 loadThumbnail (the size
  family Manager proves on device), then direct sampled
  decode of the real file (`Store.decodeSampled`, stills),
  then retriever frame at 0s/1s and embedded cover art.
  Null only on real failure.
- Manager `loadBitmap` falls back to `Store.thumbnail` on
  thumbnailer refusal instead of returning null.
- Viewer video: no background on the VideoView, gestures on
  the VideoView itself (touch overlay removed), poster
  thumbnail above the surface until
  `MEDIA_INFO_VIDEO_RENDERING_START`, then it leaves.
- Viewer stage (image preview/original, video poster) loads
  on a dedicated single-thread executor, shut down on close;
  filmstrip stays on the shared thumbnail executor.
- `decodeOriginal` last chance: sampled direct decode at
  2048px instead of null.
- Output cell: fallback icon (image/video) behind the
  thumbnail, visible only when the real frame truly cannot
  load; never a blank dark cell.
- Scope kept: full viewer only Manager + Output; tools and
  picker stay mini. Audio sheet unchanged.

## Files
`Store.java` (thumbnail fallbacks + decodeSampled),
`GalleryViewer.java` (surface, poster, stage executor,
decode fallback), `FileManager.java` (thumb fallback),
`Screens.java` (Output fallback icon), `Logic.java`
(changelog), gradle + manifest 89/1.14.9, new
`tests/Ui1149Test.java`, `run-tests.sh`, older tests'
version/changelog assertions shifted,
`ZYRO_COMPRESS_COMPLETE_LIST.txt`.

## Evidence
- `./run-tests.sh` exit 0, **92 classes passed**,
  Ui1149Test 29 checks, full-source compile PASS.
- Signed APK original key (build fail-closed, apksigner
  v2+v3 verify, zipalign OK):
  `Zyro-Compress-v1.14.9.apk`, 4,539,022 bytes,
  SHA-256 `3f9a43c2743b639012c611a372aee408f8a4711c673a40c6708b1089e5c29a1e`,
  package `com.zyro.compress`, versionCode 89,
  minSdk 24, targetSdk 36.

## NOT TESTED
Device NOT TESTED — Output thumbnails, viewer image
original, filmstrip and viewer video frames pending owner
Samsung S23 Plus check. Not claimed perfect.
