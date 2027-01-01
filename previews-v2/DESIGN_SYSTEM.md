# Zyro Compress — Design System v2 (owner review, NOT approved yet)

Identity: editorial media studio. Warm porcelain light theme and deep charcoal
dark theme designed independently, one muted clay accent, serif display for
screen titles only, clean sans for UI. No big orange fill, logo once (Home
header), Pro identification as a small tonal badge/dot only on premium tools.

## Tokens
Light: bg #F6F3EE, surface #FFFDFA, surface-2 #EEE9E0, ink #1C1D20,
muted #74706A, hairline #E2DCD3, accent clay #B07448, accent-soft #F3E7DC,
hero panel ink #1E1F23 with porcelain text.
Dark: bg #121316, surface #1E2025, surface-2 #26282F, ink #F0EEEA,
muted #9E9C97, hairline #34363D, accent #CD9A6A, accent-soft #3A2F26,
hero panel porcelain #EEEAE3 with ink text (inverted panel, not inverted theme).

## Type
Display serif 26–30 for screen titles and hero second line. UI sans:
17 semibold app name, 15 tool titles, 13 body, 11.5 metadata, 10 letter-spaced
uppercase section labels. One line where possible, never truncated tool names.

## Spacing and shape
24dp page margin, 8dp rhythm, section gap 26dp, card radius 20–26dp,
tile radius 18dp, chips pill 32–38dp high, dock floating pill 60dp.
Hairline borders instead of heavy shadows; depth from tonal contrast.

## Components
Hero: primary action panel with saved-space ring and one Start pill.
Tool grid: 4 columns, tonal icon tile 54dp, two-line label, tiny Pro dot.
Library: search pill, tab chips, storage strip with ring, 2-column media
cards with real thumbnail, duration badge, full name, size; selection =
accent border + check disc + persistent bottom summary bar (count, total, Next).
Folders: rows with folder tile, count, size, chevron.
Tool screen: wide preview, file facts, target chips, planned-result panel,
one primary action, honesty note. Progress: file card, large %, ETA,
step list (Preparing / Compressing / Saving and measuring), Background, Cancel.
Premium: ink hero, testing-open state, feature rows with subtle PRO badges,
redeem entry row.

## Micro-interactions (implementation spec)
Selection toggles in place, scroll never jumps, no blink/ghost. Press states
tonal, ripple clipped to shape. Dock active state = accent icon + dot.
Progress caps at 99% until saved and measured. Reduce-motion respected.
48dp minimum touch targets, both themes contrast-checked at implementation.

## Screens in this presentation
01 Home Light, 02 Home Dark, 03 File Manager Light, 04 File Manager Dark,
05 Selected-file state, 06 Folder browsing, 07 Media preview,
08 Tool-processing (Compress), 09 Conversion progress, 10 Premium.
Realistic Android size 412×892dp rendered at 2x. Thumbnails are abstract
placeholders; real media thumbnails apply in implementation.
Audio Speed, GIF, Image and Compare live one scroll below MORE / in Compress
hub in implementation so Home stays uncrowded; confirm with owner.
