# Zyro Compress v1.0.0 build notes

Package `com.zyro.compress`, versionCode 1, minSdk 29, targetSdk 34.
APK: `dist/Zyro-Compress-v1.0.0.apk` (2,956,650 bytes).

## Design lock

Logo A (white play triangle squeezed between two horizontal rounded
bars on blue to violet to pink gradient) and the Liquid Glass standard
from `~/workspace/next-tool-app/design-board-v2.webp`: deep navy,
blue/violet/pink, no green anywhere, frosted glass cards, hairline
borders, compact cards, one primary gradient button per screen,
premium section sized to the app. Adaptive icon foreground content box
x 33..75, y 38..70 on the 108 canvas, exact centre 54,54, inside the
safe zone. Preview: `branding/icon-preview.png`.

## Build path decision

Gradle cannot run in this environment: the Gradle daemon talks to its
client over loopback TCP and Java TCP connections are blocked here
(the socket receives an injected refusal message instead of daemon
data, verified with a plain Java socket test; Python loopback works,
Java does not). So, like the other Zyro apps, the verified build is
`./build-apk.sh`: aapt2, javac, d8, zipalign, apksigner directly.
The app is therefore pure Java with programmatic Views, no Compose.
Media3 1.4.1 AARs and their dependency closure (23 artifacts) are in
`deps/`, fetched by `tools/fetch_deps.py` from Google Maven and Maven
Central. Gradle files remain only for Android Studio import.

## Scope built (all wired, no dummy buttons)

- Splash animation: logo bars squeeze in, name reveal, gradient line.
- Engine: Media3 Transformer hardware transcoding. H.264/H.265,
  video bitrate, audio bitrate (encoder factory wrapper), resolution
  (Presentation), framerate reduction (FrameDropEffect, because
  EditedMediaItem.setFrameRate is ignored for video inputs), trim
  (clipping), speed (Sonic + SpeedChangeEffect), mute, extract audio
  (removeVideo, AAC M4A).
- Platform Pass: WhatsApp 16 MB, Discord 20 MB, Email 25 MB,
  TikTok 72 MB, YT Shorts 256 MB, X 512 MB, Instagram 650 MB,
  Telegram 2 GB, Exact MB. Estimate before, measured PASS/FAIL after,
  one automatic retry at corrected bitrate if over, already-under
  limit saves an unchanged copy and says so, output-larger-than-input
  is called out on the result screen.
- Quick Compress (High/Balanced/Smallest), Custom Size exact MB,
  codec/resolution/framerate/audio/mute options with live estimate.
- Smart Scan via MediaStore with permission explanation screen.
- Batch: multiple pick, same platform or quality setting, sequential
  queue, per-item state, cancel.
- Tools: Trim, Resize, Speed, Extract Audio, Convert, Compare
  (two players, play/pause/restart in sync).
- Home real stats from history, Recent, Activity with live progress
  and cancel, History with filters, share/open/delete.
- Settings: theme Auto/Light/Dark, save folder, filename style with
  preview, video defaults, audio defaults, haptics, compact honest
  Premium coming-soon card (no fake buy button, no ads SDK),
  About with Developer Z.A.K. gradient credit.
- Output to Movies/ZyroCompress (or DCIM/Download per setting),
  audio to Music/ZyroCompress, original never modified, share sheet.

## Deferred

- To GIF: left out entirely rather than faked. Needs a genuine GIF
  encoder pass; planned for a later version.
- Premium purchase and ads: not in v1. No AdMob SDK, no fake IDs.
  Premium card says coming soon and that v1 is free.
- In-app updater and GitHub release: not in this build.

## Tests

`./run-tests.sh`: 30/30 unit tests pass (target bitrate, estimate,
retry correction, PASS logic, platform labels, formatting, filename
patterns, quality ordering, no-upscale). One real bug was caught and
fixed by tests: size formatting dropped the decimal at 15.4 MB.

## Audit (v1.0.0)

| Area | Result | Notes |
|---|---|---|
| Unit tests | PASS | 30/30, see above |
| APK package/version | PASS | aapt2 badging: com.zyro.compress, versionCode 1, versionName 1.0.0, minSdk 29, targetSdk 34 |
| Signing | PASS | apksigner verify: v3 scheme, 1 signer; zipalign OK |
| Permissions | PASS | Only READ_MEDIA_VIDEO and READ_EXTERNAL_STORAGE (maxSdk 32) |
| No green / no em dash | PASS | Source scan clean |
| Version references | PASS | 1.0.0 in manifest, Settings header, About |
| Premium honesty | PASS | Coming soon card, no buy button, no ads claim |
| Dummy buttons | PASS | Every visible control wired; GIF omitted |
| Icon fit | PASS | Measured centre, preview checked large/small, light/dark, squircle/circle |
| Empty states | PASS | Home stats, Activity, History, Smart Scan all have honest empty states |
| Error states | PASS (code) | Job errors shown on setup/tool/batch screens, cancel supported |
| Both themes | NOT TESTED on device | Dark and Light palettes implemented; needs phone check |
| Hardware transcode | NOT TESTED | Needs the user's phone: real compress, playback, PASS measurement |
| Platform Pass retry | NOT TESTED on device | Logic unit tested; encoder behaviour varies by phone |
| Smart Scan permission | NOT TESTED on device | Flow implemented with explanation screen |
| Compare sync playback | NOT TESTED on device | Two VideoViews, play/pause/restart |

