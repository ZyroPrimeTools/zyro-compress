# Tool 1 picker drag + pipeline speed (owner 2027-01-01 22:46 PKT)
Rules check: quality, design, no-break, testing

Owner screenshot: picker handle marked, drag down se sheet
band/scroll nahi hoti thi. Dusra: time lene wala process kam
karo taake fixes/updates jaldi hon.

## 1. Sheet drag — DONE held local
Root cause: handle sirf 40x4dp decorative View tha, koi touch
listener nahi.
- Logic: sheetDragOutcome (110dp threshold / 40dp+900dp/s
  fling dismiss), sheetDragHeightDp, sheetDragTranslationDp,
  sheetSnapHeightDp — pure maths, tested.
- Ui.sheetHandle: full-width 32dp grab zone + pill.
- Ui.attachSheetDrag: handle/header finger-follow drag down
  dismiss/settle, drag up expand (picker grid 58%->80%),
  shrink pehle phir sheet move, grid top pull sheet ko hand
  over (Samsung conflict), grid scroll normal, outside tap
  + Back close. No travelling animation (owner ghost rule):
  finger follow, phir instant dismiss/settle.
- Applied same class: Compress Video picker, Screens
  sheetDialog (saari info/confirm/preview sheets), Open-with
  chooser, File Manager Select folder sheet (46%->75%).
  Audio queue pull-down pehle se tha.

## 2. Speed — code done, workflow parent browser
- tools/fetch_deps.py pinned cache hit: network skip,
  0.25s local measured, hash verify phir bhi.
- gradle.properties caching + parallel.
- Tool1: picker load + Done probe scanExecutor (thumbnail
  queue ke peeche nahi), pehli grid 90->45 cells.
- PIPELINE_SPEED.md: exact workflow changes parent browser
  ke liye (feed paths-ignore, LAME/deps cache, daemon reuse,
  sleep poll, release concurrency, dusra round parallel
  emulator jobs + AVD cache). Remote diverged, connector
  workflows edit nahi kar sakta — parent apply kare.
- App slow P0 baaki (alag round): picker RecyclerView
  recycling, progressive load + cancel, 256px thumbs.

## Evidence
- Backup DRAGPIPE-v1.14.79-2027-01-01-2247-PKT.tar.gz
  SHA-256 11fec4e1809adad2f1f2951131a5987d1a9bfed66211f80c0efdd16ff9fd63bf
  684 entries, edits se pehle.
- Tests 159/159 classes pass (Tool01A1Test 170 checks,
  sheet-drag regressions pin).
- Signed held APK dist/Zyro-Compress-v1.14.79.apk
  5,488,002 bytes SHA-256
  70cecc1bf36eb08b5f4659f35bdb956226ee0d5fc0f8bd7e7a1882e7ccd4c5fc
  original cert 3a78375c v2+v3, zipalign 16KB,
  libzyrolame arm64+arm32.
- NO release/push/APK send. Device NOT TESTED.
