# CI fix 7 — legacy launcher icon lint ReferenceType (v1.14.75/155)

Release lintVitalRelease failed: values/ic_launcher_alias.xml
declared mipmap/ic_launcher and mipmap/ic_launcher_round as
aliases to @drawable/ic_launcher_legacy (2 fatal ReferenceType).

Fix: legacy layer-list now lives as real mipmap resources
res/mipmap-anydpi/ic_launcher.xml and ic_launcher_round.xml
(same background+foreground vectors, visual unchanged).
Adaptive icon res/mipmap-anydpi-v26 unchanged. Manifest
@mipmap/ic_launcher + @mipmap/ic_launcher_round resolve on
API 24/25 (anydpi layer-list) and API 26+ (adaptive).
Deleted values/ic_launcher_alias.xml and
drawable/ic_launcher_legacy.xml. No PNG binaries.

Backup-first CIFIX7-v1.14.75-2027-01-01-1850-PKT.tar.gz
SHA-256 99f536ef36e2b307395d02f9e1a82e664daa5cb9a39d7d6531322115ee053272
718 entries verified before edits.
Tests 158/158 classes pass (Ui181Test updated).
Signed APK SHA-256 03521b90f6777d80cba632df6ee96e1bb4d3abd23c9bb146da5a1dc6b2614beb
5,455,234 bytes, v2+v3 verified, zipalign 16KB OK,
libzyrolame arm64+arm32, icon resources anydpi + anydpi-v26
both present in APK (aapt2 dump resources).
Device NOT TESTED, logo pick pending.
