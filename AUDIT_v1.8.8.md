# Zyro Compress v1.8.8 Audit

| Area | Result | Evidence |
|---|---|---|
| Home scroll lag root | PASS code | Backdrop was content parent replaying 3 full-screen gradient fills per scroll frame |
| Backdrop | PASS code | Standalone hardware-layer sibling behind content host, texture reused during scroll |
| Dock | PASS code | Look untouched, hardware layer, shadow composited not replayed |
| Press/animation vs scroll | PASS code | Reset once per gesture, resting view never invalidated |
| Shadows | PASS code | Hero 10 to 4dp, premium button 9 to 5dp, card 1dp |
| Per-draw allocs | PASS code | Logo/icon/hero paths and shaders cached, logo clipPath removed |
| Every screen | PASS code | One central scroll factory, backdrop/dock shared by all screens |
| Full regression suite | PASS | bash run-tests.sh exit 0, Ui188Test 23 passed |
| APK package/version | PASS | com.zyro.compress, 1.8.8, versionCode 36, minSdk 24, targetSdk 36 |
| Signing | PASS | Original cert 3a78375cc00b6018686ee809e4194e0bf8df6510afb65c990e56d9402cf58a9d, apksigner v2+v3, zipalign OK |
| Device scroll feel | NOT TESTED | Physical device check pending |

APK: dist/Zyro-Compress-v1.8.8.apk
Size: 4395583 bytes
SHA-256: 4aa0d749e23ed0780dedf9c4a3a3c9735cfb7031c56410b09376ce1bc5b2c400
