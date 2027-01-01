# Zyro Compress v1.8.7 Audit

| Area | Result | Evidence |
|---|---|---|
| Home scroll glitch/stuck | PASS code | Overscroll glow off, press scale delayed + slop-cancel, shell clipped, backdrop shaders cached |
| Every screen scroll | PASS code | One central scroll factory, dialog capped scroll same treatment |
| Dock/theme/logo untouched | PASS code | No dock, palette or logo change in this version |
| Full regression suite | PASS | bash run-tests.sh exit 0, Ui187Test 20 passed |
| APK package/version | PASS | com.zyro.compress, 1.8.7, versionCode 35, minSdk 24, targetSdk 36 |
| Signing | PASS | Original cert 3a78375cc00b6018686ee809e4194e0bf8df6510afb65c990e56d9402cf58a9d, apksigner v2+v3, zipalign OK |
| Device scroll feel | NOT TESTED | Physical device check pending |

APK: dist/Zyro-Compress-v1.8.7.apk
Size: 4395583 bytes
SHA-256: 1fb9d039cc124f24c659156303f86c8ba2d9b5f5a64a992a33e212a90e36f8bf