Nothing here is called perfect. The device test decides.

## Signing

New release keystore outside the project:
`~/workspace/signing-keys/zyro-compress-release.keystore`
(alias `zyrocompress`), credentials in
`~/workspace/signing-keys/zyro-compress-credentials.txt` (chmod 600).
Back both up: losing this key ends the update path for this app.
Passwords are never printed in chat or committed.

## v1.0.1 (versionCode 2): in-app GitHub updater

APK: `dist/Zyro-Compress-v1.0.1.apk` (2,973,034 bytes, SHA-256
9306df5c6934c3467cced1e15a3dc7a1f0074242a4ccdb1e697155c0580dc707).
Same release keystore and certificate as v1.0.0 (verified with
apksigner, v3 scheme), so v1.0.1 installs over v1.0.0 in place.

Updater follows the Zyro Photo & PDF Tools pattern, adapted to
`ZyroPrimeTools/zyro-compress`: raw `update.json` on main first
(no API rate limit), GitHub Releases API fallback only, friendly
busy/rate-limit messages with no raw error codes, host pinning on
metadata and every download redirect hop, 1 MB metadata cap and
download size cap. Launch check (throttled) plus periodic
background job (15 min, network required, persisted) plus manual
Check for updates in Settings. Prompt first: version, size and
changelog lines, download only after the user confirms.
Background download with progress notification, download-once with
SHA-256 reuse, package name, higher versionCode and signing
certificate verified before install, size is a hint only.
INTERNET is used only for updates; tools stay offline and the copy
says so. Settings gained a compact Updates card (current version,
last checked, status, progress, action button, auto-check toggle);
nothing else in the locked design changed.

Tests: `./run-tests.sh` 66/66 (30 Logic + 36 UpdateLogic: feed and
API parsing, host pin, version compare, download-once decision,
progress/format/throttles).

Audit (v1.0.1): PASS unit tests, APK package/version (aapt2:
com.zyro.compress, versionCode 2, versionName 1.0.1), signing v3
same certificate as v1.0.0, zipalign, permissions (media plus
INTERNET/ACCESS_NETWORK_STATE/REQUEST_INSTALL_PACKAGES/
POST_NOTIFICATIONS/RECEIVE_BOOT_COMPLETED for updates only),
no-green/no-em-dash scan, version references (manifest, gradle,
Settings header/About dynamic), premium honesty unchanged, secret
scan of publishable files clean. NOT TESTED on device: update
prompt/download/install flow, notification permission, background
job, both themes with the new Updates card, plus all v1.0.0
device items above.

GitHub publish: repo `ZyroPrimeTools/zyro-compress` does not exist
yet (checked 2026-12-29). The GitHub connector integration cannot
create it (403 Resource not accessible by integration) and has no
release/asset/topics tools, so repo creation, release v1.0.1 with
the APK asset, poster upload and topics go through the browser,
as with Zyro Photo releases. Prepared: pro README (poster
`branding/zyro-compress-design-board.jpg`, direct download button
to the v1.0.1 release asset, Platform Pass pitch, feature list,
install steps, privacy, search keywords, Developer Z.A.K. once),
`update.json` pointing at the v1.0.1 asset with exact size,
`RELEASE_NOTES_v1.0.1.md`, `PRIVACY.md`, and a 31-file text
snapshot manifest at `~/workspace/zyro-compress.paths` for
push-files once the repo exists and the GitHub App can access it.
Order: create repo, upload release asset first, then push files
including update.json, then verify live repo/README/poster/
download/raw update.json.

## GitHub publish (2026-12-29)
- Repo: https://github.com/ZyroPrimeTools/zyro-compress (public, topics set, poster at branding/zyro-compress-design-board.jpg, head 6e9369edec53cb014a51b2929eabe13d5d597bf0)
- Release: https://github.com/ZyroPrimeTools/zyro-compress/releases/tag/v1.0.1 (Latest, APK asset Zyro-Compress-v1.0.1.apk listed 2.84 MB, release page live-verified)
- Source batch push BLOCKED: `github push-files` failed with `403 Resource not accessible by integration` on git/trees. The Muse GitHub App installation does not yet include the new zyro-compress repository. Fix: org admin adds zyro-compress to the Muse GitHub App installation repository selection, then re-run the same push-files command with ~/workspace/zyro-compress.paths (31 files, manifest checked clean: README.md, update.json, PRIVACY.md, source, tests; no secrets/keystore/binary/deps).
- Until that push lands: repo README is still the generated one-liner (poster/download button NOT live yet) and raw feed https://raw.githubusercontent.com/ZyroPrimeTools/zyro-compress/main/update.json returns 404, so in-app update check will use the Releases API fallback. After push, verify README render, download button and raw feed (versionCode 2, tag v1.0.1, apkSize 2973034).
