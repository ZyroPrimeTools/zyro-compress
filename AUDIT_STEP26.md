# Step 26 — Presets (AUDIT)

Date: 2027-01-01. Held local **v1.14.73 / versionCode 153**.
Published feed untouched: `update.json` still v1.14.43/123.
No release, no push, no APK/TXT to owner. Backup before work:
`~/workspace/backups/zyro-compress/STEP25-v1.14.72-2027-01-01-1207-PKT/`
(verified). Device: **NOT TESTED** (owner Samsung S23 Plus
verdict pending).

## What was there (Critic + UX helpers, read-only, REJECT)

Only two pseudo-groups (Quality / Target size) in two
pipe/newline SharedPreferences strings: no version, tool id,
stable id, built-in flag or default. Quality list had Edit
only and resurrected defaults when emptied; target list could
be deleted but never restored. No grouping by tool, duplicate,
set-default, export/import, restore built-ins, empty state or
"Save current as preset" anywhere. Validation toast-only with
silent clamping, index-based edit/delete, scroll lost on every
refresh, selected quality card white small text on #2F7CF6
gradient (contrast), Home tile off-token 0xFF4D94FF, Premium
"More presets" row dead, hardcoded qualityPreset=1 fake
selection, empty quality list would crash setup name lookup.

## Built

- **PresetStore** (own, pure Java, JVM-tested): versioned JSON
  format v1 in `presetStoreV1`; per-tool schemas with real
  ranges/options from the tool constants for 23 preset-able
  tools (Smart Scan, Reset Tone, Presets, Activity honestly
  excluded — no setup settings). Migration folds legacy
  `qualityPresets` into Platform and `targetPresets` (Step 03
  saved sizes) into Custom exactly: edited factory entries keep
  built-in identity with user values, user entries kept,
  pipe-in-name recovered, corrupt lines skipped, duplicate
  names made unique, written-empty lists stay empty. Legacy
  keys dual-written on every save, never deleted. Built-ins
  for every tool, restore adds missing only (edited built-ins
  never overwritten, name clash restored as copy), reset one
  built-in to factory. Stable ids, duplicate below original,
  one default per tool, deleting the default clears it.
  Validation rejects out-of-range/decimal/NaN/bad option with
  plain words, never clamps; name required, ≤40, unique per
  tool case-insensitive, same name allowed in other tools.
  Export one versioned JSON; import strict parse (empty,
  malformed, wrong kind, future version, >2MB, trailing data
  refused whole), unknown-tool/invalid entries skipped and
  counted, conflicts previewed with Skip / Replace / Add as
  copies, imported defaults never silently replace an existing
  default, unicode names and user defaults round-trip.
- **PresetsScreen**: grouped by tool with counts, Add, Show/Hide,
  cards with plain settings summary, Built-in/Default as words
  (Default white on #1A63D9, never ticks), overflow Duplicate /
  Set as default / Clear default / Reset built-in / Edit /
  Delete with confirm. Edit sheet: live summary, helper range
  text, inline field errors, sheet stays open on error.
  Export/Import via system document pickers, cancel is a no-op,
  result notes plain. All-deleted honest empty state with
  Restore built-ins; restore also offered when some missing.
  Scroll + expanded groups retained across edit/delete/Back.
  Settings > Presets and Home tile open the same screen;
  Premium "More presets" row now really opens it.
- **Preset bar on every setup screen with real settings**:
  Compress Video, Platform, Custom, Batch, Video Cutter,
  Video Merger, Video Speed, Video Codec, Resize, Video
  Converter, Audio Cutter, Audio Merger, To M4A, Audio Speed,
  Compress Audio, Volume, Fade, Cover, Ringtone, Batch Audio,
  GIF, Image, Compare. Tap fills the real controls in place
  (stale preview/sample/plan cleared where the tool has one),
  manual change shows Custom, Save current as preset captures
  exactly what is on screen with validation, Edit opens
  Presets and Back returns one step. Default preset applies
  only on fresh setup open, never over retained same-file
  settings; locked Batch/Batch Audio refuse honestly and the
  bar only claims "applied" when controls really match.
- Fixes from Critic list: quality delete-all stays deleted with
  empty-list guard in setup, selected quality card solid
  #1A63D9, Home tile #2F7CF6, Settings subtitle updated.

## Evidence

- Full-source compile PASS (all main sources vs android.jar).
- Tests **156/156 classes pass**, Step26Test **447 checks**
  (schema/built-ins valid, migration exact/empty/pipe/corrupt/
  duplicates, name + value validation, add/edit/duplicate/
  delete/default/restore/reset/all-deleted, export-import
  round trip incl. unicode + defaults, refusals, conflict
  modes, wiring source checks, held version, feed untouched).
- Signed APK held local: `dist/Zyro-Compress-v1.14.73.apk`,
  5,575,590 bytes, SHA-256
  `ba902a2ddcc6ab023438185c44ce193b5744dfb7264ceff620041e71237861e7`,
  original key, zipalign OK, versionCode 153 / 1.14.73.
- Self-Critic rejects fixed before build: dead Custom chip made
  a label, locked-batch false "applied" toast removed, error
  colour dark-safe, empty import file plain note.

## NOT TESTED (device)

Old presets after update on a real install, export/import
through system pickers, conflict choices, preset apply on each
setup screen, default on fresh open, Save current, Back/scroll/
reopen, white/dark screenshots, 360dp + large font, TalkBack,
theme flip. No emulator/adb available; nothing faked.

## Next

Step 27 Activity (final). Backup Step 26 verified first.
Release/APK/TXT only on owner word.
