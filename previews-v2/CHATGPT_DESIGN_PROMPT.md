# Copy-paste prompt for ChatGPT — Zyro Compress design review

You are reviewing the design of Zyro Compress, an Android video/audio utility
app (package com.zyro.compress, developer Z.A.K.). I will attach 10 design
screens: Home Light, Home Dark, File Manager Light, File Manager Dark,
Selected-file state, Folder browsing, Media preview, Tool-processing,
Conversion progress, and Premium.

Your job is DESIGN REVIEW AND IMPROVEMENT ONLY. Do not write code. Do not
suggest removing features. Do not redesign it into a generic dashboard.

Master constraints you must respect:
- Modern, clean, simple, sophisticated, premium. Not ordinary Android cards.
- Light theme warm porcelain neutrals; Dark theme deep charcoal. The two
  themes are designed independently, never simple colour inversion.
- One muted clay accent. No large orange fills. No green identity.
- Logo appears once, in the Home header only.
- Premium tools get a subtle PRO badge/dot; free tools show no Pro label.
- Home: Compress Video hero, Smart Scan, Batch, then VIDEO / AUDIO / MORE
  tool groups, bottom navigation Home | Compress | Files | Settings.
- File Manager is the app's own media library: Recent, Videos, Audio,
  Folders, prominent search, sorting, real thumbnails, full filename,
  duration, size, preview, multi-select with persistent summary bar,
  folder counts. Selection must never blink, ghost or jump scroll.
- Free forever: Compress, Platform Pass, Video to Audio, Video Cutter,
  Audio Cutter, Video Speed, Audio Speed, Set Ringtone, File Manager,
  Background processing, plus all existing shipped free tools.
- Premium: Batch Convert, Batch Audio/Video Merge, Unlimited Fade,
  Cover Change, Reset Original Ringtone, exact targets, unlimited presets,
  remove ads only if ads are added later. Premium is currently open for
  testing; locking happens only after owner confirmation.
- Honesty rules: PASS only after measuring the saved file, 100% only after
  saving and verification, no fake MP3 labels, originals never overwritten.
- English-only UI. No truncated names. Straight-aligned text. Clean first.

Please answer in this order:
1. Overall verdict: does this feel like a premium professional product?
   Score visual hierarchy, typography, spacing, colour, iconography,
   consistency, and usability out of 10 each, with one-line reasons.
2. The five weakest points, each with the exact screen and element.
3. Concrete improvements for Home and File Manager that raise sophistication
   without adding clutter, described precisely enough to implement
   (sizes, spacing, alignment, colour roles), not vague advice.
4. Light and Dark theme critique separately: contrast, surface balance,
   selected/active states.
5. Anything that looks generic, AI-generated, repetitive or decorative,
   and what to replace it with.
6. Final recommendation: approve, approve with listed changes, or redo,
   and why.

Be blunt and specific. If a screen is already strong, say so and do not
invent changes. Keep every feature discoverable without crowding Home.
