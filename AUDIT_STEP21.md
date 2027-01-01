# AUDIT STEP 21 — Reset Tone (2027-01-01)

Rules check: quality, design, no-break, testing

Held local **v1.14.68 / versionCode 148**. No release, no push,
`update.json` still published v1.14.43/123, no APK/TXT to owner.
Backup before work: `STEP20-v1.14.67-2027-01-01-1048-PKT` verified.
Device NOT TESTED.

## Team
- Product Manager: scope Step 21 only; next Step 22 Batch Audio.
- UX/UI Designer: own ResetToneScreen, three type cards,
  current/previous/history stacked (360dp safe), one blue
  accent, dark+white tokens, 48dp targets, no ticks, English.
- Brand Designer: one name "Reset Tone" everywhere (Premium
  row renamed); reset icon moved into the blue family
  (purple/green/yellow out); launcher logo untouched,
  A/B/C pick pending.
- Developer: ToneRestoreEngine + Logic history maths +
  shared storage in NewTools.
- QA Tester: Step21Test 108 checks; full suite 151/151.
- Critic: two read-only helpers rejected the old flow first
  (below); self-review rejects also fixed before final.

## Critic rejects fixed
1. Blind one-tap reset (Home tile restored ringtone only,
   toast only, Settings jump with no explanation) retired.
   Home tile opens ResetToneScreen; nothing changes without
   a confirmation that shows Now -> After.
2. Single-slot previous storage with no name/time/history,
   and verified restore deleted both records (undo
   impossible). Now history per type (ringtone/notification/
   alarm), newest first, capped 20, Uri dedupe, name +
   timestamp + source; restore records the displaced tone,
   so undo always works. Legacy prev/ours migrate with
   time 0 shown as "Saved earlier" — no invented date.
3. Deleted old file was blindly set and Uri equality could
   claim "restored and confirmed" for a broken tone. Now
   existence preflight (MediaStore row / file / system Uri)
   refuses plainly and offers the system default
   (Settings DEFAULT_*_URI, verified against settings or
   resolved Uri) or remove-from-history.
4. RingtoneScreen restore had no previous name, no
   confirmation, and its permission dialog named the wrong
   type. It now opens Reset Tone seeded to that type — one
   restore behaviour everywhere. Ringtone result also
   offers "Open Reset Tone".
5. Self-review: permission dialog posted after the confirm
   sheet dismisses (one-sheet guard would have swallowed
   it); rebuild before dialogs, not under them; Restore
   all skips deleted targets instead of counting them as
   failed restores.

## Implementation
- `ToneRestoreEngine` ToolEngine (`resetTone`): snapshot
  per type (current name/exists, history entries with
  exists/isCurrent, restore target = newest not current),
  restore with shared `Logic.toneRestoreDecision` order
  (nothing / already / deleted / permission / ok), set via
  official `RingtoneManager.setActualDefaultRingtoneUri`
  types 1/2/4, success only on exact read-back, displaced
  tone recorded + legacy prev/ours synced only after a
  verified restore. Restore all continues past failures
  and counts only verified. Remove-from-history deletes
  only the record; the engine contains no file delete.
- Shared storage: `zyro_newtools` prefs, `history_tone_<type>`
  beside legacy `prev_ringtone_`/`our_ringtone_`. Every
  Zyro set now records the replaced tone and the made tone
  with real name and time. Legacy `resetRingtone` gained
  the deleted-file refusal and history recording.
- Screen: intro, permission card only when missing (play
  needs no permission, stated), result note live region,
  three cards (Now + Previous with play, Restore previous
  primary or disabled with reason + missing actions,
  History rows with play/Restore/Use system
  default/Remove from history, show-all over 5), global
  nothing-saved state with Open Ringtone, Restore all
  sticky bar only when 2+ types restorable. Play uses the
  type's stream usage, ringtone/alarm loop, notification
  once, 30-second preview cap stated on stop,
  PlaybackGuard focus/noisy pause, never auto-play.
  Retained scroll/note/expanded; reopen reads fresh
  (generation-guarded async), never auto-restores.
- Online official confirm: RingtoneManager types
  TYPE_RINGTONE=1, TYPE_NOTIFICATION=2, TYPE_ALARM=4 and
  get/setActualDefaultRingtoneUri (Android source/docs).

## Evidence
- Tests: 151/151 classes pass; Step21Test 108 checks
  (history encode/decode/escape/dedupe/cap/damaged,
  restore target, decision truth table incl. silent and
  deleted-before-permission, system-default verification,
  source/time labels, registry, engine/screen/entry wiring,
  held version, feed untouched). Superseded version and
  changelog-index assertions updated to Step 21 truth.
- Build: signed original key v2+v3 verified, zipalign
  16KB OK, `dist/Zyro-Compress-v1.14.68.apk` 5,460,902
  bytes (information only), SHA-256
  e09f207767dec825cbe465d2c7db7315156d6c5972d77f9c95e0e72b2fa3afdc.

## NOT TESTED (device only, owner Samsung S23 Plus)
Set each type then restore and confirm in phone Settings;
real call/notification/alarm playback; play each
current/previous/history tone and pause; confirmation
cancel changes nothing; undo after restore; restore all
3/3 and partial; deleted previous -> system default and
remove record; deleted current warning; nothing-saved
fresh state; legacy migration on a real install;
permission grant/refuse and return (no auto-restore);
silent previous; external change then reopen; back
scroll/result kept; process kill history kept; double-tap
restore; dark+white screenshots; 360dp/large font;
TalkBack flow. No emulator/adb here; no fake screenshot.
