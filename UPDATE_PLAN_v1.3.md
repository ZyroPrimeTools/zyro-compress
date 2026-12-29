# Zyro Compress update plan (reference videos, 2026-12-29)

User sent screen recordings of Compressor and CompressYourVideo and
asked: watch how smoothly and professionally they work, ours is poor
beside them, first watch properly, then make an update plan that gives
both apps real competition, nothing poor.

Videos:
- ~/workspace/user/media_library/video/1a/1a58be2a8bbfcbe23678524f75cdecaf7b6e19d85224e524882afa9345995a6c.mp4
- ~/workspace/user/media_library/video/46/4622299f9fe5bc31fe95b00cc2315516e1f7bebf283764354ba6ef30cb436d57.mp4

## What the reference apps do right (seen in video)

1. Real video preview player inside setup: play/pause, seek bar,
   5s/15s skip, time, fullscreen. The video itself is the hero.
2. Live estimate: every option tap instantly updates estimated size
   and percent smaller, no blink, no scroll jump.
3. Smart detection: "1080p Video Detected" with a clear suggestion
   and one-tap recommended resolution.
4. Everything in one setup screen: Trim inline, Quality, Resolution,
   Aspect Ratio, Audio toggle + volume, Strip Metadata, Advanced
   (Encoder H.264/H.265, Frame Rate, Bitrate) with bottom sheets.
5. Sticky Compress button always visible at the bottom.
6. Platform grid with real brand logos, grouped Social/Messaging,
   each with its max size.
7. Batch is rich: selected count, total size, estimated output,
   Fast 720p/1080p, Quality, thumbnails, strip metadata,
   Compress All, add from Gallery/Files.
8. Tools are full screens with the same player + options pattern:
   Trim film strip with handles, Resize with exact dimensions,
   Convert format grid, Extract Audio formats with estimates,
   GIF with duration guard, Speed with live duration, Compare with
   two synced players and swap.
9. Result screen: before/after size, resolution, time, Share,
   Compare, New Video. History and Activity are real and clean.
10. Motion is subtle and instant: taps respond immediately, screens
    never stack or ghost, scroll is stable, picker opens fast.

## Where Zyro Compress stands today (honest)

- Setup has a thumbnail, not a real preview player.
- Estimate exists but is not the live centre of the screen.
- Options are scattered across settings and separate tool screens.
- No aspect ratio, no strip metadata, no advanced encoder/fps/
  bitrate controls inside setup.
- Batch, result, history are thinner than the reference.
- Animation ghosting happened on device (fixed in v1.2.1, still to
  be device-verified), compress failed on portrait recording
  (fixed in v1.2.1, still to be device-verified).

## Update plan v1.3.0, real competition

Phase 1, setup screen rebuilt around the video:
- Real preview player in setup (play/pause, seek, skip, time,
  fullscreen), thumbnail only as poster before play.
- Live estimate header: original size, estimated size, percent
  smaller, updating instantly on every option, no blink.
- Smart detection card: detected resolution/fps/codec with
  recommended one-tap setting.
- Inline Trim entry with film strip, Quality, Resolution with exact
  dimensions, Aspect Ratio, Audio toggle + volume, Strip Metadata,
  Advanced sheet (Encoder, Frame Rate, Bitrate).
- Sticky Compress button, Platform Pass mode keeps PASS check and
  measured result, which the reference apps do not have.

Phase 2, tools to the same standard:
- Trim, Resize, Convert, Extract Audio, To GIF, Speed, Compare all
  use the same player + options + sticky action pattern.
- Convert format grid and Extract Audio formats only where the
  engine truly supports them, honest labels, no fake formats.
- Compare synced players with swap and size difference badge.

Phase 3, batch, result, history:
- Batch: count, total, estimate, Fast presets, Quality, thumbnails,
  strip metadata, add more, per-item progress and cancel.
- Result: before/after, PASS badge, share, compare, new video,
  open folder.
