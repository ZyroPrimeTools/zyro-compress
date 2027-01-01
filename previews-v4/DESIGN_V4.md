# Zyro Compress Design v4 — VTM layout language, Zyro identity

No code changed. Owner approval gate respected.

## Reference learning (layout/ease only, no copied assets/text/photos/branding)
- Dark navy Home: one big gradient hero left, two stacked tiles right, Pro + gear top-right.
- VIDEO/AUDIO sections: 4-column squircle tiles, colourful icon, clean label below.
- White tool screens: simple rows, big pill primary action, lots of white space.
- Merge: numbered play-circle rows, duration+size, drag handle, segmented timeline, player controls, add FAB, big MERGE pill.
- Converting: one white/grey card, name, duration, thin progress + %, Background convert pill.
- Pro: dark gradient, icon + one-line feature list.

## Zyro decisions
- Hero is Compress Video (our headline), gradient coral-red to orange, "Make any video smaller".
- Right stacked: Smart Scan + Batch (our differentiators), not cutters.
- VIDEO: Platform Pass, Video Cutter, Video Merger (Pro), Video Speed.
- AUDIO (5): Video to Audio, Audio Cutter, Audio Merger (Pro), Audio Speed, Set Ringtone.
- MORE (7, scroll): Converter, Fade (Pro), Cover (Pro), GIF, Image, Compare, Presets (Pro).
- Bottom nav: Home | Compress | Files | Settings. Logo Z once, top-left.
- Light Home: same layout, white tiles, light grey ground. Tool screens white in both (dark variants at implementation follow theme).
- Compression setup keeps honesty: planned result, PASS only after measured save, extreme-resolution warning before processing.
- Premium: testing open, redeem after owner confirmation. No ads in design.
- File Manager: search, Recent/Videos/Audio/Folders, thumbnail+duration badge, name, duration/size, selection check, persistent selected bar + Next. Real MediaStore thumbnails bind at implementation; preview scenes are placeholders.
- Sample numbers in presentation only; production binds live values.

## Screens
01 Home Dark, 02 Home Light, 03 File Manager, 04 Merge list, 05 Converting, 06 Compression setup, 07 Premium/Pro, 08 Result. 412x892dp at 2x.
Verified visually: spelling, no truncation, no label overlap (Audio Speed/Set Ringtone fixed after first render), drag handles and arrow glyphs drawn, not tofu.
