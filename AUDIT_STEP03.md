# Step 03 Custom — Audit (held local v1.14.50/130)

Rules check: quality, design, no-break, testing

Date: 2027-01-01. Backup before step verified:
`~/workspace/backups/zyro-compress/STEP02-v1.14.49-2027-01-01-0650-PKT/`
untouched. No release/push; `update.json` stays published
v1.14.43; no APK/TXT sent to owner. Device NOT TESTED on
owner Samsung S23 Plus. Nothing called perfect.

Team: coordinator + Design/QA helper + Critic/Developer
audit helper (read-only). Critic/design rejects fixed before
final (below).

Online confirmation: decimal SI megabyte 1 MB = 1,000,000
bytes, 1 GB = 1,000,000,000 bytes (SI/IEC, NIST binary
prefix guidance; MiB/GiB are the binary units). Media3
stays 1.11.2 stable.

## Engine / spec items

- ExactSizeEngine implements ToolEngine (custom): CONFIRMED.
  Decimal MB/GB, exact byte-count label, bitrate budget +
  resolution/fps through CompressVideoEngine planner,
  calibration sample existing, bounded measured correction
  loop keeps best under target.
- Never above / never pad: CONFIRMED gate level. Every
  Custom target (typed, slider, chip, recent, saved preset)
  sets exactLimit; measured over-target throws honest fail
  before save, nothing over saved. Far-under (<85%) gets
  bounded upward quality correction (max 2, total 5), best
  under kept, over candidate never replaces under. No
  padding anywhere. Real-file matrix NOT TESTED (device).
- Screen identity: CONFIRMED. Platform grid removed from
  Custom (Platform untouched), Smart Best card removed from
  Custom, hero 40sp number input with MB|GB segmented unit
  (toggle preserves bytes), live slider (number, byte label
  and live line move while dragging; estimate rebuilds on
  release), exact chips, endpoint labels, reserved error
  line, decimal explanation line.
- Recent sizes: CONFIRMED. MRU store in Prefs, dedupe by
  bytes, cap 6, corrupt tolerant, hidden when empty,
  recorded only on successful Custom result/save copy.
- Saved size presets: CONFIRMED. Same targetPresets store
  Presets tool edits; chips show name + size, applying
  fills hero number/unit and stays exact-limit; Edit opens
  Presets. Delete-all no longer resurrects defaults.
- Live line: CONFIRMED. Expected WxH, fps, Quality
  Good/OK/Poor from bits-per-pixel vs codec floor, in the
  Custom block (live on slider) and estimate card. PASS
  wording stays measured-only after encode.
- Smallest sensible: CONFIRMED in Custom now (was Quick
  only), one tap sets hero number/unit. Tiny target and
  very long video: extreme plan, Poor quality, trim offer
  in action area, honest infeasible line.
- Target bigger than source: CONFIRMED. ALREADY SMALLER
  card, Share unchanged, Save copy measured unchanged,
  Encode anyway only on insist with clear no-quality /
  never-pad note; edits requested hides share/copy framing
  and says edits encode under target.
- Connections: CONFIRMED existing paths preserved. Home
  tile, player menu, Manager menu seeded; JobQueue +
  notification; SaveVerify read-back, 100% only after
  verified save; Movies/ZyroCompress or save-folder
  setting, MP4; result play/share/details/Use in another
  tool; history + Output Folder; free-space + thermal
  warnings; original never overwritten.
- Back keeps selection/settings/scroll: LIKELY SetupState
  closure + existing scroll restore; device NOT TESTED.
- Dark/white tokens, one blue accent, 48dp touch, English
  UI, credit Zayed Ali: CONFIRMED unchanged tokens.

## Critic / design rejects -> fixes

1. Custom was Platform screen in disguise, platform tap
   silently dropped exact promise -> own Custom branch,
   grid gone, every Custom target exact-limit.
2. Saved-preset target not never-above enforced -> fixed
   with (1), preset fills hero value.
3. No own engine -> ExactSizeEngine wired into screen
   assessment/live line and verify contract.
4. MB-only small input, raw header echo, no GB -> hero
   40sp MB/GB, exact byte label, reserved error line.
5. Slider release-only, decimal destroyed -> live callback
   updates number/bytes/live line, GB tenth steps.
6. No recent sizes -> MRU store, success-only recording.
7. Preset delete-all resurrected defaults -> store fix.
8. No Good/OK/Poor, only short-side p -> WxH + quality
   level live line, bpp bands codec-aware.
9. Smallest sensible excluded Custom -> added, unit-aware.
10. Already-smaller had no share/encode-insist framing ->
    card with Share unchanged / Save copy / Encode anyway,
    edits-requested guard.
11. Correction loop kept smallest, far-under quality left
    behind -> bounded upward correction, best-under kept.
12. Already-under copy bypassed SaveVerify/free-space with
    unmeasured PASS fallback and busy copy mislabelled
    Platform -> verified copy, correct tool label, exact
    gate on queued copy, manual-save PASS from saved bytes.
13. Smart Best + Quality chips competed/duplicated in
    Custom -> removed from Custom main, Advanced remains.

## Evidence

- Tests: `./run-tests.sh` 133/133 classes passed, incl.
  new Step03Test 353 checks (targets 1/8/25/100/500 MB
  decimal exact, planner matrix feasible estimate <=
  target, decimal GB conversion, invalid input, quality
  bands, assess states, never-above, bounded correction
  direction, best-under candidate, recent MRU/cap/corrupt,
  presets decimal/GB, wiring, held version, feed v1.14.43).
  Superseded assertions updated to new truth (version
  130/1.14.50, changelog indices +1, Step02 changelog line,
  Ui1117 beginAttempt string), none weakened.
- Build: `./build-apk.sh` signed original key (fail-closed
  cert check in script), zipalign + apksigner verify.
  APK `dist/Zyro-Compress-v1.14.50.apk`, 4,698,848 bytes
  (size information only, quality first),
  SHA-256 `e57bba1fc35304183ee59714e29cab670583c3cb682cb97e36acde40d207425d`.
- NOT TESTED: device measured 1/8/25/100/500 MB results,
  back/scroll, white/dark render, 360dp/large font,
  background job, slider feel, recent/preset on phone.
- Next: Step 04 Smart Scan.
