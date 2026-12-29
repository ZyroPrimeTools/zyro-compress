# Zyro Compress v1.7.4

versionName: 1.7.4
versionCode: 26
minSdk: 24
targetSdk: 36

## Changes
- Refined light and dark theme surfaces, card contrast, borders and shadows.
- Improved compact-width bottom navigation sizing and single-line labels.
- Added explicit six-state theme screenshot capture for Home, Compress and Settings in Light and Dark modes.
- Added screenshot directory creation, absolute-path logging and an exact six-image assertion to Android instrumentation.
- Strengthened emulator verification with an explicit app PID check, post-instrumentation crash scan and screenshot artifact validation.
- Updated release automation to derive version metadata from the selected semantic-version tag and release notes.
- Release signing remains restricted to the original keystore and expected certificate SHA-256 fingerprint; temporary CI keys are not accepted for publishing.

## Verification policy
A release is eligible only after the full Zyro Compress verification workflow succeeds for the exact commit: pure-Java regression tests, Android debug build and APK verification, emulator launch, Media3 instrumentation, six theme screenshots and no app-process fatal exception.

The signed release workflow independently verifies the original signing certificate, package ID, version metadata, target SDK and APK signature before publishing.
