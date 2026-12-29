# 🚀 Zyro Compress v1.3.5: Update Banner Always Arrives

**Other apps shrink videos. Zyro makes them sendable, and checks.**

## ✨ What's fixed in v1.3.5

- 🔔 **Stale feed can never hide an update**: the update file on
  GitHub's CDN sometimes kept serving the previous version, so the
  update banner never appeared even though a new release was live.
  The app now checks both the update file and the GitHub Releases
  list on every check, and whichever shows the newer version wins.
- 🛡️ **Rate limit respected**: the Releases list answer is cached
  with its ETag, and if GitHub asks the app to slow down it waits
  until the reset time. The last known release still counts while
  waiting, so a known update is never lost.
- 💬 **One friendly message**: if both sources fail, you see one
  plain English reason with Retry, never a raw error, and never
  two prompts for the same update.

## 📲 Install

Download **Zyro-Compress-v1.3.5.apk** below and install it, or accept
the update banner inside v1.3.4. Same signing key, settings and
history stay. Android 10 or newer.

versionCode: 12
