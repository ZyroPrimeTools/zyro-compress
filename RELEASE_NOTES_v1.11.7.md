# Zyro Compress v1.11.7

versionName: 1.11.7
versionCode: 57

Actual-error fixes from device screenshots:

- First attempt fits better: audio is capped to 30% of every
  target budget (no exemption), and long videos get more
  headroom, so a 2.52 GB, 3:52:24 video aimed at WhatsApp,
  250 MB or 300 MB plans inside the limit first time.
- Retry time is honest: a retry resets its ETA with its
  progress, no more "About 18s left" at 1% of a fresh retry.
- Player in crop edit shows direct play/pause and stop on the
  screen. Frame drag still works everywhere else.
- Smart Scan is calm: slim ink selected button, smaller tick,
  no big orange block. Ticking and sorting update in place,
  no blink or ghost rebuild.
- Loading is one card only, with an animated bar, percent,
  estimated time left and elapsed time. Cancel stays clean.
- Play Protect: permissions audited, nothing unnecessary or
  sensitive beyond the in-app updater. The sideload warning
  itself cannot be removed in code; only a Play Store listing
  removes it permanently.

Signed with the original release key. Device check pending.
