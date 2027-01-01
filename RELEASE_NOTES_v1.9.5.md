# Zyro Compress v1.9.5

versionName: 1.9.5
versionCode: 43

Same design, full polish. Every tool, option and theme checked
under the v4.0 engineering constitution:

- Resize sizes are encoder-aligned at plan time and shown
  honestly before encoding.
- Fallback notes now name every change: codec, size, framerate,
  audio, volume and cleared effects. Nothing changes silently.
- Encoder capability comes from one real encoder, never merged
  numbers. Stream copy keeps rotation, monotonic timestamps and
  says when extra tracks are not copied.
- Delete tells the truth, preset editing keeps your input when
  validation fails, disabled controls read disabled, duplicate
  actions removed.
- Theme switch rebuilds the current screen in place, keeping
  your setup. Predictive back is subtle, banner and messages sit
  clear of the dock, press animation is smooth on small controls
  with no ghost layers.
- Deep coral passes contrast in both themes, touch targets are
  48dp class, screen reader labels name the file and state.
- Update metadata redirects are host-pinned on every hop, exact
  update size and SHA-256 are verified, privacy text matches the
  real controls and discloses the update check.
- Free-space check before encoding, GIF retry keeps the smallest
  real file and reports actual frames, restored queue jobs wait
  for your tap instead of auto-running.
- Edge inputs hardened: NaN, trim past the end, unknown sizes
  get no invented plan.

Design, theme identity, logo, dock and Home layout unchanged.
Signed with the original release key. Device check pending.
