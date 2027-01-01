# Tool 1 A-Z fix — owner 4-min video v1.14.84 (held local)
Backup: ~/workspace/backups/zyro-compress/TOOL01AZ-v1.14.84-2027-01-02-0302-PKT.tar.gz
SHA-256 6bf57fef6b25b0a06799134f0170c5d6deda2615aa733a346068e37a2cd88c69 (770 entries)
## Root causes + fixes (Tool 1 only)
1. Tickmark: Medium was blue circle/blue tick faded; picker cell white tick invisible; picker paint blue circle. ALL 4 checkmarks in Tool 1 now exact screenshot style: white circle, blue tick (preset, picker cell, picker paint, complete).
2. Ghost/double everywhere: elevation shadows + ripple paint outside child bounds; ScrollView does not invalidate those pixels -> trails on picker drag/scroll, Collections, setup scroll/tab/slider/chips, settings sheet, progress. Fix: flatten() one flat opaque layer on every Tool 1 page/picker sheet/dialog: elevation 0, clipChildren/clipToPadding true, fading edge 0, overscroll never, animations cancelled, alpha/scale/translation reset; all Ui.ripple/foregroundRipple removed from Tool 1; picker body opaque.
3. Warning: huge Quality-will-drop + Use 5MB button showed in Presets/Audio too. Removed from setup render; Video tab only, impossible target only, small single-row reference pill "Target size not possible, tap for info", no Use button (suggestion stays in exact-target sheet).
4. Stuck 92% failure / 99% Saving after Done (root cause): guardCallback captured setup route, progress route differed, exact-match callbackMayNavigate swallowed Done/failure as toast only. Fix: CompressVideoA1: family routes may navigate; unrelated routes still toast. Complete/Failure screens now show immediately.
5. Cancel after done: guard settled job, go Complete/Failure/Setup, never cancel finished job; progress poll transitions if settled.
## Evidence
Tests 159/159 classes, Tool01A1Test 338 checks. Held signed APK v1.14.84/164 (no version bump, no push/release/APK send) SHA-256 432d6b236a6e01f6fd1be6e0ba9c3909a583df23f36c5c4814b8e5195d47c27b, 5,504,386 bytes, v2+v3 verified. Device NOT TESTED.
