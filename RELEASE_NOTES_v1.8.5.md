# Zyro Compress v1.8.5

versionName: 1.8.5
versionCode: 33
minSdk: 24
targetSdk: 36

## Files empty line removed, premium button polished
- Exact approved preview `branding/files-no-line-polished-button-preview.webp` applied.
- “No videos yet.”, “No audio yet.”, “No images yet.” and “No GIFs yet.” are removed from every Files media tab. The illustration now sits directly above the action button with no empty-state line.
- The premium coral button is polished for both white and dark themes: refined gradient, hairline highlight, stronger top gloss, soft coral shadow, cleaner white logo circle with a larger centred squeeze/play mark, and a polished ink arrow circle.
- Button labels and real actions stay tab-wise: Compress video, Compress audio, Compress image and Compress GIF.

## Verification
- Full regression suite passed including Ui185Test 30 checks.
- Signed with the original release key, certificate matched, apksigner verify passed v2+v3, zipalign OK.
- Package com.zyro.compress, version 1.8.5, versionCode 33, Android 7.0 minimum, target API 36.
- APK size 4395583 bytes, SHA-256 93c8a2698252274b87bd26590fad8a47cd51522c043648011a7e86f910dc234b.

Physical-device visual check is still the final word.
