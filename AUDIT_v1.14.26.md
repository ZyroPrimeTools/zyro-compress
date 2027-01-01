# AUDIT v1.14.26 / versionCode 106 — HELD local, not released

Owner latest video: leaving the app and reopening showed Home and
Compress on top of each other (double title, double tools, double
dock), then it cleared. Every reopen.

## Root causes found
1. System task-snapshot preview window: the snapshot of the last
   screen (Compress) was drawn over the live rebuilt screen (Home)
   during the relaunch window animation.
2. Back on Home finished the activity, so every reopen was a cold
   relaunch with splash + snapshot mismatch instead of a resume.
3. A half-finished tab slide / predictive-back preview transform
   froze when backgrounded and resumed over the settled screen.
   `Ui.resetView` returned early at rest without cancelling a
   running view animator, and motion-animator cancel left the
   partial translation/scale in place.
4. Gallery viewer stage animator lived in a separate dialog window,
   outside the activity tree reset.

## Fix
- `android:windowDisablePreview=true` in all four themes (light,
  dark, v31, night-v31); opaque brand window background until
  frame one.
- Back on Home parks the task (`moveTaskToBack`) instead of
  finishing; reopen resumes the exact screen left, one title,
  one dock. No `super.onBackPressed()` finish path remains.
- Splash exit animation listener removes the splash in the same
  frame Home draws (API 31+).
- `onPause` park-clean: slide/back/refresh flags cleared,
  predictive-back preview rested, whole current tree + dock +
  toast + banner + viewer stage animators cancelled and rested.
- `onResume`: stray contentHost children (not current screen,
  toast or banner) dropped and rested before first frame back;
  current tree rested, invalidate.
- `Ui.resetView` always cancels the view animator, even at rest;
  motion-animator cancel restores the resting transform.
- Rotate/resize (`onConfigurationChanged`): frozen transition
  transform cleared, screen relayouts clean; theme-change rebuild
  carries no slide direction.

## Audit of the same class
Tab switch, background return, rotate, theme change, first open
after update (banner delayed, single, parent-checked), viewer
open across background, toast/banner survival — all one screen,
resting transforms, no snapshot overlay.

## Evidence
- `./run-tests.sh` exit 0, **109 classes passed, failed none**
  (new Ui11426Test, 30 checks; older tests version/changelog/feed
  shifted).
- Full-source compile PASS.
- Signed APK original key, apksigner v2+v3 verify (build
  signature.txt), zipalign OK:
  `Zyro-Compress-v1.14.26.apk`, 4,584,078 bytes,
  SHA-256 `9b8f94b86a887443df30766c3e581209a37066b1a1bfce4607b8d361827f3cd3`,
  package `com.zyro.compress`, versionCode 106, minSdk 24,
  targetSdk 36.
- `update.json` untouched (released v1.14.25). Nothing published,
  pushed or sent to owner.

## NOT TESTED
Device NOT TESTED — owner Samsung S23 Plus reopen/tab/rotate check
pending. No perfect/fixed claim.
