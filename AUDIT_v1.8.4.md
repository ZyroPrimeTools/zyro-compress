# Zyro Compress v1.8.4 Audit

Scope: exact approved preview `branding/dock-no-background-preview.webp`.
Dock untouched; only the background strip behind it removed in white and dark themes.

| Area | Result | Evidence |
|---|---|---|
| Dock shape/icons/labels/selected pill/dot | PASS code | tabBar visuals unchanged; Ui184Test checks margins, surfaces, shadow, coral selected icon |
| White theme dock | PASS code | white surface kept, shell transparent |
| Dark theme dock | PASS code | ink surface kept, shell transparent |
| Background strip behind dock | PASS code | reserved LinearLayout row replaced by full-height FrameLayout overlay in showMain and wrapMain; no bottom backdrop glow |
| Content behind dock corners | PASS code | screen is MATCH_PARENT x MATCH_PARENT under floating dock |
| Last item not hidden | PASS code | 104dp bottom clearance inside scroll range, clipToPadding off; non-scroll screens padded |
| Settings/Files wrapped screens | PASS code | wrapMain uses same mainShell overlay |
| Full regression suite | PASS | bash run-tests.sh exit 0, Ui184Test 20 passed |
| APK package/version | PASS | com.zyro.compress, 1.8.4, versionCode 32, minSdk 24, targetSdk 36 |
| Original signing | PASS | apksigner v2+v3, cert 3a78375cc00b6018686ee809e4194e0bf8df6510afb65c990e56d9402cf58a9d, zipalign OK |
| Device visual check | NOT TESTED | physical phone check pending |

APK: dist/Zyro-Compress-v1.8.4.apk
Size: 4395583 bytes
SHA-256: 58a515738003fddf1262a8e8e4dfa92fd3f7b65729aa7149dd815c2ebcb83071
