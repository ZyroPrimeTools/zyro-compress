# 🚀 Zyro Compress v1.2.1: Ghosting and Compress Fix

**Other apps shrink videos. Zyro makes them sendable, and checks.**

## ✨ What's fixed in v1.2.1

- 👻 **No more ghost screens**: changing tabs or tapping chips fast
  could stack translucent old screens over the new one. Now exactly
  one screen exists at a time, the old one is removed instantly,
  and only the new screen animates. Rapid taps stay clean.
- 🎬 **Compress no longer fails on portrait recordings**: a
  1080x2400 screen recording was being crushed to a narrow frame
  that some phone encoders reject. Resolution now limits the short
  side with exact even dimensions, so 1080p stays 1080p.
- 🛟 **Automatic encoder fallback**: if the phone encoder refuses
  the chosen settings, Zyro retries by itself with safer settings,
  H.264 first, then smaller sizes, and tells you which step worked.
  A failed size retry never loses a finished file.
- 💬 **Clear failure messages**: every failure now explains the
  reason in plain English with the next step, never a raw error.
- 🔔 **Message pill in the right place**: short messages now sit
  above the tab bar instead of floating over the middle.
- 🏷️ **Bigger social icons** in the Platform Pass card, softer
  background triangle, and portrait videos labelled with their
  real resolution.

## 📲 Install

Download **Zyro-Compress-v1.2.1.apk** below and install it, or accept
the update prompt inside v1.2.0. Same signing key, settings and
history stay. Android 10 or newer.

versionCode: 6
