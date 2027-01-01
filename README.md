# 🚀 Zyro Compress: Video Compressor with Platform Pass

![Zyro Compress design board](branding/zyro-compress-design-board.jpg)

## ⬇️ Download

### [📥 Download Zyro Compress v1.14.43 APK](https://github.com/ZyroPrimeTools/zyro-compress/releases/download/v1.14.43/Zyro-Compress-v1.14.43.apk)

Direct APK, no zip. Android 7.0 or newer. After installing, future
updates arrive inside the app direct from GitHub. A much bigger
update with every tool rebuilt on its own engine is in final
testing and will replace this download when it is released.

## ✨ Platform Pass: the headline

**Other apps shrink videos. Zyro makes them sendable, and checks.**

Pick a video, pick where it has to go: WhatsApp 64 MB media or 2 GB
Document, Discord, Telegram, LinkedIn, Gmail, or a practical target
for TikTok, Instagram and Shorts where no official size is
published, or an exact MB target of your own. Zyro estimates the
result before it starts, compresses on the phone hardware encoder,
then **measures the real output file** and reports **PASS** or
**OVER LIMIT**. No guessing, no "probably fits".

## 🎬 27 tools, each with its own engine

- 🎬 **Video**: Compress Video (Quality / Exact size / For app),
  Platform, Custom exact size, Smart Scan with real duplicate
  detection, Batch queue that survives app restart, Video Cutter
  (Fast copy shows the real keyframe start, Exact cut), Video
  Merger, Video Speed with selected-part ramp, Video Codec
  (H.264 / H.265 / AV1 where the phone can), Resize with exact
  pixels and Fit / Crop / Pad preview
- 🎵 **Audio**: Video Converter to M4A / MP3 / WAV / Opus, Audio
  Cutter with zoomable waveform, Audio Merger with crossfade and
  loudness match, To M4A batch convert, Audio Speed with voice
  pitch, Compress Audio with exact target, Volume with real
  loudness measurement and limiter, Fade curves, Cover and tags,
  Ringtone / Notification / Alarm with restore history
- 🧰 **More**: Batch Audio, GIF with live animated preview and
  exact target size, Image Compress / Resize / Convert / Compare
  with location-removal choice, Compare two videos in sync,
  Presets for every tool with export and import, Activity with
  running, waiting, failed and done jobs
- ▶️ **Players and Files**: full video and audio players, a
  gallery-grade Files manager with Output Folder, every tool
  connected to the manager, players, save path and Output Folder
- 🔔 **In-app updates**: checks GitHub in the background, asks
  before downloading, verifies package, size, hash and signing
  before install
- 🎨 **Clean premium design**: one blue accent, white and dark
  themes, English UI, no fake buttons, no fake results

Every job is complete only after the saved file is read back and
measured. Originals are never overwritten.

## 🔒 Privacy

- Videos, audio and photos are processed **on your phone only**.
  Nothing about them is uploaded.
- No account, no login, no analytics, no tracking, no watermark.
- Internet is used to check and download app updates from this
  GitHub repo, and to send automatic crash reports through a
  Cloudflare relay to a private developer page on GitHub. A crash
  report contains only the tool, screen, error, app version, phone
  model and time, never your files or file names, and it can be
  turned off in Settings, Privacy Policy. Every tool works fully
  offline. See [PRIVACY.md](PRIVACY.md).

## 📲 Install

1. Tap the download button above and download the APK.
2. Open the downloaded file. If Android asks, allow installs from
   your browser or file manager, then tap **Install**.
3. If Play Protect shows a warning for this sideloaded build, tap
   **More details**, then **Install anyway**. This is normal for
   apps installed outside the Play Store.
4. Open Zyro Compress, pick a big video, choose WhatsApp in
   Platform, and watch it pass.

Updating from an older version: install the new APK over it, or
accept the in-app update prompt. Same signing key, your settings
and history stay.

## 🛠️ Technical

- Package `com.zyro.compress` · Latest release v1.14.43
  (versionCode 123)
- Min Android 7.0 (API 24) · Target Android 16 (API 36)
- Engine: Jetpack Media3 1.11.2 Transformer and ExoPlayer,
  hardware-first video encoder with software-decoder fallback,
  LAME MP3 encoder (LGPL, source in `native/`)
- Build: `./build-apk.sh` (signed release, original key only,
  fail-closed) · Tests: `./run-tests.sh`

See [RELEASE_SIGNING.md](RELEASE_SIGNING.md) for signing.

## 🔎 Search keywords

video compressor, compress video, reduce video size, shrink video,
WhatsApp 64 MB video, exact MB video, batch video compressor,
video cutter, video merger, audio cutter, audio merger, ringtone
maker, video to mp3, video to gif, image compressor, offline
media tools, no watermark, Android video compressor

---

Made with care by **Developer: Zayed Ali** · Zyro Prime Tools
