# Step 02 Platform — Audit (held local v1.14.49/129)

Rules check: quality, design, no-break, testing

Date: 2027-01-01. Backup before step verified:
`~/workspace/backups/zyro-compress/STEP01-v1.14.48-2027-01-01-0637-PKT/`
untouched. No release/push; `update.json` stays published
v1.14.43; no APK/TXT sent to owner. Device NOT TESTED on
owner Samsung S23 Plus. Nothing called perfect.

Team: coordinator + official-limits research helper +
read-only Critic/UX/QA audit helper. Critic rejected first
pass; valid rejects fixed before final (below).

## Official limits research (2027-01-01)

CONFIRMED from official pages opened: WhatsApp 64MB slow /
100MB fast, 480p/720p, Document 2GB (faq.whatsapp.com);
Discord free 20MB, Nitro Basic 50MB, Nitro up to 1GB with
conflict note (some official pages still 500MB)
(support.discord.com); Gmail 25MB total attachments
(support.google.com); TikTok Studio web <10GB/30min/
720x1280+, app upload 60min, app size NOT stated
(support.tiktok.com); Shorts 3min square/vertical, size
NOT stated (support.google.com/youtube); Telegram 2GB /
Premium 4GB (telegram.org); LinkedIn 5GB/15min + ranges
(linkedin.com/help, page itself 2 years old).
LIKELY only (official page blocked, not retried): X
512MB/140s (help.x.com), Instagram Reels 20min, >3min not
recommended, aspect 1.91:1-9:16 (help.instagram.com 403).
Unverified targets marked NOT VERIFIED in table/UI:
TikTok 72MB, YT Shorts 256MB, Instagram 650MB, X 512MB.
No platform states byte-exact values; aim is 98% of cap.

## Engine / spec items

- PlatformFitEngine implements ToolEngine (platform):
  CONFIRMED. Uses CompressVideoEngine planner; assess =
  size AND duration gate; estimate/run/cancel/verify.
- One data table 13 targets: CONFIRMED Logic.PLATFORMS
  max bytes/duration/aspect/source/last-checked 2027-01-01.
- Aim below limit + measure/correct: CONFIRMED planner at
  98% aim, MainActivity up to 5 measured corrections,
  PASS only measured size+duration, OVER honest.
- Too long trim/split: CONFIRMED assessment card Trim to
  platform max (exact range seed) + Split into N parts
  (queued real jobs, each part planned at aim, PASS vs
  limit, history/Output per part, last opens Result).
  Device split encode NOT TESTED.
- Already fits: CONFIRMED Share unchanged + Save copy
  unchanged (SaveVerify path existing); size-fit but
  duration-over is NOT already-fits (critic fix).
- Impossible: CONFIRMED CANNOT FIT card + clear line;
  smallest-possible encode still offered, OVER measured.
- UI grid cards: CONFIRMED existing 3-col platform cards,
  same-style brand icons (own colours), limit under name,
  preview playerCard, planned resolution/quality estimate,
  Fit for <platform> button, assessment card with aspect/
  source/checked date. Dark/white tokens, 48dp.
- Result PASS/OVER + Share: CONFIRMED passBadge, Over
  limit headline, Send Ready measured line, direct
  Share to <platform> primary button, play/share/details/
  Use in another tool existing.
- Connections: CONFIRMED Home/player/Manager/share-in
  seeded existing paths, JobQueue+notification, 100% only
  after SaveVerify, history Output, free-space warning,
  original never overwritten, MP4 Movies/ZyroCompress or
  setting.
- Back keeps selection/settings/scroll: LIKELY SetupState
  survives rebuild; device NOT TESTED.
- Background job: LIKELY existing foreground service.

## Critic rejects -> fixes

1. No own engine/table fields -> PlatformFitEngine +
   duration/aspect/source/date table.
2. Duration not gated -> assess gate, TOO LONG card,
   trim/split offer, main Fit button blocked when too
   long (toast guides to trim/split).
3. Size-fit claimed already-fits even when duration over
   -> alreadyUnder excludes too-long.
4. X claimed verified -> marked NOT VERIFIED (official
   page blocked); Email 20MB guess -> Gmail 25MB verified
   with total-attachments note.
5. Assessment card on Quality-presets tab (irrelevant)
   -> hidden there; Exact MB/saved preset unchanged.
6. No direct result Share -> Share to <platform> button.
7. Aim not below limit -> planner at 98% aim, PASS vs
   full limit measured.
8. Free-space gate demanded 3x GB limit (LinkedIn 15GB
   free for 100MB input) -> expected bounded by input.
9. Already-fits copy unmeasured/mislabelled/bypassed
   history door -> saved copy measured, real tool label,
   HistoryStore, platform name in note.
10. Send Ready PASS for unverified, Output OVER announced
    as PASS, LinkedIn generic icon, no H.265/AV1 upload
    warning -> all fixed.
11. Share-in: single video opens Step 28 tool chooser
    (Platform seeded there), not direct Platform screen
    as spec text says. Kept Step 28 behaviour deliberately
    (registry chooser for video/audio/image); noted here
    honestly instead of breaking Step 28.

## Evidence

- Tests: `./run-tests.sh` 132/132 classes passed, incl.
  new Step02Test 140 checks (table completeness/order,
  verified flags, duration table, aim, assess gates,
  split ranges cover/no-gap, planner per target,
  PASS/OVER, wiring, held version, feed v1.14.43).
  Superseded version/changelog assertions updated.
- Build: `./build-apk.sh` signed original key, v2+v3
  verified, zipalign OK. APK
  `dist/Zyro-Compress-v1.14.49.apk`, 4,690,656 bytes
  (size information only, quality first),
  SHA-256 `1976c5e205c3ccc9cd5647ea30d6821a0aa05c047d8489dd0bad83772d201479`.
- NOT TESTED: device each target long/short, share-in
  landing, split encode, back/scroll, white/dark render,
  background job, X/Instagram official re-verify.
- Next: Step 03 Custom.
