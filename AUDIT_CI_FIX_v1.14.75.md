# CI fix v1.14.75 (2027-01-01)
Rules check: quality, design, no-break, testing

Owner said Release. CI verify run #316 failed; LAME step
passed in all jobs. Root causes from logs, fixed here:

1. Manifest merger: minSdk 24 < androidx.heifwriter
   minSdk 28. Fix: tools:overrideLibrary=
   "androidx.heifwriter" on uses-sdk. Safe because AVIF
   is only offered on Android 14+ (SDK 34+) with a real
   AV1 encoder (ImageEngine.avifAvailable /
   encodeAvif guard); app minSdk stays 24.
2. tools/fetch_deps.py exited on version conflict
   (annotation seed 1.9.1 vs transitive 1.6.0). Fix:
   keep highest version (Gradle rule), proper version
   compare, re-resolve winning version's dependencies,
   deterministic sorted output. Seed never downgraded.
   Fresh clean-dir run: 21 artifacts, annotation 1.9.1
   kept, jspecify 1.0.0 now resolved and pinned in
   deps.sha256 (1fad6e6b...dfbab).

Evidence:
- Backup first: CIFIX-v1.14.75-2027-01-01-1636-PKT.tar.gz
  SHA-256 e51b72ba...2e4dd0 verified, 731 files.
- Tests: 158/158 classes pass.
- Signed APK rebuilt original key, v2+v3 verified,
  cert SHA-256 3a78375c...58a9d, zipalign 16 KB OK,
  libzyrolame.so arm64+arm32 present,
  versionCode 155 / 1.14.75, minSdk 24 targetSdk 36.
- APK SHA-256 19a7e4cd...0559, 5,591,974 bytes.
- Device NOT TESTED. No tag/release/update.json yet;
  parent continues after CI green.
