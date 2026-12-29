# 🚀 Zyro Compress v1.3.4: Compress Fixed, Files Redesigned

**Other apps shrink videos. Zyro makes them sendable, and checks.**

## ✨ What's fixed in v1.3.4

- 🎬 **Compress works on tall portrait videos**: a 1080x2340
  recording failed in every mode because the phone decoder
  rejects that size, and smaller output settings cannot fix a
  decoder. Retries now go down to the safest settings: H.264,
  720p then 480p then 360p, software decoder and encoder, frame
  rate capped, audio normalised, then no audio, HDR forced to
  SDR. Each retry shows on screen.
- 🎚️ **Encoder-safe bitrates**: bitrates are clamped into the
  band phone encoders accept for the output size, and the
  encoder operating rate is capped instead of unbounded.
- 💬 **Honest failure reason**: if every try still fails, the
  message says how many tries ran and which stage really failed,
  decoder, encoder, audio or file writing, in plain English.
- 🖼️ **Player poster**: setup and tools now show the video
  poster frame instead of a black box, and a clear preview
  message if the phone cannot preview that video.
- 🗂️ **Files screen redesigned**: full-width slim summary strip
  with the whole label always visible, never cut. Filters are an
  equal 3 by 2 grid, no chip hanging alone. Clear all sits in the
  summary strip. Empty state is a compact card under the header,
  not half a screen of nothing.

## 📲 Install

Download **Zyro-Compress-v1.3.4.apk** below and install it, or accept
the update banner inside v1.3.3. Same signing key, settings and
history stay. Android 10 or newer.

versionCode: 11
