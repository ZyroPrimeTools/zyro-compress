# Audit v1.11.7 — actual-error fix batch

Requirement: user device screenshots 2026-12-30 — 100% ke bad
wapas retry (2.52 GB, 3:52:24), player direct play/stop nahi,
Smart Scan orange + blink/ghost, loading 2 nested cards,
Play Protect Harmful app blocked. No blind work.

## Root causes (CONFIRMED in code)
1. Retry/ETA: audio cap had a >=1 Mbps exemption and flat 4%
   headroom on multi-hour encodes, so first attempts could
   overshoot and retry after 100%. ETA bug separate and exact:
   retry zeroed jobProgress directly, leaving the previous
   attempt's ETA ("About 18s left" at 1% of a fresh retry).
2. Player: crop edit (aspectEdit) hid centre play and the whole
   control bar, so no direct play/stop on screen.
3. Smart Scan: every tick/sort rebuilt the whole list
   (removeAllViews + new thumbnail views) = blink/ghost.
   Selected button was the big orange primary pill; thumbnail
   placeholder was orange gradient.
4. Loading: jobStrip drew its own glass card inside the
   action-area sheet card = two nested cards, no bar/ETA.
5. Play Protect: manifest audited. 11 permissions, all used:
   media read (Smart Scan), legacy storage (maxSdk 28/32),
   INTERNET + REQUEST_INSTALL_PACKAGES (in-app updater;
   API 26+ install intent is blocked without the permission,
   verified against Play Console policy help 2026-12-30),
   notifications, boot (persisted update-check job), foreground
   service + dataSync/mediaProcessing (encode service).
   No accessibility/SMS/contacts/location/mic/query-all.
   Exported: MainActivity (launcher/share/view) and
   UpdateJobService (BIND_JOB_SERVICE) only; provider and
   receivers not exported. The sideload Play Protect warning
   cannot be removed in code and is NOT claimed fixed; only a
   Play Store listing removes it permanently. README already
   documents More details -> Install anyway.

## Implementation
- Logic.targetAudioCapBps/planMargin: audio <=30% of every
  target budget; long/low-bitrate first attempts get 10%
  headroom (7% at 10+ min, extreme unchanged). User file plans
  WhatsApp 64 / 250 / 300 MB estimate inside limit, audio
  8k/32k/32k. PASS still measured-only, corrections remain.
- MainActivity.beginAttempt: progress + ETA + per-attempt clock
  reset together on every retry/fallback/GIF retry. Elapsed is
  total job time, ETA is per attempt.
- Ui.PlayerView: centre play/pause always visible in crop
  edit plus small stop button, both above overlay as separate
  touch targets; frame drag/pinch unchanged elsewhere.
- Screens Smart Scan: rows/checkboxes cached by uri, tick and
  sort repaint/reorder in place, thumbnails never reload;
  slim 44dp ink selected button, 22dp ink tick, neutral thumb
  placeholder. No orange selected block.
- Screens jobStrip: single card (action-area surface), animated
  shimmer bar, percent, ETA + elapsed, queue count, Cancel.
  Activity card also shows ETA + elapsed.
- Version 1.11.7 / versionCode 57 manifest + Gradle, changelog
  first, README synced.

## Evidence
- ./run-tests.sh exit 0: 60 classes passed, failed none; new
  Ui1117Test 58 checks (audio cap all budgets, user-file plans
  inside limit, ETA/elapsed labels, beginAttempt wiring, player
  edit controls, scan in-place guards, single-card strip,
  exact permission list + sensitive absences).
  Full-source compile 15/15 PASS.
- APK dist/Zyro-Compress-v1.11.7.apk: 4,420,238 bytes,
  SHA-256
  36aaacac7b24d82e16edf928b5cf4de47b7526016558b08e241ff02a3d4e8417.
  Badging com.zyro.compress versionCode 57 / 1.11.7, minSdk 24,
  targetSdk 36, 11 permissions; apksigner v2+v3 PASS, 1 signer
  original key; zipalign OK.
- update.json synced tag v1.11.7, versionCode 57, size/SHA above.

## Not tested
- Device first-attempt fit on the 2.52 GB file, retry ETA,
  crop-edit play/stop feel, Smart Scan blink, loading animation
  and Play Protect behaviour NOT TESTED; user verdict pending.
  No perfection claim. Play Protect warning may still appear.

FINAL STATUS: IMPLEMENTATION COMPLETE — VERIFICATION INCOMPLETE
