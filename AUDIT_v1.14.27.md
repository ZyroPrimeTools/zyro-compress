# AUDIT v1.14.27 / versionCode 107 — HELD local, not released

Owner report: app band honay ke bawajood music khud start ho
jata hai (automatic music start despite closing).

## Root causes found
1. `MainActivity.onPause` paused NOTHING. A playing
   VideoView/MediaPlayer kept its audio going while the app
   was backgrounded/parked (`moveTaskToBack`), and VideoView's
   saved target state restarted playback by itself when the
   surface came back on reopen — music starting on its own.
2. Gallery viewer autoplays in `onPrepared` unconditionally;
   backgrounding with the viewer open had no pause at all.
3. Mini-player fullscreen dismiss resumed inline playback with
   `big.isPlaying() || wasPlaying`, so music the user had just
   paused in fullscreen restarted by itself on close.
4. `releaseCachedPlayer` only removed the view; a cached tool
   player already detached for reuse (parentless) was never
   stopped, so its sound could outlive the tool screen.
5. No single-sound rule: tool player, viewer, Compare and the
   audio sheet could overlap.

## Crash repo check
Private repo ZyroPrimeTools/zyro-compress-crashes: issues #7
and #8 (open, 2026-12-31 21:33 PKT, app 1.14.25, Files screen)
are a real `StackOverflowError` at
`FileManager$Manager.hasSelection(FileManager.java:515)` —
the method called itself, so Files rendering recursed until
the stack blew. Fixed here: count entries directly
(`!selected.isEmpty() || !selectedFolders.isEmpty()`).
Issues #1–#6 are the closed relay tests. Nothing in the repo
is about playback; the music bug produced no crash.

## Fix — one PlaybackGuard for every sound source
- New `Ui.PlaybackGuard` registry: register / unregister /
  pauseAll / claim (starting one source pauses the rest, so
  exactly one sound at a time).
- Registered: tool mini player + its fullscreen stage
  (`Ui.PlayerView`, incl. picker mini and sample sheet),
  Gallery viewer, Compare pair, FileManager audio sheet.
- `MainActivity.onPause` and `onDestroy`: `pauseAll()`.
  Background = silence; reopen never resumes by itself, only
  a user play tap starts sound again.
- Screen navigation (`setScreen`, non-refresh) pauses all
  first; a same-tool refresh rebuild keeps the reused player
  playing. Cached player release is now explicit
  (`releasePlayer()`: unregister + stop) even when detached.
- Player detach (viewer/tool/dialog closed) releases the
  player; gallery cleanup and audio-sheet dismiss unregister.
- Gallery viewer: background pause sets `backgroundPaused`;
  prepared/surface return stays paused with the play icon up
  until the user taps play (a user swipe to another item is a
  fresh play intent).
- Fullscreen dismiss resumes inline only if fullscreen was
  actually playing at close and not user/background paused.
- Compare pause clears `playing` and restores the
  "Play both in sync" label, so the button never lies.

## Evidence
- `./run-tests.sh` exit 0, **110 classes passed, failed none**
  (new Ui11427Test, 31 checks; older tests version/changelog
  shifted).
- Full-source compile PASS (inside run-tests.sh).
- Signed APK original key fail-closed, apksigner v2+v3 verify,
  zipalign OK: `Zyro-Compress-v1.14.27.apk`, 4,584,078 bytes,
  SHA-256 `f75a25791b22fd6d0c022479ad019cca33a5ae2d2d27e4ca3418bf7a3c284f3b`,
  package `com.zyro.compress`, versionCode 107, minSdk 24,
  targetSdk 36.
- `update.json` untouched (released v1.14.25). Nothing
  published, pushed or sent to owner.

## NOT TESTED
Device par nahi chala: background pause, reopen par khud
start na hona, viewer/tool band karne par awaaz band, aur
Files crash fix owner ke Samsung S23 Plus check ke baad hi
confirm hoga. Perfect claim nahi.
