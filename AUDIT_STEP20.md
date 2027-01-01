# AUDIT STEP 20 — Ringtone (2027-01-01)

Rules check: quality, design, no-break, testing

Held local **v1.14.67 / versionCode 147**. No release, no push,
`update.json` still published v1.14.43/123, no APK/TXT to owner.
Backup before work: `STEP19-v1.14.66-2027-01-01-1035-PKT` verified.
Device NOT TESTED.

## Team
- Product Manager: scope Step 20 only; Reset Tone tile untouched
  for Step 21; per-type restore inside Ringtone is additional.
- UX/UI Designer: own RingtoneScreen (Fade/Cover pattern), one
  name, blue accent, dark+white tokens, 48dp targets, no ticks
  on target buttons, English only.
- Brand Designer: launcher logo untouched (A/B/C pick pending);
  Home tile colour moved on-token blue #2F7CF6.
- Developer: RingtoneEngine + Logic tone maths + queue wiring.
- QA Tester: Step20Test 111 checks; full suite 150/150.
- Critic: reject-first findings below, all fixed or noted.

## Critic rejects fixed
1. Blind whole-file set (Home/player/cutter) retired; every entry
   opens RingtoneScreen seeded (player position = suggestion
   start) so the owner sees and adjusts the part first.
2. Honesty defect: unverified set/restore returned success=true.
   Now success = read-back verified only
   (`Logic.toneSetVerified`); unverified keeps the previous tone
   remembered and says the phone did not confirm (brand limit),
   with pick-in-Settings guidance. Restore no longer deletes
   previous/ours prefs when unverified.
3. Permission flow was toast-then-Settings jump. Now explanation
   card + dialog before "Modify system settings", Allow / Save
   only / Cancel; refused = save-only file, stated in result.
4. Only TYPE_RINGTONE + hardcoded name. Now Ringtone /
   Notification / Alarm (official types 1/2/4), user name,
   current tone per type, previous per type + restore per type.
5. No waveform/trim/fade/preview. Now real peaks, draggable
   handles, Start/End/Length boxes, 30-second suggestion,
   fade switch with real lengths, preview loop of the exact
   encoded selection at the target stream volume.

## Implementation
- `RingtoneEngine` ToolEngine: streaming decode of the chosen
  range only (very long files never loaded whole), smooth fade
  via shared `Logic.FadeStream`, AAC M4A, tags title=user tone
  name + artist/album/cover read-back, verify codec+duration
  before return, delete+fail on mismatch.
- Queue: JobSpec `audioRingtone/ringtoneType/ringtoneName/
  ringtoneFade`, persistence `s_*`, generic loops guarded,
  SaveVerify to Music/ZyroCompress + Output/history, 100% only
  after verified save. Tone applied only after the verified
  save: copy into Ringtones/Notifications/Alarms with exactly
  one of IS_RINGTONE/IS_NOTIFICATION/IS_ALARM, RingtoneManager
  set, actual-default read-back; outcome joins result/history
  note. Permission missing at job time = saved only, stated.
- Previous tone per type preserved via existing prefs +
  `Logic.tonePreviousToKeep` (current-is-ours keeps the older
  previous; silent previous stays silent).
- Entries: Home tile (ringtone folders picker first), player
  "Set as ringtone from here", Manager/share registry, Audio
  Cutter result, Ringtone result retry. Retained state same
  file+seed: selection/settings/scroll.
- Free-space gate on the same estimate; original never
  overwritten; output name distinct per type/range/fade.

## Evidence
- Tests: 150/150 classes pass; Step20Test 111 checks (type
  values/flags/folders, suggestion window seed/near-end/very
  long, range errors, fade maths, name clean, output names,
  previous decision, verified honesty, wiring source checks,
  held version, feed untouched).
- Build: signed original key, zipalign 16KB OK,
  `dist/Zyro-Compress-v1.14.67.apk` 5,444,518 bytes,
  SHA-256 59d4bd2d6a58d6e2d746152db0b8dd1c2ddbde739f6d0b45cef7d8152db8657a.

## NOT TESTED (device only, owner Samsung S23 Plus)
Set each type and confirm in phone Settings; real call /
notification / alarm playback; current tone titles; per-type
restore incl. silent previous; permission grant/refuse flows;
Samsung brand-limit message; preview loop + fade audibility;
waveform drag; TalkBack; 360dp/large font; dark+white
screenshots; background during job; very long file on device.
Known: preview capped at 2 minutes (stated on screen, saving
still works); name-field focus can drop if waveform/current
tones finish loading while typing (state kept, Fade pattern).
