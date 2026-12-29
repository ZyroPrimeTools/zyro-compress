# Zyro Compress v1.7.0

versionCode: 22

## Reliability and compatibility
- Upgrade all Media3 Transformer, Effect and Common modules together to stable 1.11.2.
- Enable Media3 CodecDB Lite chipset-specific encoder and B-frame recommendations when device benchmark data is available; retain safe defaults when no recommendation exists.
- Move the app target and compile SDK to Android API 36.
- Use the Android media-processing foreground-service type for video work on Android 15+, with a bounded timeout handler.
- Preserve waiting queue entries when Android ends a media-processing session; keep the interrupted active job available for retry.
- Separate software-decoder fallback from video-encoder selection. A decoder fallback no longer forces a software video encoder; Media3 retains its hardware encoder selection and fallback chain.
- Add a final low-resolution default/hardware-first decoder retry after strict software-decoder attempts, including audio extraction, and disclose which decoder path was used.
- Run sample previews through the same safe codec fallback ladder as full compression, and report decoder, resolution, audio-bitrate and effect changes when safer settings were needed.

## Interface
- Add safe edge-to-edge insets for status bars, navigation bars, display cutouts and the on-screen keyboard on Android 11+.
- Keep transparent system bars consistent when the user switches light/dark theme while the app is open.
- Add balanced vertical spacing between wrapped filter rows.
- Hide the zero-count summary strip on an empty Files screen and remove the duplicate sort label from the saved-size summary.

## Verification
- Pure-Java regression suite.
- Android Gradle debug APK build against API 36.
- APK package, version, target SDK and signature verification in CI.
- Signed release pipeline requires the existing release keystore and verifies its SHA-256 certificate fingerprint before publishing.

Device-specific hardware codec behavior and physical-device UI testing must be reported separately from CI results.
