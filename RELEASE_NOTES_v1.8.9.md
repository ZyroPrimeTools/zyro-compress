# Zyro Compress v1.8.9

versionName: 1.8.9
versionCode: 37
minSdk: 24
targetSdk: 36

## Home scroll deep fix, other screens untouched
- Root cause: Home had a fixed header and its content barely exceeded the remaining viewport, so the scroll range was only a few dp and down/up felt stuck, while the taller Compress, Files and Settings screens scrolled fine.
- Home is now one full-page scroll, header included, so the whole page moves down and up freely with a real scroll range and Batch clears the floating dock.
- Home content renders once into a hardware layer; the compositor translates it while scrolling.
- No press-scale on Home quick-action rows, so nothing scales under the finger against the scroll; ripple still answers.
- Compress, Files, Settings and every other screen untouched.

## Verification
- Full regression suite passed including Ui189Test 9 checks.
- Signed with the original release key, certificate matched, apksigner verify passed v2+v3, zipalign OK.
- Package com.zyro.compress, version 1.8.9, versionCode 37, Android 7.0 minimum, target API 36.
- APK size 4399679 bytes, SHA-256 74d0dc39d736cdf0b461f4ad95ed00e19b180e528cd86c06c6b611139e91d5c7.

Physical-device Home scroll check is still the final word.
