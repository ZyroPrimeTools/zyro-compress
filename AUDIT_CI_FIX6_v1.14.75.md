# AUDIT CI FIX6 v1.14.75 (2027-01-01)
Rules check: quality, design, no-break, testing

CI #322: java PASS, quality PASS, Android compile + Android 11 media PASS
(CBR/VBR fix works), only Android 7.0 min-SDK smoke FAIL:
INSTALL_FAILED_NO_MATCHING_ABIS on x86_64 emulator; debug APK carried
arm64-v8a + armeabi-v7a libzyrolame.so only.

Fix: tools/build_lame.sh optional LAME_ABIS env (space-separated),
default unchanged arm64-v8a + armeabi-v7a (release path identical).
x86_64 -> x86_64-linux-android24, x86 -> i686-linux-android24,
unknown ABI fails closed. CI debug build adds x86_64 so the debug
APK installs on the x86_64 min-SDK emulator; release APK stays
arm-only, app behavior unchanged.

Evidence:
- Backup-first CIFIX6-v1.14.75-2027-01-01-1752-PKT.tar.gz
  SHA-256 4526b5e6da0a09b74a7265b6e0493e007039d15a6dc873795aebf365bf12de71,
  717 entries, verified before edits.
- bash -n tools/build_lame.sh OK.
- Real x86_64 build in /tmp sandbox with NDK r28c: ELF 64-bit x86-64
  libzyrolame.so 263,128 bytes, LOAD alignment 0x4000 (16 KB).
- Local jniLibs still arm64-v8a + armeabi-v7a only.
- Tests 158/158 classes pass.
- Signed release APK rebuild SHA-256
  c6b4fc2d0d612bf00b9efd216df227004d44921580c4a3e63d93c7d7c89c0b70,
  5,455,143 bytes, libzyrolame.so arm64 (242,560) + arm32 (215,296)
  only, no x86_64 in release APK.
- Device NOT TESTED, logo A/B/C pick pending.

Workflow edit (parent browser, connector cannot edit workflows):
verify.yml android-debug-build job only, LAME step line becomes
  NDK="$ANDROID_HOME/ndk/28.2.13676358" LAME_SRC="$RUNNER_TEMP/lame-3.100" LAME_ABIS="arm64-v8a armeabi-v7a x86_64" bash tools/build_lame.sh
plus after armeabi test line:
  test -s app/src/main/jniLibs/x86_64/libzyrolame.so
plus in Verify APK step after armeabi unzip line:
  unzip -l "$APK" | grep -q "lib/x86_64/libzyrolame.so"
Other jobs and release.yml unchanged (arm only).
