# Zyro Compress v1.9.0 forensic audit

Method: bit-by-bit code audit of every screen, tool, job path and
theme token against the three device screenshots (Activity queue,
Activity scrolled, Platform Pass setup with job sheet), plus the
full pure-Java regression suite and a signed APK build. No device
was available here, so device rows are NOT TESTED, never PASS.

## Root causes found and fixed
1. Cancel looked dead: (a) Engine.run/stream-copy/GIF reset the
   cancelled flag at every attempt, so a Cancel between attempts
   was lost; (b) no watchdog if Transformer.cancel() never
   reported, the job hung at 1%; (c) the same job could be queued
   4 times, so cancelling the running one instantly started an
   identical job at 1%; (d) no immediate UI feedback.
   Fix: beginJob() resets once, entry checks throw, 3s cancel
   watchdog, duplicate queue guard, Cancelling status, honest
   "Cancel this job" label when a queue waits.
2. Remove threw the user back: removeQueuedJob/cancelAllJobs fired
   the queued job's setup callback, which rebuilt the Platform
   setup screen over Activity. Fix: waiting callbacks never fire
   (Batch state callbacks still settle), Activity refreshes in
   place with a toast.
3. Finished jobs yanked the screen: result/error callbacks
   navigated from any screen. Fix: route-guarded callbacks, toast
   elsewhere, Batch state always updates, Batch rebuild only on
   the Batch screen.
4. Back was full-back: Setup/Tool/Scan/Batch/Compare always went
   to the Compress hub (Batch to Home) regardless of origin.
   Fix: one-level nav stack, origin restored, rebuilds never push.
5. Setup sheet covered the platform grid: full job card plus
   Queue button in the fixed action area. Fix: slim one-line job
   strip (status, percent, Cancel) in setup and tool action areas;
   full card stays in Activity and Batch.
6. Dark theme hid values: gradientText used an ink shader, so job
   percent, estimate, resize size, result values and Z.A.K. were
   invisible on dark. Fix: palette-aware value text.
7. Appearance sample dock was always ink. Fix: white dock on
   light, ink dock on dark, selected pill and labels per theme.
8. Lines broke to a second line: queue meta ("position 1" wrapped),
   batch meta, long Activity paragraph, WhatsApp Document /
   Telegram Premium tile names truncated. Fix: short labels
   (Waiting 1, WhatsApp Doc, TG Premium), single-line meta,
   one-line Activity note.

## Per area
- Home: PASS code (full-page scroll unchanged), device NOT TESTED
- Compress hub / tools list: PASS code, device NOT TESTED
- Quick Compress: PASS code (setup, strip, queue guard), device NOT TESTED
- Platform Pass: PASS code (tiles one line, strip, cancel), device NOT TESTED
- Custom Size: PASS code, device NOT TESTED
- Smart Scan: PASS code (back stack, cancel scan), device NOT TESTED
- Batch: PASS code (state settles, cancel-all, one-line meta), device NOT TESTED
- Trim: PASS code (lossless/exact, back to origin), device NOT TESTED
- Resize: PASS code (exact/percent/custom, value visible dark), device NOT TESTED
- Convert: PASS code (H.264/H.265, remux honesty), device NOT TESTED
- Extract Audio: PASS code (copy/re-encode, trim, chips real), device NOT TESTED
- To GIF: PASS code (range/fps/width/colours, cancel flag), device NOT TESTED
- Speed: PASS code (preview speed, spec speed), device NOT TESTED
- Compare: PASS code (back stack, drift ticker route-guarded), device NOT TESTED
- Image compress (Files): PASS code (unchanged path), device NOT TESTED
- Files Video/Audio/Image/GIF: PASS code, device NOT TESTED
- Activity / queue: PASS code (cancel/remove/cancel-all in place), device NOT TESTED
- Result / share / open: PASS code (no yank from other screens), device NOT TESTED
- Settings + sub-screens: PASS code (sample dock both themes), device NOT TESTED
- Player / fullscreen: PASS code (unchanged), device NOT TESTED
- Light theme: PASS code, device NOT TESTED
- Dark theme: PASS code (values visible), device NOT TESTED
- Back navigation: PASS code (one level, origin), device NOT TESTED
- Updater feed: PASS code (v1.9.0 vc38 prepared), live NOT TESTED
- Signing: PASS (original cert matched, v2+v3, zipalign OK)
- Tests: PASS (full suite exit 0, Ui190Test 33 checks)
- FAIL: none known. Physical device is the final word.
