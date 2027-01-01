# CI fix 3 — v1.14.75 (2027-01-01)
Rules check: quality, design, no-break, testing

CI #320: java-regression PASS, manual pipeline PASS, Android compile
FAIL only at emulator instrumentation. EngineExportInstrumentedTest
transcoded to 160x120; emulator H.264 encoder rejected it
(ERROR_CODE_ENCODING_FORMAT_UNSUPPORTED, both decoder modes).
App launch/install/assemble/LAME all passed; theme QA not reached.

Root causes fixed:
- Test guessed a size below the encoder minimum. It now probes the
  real AVC encoders (VideoCapabilities.isSizeSupported), picks the
  largest supported candidate, transcodes for real, and verifies
  output dimensions + duration.
- Logic.fallbackTargetSize could retry below a 176px short side,
  which encoders with that minimum reject outright. Floor added;
  a target already below 176 is never shrunk further.
- Error message claimed retries "down to H.264 360p" even for
  smaller sources. Wording now honest, no invented size.

Evidence: backup CIFIX3-v1.14.75-2027-01-01-1715-PKT.tar.gz
SHA-256 b8daa7e5...ce9266 verified, 702 files. Local tests
158/158 classes pass. Signed APK SHA-256
3c964a275a6e7a316fe614ca4818499b284df8932b664c53ddd828ef500c16ba,
5,455,143 bytes, original cert 3a78375c...58a9d v2+v3, zipalign
16 KB OK, libzyrolame.so arm64+arm32, versionCode 155.
Device NOT TESTED, logo A/B/C pick pending.
