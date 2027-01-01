# Zyro Compress Design v5 — final polish

No code changed. Owner approval gate respected. Base: v4 layout the owner called ok.

## What changed
- Home top bar: logo + "Zyro Compress" left. Right, in order: small Pro pill, notification bell with a small red dot, Settings gear. Same in Light and Dark.
- New Notifications screen: Today / Yesterday groups, finished jobs, update available, merge finished, large files found. One line each, time on the right, Clear at top. Note at the bottom: only finished jobs and app updates.
- Settings lives only in the top bar gear. Bottom navigation is Home, Compress, Files, evenly spaced.

## Copy rules (human, not AI)
- One sans family everywhere. SemiBold for titles and labels, Regular for body. No serif mix.
- Sentence case. Section titles are "Video", "Audio", "More tools", not all caps.
- Short, plain sentences a person would write: "Pick a video. Choose a size." "Drag to change the order." "Saved. Size checked."
- No em dashes. No filler phrases like "seamless", "powerful", "unlock", "elevate", "journey".
- Buttons say what happens: "Merge files", "Run in background", "Start using Pro".
- Honest lines stay plain: "Pass is shown after the saved file is checked." "At this size it becomes 344 × 144. Faces may look soft."
- Numbers carry their source in production. Presentation numbers are sample data only.

## Alignment rules
- 4pt spacing grid. Screen margin 20, tile gaps 12 to 16, section gaps 24 to 28.
- Icons sit on one optical centre per tile, same stroke weight family, labels centred under tiles, two lines max.
- Top bar items share one baseline. Bell dot sits on the bell shoulder, not floating.
- Bottom bar: icon above label, active item in brand red, others muted.

## Screens
01 Home Dark, 02 Home Light, 03 Notifications, 04 File Manager, 05 Merge list, 06 Compression setup, 07 Premium Pro, 08 Result, 09 Converting. 412x892dp at 2x.
Verified visually on both contact sheets and Home zoom: spelling clean, no truncation, no overlap, gear reads as a gear.
Real MediaStore thumbnails bind at implementation. Premium stays open while testing, redeem after owner confirmation.
