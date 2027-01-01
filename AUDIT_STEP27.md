# Step 27 Activity — Audit (2027-01-01)

Held local v1.14.74/versionCode 154. No release, no GitHub push,
`update.json` still published v1.14.43/123, no APK/TXT to owner.
Backup before work: `STEP26-v1.14.73-2027-01-01-1227-PKT` verified.

## Team
- Product Manager: Activity is the one place for every job state.
- UX Designer: four sections, filter chips, paused Resume card,
  deleted-file plain naming, retained filter/paging/scroll.
- UI Designer: existing tokens, one blue accent, dark+white,
  48dp targets, compact heads, no duplicate title.
- Brand Designer: tool icon per running job, no new logo.
- Developer: `ActivityRepository` (pure Java) + `ActivityScreen`.
- QA Tester: Step27Test 80 checks, full suite 157/157.
- Critic: rejected first state; rejects below fixed, then
  self-review rejects fixed before build.

## Implemented (CONFIRMED by tests/build)
- `ActivityRepository`: one source of truth snapshot — Running,
  Waiting, Failed, Done; canonical tool key in all sections
  (Speed→Video Speed, Trim Audio→Audio Cutter, Video Converter
  and Extract Audio→Video to Audio, To GIF→GIF); filter chips
  only for present tools with unfiltered counts; bogus filter
  falls back to All.
- Real signed saved-space total from measured history only:
  bigger outputs count negative ("X bigger"), unknown sizes
  excluded, label "in last 200 finished jobs" (history cap),
  never a lifetime claim. Compress hub same signed truth,
  weighted average; dead fake `recordToolHistory` (input=output)
  removed.
- Actions: waiting Cancel this job / Cancel all jobs, Pause
  after this job, paused card with reason + Resume queue,
  failed Retry (exact settings) / Dismiss / Retry all failed,
  done Open in right player/viewer (audio queue, video, image,
  GIF), Share with real mime, Clear history confirm stating
  Output Folder also clears and files stay; clear touches
  history only, never waiting/failed/update, never deletes files.
- Deleted/moved output: visible Done page probed async (not 200
  on main thread), row named "File deleted or moved: name",
  Open/Share replaced by Remove from history; missing re-probed
  so a restored file heals.
- Bell opens Activity; old capped Notifications list retired
  (one truth). Job notifications (running/paused/done + paused
  receiver fallback) carry open-Activity extra, handled cold
  and warm. Update notices show in Activity (live banner or
  pending undismissed release), action reuses Settings route.
- Restart: waiting jobs stay Waiting, paused with reason,
  Resume runs them; no dump into Failed, no silent drop.
  `queuePaused`/reason persisted. Failed cap explicit
  `Logic.MAX_FAILED_JOBS = 50` (was silent 10).
- Hundreds of entries: per-section paging 30 + Show more,
  retained paging/filter/scroll; refresh signature from item
  identities/state/history, progress excluded (jobCard paints
  percent in place). Live progress + "About … left (estimate)"
  everywhere via `Logic.jobTimeLabel`.
- Home tile preserved; English UI; developer credit Zayed Ali.

## Critic rejects fixed
P0: no repository; Done/filter/saved/open/share/clear missing;
false "All clear" with history; saved total hid negatives;
bell/notification did not open Activity; update notices absent;
restart waiting→Failed cap-10 drop; paused queue dead-end;
700 views no paging. P1: non-canonical tool labels; weak
refresh signature; deleted output unnamed; running icon always
compress; waiting "Remove" wording; filtered counts unlabelled;
waiting position wrong under filter; probe cache never healed.
All fixed above; sample encode stays in its tool screen (not a
queued job, no fake Activity row).

## Evidence
- Tests: `./run-tests.sh` 157/157 classes pass, Step27Test 77.
- Build: `./build-apk.sh` signed original key,
  `dist/Zyro-Compress-v1.14.74.apk`, 5,591,974 bytes,
  SHA-256 `f2723feed3dffd43c4580203357c1051258f5173b9c00bf6c29ad2ebc6fd8428`.
- `update.json` verified still v1.14.43/123 held local.

## NOT TESTED / limitations
- Device NOT TESTED (Samsung S23 Plus verdict pending): bell and
  notification tap routing, restart with real queue, deleted
  output probe, hundreds-entry scroll, dark/white look.
- UX/UI/QA helper pre-build reject integrated: Done/filters/
  saved/paused/retention/bell-routing/deleted-state all real;
  Cancel-all now confirms exact scope, bell dot/description
  cover Failed, filter-empty has Clear filter. Section order
  kept spec Running/Waiting/Failed/Done.
- File-less tools (Smart Scan, Compare, Presets, Reset Tone)
  create no Done rows by design; no fake history.
- 31-step program tools complete held local. Next: final A–Z
  audit by parent. Release/APK/TXT only on owner word; logo
  A/B/C pick still pending.