- History/Activity clean, filters wrap, actions equal width.

Phase 4, motion and feel:
- One screen at a time, instant tap response, subtle transitions,
  no ghosting, no blink, premium haptics, Reduce motion respected.
- Every option updates in place, scroll position kept.

Phase 5, proof before release:
- Full audit PASS/FAIL/NOT TESTED, tests, GitHub release, update
  feed, then user device test on the same recording that failed.

Design stays locked Logo A Liquid Glass, no green, English only,
compact sections, premium sized to the app. Platform Pass measured
PASS check remains the headline the reference apps cannot match.

## Revision 2026-12-29 05:16 PKT, user direction

User: we must be better than them, not copy them, so they copy us.
Plan again, and look at issues like these screenshots.

Screenshot issues to fix and never repeat:
- Reset confirm sheet is transparent, background chips show through,
  text overlaps and is unreadable. Sheets must be opaque glass with
  a dimmed backdrop, clear title, body, and buttons.
- Appearance Preview card: mini tab bar labels clipped and
  misaligned, Home at the edge, large empty space below the card.
  Preview must align exactly, and screens must not waste space.

Better than reference, not a copy:
- Platform Pass measured PASS check stays the headline, reference
  apps only estimate.
- Send Ready report after compression: real size, limit, PASS or
  OVER, share button for that platform.
- Quality Guard: never output bigger than input silently, never
  upscale, warn before quality drops too far.
- One-tap Smart Best: app reads the video and picks the best
  balance, user can still change everything.
- Compare slider before/after in result, not only two players.
- Storage proof: real saved total from history, honest numbers.
- Own Liquid Glass identity, Logo A, no green, English only.

Quality gates for every release:
- Every sheet/dialog opaque, backdrop dimmed, text readable.
- Every screen checked in dark and light, no clipped labels,
  no wasted empty space, no overlap.
- Rapid tab/chip tapping never ghosts or stacks screens.
- Real device test on the recording that failed before release
  is called good.

## Advanced developer review 2026-12-29 05:17 PKT

Verdict: direction is right, but the plan as a feature list alone
is not enough. Building features on the current screen-rebuild
foundation will repeat ghosting, transparent sheets, clipped
labels, and silent failures. Foundation first, then features.

Phase 0, foundation before any new feature:
- One navigation state machine, one content screen, rapid-tap safe,
  back stack tested.
- Design tokens: colour, radius, spacing, type scale, sheet style.
  Sheets opaque glass, dimmed backdrop, readable text, always.
- Shared components: player, option row, chip group, sticky action
  bar, estimate header, confirm sheet. Tools reuse, never rebuild.
- Estimate engine with unit tests: target MB, quality, resolution,
  fps, audio, trim length, portrait/landscape, long video.
- Job engine: queue, progress, cancel, fallback chain, error
  mapping, result measurement, history write, notification.
- Performance rules: metadata off main thread, thumbnails cached,
  no full-screen rebuild on option tap, scroll position kept.

Phase 1, setup screen with player, live estimate, smart detection,
inline options, sticky action, Platform Pass and Smart Best.
Phase 2, tools on the shared pattern, honest formats only.
Phase 3, batch, result Send Ready report, compare slider, history.
Phase 4, polish: motion, haptics, both themes, empty/error states,
accessibility labels, large font and small screen checks.

Risks named honestly:
- Player inside setup is the biggest build risk, prototype first.
- Estimate can never be exact, measured PASS check covers it.
- Encoder behaviour differs per phone, fallback chain required.
- Aspect ratio and metadata strip need engine proof before UI
  promises them.
- No release called good before user device test on the failed
  recording and rapid-tap check.

## User direction 2026-12-29 05:31 PKT

User will now point out things one by one. Each fix must be an
advanced-level professional fix: check online best practice, update
own knowledge, apply properly so the app reaches fully advanced
level. Fixes are not landing right yet. Wait for his items, then
work on exactly what he names, advanced-level development.
