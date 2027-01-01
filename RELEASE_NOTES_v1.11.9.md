# Zyro Compress v1.11.9

versionName: 1.11.9
versionCode: 59

Gallery save + speed, researched first:

- Save root fix: MediaStore SIZE column is stale while a file is
  pending on some phones; the old check deleted a correctly
  copied file and said "Could not save to gallery". Now verified
  by written bytes + file descriptor, unique-name retry, and
  Movies/ZyroCompress fallback folder.
- Encoded file is never lost on a save failure and never
  re-encoded for it: it stays in the app, Save retries saving only.
- Faster simple compress: no GL effect when size is unchanged,
  frame-drop only when actually reducing, AAC audio copied
  (transmux) when it fits with no audio edit, H.264 fast default
  (H.265 still a choice and auto for extreme targets),
  calibration sample only on tight limits and shorter.
- Duplicate FAILED entries for the same job removed.
- Progress stays 99% while saving; 100% only when saved + measured.

Signed with the original release key. Device check pending.
APK 4424334 bytes, SHA-256 8653bd5cf57e5840fbeef90c40f93b95961289d8aa1ff915e612e8782601821b
