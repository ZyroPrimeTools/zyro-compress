# Zyro Compress v1.8.7

versionName: 1.8.7
versionCode: 35
minSdk: 24
targetSdk: 36

## Smooth premium scroll, every screen
- Home scroll glitch/stuck feel fixed at the root, same fix on every screen through the one central scroll factory.
- No edge glow/stretch fighting the short scroll range; native smooth fling kept.
- Press scale now waits for a rested finger and cancels instantly the moment a scroll starts, so rows no longer shrink/glitch under the finger while scrolling.
- Shell clipping restored so the backdrop is not redrawn on every scroll frame; backdrop gradients are cached instead of allocated per draw.
- Dock, theme, logo and layout untouched.

## Verification
- Full regression suite passed including Ui187Test 20 checks.
- Signed with the original release key, certificate matched, apksigner verify passed v2+v3, zipalign OK.
- Package com.zyro.compress, version 1.8.7, versionCode 35, Android 7.0 minimum, target API 36.
- APK size 4395583 bytes, SHA-256 1fb9d039cc124f24c659156303f86c8ba2d9b5f5a64a992a33e212a90e36f8bf.

Physical-device scroll check is still the final word.
