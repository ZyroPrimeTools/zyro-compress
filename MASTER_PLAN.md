# Zyro Compress — Final Master Development Plan (summary)

Repository: ZyroPrimeTools/zyro-compress · Package: com.zyro.compress · Developer: Zayed Ali
Platform: Android · Policy: GitHub-first, offline-first, no paid activation server.
Owner approved start 2026-12-30. Modern clean easy look with full features. Preserve all working features; no unnecessary rewrite or regression.

## Objective
Professional video/audio utility: modern clean simple UI, powerful real media engine, independent in-app File Manager, genuine Free/Premium entitlements, GitHub-controlled license generation, offline Premium verification, reliable output saving and recovery.

## Custom File Manager (every tool, same manager)
Tabs: Recent | Videos | Audio | Folders. Real thumbnail, complete filename, actual duration, actual size, clear metadata, preview playback. Search; sort Newest/Biggest/Longest/Name. Multi-select for batch/merge, stable selection, no blink/ghost, scroll never jumps, bottom bar count + total size + Next. MediaStore + Android storage APIs, permission only when required, system document-picker fallback when denied.

## Modern UI
Home: branding, small Pro badge, Settings gear, Compress Video hero, Smart Scan, Batch.
VIDEO: Platform Pass, Video Cutter, Video Merger, Video Speed.
AUDIO: Video to Audio, Audio Cutter, Audio Merger, Audio Speed, Set Ringtone.
MORE: Audio Converter, Fade In/Out, Cover Change, GIF, Image, Compare, Presets.
Nav: Home | Compress | Files | Settings.
Light + Dark proper, clean typography/spacing, no oversized orange fill, no duplicate logos/unnecessary text, consistent tool screens/player/action buttons, real progress/%/ETA/background/cancel, result actual size + PASS + Share + Open. Pro badge subtle; free features no Pro labels.

## Media engine
Preserve: Quick Compress, Platform Pass, Custom Size, Smart Scan, existing video batch, Trim, Resize, Video Speed, Extract Audio, H.264/H.265, Compare, GIF, History, Statistics, Background, GitHub updates.
New: Audio Merger, Video Merger, Audio Cutter, Audio Speed, Fade In/Out, Set Ringtone, Reset Original Ringtone, Batch Convert, Batch Audio Merge, Batch Video Merge, Cover Change.
Real codec/container validation, sample-rate/channel/bitrate handling, resolution/fps compatibility, metadata where supported, accurate duration/output measurement, no fake extension changes, no fake MP3 cover, cover via compatible real encoder/container, MP3/M4A capability honest. Originals never overwritten. Failed save retains completed temp output for retry. 100% only after saving + verification.

## Free / Premium
FREE permanently: Compress, Platform Pass, Video to Audio, Video Cutter, Audio Cutter, Video Speed, Audio Speed, Set Ringtone, File Manager, Background. All existing shipped free capabilities stay free (Smart Scan, current video batch, Resize, GIF, Compare, History, existing presets). No working free feature silently becomes paid.
PREMIUM: Remove Ads (only if ads later), Batch Convert, Batch Audio Merge, Batch Video Merge, Unlimited Fade, Cover Change, Reset Original Ringtone, Premium Custom Exact Targets, Unlimited Premium Presets.

## GitHub-only licensing
Repo A public ZyroPrimeTools/zyro-compress: app, verification code, public key, premium definitions, docs, Actions. Never private key or customer codes.
Repo B private ZyroPrimeTools/zyro-compress-license-admin: generation workflow, private key in Actions Secrets, issuance history, scripts, admin docs. No Firebase/Supabase/paid API.
ECDSA P-256 + SHA-256; app holds public key only. Payload: unique license ID, product ID, duration, issue + expiry UTC timestamps, app ID, device public-key fingerprint, entitled features, format version; fully signed.
Device binding: Android Keystore app key pair, public-key fingerprint = Device ID, copyable in Premium settings; copied code must not unlock another device; replacement issuable if key lost.
Durations: Weekly 7d, Monthly 30d, Yearly 365d; show remaining + expiry.
Generator workflow: select duration, enter Device ID, unique ID, sign, record privately, downloadable artifact, never expose private material in logs/artifacts; owner only.
Redeem screen: enter code, Activate, status, plan/expiry, device binding, activation history, copyable Device ID. Reject invalid signature/wrong device/wrong product/expired/invalid duration/duplicate local activation/unsupported version. Persist securely, offline redeem.
Limits honest: offline expiry depends on device clock (detect rollback, no impossible guarantee); optional signed revocation check online, offline revocation not instantaneous. Private key never in APK/public repo/source/releases.

## Testing then locking
Testing stage: all Premium open, Pro badges visible, every premium feature usable, no locking, full checklist, real output verification. Testing builds clearly marked, never permanent unlocked production.
Locking only after owner confirmation: entitlement checks, lock premium, redeem active, test valid/invalid, 3 durations, wrong device, expiry, offline.

## Ads
None during development/testing. AdMob later only with owner approval. No ad SDK/tracking/analytics without explicit approval.

## Development order
1 Repository/source audit. 2 Design previews Home/File Manager Light+Dark, owner approval before implementation. 3 UI + File Manager. 4 Missing media features, each real/preview/progress/cancel/background/save-verify/playback/recovery. 5 Premium testing open, PASS/FAIL/NOT TESTED. 6 GitHub license generator private repo + secrets + 7/30/365 tests + key audit. 7 Production locking after owner approval. 8 Release: full audit, regression, builds, signing verify, SHA-256, install/upgrade tests, GitHub Release separate APK, verify asset + feed.

## Quality gates
No fake functionality, dead buttons, broken existing tools, original-file loss, incorrect 100%, fake conversion success, private keys in public files, unverified license activation, unverified release claims. Every test PASS / FAIL / NOT TESTED. Every release actual APK + signing verification. Device results honest.
Final rule: offline-first, GitHub only external infrastructure, no paid activation server/monthly subscription, owner controls Premium/codes/durations/keys/locking.
