# Audit v1.9.9 — Home Platform card rework

User direction (2026-12-30 00:39 PKT, screenshot v1.9.8): card at
top does not look premium; move it to the very bottom and make it
Premium. Truncated names in screenshot (WhatsA..., Nitro Ba...,
YT Shor..., Instagr..., TG Pre...) fixed.

## Changes
- homePlatformCard moved from under WELCOME BACK to very bottom of
  Home scroll, below Quick Actions (Batch last row), 20dp spacer
  before, 10dp + body bottom padding clearance above dock.
- Top clean compact: WELCOME BACK, stats row, Compress a video,
  Quick Actions. No headline return, no wasted space.
- Premium redesign within ivory/ink/coral identity: rich ink
  gradient surface both themes (light 0xFF232833 to 0xFF101218,
  dark elevated 0xFF262B38 to 0xFF14161A), coral stroke, coral
  shadow, 28dp radius, PLATFORM PASS coral label, ivory title
  "Pick a platform.", subtitle, white logo mark, coral gradient
  edge line.
- 2-column glass tiles, 60dp height (48dp+ target), brand icon
  white in circular coral-glass badge, full name single line
  13.5sp ivory, limit below in light coral. All 13 names fully
  visible: WhatsApp, WhatsApp Doc, Discord, Nitro Basic, Nitro,
  Email, TikTok, YT Shorts, X, Instagram, Telegram, TG Premium,
  LinkedIn. No green, no tick marks, ripple clipped 18dp.
- Taps unchanged real: pickVideoInfo then setupPlatform with exact
  platform preselected. Honest target wording kept. Accessibility
  full name + limit + unverified note.

## Evidence
- Tests: ./run-tests.sh exit 0, 50 classes passed, failed none.
  New Ui199Test 26 checks (bottom order, card once, headline gone,
  premium tiles, 2-column, ink both themes, preselect, honest
  target, all 13 full names, changelog first). Ui198Test updated
  to new title/grid. Full-source compile 15/15 PASS.
- APK: dist/Zyro-Compress-v1.9.9.apk, 4,412,046 bytes,
  SHA-256 725009dad709576192aea7693f998b2905beef3ed7663e9f8d40d3aee862bef6
- Badging com.zyro.compress versionCode 47 / 1.9.9, minSdk 24,
  targetSdk 36, 11 permissions unchanged. apksigner v2+v3 PASS,
  1 signer, original-cert gate, zipalign OK.
- Synced: README, update.json (size+SHA, versionCode 47),
  RELEASE_NOTES_v1.9.9.md, in-app changelog v1.9.9 first.
- Device visual/smooth NOT TESTED, user verdict pending.

FINAL STATUS: IMPLEMENTATION COMPLETE — VERIFICATION INCOMPLETE
