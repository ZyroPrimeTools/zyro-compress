# AUDIT v1.14.32 (HELD, not released)

Owner direction (2026-12-31 23:05 PKT): File Manager almost ok;
fix the Video Player, Audio Player and Image viewer inside it
to Samsung pro level, UI Samsung-like cool, everything fit;
audio player especially "kuch khaas nahi hai". Each type gets
only its own tools. New HELD v1.14.32/112, no release, status
only. Published Latest stays v1.14.31; `update.json` untouched.

## Discovery (CONFIRMED from source)
- Manager audio tap opened only a small sheet
  (`FileManager.showAudioPreview`): 64dp icon, one play button,
  Close/Select toolbar. Picker audio uses the same sheet.
- Video/image used `GalleryViewer`: single tap toggled play,
  no centre button, no speed, no scrub time pill, no auto-hide.
- Tools hid behind one "Use in tool" button; audio had none.
- Image Resize/Convert/Compare did not exist; only
  `MainActivity.compressImage`. `Screens.compare` is
  video-vs-video, not suitable for images.
- Fade/Cover/Ringtone were picker-first only.

## Changes
1. **Audio pro player** — new `AudioPlayer.java`, full screen,
   theme aware (dark navy / light white, Samsung blue
   `#2F7CF6`, no pink): big cover art (embedded picture via
   MediaMetadataRetriever, clean music tile fallback), name
   (2 lines), meta with size/date, "N of M" queue count, seek
   bar with current/total times and live scrub time, big round
   78dp play/pause, previous/next through the visible audio
   queue (previous restarts after 3s, else previous track),
   speed chip 0.5x–2x, repeat off/all/one, volume slider +
   mute, audio-only tool strip, Share/Open bar, top back +
   share/open pill. Autoplay on open (tap = play intent).
   PlaybackGuard registered; background pauses, never
   auto-resumes; dismiss releases the player. Manager browse
   audio and Output Folder audio open it; picker keeps the
   mini sheet unchanged.
2. **Video Samsung Gallery style** (`GalleryViewer`): single
   tap toggles chrome softly (no longer play/pause), big 74dp
   centre play/pause when paused with chrome on, double-tap
   ±10s skip with "-10s"/"+10s" label, seek scrub shows exact
   time pill in the centre, speed pill cycling 0.5x–2x via
   `MediaPlayer.setPlaybackParams` (reset to 1x per entry),
   mute, rotate/fullscreen kept, name/size/date on top,
   controls auto-hide after 3s while playing, soft fade, no
   ghost/double text (alpha-free transitions unchanged).
3. **Image viewer**: double-tap zoom animated 240ms decelerate
   around the tap point, pinch unchanged, swipe + filmstrip
   unchanged, name/size/date shown.
4. **Tools per type only**: tool strip above the action bar in
   the viewer and under the audio player; "Use in tool" button
   removed; More menu lists the same kind's tools. Video:
   Platform, Compress Video, Video Cutter, Resize, Video
   Codec, Video Speed, Video to Audio, GIF. Audio: Compress
   Audio, Audio Cutter, Audio Speed, Volume, Fade, Ringtone,
   Cover. Image: Compress Image, Resize, Convert, Compare.
   Sets live in `Logic.playerTools(kind)`; unknown kind = none.
5. **Real image tools**: `MainActivity.imageVariant` +
   `Store.saveImageVariant` — Resize (1920/1280/720/480px long
   edge), Convert (JPEG/PNG/WEBP, alpha flattened for JPEG),
   decode original upright, save to gallery, history entry,
   original never overwritten. Image Compare screen: this image
   + pick a second, real size and dimensions under each.
   Fade/Cover/Ringtone open directly on the player's file
   (`fadeScreen`/`coverWithAudio`/`setRingtoneUri` extracted).
6. Meta lines in Manager and Output now carry the date
   (name/size/date requirement).

## Evidence
- `./run-tests.sh`: **115 classes passed, failed: none**
  (new `Ui11432Test`, 66 checks: per-kind tool sets with no
  wrong tools, speed cycle/labels, repeat/queue/previous
  rules, audio player guard/queue/artwork, viewer centre
  button/scrub pill/skip labels/speed/auto-hide/tool strip,
  image tools dispatch, exactly 2 `GalleryViewer.show` call
  sites = full viewer only Manager+Output, version/feed/
  changelog).
- Full-source compile against android-36 jar: PASS (inside
  run-tests).
- `./build-apk.sh`: signed APK with original key, fail-closed
  cert check. `Zyro-Compress-v1.14.32.apk`, 4,604,558 bytes,
  SHA-256
  `fa8b1931263eb5ece45ea96949149cf2d1cbf5b3694574ef20c78d4ea1e96039`.
- Changelog line prepended; complete-list TXT updated
  (v1.14.32/112 HELD, published Latest v1.14.31).

## Known limits / NOT TESTED
- **Device NOT TESTED.** Owner phone check (Samsung S23 Plus)
  pending; nothing here is claimed perfect/fixed on device.
- Centre overlay in the viewer is a full-screen wrap added
  last; touch pass-through to stage gestures/tool strip needs
  device confirmation.
- Speed change while paused may restart playback on some OEM
  players; needs device confirmation.
- Output audio duration shows 0:00 until the player prepares.
- Audio artwork decode runs on the thumbnail executor; large
  embedded art cost not measured on device.
- Not released, APK/TXT not sent, per owner delivery rule.
