# Audit v1.11.4

User device evidence: 2.52 GB, 1920x800, 3:52:24 video; player
seek stuck and returned to start; 3 GB file must reach
300-250 MB.

Research: official Android Media3 scrubbing guidance
(developer.android.com/media/media3/exoplayer/scrubbing,
checked 2026-12-30): frequent seekTo aborts in-flight seeks
and resets the decoder; scrubbing needs coalesced/throttled
seeks. Sync-point seeking is faster than exact on large files.
This player is MediaPlayer/VideoView (Media3 is the encode
engine), so the equivalent SEEK_CLOSEST_SYNC is used.

Root cause CONFIRMED in code: seek maths multiplied int
progress by int duration; 1000 x 13,944,000 ms overflows int
and wrapped seeks toward start. Also the ticker/skip buttons
read the stale decoder position during in-flight seeks.

Fixes: long seek maths (Logic.seekProgressMs/seekBarProgress),
pendingSeekMs preserved until onSeekComplete, throttled
400 ms scrub preview + final seek on release, buffering
indicator, full h:mm:ss label, one error recovery at the
same position, Compare shared seek coalesced to release.

Big target: chips 200/250/300 MB, slider/typing to 500 MB.
Audio capped to 30% of a sub-1 Mbps budget (old plan kept
128k audio, ~10k video for 250 MB). Plans for the user video:
200 MB -> 344x144 24fps 78k+32k est 192 MB; 250 MB ->
344x144 24fps 105k+32k est 240 MB; 300 MB -> 344x144 30fps
133k+32k est 287 MB. Not extreme, estimate inside target,
PASS measured-only with existing corrections. Normal
WhatsApp 64 MB/60s audio unchanged; 5 MB extreme unchanged.

Evidence: ./run-tests.sh exit 0, 57 classes passed, new
Ui1114Test 42 checks. Full-source compile 15/15 PASS.
APK 4416142 bytes, SHA-256 1b4e0acce1dbf24610e7b0fca1d3dfc17dea9cf2edf5aa7f2b317fed8678f5ce, versionCode 54, minSdk 24,
targetSdk 36, apksigner v2+v3 PASS, 1 signer, zipalign OK.
Device seek/encode NOT TESTED, user verdict pending.

FINAL STATUS: IMPLEMENTATION COMPLETE — VERIFICATION INCOMPLETE
