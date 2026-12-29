# Android Compatibility Report, Zyro Compress v1.6.0

- minSdk 24 (Android 7.0), targetSdk 34, compileSdk 34.
- Package com.zyro.compress, versionName 1.6.0, versionCode 19.

## Per-version handling

- Android 7.0-7.1 (API 24-25): legacy public-folder save with
  WRITE_EXTERNAL_STORAGE (maxSdk 28), classic MediaStore
  external URI, PNG launcher icons, no notification channels,
  startService route, READ_EXTERNAL_STORAGE for scan.
- Android 8.0-8.1 (API 26-27): notification channels,
  startForegroundService, adaptive icon.
- Android 9 (API 28): legacy save still, channels, adaptive icon.
- Android 10-12L (API 29-32): scoped MediaStore with
  RELATIVE_PATH and IS_PENDING, all-volume scan, foreground
  service type, READ_EXTERNAL_STORAGE to API 32.
- Android 13 (API 33): READ_MEDIA_VIDEO, POST_NOTIFICATIONS
  asked in context, predictive back callback.
- Android 14 (API 34): READ_MEDIA_VISUAL_USER_SELECTED limited
  access accepted for Smart Scan, dataSync foreground type with
  its permission, predictive back.
- Android 15-16 (API 35-36): NOT TESTED. Code uses no API above
  34 unguarded; foreground type should move to mediaProcessing
  when targetSdk reaches 35, noted in the manifest.
- Android 17 (API 37, stable since June 2026, verified from
  official Android docs): NOT TESTED. This build environment
  has only the android-34 platform, so no API 37 test was run
  and no Android 17 support claim is made. targetSdk stays 34;
  raising it is a separate release with its own testing.

## Dependencies

- Media3 1.4.1, all modules one version. AAR minSdk 19,
  Transformer 21, so API 24 is supported by the libraries.
- AndroidX Core 1.8.0, Lifecycle 2.3.1, ExifInterface 1.3.6:
  AAR minSdk 14.
- No dependency blocks minSdk 24.

## Testing evidence

- Build verified: aapt2 badging sdkVersion 24, target 34.
- Static compatibility review: every API 25+ call site guarded
  or on a version-scoped route.
- Emulator tested: NONE, no emulator in this environment.
- Physically tested: NONE here. Owner device verdict pending.
