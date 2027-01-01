# Zyro Compress v1.8.4

versionName: 1.8.4
versionCode: 32
minSdk: 24
targetSdk: 36

## Dock background removed, exact approved preview
- The dock itself is untouched: same shape, icons, labels, selected pill, coral dot, margins and soft premium shadow.
- White theme keeps the white dock; dark theme keeps the dark dock.
- The reserved background row/strip behind the dock is removed in both themes. The dock now floats over the full-height screen, so the screen background and scrolling content show through around its corners exactly like the approved preview.
- Scrollable screens keep bottom clearance inside the scroll range, so the last item can always scroll clear of the floating dock.

## Verification
- Full regression suite passed including Ui184Test 20 checks.
- Signed with the original release key, certificate matched, apksigner verify passed v2+v3, zipalign OK.
- Package com.zyro.compress, version 1.8.4, versionCode 32, Android 7.0 minimum, target API 36.
- APK size 4395583 bytes, SHA-256 58a515738003fddf1262a8e8e4dfa92fd3f7b65729aa7149dd815c2ebcb83071.

Physical-device visual check is still the final word.
