# Zyro Compress v1.7.5

versionName: 1.7.5
versionCode: 27
minSdk: 24
targetSdk: 36

## Clean screens
- Files now shows only All, Today and This Week. Compressed and Tools chips are removed.
- Smart Scan size section removed. The Nothing selected card is removed; a slim Compress selected action appears only after ticking videos.
- Old Files summary, PASS filter, search and selection bar stay removed.
- More bottom clearance so the tab bar does not cover the last cards.

## Never bigger output
- Every compress mode now measures the real output. If it is not smaller than the original, it retries up to twice at corrected lower video and audio bitrate and lower resolution, keeping the smallest measured file.
- If it still cannot shrink, the original copy is saved instead when the container matches, with an honest note. Audio extraction retries at lower audio bitrate.

## Verification
- Full regression suite passed including Ui175Test.
- Signed with the original release key, certificate matched.
- Package com.zyro.compress, version 1.7.5, versionCode 27, Android 7.0 minimum, target API 36.

New theme preview is separate and not applied until confirmed.
Physical-device visual and compression check is still the final word.
