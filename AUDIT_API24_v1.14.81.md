# Android 7 API 24 startup audit v1.14.81
Rules check: quality, design, no-break, testing

Smoke: debug APK install Success, am start issued, pidof absent 30s,
logcat unreachable (workflow defect, parent browser reorder needed:
pidof failure must dump logcat before exit).

Findings (CONFIRMED in source):
- java.nio.file.Files is API 26. CrashReporter.install runs in
  MainActivity.onCreate and uploadPending referenced
  Files.readAllBytes; AudioExtractEngine, CoverTagEngine and
  CoverScreen had the same API 26 reference. All replaced with
  Logic.readFileBytes/writeFileBytes stream helpers (API 24 safe).
- Dead MainActivity.previewBack(android.window.BackEvent) put an
  API 33 class in a method signature; removed. Predictive back
  registration stays SDK>=33 guarded.
- Haptic CONFIRM/REJECT constants are SDK>=30 guarded with
  CONTEXT_CLICK/LONG_PRESS fallback; no VibrationEffect anywhere.
- One unguarded setAutoSizeTextTypeUniformWithConfiguration
  (API 26) in Screens platform chip; now SDK>=26 guarded with
  fixed-size fallback, same as the other call sites.
- Lint NewApi on source copy: no issues (it missed Files, so
  source-scan regression checks pin the guards in Tool01A1Test).

Evidence: backup API24-v1.14.81 tar SHA b13b27a2 verified 738
entries before edits; tests 159/159 (Tool01A1Test 253); signed
APK rebuilt SHA bcc39eb0, dex has zero BackEvent and zero
java/nio/file/Files references. Device/emulator NOT TESTED here;
CI Android 7 smoke is the proof, with logcat dump on failure.
