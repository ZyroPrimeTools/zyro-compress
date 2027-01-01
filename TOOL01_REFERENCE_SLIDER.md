# Tool 1 reference slider + all sizes (2027-01-02, held local)
Rules check: quality, design, no-break, testing

Owner reference Compressor screenshots/video: thick rounded target bar, vertical line handle, full drag live MB/estimate/dims/%, warning pill "Target size not possible, tap for info", chips style. Add: har size video mutabik fully support.

Fix (Tool 1 only, v77 design otherwise unchanged, own code/branding):
- styleReferenceTargetSeekBar: 16dp thick rounded track, filled blue, 5x44dp vertical line handle extending above/below, plain blue MB value right (tap to type exact MB/GB kept).
- Drag live: MB value, estimate card value, % smaller, detail dims/fps/codec/audio all update while dragging; warning pill appears/disappears live under slider (tap info + Use X MB instead kept), no duplicate bottom warning.
- Chips reference style: H.264 (Compat) / H.265 (Efficient) pill chips, Resolution Original · <short>p, Framerate Original · <fps> / 60fps / 30fps.
- All sizes: slider range adapts per video (tiny <2MB floor src/100, MB floor 0.1MB, >=100MB floor 0.5MB, max original or larger typed/chip target), 10000 log steps for fine GB control; estimate/warning/encode exact target never above for tiny/MB/GB (test loop 0.8MB, 18.4MB, 250MB, 5GB, 20GB).
- Cancel real, ghost zero, custom exact kept.

Backup: TOOL01REFSLIDER-v1.14.83-2027-01-02-0226-PKT.tar.gz SHA-256 5044729cd200ece7be6649dd11b24f5f2c14ff2d0d592c65416162a56a3b68e5, 723 entries verified.
Tests: 159/159 classes pass, Tool01A1Test 330 checks, full-source compile pass.
Signed held build v1.14.83/163 SHA-256 2deb2183b4be6a1a433fed0adacc511adf8e68fb591f0badf8132339865ea673, 5,504,386 bytes (dist release copy restored after build).
Device NOT TESTED. No release/push/APK send; owner Release word pending.
