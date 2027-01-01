# AUDIT v1.14.2 — Soft + Smooth + Animations (HELD, not released)

Owner direction: full check, wherever soft+smooth+animation needed add
properly, no blind work, research top method online first, Gemini idea
if needed, check well then apply. No excuses.

## Research (2026-12-31)
- Material 3 motion tokens (official Material Components motion guide,
  via search): emphasized cubic-bezier(0.2,0,0,1), emphasized-decelerate
  (0.05,0.7,0.1,1) entering, emphasized-accelerate (0.3,0,0.8,0.15)
  exiting; durations short 50-200ms small state, medium 250-400ms
  entering/exiting, long 450-600ms large surfaces. Patterns: shared-axis
  (related steps slide+fade), fade-through (sheets), container transform.
  Sources: https://bd324d61.googlefonts-3u0.pages.dev/guide/theming/Motion
  and Material 3 motion summaries found in search.
- Android animation performance: animate transform/alpha only
  (translation/scale/alpha, GPU composited), avoid layout properties,
  150-400ms UI feedback, >500ms feels slow, always set interpolator.
- Gemini (gemini-3-flash-preview; 2.5-flash 404 unavailable, flash-lite
  503): splash fade/scale, staggered cards, chip scale, toggle thumb,
  press 0.97, smooth progress, result settle, scrim sync, dock icon
  scale, banner slide. Adopted: press, toggle, progress glide, scrim
  sync, banner/toast rise, selection rise. Rejected as gimmick/risk:
  circular theme reveal (ghost/double-screen history), compression
  pulse (distracting), overshoot result scale (bounce), staggered grid
  (blink/ghost on rebuilds; shared-axis already covers entrance),
  swipe-to-delete (logic change, out of scope).

## Full audit (code-traced)
Already good: shared-axis X tabs/segment 300ms emphasized, shared-axis
Y nav, sheet fade-through .96/300ms, menu slide, press scale scroll-safe,
toggle knob, dock hide/show, sort swipe, progress shimmer, ripple.
Missing/janky found:
1. Toast pill instant appear/disappear.
2. Update banner instant appear (fresh).
3. Dock DecelerateInterpolator, no alpha, 240ms off-system.
4. Menu card Decelerate 320ms, scrim instant.
5. Selection bar rise no interpolator/alpha; header swap instant
   (kept instant: layout swap, animating = jump).
6. Toggle/press Decelerate off-system durations.
7. Job progress fill width jump (one card) + ProgressBars jump.
8. Segment selected pill instant swap.
9. Dialog exit instant (kept: exit fade = ghost history v1.13.6).
10. Theme switch instant (kept: half-theme double screen history).
11. Splash system-only (kept: no fake splash delay).

## Applied: one motion system
Logic constants MOTION_ENTER 300 / EXIT 190 / SMALL 200 / PRESS 90+160 /
DOCK 260 / TOAST 240 / BANNER 300 / SELECTION 240 / MENU 300 / RISE 14dp.
Ui helpers riseIn, fadeOutThen, settleIn, smoothProgress, all
transform/alpha only, emphasized easing, Reduce motion = instant.
Applied to toast in/out, banner fresh rise, dock emphasized+alpha,
menu panel+scrim sync, selection bar, segment settle, toggle, press,
job fill glide, converting/update progress glide. No layout/logic/name
changes, both themes, dock still during screen transitions.

## Evidence
./run-tests.sh exit 0, 85 classes passed, Ui1142Test 24 checks
(motion ranges, reduce-motion gates, applied call sites, no bounce).
Full-source compile PASS. Signed APK original key (build fail-closed):
Zyro-Compress-v1.14.2.apk 4,518,542 bytes
SHA-256 5b39a33eaec06558ffb9e3e419240c8ecfe5a7f8f29fbaf5e77fd8fa2d9e1370
package com.zyro.compress, versionCode 82, minSdk 24, targetSdk 36.
update.json untouched, nothing published/pushed.
Device NOT TESTED. Not claimed perfect.

## Hero icon follow-up (owner screenshot, light mode)
Only Video Converter hero icon replaced: old outline film+note
(videoToAudio, still used in Output menu) -> new heroConverter
solid white clapperboard, coral convert arrows cutout, music-note
badge, 64dp centred on gradient. No other icon/card/text/layout/
logic touched. Ui1125Test hero assertions updated (13 checks).
Suite re-run: 85 classes passed. APK rebuilt original key,
4,518,542 bytes, SHA-256 above. Device NOT TESTED.

## Search bar full width follow-up (owner marked screenshot)
Files light mode, blue marks at Search media edges: browse search
had 8dp side margins while Manager | Output Folder segment is
edge-to-edge. Fix: browse searchSide=0 (full width, both themes,
height unchanged so header cannot jump); picker search keeps 8dp.
Output state has no search bar; segment already full width.
Only this change. Ui1142Test +3 checks (27 total), Ui1135/1136
search assertions updated. Suite: 85 classes passed.
APK rebuilt original key (fail-closed), 4,518,542 bytes,
SHA-256 cde69c9cc0ee51586b59776d6a2e9e5a31ac0f39263e96c8cf07a209723a3636.
update.json untouched, nothing published. Device NOT TESTED.
