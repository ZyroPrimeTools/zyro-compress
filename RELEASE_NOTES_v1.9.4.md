# Zyro Compress v1.9.4

versionName: 1.9.4
versionCode: 42

Same design, honest numbers. P1 forensic fix batch:

- PASS is now shown only from the measured output file. Before
  encoding the badge says FITS ESTIMATE or ALREADY FITS.
- Estimates are computed from the effective clamped encoder
  bitrate, never below the encoder floor.
- The first encode attempt uses the shown plan bitrate, never a
  silently raised density bitrate.
- Platform Pass retries up to three measured corrections,
  keeping the smallest measured file.
- Copy-original never discards your edits; edited output is kept
  and the result spec line is probed from the real file.
- Cancel force-stops the encoder and quarantines it before the
  next job, so two exports never run at once.
- "Space saved on Home" toggle now really shows or hides the
  Home storage stats.
- Back from Compare returns to Result; Presets opened from Setup
  or the Compress hub returns there from both header and system
  Back; confirmation messages survive navigation.
- Update notification taps go through a non-exported trampoline
  with a one-time token, so other apps cannot trigger update
  downloads or installer prompts.
- Release workflow, test harness (all 15 main sources compile),
  script permissions and version gates fixed.

Design, theme, logo, dock and Home layout unchanged.
Signed with the original release key. Device check pending.
