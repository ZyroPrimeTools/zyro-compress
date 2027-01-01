# Audit v1.9.4 — P1 forensic fix batch

Standard: Universal Permanent AI Engineering Constitution v2.0.
Source: FORENSIC_DISCOVERY_v1.9.3.md §6/§12. Design/UI unchanged
(no theme, logo, dock or Home layout change; the Home stats row
only hides when the user turns its own toggle off).

## Per-defect status

| ID | Status | Evidence |
|---|---|---|
| D-01 pre-encode PASS | PASS code+test | `Logic.preEncodeBadgeLabel` FITS ESTIMATE / ALREADY FITS / TOO LONG; PASS only from `Logic.isPass(actual, limit)`. P1Fix194Test badge checks. Device NOT TESTED |
| D-02 estimate below floor | PASS code+test | `Logic.neverBiggerPlan` re-clamps to encoder floor; SmartBest/SmartSuggestions/Batch estimates from clamped bitrate, fake fraction/source caps removed. 134 kbps worked-example test. Device encoder floor (`encoderSafeBitrate`) can still raise above Logic floor: NOT TESTED |
| D-03 step-0 density raise | PASS code+test | `Logic.attemptBitrate`: attempt 0 (and any attempt under a size limit, and samples) clamp-only; density rescue only on refusal without a limit |
| D-04 cancel abandons Transformer | PASS code, device NOT TESTED | Poller field + removal, `forceStop` on cancel/timeout/interrupt, orphan quarantine with bounded 10 s wait, cancelled-before-start guard, `beginJob` keeps orphan reference. Pure decision tests pass; real codec cancel latency NOT TESTED |
| D-05 one Platform correction | PASS code+test | Up to 3 measured corrections (`shouldCorrectPlatform`), smallest measured file kept, `current` updated, aspect preserved, audio lowered when it threatens the limit. Device encode NOT TESTED |
| D-06 copy discards edits | PASS code+test | `copyWouldDiscardEdits` gates already-under copy; never-bigger copy gated on no spec edits; copy via separate tmp with verified length; spec line probed from output or labelled "Settings used:"; copy spec uses real codec/audio |
| D-07 fake toggle | PASS code | "Space saved on Home" now shows/hides Home storage stats row. Device visual NOT TESTED |
| D-08 Compare back | PASS code | Result registers itself as stack entry (`currentScreenRebuild`), Compare pushes Result, Back returns to Result; Result Back goes to Files |
| D-09 Presets back | PASS code | `openPresets` + `runSettingsReturn`: header and system Back share one return action (Setup rebuild / Compress hub / Settings list), no phantom press |
| D-10 toast deleted | PASS code | Toast pill survives `setScreen` like the update banner, timed removal unchanged |
| D-11 exported extras | PASS code, device NOT TESTED | Non-exported `UpdateTrampolineActivity` + one-time in-process token consumed by MainActivity; forged direct extras ignored. Notification tap flow NOT TESTED on device |
| D-12 release workflow | PASS code, CI NOT TESTED | `release.yml` reads `RELEASE_NOTES_v${VERSION}.md`; notes carry `versionName:`/`versionCode:` lines the workflow greps |
| D-13 suite compiles 3/14 | PASS | `run-tests.sh` compiles all 15 main sources against android.jar API 36 + real deps before running tests; it caught a real compile error during this batch. CI regression job now installs API 36. String-matching tests remain for Android-bound wiring, behaviour tests added for pure logic |
| D-38 exec bits | PASS local | `chmod +x run-tests.sh build-apk.sh`; `./run-tests.sh` and `./build-apk.sh` run directly, exit 0. Note: snapshot push does not carry file modes, CI already chmods |
| D-39 README stale | PASS | README download, update and Technical lines all v1.9.4 / versionCode 42 |
| D-40 hardcoded version gate | PASS | `build-apk.sh` derives VERSION and VERSION_CODE from the manifest; badging gate uses both |

## Tests

- `./run-tests.sh` exit 0: 45 test classes, 1,350 checks passed,
  0 failed (LogicTest 30, UpdateLogicTest 40, P1Fix194Test 43,
  rest as printed by the suite).
- Full-source compile: 15/15 main Java files, PASS.
- Instrumented/device tests: NOT TESTED.

## Build

- `dist/Zyro-Compress-v1.9.4.apk`, 4,399,679 bytes.
- SHA-256 `d6497fc80e3cf8d7240595d2b1fd2cfcef0db4dbc0a287485a1df035919b149f`.
- Badging: com.zyro.compress versionCode 42 versionName 1.9.4,
  minSdk 24, targetSdk 36. Permissions: same 12 as v1.9.3.
- apksigner verify PASS v2+v3, 1 signer, original certificate
  matched by the fail-closed build gate. zipalign OK.

## Known limitations

- Device visual, smooth feel, real encode, cancel latency,
  notification tap flow and platform acceptance: NOT TESTED.
  User device verdict pending; not claimed perfect.
- P2/P3 register items from the forensic report remain open
  except where a same-line companion was included above.
- Publish state is recorded in the release report, not here.
