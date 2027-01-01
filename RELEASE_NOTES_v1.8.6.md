# Zyro Compress v1.8.6

versionName: 1.8.6
versionCode: 34
minSdk: 24
targetSdk: 36

## Every screen scrolls freely
- Root fix: the central page ScrollView now takes only the remaining viewport height below the fixed header (0dp + weight) instead of wrapping to the full content height.
- Home no longer looks stuck, and Batch can scroll fully clear of the floating dock instead of staying cut behind it.
- The same central scroll factory serves Home, Compress, Files, Settings and its sub-screens, Activity, Setup, Tools, Smart Scan, Batch, Result and Compare, so no screen keeps the stuck-scroll bug.
- Tool chooser, sheet bodies and update notes now scroll inside a capped area on small or landscape screens, keeping their buttons reachable.

## Verification
- Full regression suite passed including Ui186Test 20 checks.
- Signed with the original release key, certificate matched, apksigner verify passed v2+v3, zipalign OK.
- Package com.zyro.compress, version 1.8.6, versionCode 34, Android 7.0 minimum, target API 36.
- APK size 4395583 bytes, SHA-256 30e6e5b0c0ac2b657b94a8659244573d9abaefb5f51849c9a2ee3b5c0e98a400.

Physical-device visual check is still the final word.
