# Tool 01 Compress Video — Fix Round 2 (owner videos, 2027-01-01)

Rules check: quality, design, no-break, testing.
Clean, Modern & Beautiful App Design with soft and smoothness.
Backup-first: `~/workspace/backups/zyro-compress/TOOL01FIX2-v1.14.78-2027-01-01-2207-PKT.tar.gz`
SHA-256 `ce0329e5a8bfbc0cc6be0ead2f519571b49a1c10a6ba04dfdcab4b5ed8ad44c6`, 907 entries verified.
Held local: NO release/push/APK send. Version stays v1.14.78/158.

## Videos inspected
- Reference (123s): empty + circle, Original/Estimated simple card,
  Presets|Video|Audio, target chips, Advanced Options slider,
  progress live MB + red Cancel.
- Device (220s): ghost/double on scroll/tabs/chips/slider/progress,
  heavy thumbnail+filename card, 21.7MB under 25/50/100MB dropped
  to 426x240/640x360 + "Quality will drop", estimate jumps
  20.6 -> 27.6 -> 19.6, no-audio controls bright blue, 3 encode
  passes with percent restarting, 99% Saving stuck, Cancelling
  stuck, Done blue at 0 selected, Collections overlap, Framerate
  clipped by Start.

## Root causes + fixes
1. Ghost: tab switch rebuilt without refresh flag (animated swap),
   translucent/no-bg header+Start bar let scrolled text show
   through, progress text repainted every poll, card elevation
   shadow replayed on scroll. Fix: instant in-place tab swap,
   opaque header/Start backgrounds, changed-only progress repaint,
   fixed-height single-line progress labels, estimate card
   elevation 0. Soft smoothness = smooth scroll/tap, never ghost.
2. Card: heavy 72dp thumbnail + filename block removed;
   reference-simple Original -> Estimated, % line, dims/duration/
   fps/codec detail line. Card tap still previews.
3. Target: `Logic.a1Plan` already-under-target now returns the
   chosen quality plan (1080p kept), no density step-down, no
   warning (`a1TargetWarning` false when alreadySmaller),
   Higher-Quality estimate capped at source size (no 27.6 jump),
   slider estimate monotonic Less <= Balanced <= Higher.
4. Audio: disabled chips grey surface + muted text (Original no
   longer bright blue), controls alpha 0.35, truly disabled.
5. Progress: upward exact corrections bounded to 1 (was 2, i.e.
   3 passes); overall percent mapping first pass 0-70, retry
   70-95 "Improving quality", Saving 99 — never restarts at 0.
   Cancel during Saving honoured before/after save (saved file
   deleted, honest Cancelled, no Done-after-cancel); Cancel tap
   paints Cancelling instantly.
6. Picker: Done 0-selected grey disabled pill (not faded blue);
   Collections name single-line ellipsized, row centred.
7. Framerate: setup bottom padding 96dp + opaque Start bar.

## Evidence
- Tests: `./run-tests.sh` 159/159 classes pass,
  Tool01A1Test 149 checks (round2: under-target 25/50/100 keeps
  1920x1080 + no warning, slider monotonic, upward bound).
- Signed held APK `dist/Zyro-Compress-v1.14.78.apk` 5,488,002 bytes, SHA-256 `e94601abf0ce88c7dc2ac75567ef76e1047d2abc06764a89dbcb51df1bc68684`, cert original `3a78375c...58a9d`, zipalign 16KB OK, libzyrolame arm64+arm32.
- Device NOT TESTED — owner Samsung check pending, no perfect claim.
