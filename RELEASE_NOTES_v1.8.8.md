# Zyro Compress v1.8.8

versionName: 1.8.8
versionCode: 36
minSdk: 24
targetSdk: 36

## Deep scroll performance, smooth 60fps every screen
- Root cause found: the backdrop was the content parent, so every scroll frame replayed three full-screen gradient fills (linear plus two huge radial glows). Fill-rate bound, that was the lag-lag scroll.
- Backdrop is now its own hardware-layer sibling behind the content: rendered once into a GPU texture, reused by the compositor on every scroll frame, never redrawn while scrolling.
- Dock look untouched, rendered once into a hardware layer over the scrolling content.
- Press reset no longer invalidates the row under the finger on every move event; once per gesture, and resting views are never touched.
- Logo, icons and hero art cache their paths and shaders; no per-draw allocations, no clipPath offscreen pass on the logo.
- Hero and premium-button shadows lightened, card shadow 1dp: premium look kept, shadow replay cost cut.
- Window background fill under the opaque backdrop removed.
- Theme, logo, dock shape and layout unchanged.

## Verification
- Full regression suite passed including Ui188Test 23 checks.
- Signed with the original release key, certificate matched, apksigner verify passed v2+v3, zipalign OK.
- Package com.zyro.compress, version 1.8.8, versionCode 36, Android 7.0 minimum, target API 36.
- APK size 4395583 bytes, SHA-256 4aa0d749e23ed0780dedf9c4a3a3c9735cfb7031c56410b09376ce1bc5b2c400.

Physical-device scroll feel is still the final word.
