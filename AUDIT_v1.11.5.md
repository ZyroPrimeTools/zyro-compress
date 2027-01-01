# Audit v1.11.5 — Home Quick Actions Compress row

Requirement: user Home screenshot 2026-12-30 — move the circled
orange "Compress a video" pill into Quick Actions, above Smart
Scan and Batch, same design/UI as those rows, no orange.

## Implementation
- `Screens.home`: coral `primaryButton` pill and its 18dp spacer
  removed; stats row keeps its 14dp spacing, QUICK ACTIONS label
  follows directly, no leftover gap.
- `Screens.homeQuickActionsCard`: exactly three rows via the
  shared `quickActionRow` builder — Compress a video
  ("compress" icon, "Pick a video to shrink", `quickPick(a)`,
  the same picker flow the pill opened), Smart Scan, Batch —
  split by two inset hairlines (`quickActionDivider`, 58dp
  inset, extracted from the previous single divider).
- No orange/coral fill in the card; icon circle, title,
  subtitle and chevron come from the shared row builder, so
  both themes match Smart Scan/Batch exactly.
- Version 1.11.5 / versionCode 55 in manifest + Gradle;
  changelog first line v1.11.5; README download/install/version
  synced (also fixed stale "Version 1.11.3" line).

## Evidence
- `./run-tests.sh` exit 0: 58 classes passed, failed none;
  new Ui1115Test 25 checks (pill absent, no gap, row order,
  picker flow, dividers, no coral in card, both theme
  surfaces, version sync). Full-source compile 15/15 PASS.
- Older guards updated to new truth: Ui1101Test (3 rows,
  order), Ui199Test (home order), Ui191Test (no pill button),
  Ui180Test label; version/changelog guards bumped to
  1.11.5/55 across the suite.
- APK `dist/Zyro-Compress-v1.11.5.apk`: 4,416,142 bytes,
  SHA-256
  `7b0f45985ac7d82307afed08ea94d5363ef10b157588f28a340d5992f4e60732`.
  Badging com.zyro.compress versionCode 55 / 1.11.5, minSdk 24,
  targetSdk 36; apksigner v2+v3 PASS, 1 signer, original key
  (build fail-closed on cert match); zipalign OK.
- `update.json` synced: tag v1.11.5, versionCode 55,
  apkSize 4416142, SHA above.

## Not tested
- Device visual (light/dark Home row look, spacing on phone)
  NOT TESTED; user verdict pending. No perfection claim.

FINAL STATUS: IMPLEMENTATION COMPLETE — VERIFICATION INCOMPLETE
