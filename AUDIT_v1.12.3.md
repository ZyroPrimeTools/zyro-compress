# Audit v1.12.3 — advanced tool checker

Date: 2026-12-31. Scope: all 27 Home tools + File Manager, Premium, Notifications, Settings. Three independent trace slices (video, audio, more/system), each route → picker → options → engine → progress/cancel → save verify → result.

## Tabs fixed
Home = full 27-tool grid. Compress = compress-only (hero, Smart Scan, Batch, Platform, Custom, Audio compress, Image, Presets, Activity, History, real saved stats from history). Duplicate grid removed; Ui1123Test guards it.

## Bugs found and fixed
1. Compress Audio route name mismatch: screen showed "Save at 150% volume", no chips/estimate. Normalised in audioTool.
2. Batch Convert ignored null gallery save and counted it saved. Now counted failed.
3. NewTools outputs (merge/fade/cover/batch) wrote no history, invisible in Files/Notifications. recordToolHistory added.
4. Audio passthrough on size-limit jobs defeated planned audio rate and all correction retries. Passthrough now only without a limit; smaller-retry clears it.
5. Platform excluded from never-bigger retries (label check missed "Platform"). Included.
6. Merger claimed drag, only arrows exist. Text corrected.

## Known limits left honest (not fake-fixed)
- PASS is measured size only; platform duration/aspect rules are text.
- Custom and Platform share one setup screen by design; Custom starts exact-on.
- Premium is display-only, everything open while testing, no gate/redeem.
- Notifications screen mirrors running job + history; no update rows.
- Compare rebuild loses playback position; GIF preview race; preset delete-all resurrects defaults; FileManager 4000/type cap undisclosed. Logged for next batch.
- Output validity gate is length>0 plus gallery byte verification; probe is spec-line only.

## Evidence
- Tests: ./run-tests.sh exit 0, 66 classes passed, failed none (Ui1123Test 16 checks).
- APK: dist/Zyro-Compress-v1.12.3.apk, 4,485,774 bytes, SHA-256 fc1d95688395249a8c27ffe285aa8a3c9078336b64370ed30001042ca9be3dd8, original key, versionCode 63.
- Real list: TOOLS_REAL_LIST.md.
- Device: NOT TESTED. Owner phone check pending.
- Publish: not done here, parent browser publishes v1.12.3 superseding v1.12.2.

Final status: IMPLEMENTATION COMPLETE — VERIFICATION INCOMPLETE
