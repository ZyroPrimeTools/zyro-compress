# Zyro Compress v1.13.7 audit (HELD)

- Root cause: full-width translationX throw kept new screen travelling across the whole display; owner video showed duplicate overlap of both screens. The 28dp/180ms replacement was then judged not soft enough.
- Fix: Material 3 shared-axis X. Outgoing screen/content is removed before incoming content becomes visible; incoming content slides 30dp and fades sequentially (60ms delay, 240ms fade) over the opaque theme background, total 300ms, emphasized cubic-bezier(0.2, 0, 0, 1). White #F6F7FB and dark navy #0B0E20 both opaque; no ghost/overlap. Dock/chrome stays still.
- Applied to Home/Compress/Files tabs, Manager/Output Folder segment, picker All/Folder and media tabs, Output labels and tool tabs. Tracked motion animators are cancelled/reset on rapid taps so partial alpha/scale cannot survive.
- Sheets: Material 3 fade-through, scale 0.96 to 1 plus fade, 300ms emphasized cubic, window animations off. Includes preview, Select Label/action, update and confirm sheets.
- Segment: Manager | Output Folder always visible; segment touch excluded from swipe detection so tap is reliable. Swipe threshold 48dp.
- Output layout unchanged from screenshot: hamburger + side-scroll chips, Yesterday, grid.
- Tests: ./run-tests.sh exit 0, 80 classes passed, Ui1137Test 32 checks, full-source compile PASS (17 sources).
- APK: 4,510,350 bytes, SHA-256 add9d78cefc550d100255eebb4ee5fca723aa8185180bb681070ee58f58c673a, original signing v2/v3 verified, zipalign OK, minSdk 24, targetSdk 36, Developer Zayed Ali.
- NOT TESTED on device. HELD, not released. Published Latest v1.13.6; update.json untouched.
- Final status: IMPLEMENTATION COMPLETE — VERIFICATION INCOMPLETE, HELD LOCAL.
