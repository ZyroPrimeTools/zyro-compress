# Audit v1.14.0 (local HELD, not released)

Owner confirmed preview (reference Video to MP3 Settings style, own
branding): plain back arrow (no circle/card) + Settings title, top
Premium card (Zyro Compress Pro, Remove ads, Unlock all features,
gradient Get Premium; testing-open unchanged), accent section
headings, simple text rows with grey subtitle + divider, both
white/dark themes. Sub-pages same clean style + plain back.

Clean list only: General (Auto-save, Save location, Presets),
Video & Audio (Default codec/resolution/framerate/audio bitrate),
Display (Theme, Haptic feedback, Reduce motion), More (Updates
check+auto, Share app, Privacy Policy, Open source licenses,
Reset settings). Version + Developer Zayed Ali once at bottom.

Faltu 1-14 removed: dead Space saved toggle, Show bitrate, Size
units (Auto fixed), Filename builder (fixed name_compressed),
Preset tabs toggle (tabs always on), Default target ratio slider
(Quick fixed 70% share), Default volume slider (100% default,
per-job slider kept), Mute by default (per-video mute kept),
How updates work guide, triple name/version, per-section Resets
(one Reset settings kept), full changelog history, Video+Audio
merged into one page, Theme page renamed Display. Dead prefs
removed from Store (showSavedHome, showBitrate, showPresetTabs,
units, nameTokens/Prefix/Suffix/Pattern, targetRatio,
volumePercent, mute, resetSection); kept defaults preserved.

Files: Screens.java, Store.java, MainActivity.java, Logic.java
(changelog), app/build.gradle + AndroidManifest (1.14.0/80),
tests (version assertions + obsolete Settings assertions updated,
new Ui1140Test 52 checks), run-tests.sh, TXT, this audit.
update.json untouched; nothing released/published/pushed.
Tests: ./run-tests.sh exit 0, 83 classes passed, Ui1140Test 52
checks, full-source compile PASS.
APK Zyro-Compress-v1.14.0.apk: 4,510,350 bytes, SHA-256
b4ab8b8fcc51849afe266af1b199c26d93ca86007bcda242a3cf44c909c6d5af,
package com.zyro.compress, versionCode 80, minSdk 24, targetSdk 36,
original signing verified by build (fail-closed cert check).
Device NOT TESTED.

Two-tone icon upgrade (owner confirmed preview): every tool icon
Home + Compress + chooser/premium/output menu now detailed flat
duo-tone/multi-colour canvas artwork, each tool its own key
(compressVideo brackets+inward arrows, audioCompress squeezed
wave, platform play+check badge, custom dial, scan magnifier+scan
line+sparkle, batch stacked cards+plus, image photo+sun, cutters
scissors+note/filmstrip, mergers overlapping cards+plus, codec
clapperboard+convert arrows, videoSpeed >>, audioSpeed gauge,
toM4a eq in green circular arrows, volume/fade/cover/ringtone/
resetTone/batchAudio/gif/compare/presets/activity/resize).
Uniform slate icon box #25273B dark / #ECEEF6 light replaces
heavily tinted boxes (toolGridTile, sideTile, iconTile2 square).
Layout/names/Pro/grid/Saved card/dock/logic untouched; dock icons
unchanged. Tests 83 classes passed, Ui1140Test 82 checks.
APK rebuilt: 4,514,446 bytes, SHA-256
909f10255ece1a4802717c14ccb4a838abcb4665bde53acfce80950e91844966.
Device NOT TESTED. Still HELD, not released.
