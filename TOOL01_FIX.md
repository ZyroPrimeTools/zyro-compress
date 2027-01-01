# Tool 01 Fix — Compress Video 100% (owner device video, held local)
Rules check: quality, design, no-break, testing. Clean, Modern & Beautiful.
Status: IMPLEMENTATION COMPLETE — VERIFICATION INCOMPLETE (device NOT TESTED).
Held local: NO release/push/APK sent. Version stays v1.14.77/157.
Backup: TOOL01FIX-v1.14.77-2027-01-01-2054-PKT.tar.gz SHA-256 6350958aef901db96f843a85eee7b813da04d0b7106973a444efa4615b5f0dc7 (702 entries, verified before edits).

## Frame mapping (owner video -> fix)
1 Ghost/double: picker Dialog windowAnimations=0; selection/segmented repaint in place (no grid rebuild); estimate thumb cache + picker thumb LRU (90); progress/complete markRefresh instant swap; save-copy progress flash removed; stale job listener cleared on complete.
2 Empty: big soft circle with + (not compress glyph), only "Select a video to compress", extra line removed, saved footer kept.
3 Picker: Done/Preview/Clear truly disabled at 0 (enabled+clickable+alpha), single selection in-place ring/check only old+new cell, no two checks, cached thumbs smooth scroll.
4 Setup card: Original -> Estimated + % smaller / Already smaller note, dims/fps detail, filename one small line.
5 Estimate: Medium 21.7->27.6 root = clampVideoBitrate 400k floor after never-bigger cap; a1Plan now scales to 95% source, presets never estimate bigger (Higher Quality slider explicit, labelled bigger). Target only limits downward: aim=min(target, quality estimate, source); 20.5MB + target100 no longer 93.1; alreadySmaller flagged + note. Actual neverBigger retry unchanged.
6 Labels: High/Medium/Low + descriptions, "Target Size Presets", chips end-padding no cut text.
7 Video: "Advanced Options", "Target Size" + MB value, Less Space/Balanced/Higher Quality full, tab switch scroll-top + 48dp bottom padding, Framerate not clipped by Start.
8 Audio: Remove Audio toggle palette-correct off-track (dark hardcode removed), no-audio/remove dims + chips truly disabled (no ripple/press), volume disabled+unfocusable.
9 Complete: "Delete Original Video", "Compress Another Video", instant swap no overlap, same-size honest line.
10 Preview: time own centred row above controls, full 0:00 / 9:11, no ellipsize/squeeze/overlap.
11 Back: setup->empty, complete->empty, progress no back (Cancel only), empty system back.

## Evidence
Tests 159/159 classes pass (Tool01A1Test 130 checks incl owner estimate cases + ghost wiring).
Signed held APK dist/Zyro-Compress-v1.14.77.apk 5,488,002 bytes SHA-256 415483aa657e6b050b370a79b570a4aea6718a167560df3cdfeb270e4d7d9d2a, zipalign 16KB OK, libzyrolame arm64+arm32.
Known: device NOT TESTED; Higher Quality may estimate bigger by explicit choice (labelled); estimate scale-down bitrate below encoder floor possible, never-bigger retry protects actual file.
