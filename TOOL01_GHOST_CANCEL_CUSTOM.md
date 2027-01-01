# Tool 1 Ghost / Cancel / Custom Target — 2027-01-02 00:35 PKT owner video (77.65s)

Rules check: quality, design, no-break, testing. Scope: Tool 1 Compress Video ONLY
(shared Engine cancel + Logic parser are Tool 1 path; no other tool UI touched).
Held local, NO release/push/APK sent. Version stays v1.14.81/161 held.

## Backup-first
- ~/workspace/backups/zyro-compress/TOOL01GHOST-v1.14.81-2027-01-02-0035-PKT.tar.gz
- SHA-256 df1f4e96bdfd2c1a16dd02ff7c91d80978b95cad3b086ab23be9531f5a7abf24, 2784 entries verified.

## Owner evidence
Ghost/overlap scroll/tab/slider/chips/progress; Cancel does not stop process
(returns setup ~75s, encode continued); target size user must type own size like
reference Compress app; design like v1.14.78 (cool), with new fixes.

## Root causes + fixes
1. Ghost: Tool 1 animated alpha/translation/scale (softIn/popIn), press-scale on
   cards/chips/start/cancel, border-stroke animation, elevation shadows inside
   scroll, picker sheet rise + slide/fade close, audio height/alpha collapse,
   animated progress bar — all over transparent page/col/scroll containers.
   Fix: ALL removed/instant in CompressVideoScreen; opaque(a,page,col,scroll)
   theme background on empty/setup/progress/complete/failure; instant tab swap;
   changed-only progress repaint kept; ripple+haptic kept. Single resting layer
   every frame.
2. Cancel: one Transformer.cancel() post could be missed by busy codec; 3s
   watchdog then threw and UI returned to setup while orphan encode continued.
   Fix: Engine.cancel() repeats every 400ms (bounded 12s) until callback clears
   Transformer; watchdog grace 3s -> 10s so Cancelling stays until process truly
   ends or quarantine bound; MainActivity delayed partial-temp sweep deletes
   partial even if slow codec writes last chunk; tmp.delete in finally kept;
   orphan reuse gate kept (no new encode over a stopping one).
3. Custom target: customTargetMb integer MB invisible, no entry point.
   Fix: exact bytes state (customTargetBytes+customTargetGb); Custom chip in
   Target Size Presets (selected label "≤ 12.5 MB Custom"); Video tab MB value
   is tappable pill; sheet with hero decimal input + MB|GB, live exact byte
   line, live candidate plan (estimate/dims/fps, already-smaller, quality-drop,
   impossible + "Use X MB instead" fill), clear custom, invalid stays open.
   Logic.a1ExactTargetBytes floor-to-bytes (typed ceiling never exceeded),
   comma decimal, cap 100 GB, precision-preserving reopen text. Apply feeds
   existing exact-limit CBR + calibration + measured correction + exactLimitKept
   gate: saved file never above typed size, may be smaller for quality.
   Impossible apply blocked in sheet with suggestion; chip/settings impossible
   keeps existing warning/suggestion/start gate.
4. Design v1.14.78 proportions restored: 20dp sides, spacers 16/18, preset
   cards 16/14 padding 15.5sp, tabs padding 4 / 14sp, target chips 16/10
   padding 56dp full text, headings 15sp. Compact fixes kept: chips full text
   no truncation, slim sliders, picker selected blue, no duplicate estimate
   line, drag sheet, 99% saving, single UiState/plan, haptics, failure/settings.

   Extra from team audit: tab switch + progress/complete/failure no longer
   restore old scrollY into different-height content (starts at top, v1.14.78
   behaviour); Cancel freezes bar/MB/status on Cancelling; Tool 1 start blocks
   on sampleRunning/queuePaused/currentJob so a queued job cannot ignore
   Cancel; executor task rechecks cancelRequested at start.

## Evidence
- Tests: ./run-tests.sh 159/159 classes PASS, Tool01A1Test 278 checks
  (parser table, roundtrip, plan never-above, ghost-free wiring, cancel wiring).
  Full-source compile PASS inside suite.
- Signed held APK dist/Zyro-Compress-v1.14.81.apk 5,504,386 bytes
  SHA-256 e750e4c6788358be54d3e63fbea7b52483d437d8b86ecb5febbd30be14caa5c2
  (build-apk.sh original-key fail-closed; version still 1.14.81/161 held).
- Device NOT TESTED. Owner Samsung S23 Plus check required: scroll/tab/slider/
  chips/progress ghost, Cancel truly stops + no partial + notification ends,
  custom 12.5 MB / 0.5 GB measured output ≤ typed, impossible suggestion,
  both themes. Perfect claim nahi.
