# Audit v1.8.3

- Files tabs PASS code: Video, Audio, Image, GIF only, one row, labels fit 320/360/412dp, selected ink on white theme and ivory on dark theme
- Files filter PASS code: real output-extension filtering per tab, tool-name rescue for older extensionless Audio/GIF/Image entries, no cross-tab leakage in tests
- Empty state PASS code: centre coral rings/dots, stacked white card in light theme and dark card in dark theme, squeeze bars and play disc
- Empty lines PASS code: No videos yet / No audio yet / No images yet / No GIFs yet
- Premium button PASS code: coral gradient, top gloss, soft shadow, white squeeze-mark circle, short tab label, ink arrow circle, clipped ripple and press effect
- Button actions PASS code: Video Quick pick, Audio Extract Audio, GIF To GIF, Image real on-device JPEG compression with orientation, 1920 long-edge cap, quality steps, smaller-than-original gate, Pictures/ZyroCompress save and history entry
- Dock/logo PASS code: unchanged white dock/logo on white theme and dark dock/logo on dark theme, no strip behind dock
- Old Files UI PASS code: All/Today/This Week and Nothing here yet removed
- Tests PASS: full regression suite exit 0, Ui183Test 46 checks
- Signing PASS: original cert 3a78375cc00b6018686ee809e4194e0bf8df6510afb65c990e56d9402cf58a9d matched, apksigner v2+v3, zipalign OK
- APK PASS: com.zyro.compress, 1.8.3, versionCode 31, minSdk 24, targetSdk 36, 4395583 bytes, SHA-256 e4eef7de42d02eea760b5976ab10e888260e1897adf25ddde6ea3c94fc6e2e65
- Device visual/compression NOT TESTED
- FAIL: none
