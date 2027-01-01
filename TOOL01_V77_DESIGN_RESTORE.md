# Tool 1 v1.14.77 design restore (2027-01-02)

Owner: v1.14.77 design/UI acha tha, issues code mein thay, design kharab kar diya gaya.
Restore screenshots exact, code fixes barqarar. Tool 1 only, held local, no release/push.

Backup-first: `~/workspace/backups/zyro-compress/TOOL01V77DESIGN-v1.14.82-2027-01-02-0148-PKT.tar.gz`
SHA-256 `949de09efb55d374d330bc9affbdf4d4187c27bec71afd737d634316cc7098ea`, 765 entries.

## Restored (screenshot proportions)
- Estimate card: 72x72 thumbnail+play, filename 14sp, meta 12.5sp, Original -> Estimated 20sp, "% smaller" centred blue, detail line (dims · duration · fps · codec · audio).
- Tabs: glass track, blue filled selected (SELECTION_BLUE), white text 14sp, no icons.
- Presets High/Medium/Low: selected solid ACCENT_DEEP blue filled, white text, white check circle 28dp, radius 22.
- Target Size Presets chips: two-line column radius 18, "10 MB" 15sp / "GitHub" 12sp, blue filled selected; Custom chip same style (exact label + Custom).
- Video: Advanced Options, Target Size value pill (tap = custom exact), slim slider, Less Space/Balanced/Higher Quality; Encoding blue filled cards radius 20 no radio; Resolution/Framerate blue filled pills, framerate Original/60/30.
- Audio: plain Remove Audio row (no card/heading), Audio Bitrate chips Original/160/128/96/64 blue pill + kbps, Volume slim slider, no dots.
- Progress: 64x64 thumbnail card + filename, big blue 34sp "MB so far", COMPRESSING VIDEO letter-spaced, thin bar, % under, red outline Cancel 52dp.
- Gear settings: blue section labels + divider list style; editable chips/filename/folder/haptics kept.
- Dead ruined-design helpers removed: tintBorder/selFill/optionRow/radioDot.

## Code fixes kept (not reverted)
Cancel real (s.cancelling, disable, cancelJob, freeze, repeated stop in Engine), custom exact target (chip+sheet+tappable MB, never above typed), ghost zero (no alpha/translation/scale, opaque, instant swap), sheet drag, 99% saving watchdog/stat verify, haptic on controls, single UiState/plan, suggestion/failure, API24 guards, editable target prefs.

## Evidence
- Tests: `./run-tests.sh` 159/159 classes PASS, Tool01A1Test 290 checks (design pins updated to v77, functional pins kept + cancel/haptic pins added).
- Signed held APK v1.14.82/162: 5,504,386 bytes, SHA-256 `edf7b84ff26f883eb19ffb62e2b42c93765c8f0de52dfb6fdd03f894f638d1be`.
- Device NOT TESTED: owner Samsung check baaki (design match, ghost, Cancel, custom). Perfect claim nahi.
- DESIGN_LEARNINGS + DEV top10 tokens applied: one blue role, 48dp targets, tabular-ish centred numbers, no travelling animation, last-good design restored not regressed.
