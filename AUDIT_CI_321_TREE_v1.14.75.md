# CI #321 remote tree audit — v1.14.75 (2027-01-01)

Rules check: quality, design, no-break, testing

- Backup first: `~/workspace/backups/zyro-compress/CIFIX4-v1.14.75-2027-01-01-1732-PKT.tar.gz`
  SHA-256 `c7b8147f9a271b8f54204870f09882764894eaa82f6bf1e7b3d0a6626d01cabb`, 715 entries, verified.
- Remote main head: `2884acb5bb81a78574457f88fa74d68280e3f9b2`.
- Full remote tree walked via GitHub connector: 493 files.
- Local tree (excluding dist/deps/build/app-build): 659 files.
- **Remote-only files: NONE.** Every remote file exists locally.
  Local-only files are root APK/ZIP artifacts, `libzyrolame.so` binaries
  (built in CI by design), HANDOVER_PROMPT.txt and FOR_CHATGPT.md.
- Remote `app/src/androidTest` contains exactly the two local files,
  same sizes: EngineExportInstrumentedTest.java (11216 bytes),
  ThemeUiInstrumentedTest.java (6593 bytes), package `com.zyro.compress`,
  tests `transcodesWithDefaultDecoder` / `transcodesWithStrictSoftwareDecoder`.
- Code search for `zyroprime` in repo: 0 results.
- Conclusion: the CI #321 browser log report naming
  `com.zyroprime.compress...transcodesPushedInputToValidMp4` 192x192 and
  gradlew/bundled-LAME steps does NOT match this repository. It must not
  be used for fixes. No stale files to delete; deleting anything would
  break the local snapshot.
- Public run page confirms only: Android compile job failed in emulator
  step (step 11), java + manual pass. Logs need owner sign-in.
- Local tests: 158/158 classes pass.
- Next: parent browser task reads true signed-in logs for run
  53137689507 job 164548155622 step 11, exact failed test/step lines.
  Then fix root cause, CI green, tag v1.14.75, release, feed, APK+TXT.
- Device NOT TESTED, logo A/B/C pending. No tag/release/feed touched.
