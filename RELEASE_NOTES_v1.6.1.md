# 🚀 Zyro Compress v1.6.1: Square Video Compress Fixed

**Other apps shrink videos. Zyro makes them sendable, and checks.**

Fixed from real device evidence: a 5.4 MB square 1080x1080 video
failed Quick Compress on all five tries, and the estimate said
8.4 MB, bigger than the original.

## ✨ What's new in v1.6.1

- 🎯 **Encoder-aligned sizes**: 9:16 crop from square now encodes
  at 400x720 instead of 404x720, which hardware encoders that
  need 16-pixel alignment rejected outright.
- 🔁 **Fallback truly shrinks**: every retry now encodes a
  smaller, aligned frame with a sane bitrate density. Before,
  all five tries hit the identical rejected size.
- 🧹 **Crop clearing clears the frame**: safest retries no
  longer keep the cropped target size.
- 🎛️ **Encoder capability check**: bitrate is clamped into the
  range this phone encoder truly supports, queried from the
  device, so configure is not rejected for bitrate.
- 📉 **Honest estimates**: Keep quality, Balanced and Smallest
  are now distinct fractions of the real source, never planned
  above an already efficient original.
- 🏷️ **Honest Platform Pass**: SIZE PASS and format are stated
  separately, platform acceptance is never guaranteed by size
  alone.

## 📲 Install

Download **Zyro-Compress-v1.6.1.apk** below and install it, or
accept the update banner inside the app. Same signing key,
settings and history stay. Android 7.0 or newer.

versionCode: 20
