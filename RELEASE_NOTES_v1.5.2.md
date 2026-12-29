# 🚀 Zyro Compress v1.5.2: Update Check Tells the Truth

**Other apps shrink videos. Zyro makes them sendable, and checks.**

Fixed from a real device screenshot: the phone was on v1.5.0,
v1.5.1 was already published, and a manual check still said
"You are on the latest version". That was our bug.

## ✨ What's new in v1.5.2

- 🔄 **Manual check is always fresh**: tapping Check for updates
  now bypasses the background rate-limit backoff, sends no cached
  validator, and cache-busts every source. A manual check can
  never be answered by an old cached copy.
- 🛰️ **Third update source**: when the first two sources show
  nothing newer, the app also reads the update feed through the
  GitHub API contents endpoint, which has no CDN cache in front
  of it. A just published update is visible at once.
- ✅ **Latest means proven latest**: the app only says you are on
  the latest version when a fresh source confirms it. If only
  stale or cached answers arrive, it honestly says it could not
  confirm and asks you to check again, instead of claiming
  latest.
- 🗂️ **Smart Scan selection states**: Compress selected looks
  properly disabled until a video is ticked, checkboxes read as
  real premium boxes with a clear tick, and video sizes are one
  clean colour instead of a hard-to-read gradient.

## 📲 Install

Download **Zyro-Compress-v1.5.2.apk** below and install it, or
accept the update banner inside the app. Same signing key,
settings and history stay. Android 10 or newer.

versionCode: 17
