# Zyro Compress — Design System v3 (corrected, for owner review)

Status: presentation only. No code changed, no implementation, no premium lock,
no redeem activation. Implementation only after explicit owner approval.

## 1. Typography — ONE family
- Single sans family everywhere: **Noto Sans** (Android: Roboto/Noto Sans system sans).
- Weights only: Regular 400, Medium 500, SemiBold 600, Bold 700.
- No serif anywhere (v2 serif display removed per second review).
- Scale: Display 27/700, Title 19/700, Section 10.5/700 tracked, Body 13-14/500-600,
  Caption 11/500, Chip 12.5/600. Same scale on Home, Library, Compression,
  Preview, Processing, Premium.

## 2. Colour — Light and Dark designed independently
- Light (warm porcelain): bg #F6F3EE, surface #FFFDF9, ink #1D1E21,
  muted #706C66, line #E0DAD0, clay accent #A96C40, accent-soft #F2E6DA.
- Dark (deep charcoal): bg #111215, surface #1D1F24, ink #F1EFEB,
  muted #A09E99, line #33353C, clay accent #D09C6C, accent-soft #382D23.
- Hero inverts as a deliberate focal surface (ink hero in Light, porcelain in Dark).
- Warning soft surfaces separate per theme. No large orange fill; clay is accent only.

## 3. Layout and components
- 24dp page margin, 4-column tool grid, 52dp icon tiles, 11sp SemiBold labels,
  two-line label wrap, straight baselines, hairline section rules.
- Home shows the COMPLETE tool set: VIDEO 4, AUDIO 5, MORE 7, plus hero,
  Smart Scan, Batch. Nothing removed, nothing hidden below a fold at 412x892.
- Pro shown as small dot/badge only on premium tools; free tools unlabelled.
- Logo once (Home header). Dock: Home, Compress, Files, Settings.
- Library: search, Recent/Videos/Audio/Folders tabs, storage strip, 2-column
  thumbnail grid with duration badge, full filename (wraps to 2 lines, never
  clipped), size, selection ring + check disc, persistent selection bar.
- Compression: preset/target chips, planned output card (resolution, fps, audio),
  bitrate slider labelled Auto by target, extreme-resolution warning card.
- Progress: percent, ETA, elapsed, Preparing/Compressing/Saving-and-measuring
  steps, Background, Cancel with plain consequence text.

## 4. Thumbnails and sample data honesty
- Presentation thumbnails are photographic-style rendered scenes (mountain, desert,
  sea, forest, city, sunset, audio waveform) standing in for real media.
  At implementation they bind to actual device media thumbnails via MediaStore;
  no abstract placeholder ships.
- All numbers in this presentation (12.4 GB saved, 2,619 files, 62.1 GB, 70%,
  folder counts, 68%, ETAs) are SAMPLE data for layout only, each labelled with
  its production source on screen ("Your history", "counted live",
  "counted on device", "measured from real progress"). Production binds every
  value live; no hardcoded demo value ships.

## 5. Quality disclosure
- Planned resolution/fps/audio shown before processing.
- Extreme targets get an explicit warning card naming the exact reduced
  resolution (e.g. 344 x 144 for 250 MB on a 3:52:24 video) and the visible
  consequence, before the user starts.
- PASS appears only on the measured saved file (success screen), never on estimate.

## 6. Premium during testing
- Premium screen states TESTING OPEN; every Pro tool usable; redeem row shows
  "Locked - activates after owner confirmation". No lock, no redeem activation.

## 7. States covered in this presentation
Light/Dark, selected/unselected, empty library, large collection (2,619 items),
long filenames (full wrap), permission denied with system-picker fallback,
processing with cancel, failure with save-retry recovery, success verified PASS,
folder browsing, media preview.

## 8. Responsive and font scaling
- Board 16 shows 360dp, 412dp and 412dp at 1.3x font scale: same grid,
  labels wrap inside columns, no overlap, no clipped text.
- Production rule: grid columns from available width, labels wrap to 2 lines,
  touch targets stay >=48dp at every font scale.

## Checklist — second-review point to screen evidence
| # | Review point | Evidence |
|---|---|---|
| 1 | Consistent typography, no serif mix | All 16 screens, one Noto Sans family |
| 2 | Real media artwork thumbnails | 03/04/05/06/07/08/12 photographic scene tiles + audio waveform; device binding noted above |
| 3 | Home spacing/grid/icons/labels, no feature removed | 01/02 complete VIDEO 4 + AUDIO 5 + MORE 7 aligned grid |
| 4 | Output-quality explanation, extreme resolution disclosed | 08 planned-output card + warning card 344 x 144 |
| 5 | Storage stats clarified, no hardcoded demo claim | 01 "*Your history", 03/04 "counted live", 06 "counted on device", 09 "measured from real progress"; sample-data note section 4 |
| 6 | Premium open, no redeem/lock | 10 TESTING OPEN, redeem Locked |
| 7 | All states verified | 01-15 as listed in section 7 |
| 8 | Responsive sizes + font scaling | 16 board 360/412/1.3x |

## Files
01-home-light, 02-home-dark, 03-file-manager-light, 04-file-manager-dark,
05-selected-file, 06-folder-browsing, 07-media-preview, 08-compression-quality,
09-conversion-progress, 10-premium-testing-open, 11-empty-library,
12-large-collection-long-names, 13-permission-denied, 14-failure-recovery,
15-success-verified, 16-responsive-font-scaling, contact-sheet-1/2/3.
Render script: render_v3.py (PIL, exact text). Screens 412x892dp at 2x.
