# Zyro Compress v1.11.4

versionName: 1.11.4
versionCode: 54

Large-video player seek and big target compress:

- Player seek fixed for large videos: scrubbing, forward/back
  10 seconds and double-tap skip no longer stick or jump back
  to the start. Seek maths is overflow-safe for multi-hour
  videos, the target position is preserved while the decoder
  catches up, and seeking uses the closest keyframe.
- Time label always shows the full length, for example
  0:09 / 3:52:24, never cut.
- Buffering shows while a seek lands. If playback errors, one
  recovery attempt keeps the same position.
- Big exact targets: new 200 MB, 250 MB and 300 MB chips in
  Quick, Custom and Platform, slider and typing up to 500 MB.
- Big-video plan balance: a 2.52 GB, 3:52:24 video to 250 MB
  plans about 240 MB with audio capped so video keeps the
  bits. PASS still comes only from the measured file.
- WhatsApp Doc platform tile shows its full name.

Signed with the original release key. Device check pending.
