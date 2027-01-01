# Zyro Compress v1.8.6 Audit

Scope: main-screen scroll stuck, Home Batch cut behind dock, and no stuck scroll anywhere.

Root cause: every page is a vertical LinearLayout with a fixed header and a ScrollView added with wrap-content height. The ScrollView measured itself as tall as its full content, so Android saw no scroll range; content overflowed the page and Batch stayed cut behind the floating dock. Setup already used 0dp + weight and was the only unaffected pattern.

Fix: `MainActivity.scroll()` now gives every page ScrollView MATCH_PARENT width, 0dp height and weight 1, so it occupies only the remaining viewport and its content scrolls. Dock clearance (104dp, clipToPadding off) stays inside the scroll range. Dialog bodies use a capped scroll area.

| Area | Result | Evidence |
|---|---|---|
| Home scroll | PASS code | central ScrollView 0dp + weight viewport |
| Home Batch behind dock | PASS code | content scrolls, 104dp clearance inside range |
| Compress / Files / Settings scroll | PASS code | same central scroll factory |
| Settings sub-screens scroll | PASS code | same central scroll factory |
| Activity scroll | PASS code | same central scroll factory |
| Setup scroll | PASS code | already 0dp + weight, unchanged |
| Tools / Smart Scan / Batch scroll | PASS code | same central scroll factory |
| Result / Compare scroll | PASS code | same central scroll factory |
| Tool chooser dialog | PASS code | capped scroll, Cancel stays reachable |
| Sheet dialogs | PASS code | capped body scroll, buttons stay reachable |
| Update notes dialog | PASS code | capped notes scroll |
| Press touch handling | PASS code | pressable returns false, never consumes scroll |
| Full regression suite | PASS | bash run-tests.sh exit 0, Ui186Test 20 passed |
| APK package/version | PASS | com.zyro.compress, 1.8.6, versionCode 34, minSdk 24, targetSdk 36 |
| Original signing | PASS | apksigner v2+v3, cert 3a78375cc00b6018686ee809e4194e0bf8df6510afb65c990e56d9402cf58a9d, zipalign OK |
| Device visual/scroll check | NOT TESTED | physical phone check pending |

APK: dist/Zyro-Compress-v1.8.6.apk
Size: 4395583 bytes
SHA-256: 30e6e5b0c0ac2b657b94a8659244573d9abaefb5f51849c9a2ee3b5c0e98a400
