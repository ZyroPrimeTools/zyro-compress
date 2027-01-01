# Zyro Compress v1.8.3

versionName: 1.8.3
versionCode: 31
minSdk: 24
targetSdk: 36

## Files, exact approved preview
- Files tabs are now Video, Audio, Image and GIF. Each tab is a real filter over finished history by output type, with older Audio, GIF and Image entries rescued by their tool name when the saved title has no extension.
- The old All, Today and This Week tabs and the slim Nothing here yet card are gone.
- Empty tabs show the approved centre illustration: coral rings and dots around a stacked card with coral squeeze bars and play disc, white card on white theme and dark card on dark theme.
- Short empty line per tab: No videos yet, No audio yet, No images yet, No GIFs yet.
- Premium coral gradient button with top gloss, white squeeze-mark circle, short label and ink arrow circle. The label follows the tab: Compress video, Compress audio, Compress image, Compress GIF.
- Every button is real: Video opens Quick Compress picking, Audio opens Extract Audio, GIF opens To GIF, and Image picks an image and compresses it on device to a smaller JPEG saved in Pictures/ZyroCompress with a Files history entry. An image that cannot get smaller is not saved as a fake result.
- White theme keeps the white dock and white-type logo; dark theme keeps the dark dock and dark-type logo.

## Verification
- Full regression suite passed including Ui183Test 46 checks.
- Signed with the original release key, certificate matched, apksigner verify passed v2+v3, zipalign OK.
- Package com.zyro.compress, version 1.8.3, versionCode 31, Android 7.0 minimum, target API 36.
- APK size 4395583 bytes, SHA-256 e4eef7de42d02eea760b5976ab10e888260e1897adf25ddde6ea3c94fc6e2e65.

Physical-device visual and image-compression check is still the final word.
