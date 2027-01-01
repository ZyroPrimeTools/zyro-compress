# Step 05 Audit — Batch

Held local **v1.14.52/versionCode 132**. No release, no push,
`update.json` still published v1.14.43, no APK/TXT to owner.
Backup before step: `STEP04-v1.14.51-2027-01-01-0711-PKT`
(SHA-verified, untouched). Device Samsung S23 Plus /
Android 17 / One UI 9.0 — **NOT TESTED**.

Team: Product Manager (scope/order), UX Designer (pause/resume
semantics), UI Designer (summary/rows/dark+white/48dp),
Brand Designer (one blue accent, logo untouched, owner pick
pending), Developer (BatchEngine + queue gates), QA Tester
(Step05Test + full suite), Critic (audit/design helpers +
first-pass rejection fixes below).

Online confirmation (official): PowerManager thermal status
API 29+ (`getCurrentThermalStatus`, severe = 3, pause heavy
work); foreground service types Android 14 mandatory type +
permission, Android 15 `mediaProcessing` type with 6h/24h
timeout and `Service.onTimeout` (developer.android.com FGS
timeout page) — existing JobService already declares
dataSync|mediaProcessing with timeout handler, preserved.
Media3 stays 1.11.2 stable.

## Engine
- **BatchEngine.java (new, own engine, ToolEngine, pure Java)**:
  per-item state waiting/running/done/failed/cancelled with
  legal transitions only (done terminal, never redone),
  persisted after every change to `zyro_batch` prefs (settings,
  pause, low-battery option, override, estimate, measured
  output bytes/uri, PASS/Over, error). Resume after kill/
  restart: running honestly requeues (no verified output),
  done keeps measured output, 55-item restore tested (no
  cap-10 loss), corrupt rows skipped, fake done without
  measured bytes requeued. Dedupe by uri with skipped count.
  Duration-weighted total progress, ETA estimate from real
  elapsed/work (labelled estimate, unknown stays unknown),
  saved space measured done-only. Gates: thermal severe+
  pauses, low battery ≤15% + not charging + owner option
  pauses (manual Resume continues anyway once), low storage
  (3x reserve, overflow-safe) pauses — gates never fail an
  item. One hardware encode at a time via existing job queue.
- **MainActivity**: queue pause between items (hardware encode
  cannot pause mid-file, label says "Pause after this video"),
  Batch gates re-checked before each item starts (gated item
  returns to queue front, place kept), thermal/storage no
  longer fail Batch items at enqueue, Cancel-all scoped to
  Batch jobs only (`cancelBatchJobs`), durable `zyro_queue`
  prefs and FGS timeout/retry/cancel preserved.
- **JobService/JobActionReceiver**: notification real progress
  + Pause/Resume + Cancel this/Cancel all; paused notification
  with Resume/Cancel all; process-restart Resume opens app to
  persisted Batch. mediaProcessing/dataSync types unchanged.
- **Screens Batch**: canonical route "Batch" (old "Batch:N"
  wedged Cancel-all settle callbacks — Critic P0), retained
  state + scroll restore, persisted resume on Home tile,
  Manager/Smart Scan/player seeding deduped, summary done/total
  + total progress bar + ETA (estimate) + measured saved,
  same setting for all locked mid-run, per-item quality
  override (locked once queued), Pause/Resume, Retry failed
  and cancelled (honest label), Cancel all, Add more (background
  probe, duplicate/unreadable counts told), per-item thumbnail/
  estimate (estimate)/state/progress bar/result + PASS badge +
  Use in another tool, failed reason on row, permission-lost
  item fails alone with clear message, partial-access banner,
  empty state, Clear batch. Probe/plan off main thread for
  50+ files. Each output through existing SaveVerify/history/
  Output Folder path; 100% only after verified save; originals
  never overwritten; free-space gate before each item.

## Critic rejection -> fixes (before final)
1. Route "Batch:N" vs "Batch" checks wedged Cancel-all ->
   canonical "Batch" route, Ui190Test updated to new truth.
2. Cancel-all killed unrelated jobs -> scoped cancelBatchJobs.
3. Retry secretly included Cancelled -> honest label.
4. Thermal/storage failed items at enqueue -> pause gates at
   item start, item keeps queue place.
5. Battery Resume loop (gate re-paused instantly) -> manual
   Resume bypasses low-battery once; thermal/storage still guard.
6. Thermal message promised auto-resume -> "Tap Resume when
   it cools down."
7. Override editable after queueing (screen lie) -> locked
   with clear message once started.
8. Synchronous 50-file probe on main -> background prepare,
   enqueue on main in order.
9. Manifest versionCode + changelog indices stale in tests ->
   updated to Step 05 truth, not weakened.

## Tests / build
- `./run-tests.sh` PASS: full-source compile PASS,
  **135/135 test classes**, new Step05Test 113 checks (state
  machine, persistence round-trip/corrupt, resume 55, dedupe,
  thermal/battery/storage gate boundaries, ETA/saved math,
  override, cancel/retry, runner fail-alone, wiring, held
  version/changelog/feed).
- `./build-apk.sh` PASS signed original key, dist
  Zyro-Compress-v1.14.52.apk 4,723,424 bytes (info only,
  quality first), SHA-256
  372052b01557d0d5295e71775c9044872cc4fe4f1ef2a012ea32521abb27426d.
- NOT TESTED (device): 10-file kill/reopen, corrupt file alone
  on device, back keeps scroll/selection/settings, white+dark
  360dp/large-font screenshots, background during job, real
  thermal/battery/storage behaviour, 50+ scroll smoothness,
  notification Pause/Resume on device. No emulator/adb here;
  no fabricated screenshots.
- Known limit: durable queue restore also surfaces waiting
  jobs in Activity (existing behaviour, cap 10 there); the
  persisted Batch screen is the canonical resume for Batch,
  with no cap. Retrying the same job from both places is
  guarded by the existing duplicate-job check while queued.

Next: Step 06 Video Cutter.
