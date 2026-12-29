# 🚀 Zyro Compress v1.6.0: Ultimate Upgrade

**Other apps shrink videos. Zyro makes them sendable, and checks.**

A complete engineering, design and compatibility upgrade, from a
full file-by-file and feature-by-feature audit.

## ✨ What's new in v1.6.0

- 📱 **Android 7 to 17+**: minimum Android is now 7.0 (API 24),
  down from Android 10. Storage, permissions, notifications and
  the foreground service each use the right route per version:
  scoped MediaStore on Android 10+, classic public folders with
  the classic permissions on Android 7-9.
- 🔍 **Smart Scan without a ceiling**: the old 100-video limit is
  gone. Every external volume is scanned, duplicates are dropped,
  the real count and total size are shown, an incomplete scan
  says so, rows render in pages, and the scan can be cancelled.
  It also runs on its own thread, never behind an encode.
- 📋 **Durable queue**: waiting and failed jobs persist with their
  exact settings and survive process death and app restarts. A
  job interrupted by the app closing comes back as failed with
  honest diagnostics and Retry, never silently re-run and never
  lost. The queue now holds up to 500 jobs, so a big Batch
  selection no longer fails past 20.
- ✅ **No duplicate runs**: Batch retry only re-runs failed or
  cancelled items, never ones already queued.
- 🧹 **Cleanup**: stale temp files from killed jobs are swept,
  including GIF temps.
- 🎛️ Design stays locked Logo A Liquid Glass, no green, English
  only, no tick marks on buttons, chip text inside the pill.

## 📲 Install

Download **Zyro-Compress-v1.6.0.apk** below and install it, or
accept the update banner inside the app. Same signing key,
settings and history stay. Android 7.0 or newer.

versionCode: 19
