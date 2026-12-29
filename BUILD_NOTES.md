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

## Publish complete (2026-12-29)
- User selected zyro-compress in the Muse GitHub App; source push then succeeded in one batch (31 files, commit c1e9acdf).
- Live verified: raw update.json (versionCode 2, v1.0.1, correct APK URL/size) and raw README (poster, direct download button, feature list).
- Repo https://github.com/ZyroPrimeTools/zyro-compress · Release https://github.com/ZyroPrimeTools/zyro-compress/releases/tag/v1.0.1

## v1.1.0 (versionCode 3): design board rework

User checked v1.0.1 on his phone and said the design was not like the
approved design board image, and pointed at reference app sizes
(Compressor 67.83 MB, Compress Video 36.07 MB vs ours 2.9 MB). Size was
not inflated artificially; the real gaps were design fidelity and tool
depth, and those were fixed.

Design fidelity changes, exact board target:
- Splash: bigger glowing Logo A with elevation, white ZYRO Compress,
  letterspaced violet VIDEO COMPRESSOR, gradient line, tagline
  "Compress. Share. Anywhere.", bottom wave glow.
- Home: logo + name header with glass bell (Activity, job dot), board
  space-saved glass card with View pill, FEATURED Platform Pass hero
  with custom gradient, sweeping play ribbon, ghost play triangle and
  arrow circle, Tools section first with big glass tiles
  (Compress/Trim/Convert/History) and See all, then Compress and
  Video Tools sections, Recent, footer.
- Floating glass tab bar exactly Home / Compress / Files / Settings,
  selected tab translucent gradient with hairline border. Compress tab
  is a hub with every compress mode and tool. Files is History.
- Setup: big thumbnail card with play overlay (tap plays inline),
  duration badge, filename, size/resolution/duration meta, logo mark;
  Select platform 3-column chip grid with glyph, name and size;
  Exact MB, saved preset and All presets chips; Quality row with
  High/Balanced/Smallest; Estimated result card with outline PASS
  badge; big gradient "Compress Video →" button; small note under it.
- Own gradient line-icon set drawn on canvas (compress, trim scissors,
  convert arrows, history clock, home, files, sliders, bell, scan,
  batch, custom, resize, audio, gif, speed gauge, compare, search,
  share, trash, check, spark, star, info and more). No system glyphs
  in the UI. Glass cards now have gradient fill, hairline border,
  elevation and ripple. Chips are rounded rectangles like the board.
  PASS badge is the board outline style. Light theme kept premium.

Tools, all wired:
- Platform Pass all presets + Exact MB + saved target preset, estimate,
  measured PASS, auto retry. Quick Compress now respects the target
  ratio setting. Custom Size exact MB. Smart Scan. Batch queue.
- Trim: film strip of real frames with selected range highlight and
  range bar, start/end sliders, live clip length.
- Resize, Convert H.264/H.265, Speed, Extract Audio M4A.
- To GIF genuinely implemented: MediaMetadataRetriever frames plus
  GifEncoder (median-cut 256 colour palette, LZW, GIF89a loop),
  start/duration/fps/width options, saved to Pictures/ZyroCompress.
- Compare sync play/pause/restart plus Swap. History filters
  All/Today/This Week/Compressed/Tools/PASS, date groups, newest
  first, share/open/delete, GIF mime. Activity live progress/cancel.
  Recent and real stats from history.

Settings, Compressor level, every setting has a real effect:
- Settings home with search (multi-word match), app card with version,
  section rows with icon tiles: General, Presets, Video, Audio,
  Appearance, Updates, Premium, About.
- General: auto-save (off means result screen manual Save, nothing
  enters gallery before), save location, size units, display options
  (show bitrate, space saved on Home, preset tabs in setup), filename
  builder with tap-to-add/remove ordered chips for prefix, original
  name, compressed, suffix, date, time, random, resolution, framerate,
  video/audio bitrate, encoding, audio status, preset, prefix/suffix
  fields and live preview. Used by setup, tools, batch and GIF names.
- Presets: quality High/Medium/Low editable (name, height, fps, size
  percent, audio) used by the setup Quality presets tab; target size
  presets editable/add/delete (GitHub 10 MB through X Premium 8 GB
  defaults), used in setup; per-section resets.
- Video: codec, resolution, framerate, target size ratio slider.
  Audio: bitrate chips, mute default, volume slider with a real PCM
  gain AudioProcessor in the engine. Appearance theme/haptics.
  Updates card unchanged. Premium compact and honest. About with
  gradient Developer: Z.A.K., share, reset.

Tests: 97/97 (30 Logic + 36 UpdateLogic + 31 ReworkTest: presets,
filename builder, GIF planning, GIF encoder header/trailer/loop/LZW,
settings search, units).

Audit (v1.1.0): PASS unit tests, APK package/version (aapt2
com.zyro.compress, versionCode 3, versionName 1.1.0), signing v3 same
certificate as v1.0.1 (SHA-256 digest identical, verified with
apksigner), zipalign, permissions unchanged, no-green scan clean
(only Color.green() channel call), no em/en dash in source, version
references, premium honesty, dummy buttons none (GIF real).
NOT TESTED on device: design fidelity on the user's phone, hardware
transcode/playback, GIF frame extraction quality and speed, trim
strip rendering, volume gain audibility, both themes, update prompt
from installed v1.0.1 to v1.1.0. Nothing is called perfect.

Publish order for v1.1.0: GitHub Release v1.1.0 with APK asset first
(browser route, connector has no release creation), then push
README.md + update.json + source in one batch, then verify live
README, download URL and raw update.json. Until the release exists,
update.json must not be pushed, or installed v1.0.1 would be offered
a download that 404s.

## v1.1.0 published (2026-12-29)
- Release v1.1.0 Latest with APK asset 2.87 MB: https://github.com/ZyroPrimeTools/zyro-compress/releases/tag/v1.1.0
- README + update.json pushed (commit c4faf7a); feed verified via GitHub API: versionCode 3, apkSize 3005802, correct APK URL. Raw CDN may lag a few minutes; app also has Releases API fallback.
- Installed v1.0.1 should now receive the in-app update prompt; user device verdict pending.

## v1.1.1 (versionCode 4): user screenshot fixes

User tested v1.1.0 and marked UI issues on 7 screenshots. Design was
approved overall; only fixes were made, approved parts untouched.

- System Back now goes one level back inside the app from every
  screen (tabs, setup, tools, scan, batch, result, compare, Settings
  sub-screens). Only Home closes the app. Logic.backRoute is unit
  tested. In-app back button redesigned: 44dp glass circle, gradient
  hairline ring, clean chevron icon, ripple, same everywhere.
- Chip clipping fixed at the root: horizontal chip scrollers removed.
  New Ui.FlowLayout wraps chips to the next row (audio, filename
  builder chosen/available, history filters, save location, batch,
  tool options). Theme/Quality/Units/Codec groups are equal width
  segmented rows. Chips slimmed to 36dp, tonal buttons 42dp.
- Left-edge clipping and header subtitle overlap fixed (full-width
  scroll child, no fill-viewport stretch, ellipsized header text).
  Bottom padding raised so the last row scrolls fully into view.
  Appearance gained a live preview card instead of empty space.
- Platform brand icons: Ui.PlatformIconView draws recognizable
  vector glyphs for WhatsApp, Discord, Email, TikTok, YT Shorts, X,
  Instagram, Telegram, Facebook, Messenger, GitHub, BlueSky, Reels,
  Stories and Premium, in brand colors with no green. Used in the
  platform grid and target preset rows.
- Platform Pass estimate honesty: Logic.targetPlan. Quality caps
  resolution/audio and can never blow the target. Audio is lowered
  step by step (down to mute) so feasible targets estimate inside
  the limit with a PASS badge and a clear note. Impossible targets
  (screenshot case: 3:52:24 video to WhatsApp 16 MB) now show
  TOO LONG, the smallest possible estimate (about 133 MB, not the
  old 293 MB), a plain English explanation, a Trim first button,
  and Compress to smallest possible at 360p, 24fps, muted.
- Roman Urdu removed from the whole UI (tile subtitle, preset
  toasts, share text, result headline). Source scan clean.
- Smoothness: 180ms screen fade/rise, settings search keeps focus
  and cursor while typing, action rows share width evenly, update
  button full width so its label never clips.

Tests: 148/148 (30 Logic + 36 UpdateLogic + 31 ReworkTest + 51
FixTest: back routes, chip wrap rows, platform icon keys, target
plan feasible/audio-lowered/impossible/muted/big-limit).
APK dist/Zyro-Compress-v1.1.1.apk 3013994 bytes, versionCode 4,
signing certificate identical to v1.1.0 (apksigner verified),
zipalign OK, permissions unchanged, no green, no em/en dash.
NOT TESTED on device: back behaviour on the user's phone, chip
wrapping at his exact width, platform icon look, estimate flow,
both themes, update prompt from v1.1.0. Nothing is called perfect.

Publish order: GitHub Release v1.1.1 with APK asset first (browser),
then push README.md + update.json (prepared locally, exact size
3013994), then verify live README, download URL and raw update.json.
Source without README/update.json was pushed before the release so
installed v1.1.0 never sees a 404 update.

## v1.2.0 (versionCode 5): premium polish from user device notes

User checked v1.1.1, noted 11 issues (NEXT_UPDATE_NOTES.md), then
asked for the fix build plus anything he missed, at a five-brand
team standard. All 11 notes plus self-found audit fixes shipped.

- Blink root cause: every tap rebuilt the whole screen on a brand
  new backdrop with content fading in from alpha 0. Now one
  persistent backdrop lives for the session, navigation crossfades
  with rise/slide above it, and in-place refreshes (save location,
  filename builder, every chip, filter, slider, theme) crossfade
  over the old state with scroll position preserved. No black
  blink, no jump to top, anywhere.
- Motion system: 250ms navigation, back direction slide, staggered
  card entry, theme backdrop colour crossfade, animated toggle
  knob, animated job progress, PASS result logo celebration,
  press scale on every tappable surface, sheet dialog entry.
  Reduce motion setting in Appearance, plus the system animator
  scale is respected.
- Press effect: ripple masked to the exact rounded shape of each
  card, row, chip, tile, tab and button, foreground ripple on
  custom-drawn surfaces (hero, back button). Hold never grows a
  big circle across the card.
- Haptics: CONTEXT_CLICK for main actions, CLOCK_TICK for
  selections, 160ms dedupe so one action can never double buzz,
  system Back adds no app haptic (the system already answers),
  toggle ticks after the change so switching haptics off is
  silent. Settings toggle respected everywhere.
- Platform Pass hero: social platform icons (WhatsApp, Discord,
  TikTok, YT Shorts, X, Instagram, Telegram) inside the card,
  each tap preselects that platform in setup. Email is not social
  and stays out of the hero. Home and Compress heroes are mirrored
  variants with different subtitles, no repeated WhatsApp card.
  Icon size adapts to narrow screens.
- Home footer line removed. Files header clean, job summary moved
  into a premium card below the filters with total saved and a
  Newest first pill. Filter chips wrap, verified in code.
- Roman Urdu: the three tile subtitles the previous scan missed
  are English now. Verified with a word-boundary scan over every
  string literal in the app: zero hits.
- About card compacted, Privacy Policy card added with a full
  professional in-app policy (on-device processing, no upload,
  internet only for GitHub updates, permission reasons, data
  location, deletion, honest ads/Premium state, children and
  third parties, policy changes). PRIVACY.md updated to match.
  allowBackup turned off so settings/history stay on the phone.
- Appearance: live preview with logo, chips, PASS badge and tab
  pill, Reduce motion toggle, light theme logo saturated with
  elevation, PASS badge contrast fixed for light theme.

Self-found audit fixes (not in the user notes): settings search
filters in place without resetting keyboard, cursor or scroll;
filename preview updates while typing prefix/suffix and duplicate
tokens are refused with a message; slider labels move live during
drag (ratio, volume, trim, GIF start); Compare play/pause/restart
act in place instead of recreating both players; saved preset chip
opens a real chooser instead of only the first preset; Batch
offers all 8 platforms and applies the height cap and correct
audio values in platform mode; destructive actions ask first
(clear history, delete file, delete preset, reset settings and
sections) with delete shown in pink; notification permission is
asked when an update download starts, not cold on first launch;
Recent is a horizontal rail again; Activity scrolls; duplicate
header subtitles removed; Updates and Premium screens gained
useful honest content instead of empty space; Resize refuses
upscale on already-small videos; target preset size capped;
Smart Scan permission denial explains itself; history guards
empty file URIs; accessibility labels and selected states on
tabs, chips, toggles, bell, hero icons and rows; toast length
matches message length; splash is shorter and cannot reopen the
app after the user leaves.

Tests: 165/165 (30 Logic + 36 UpdateLogic + 31 ReworkTest + 51
FixTest + 17 PolishTest: social platform list, hero preselect,
haptic dedupe window, motion duration bounds).
APK dist/Zyro-Compress-v1.2.0.apk 3026282 bytes, versionCode 5,
SHA-256 c7d411bc4f2a79c5f4ddea0cbb28c2c1dbfc807ad1e1863f681c085c8962a25a,
signing certificate identical to v1.1.1 (apksigner verified),
zipalign OK, permissions unchanged, no green-dominant colour in
source, no em/en dash, Roman Urdu literal scan zero hits,
premium honesty unchanged (no ads, no purchase button).
NOT TESTED on device: motion feel, haptic feel, ripple look,
hero icon taps, theme crossfade, privacy screen, both themes,
update prompt from v1.1.1, plus earlier hardware items. Nothing
is called perfect, the device verdict is the user's.

Publish order: GitHub Release v1.2.0 with APK asset first
(browser), then push README.md + update.json (parent prepares
feed with exact size 3026282, versionCode 5), then verify live
README, download URL and raw update.json. Source without
README/update.json is pushed before the release so installed
v1.1.1 never sees a 404 update.

## v1.2.1 (versionCode 6): ghosting + compress fail urgent fix

User sent two screen recordings of v1.2.0. Frames confirmed severe
animation ghosting (translucent old screens stacked over new ones,
duplicate cards/text/tab bars on rapid tab changes) and Quick
Compress failing with "Video frame processing error" on a portrait
screen recording (40.3 MB, 0:56, labelled 4K).

- Ghosting root cause: setScreen crossfaded the new screen over the
  old and removed the old in the animation end action. A rapid
  second swap cancelled that action, leaving the old screen alive
  and translucent forever; stagger also left cards at alpha 0.
  Fix: old screen removed synchronously before the new one is
  added (root.removeAllViews, exactly one content screen), refresh
  swaps instantly in place with scroll preserved, navigation
  animates only the new screen over the backdrop for 190ms with a
  generation guard, stagger removed, Reduce motion instant.
- Compress fail root cause: resolution caps limited height only,
  so a portrait 1080x2400 recording at Balanced 1080p became a
  narrow 486x1080 frame some encoders reject, and it was labelled
  4K. Fix: caps limit the short side (1080x2400 is 1080p, kept
  untouched at a 1080 cap), exact even encoder size via
  Presentation.createForWidthAndHeight in setup, tools and batch.
- Automatic encoder fallback in executeJob: chosen settings, then
  H.264 with original frame rate and untouched audio, then 1080 /
  720 / 480 / 360p caps, deduplicated, status shown per retry,
  result note names the step that worked. Over-limit size retry
  writes to a separate file and keeps the first finished file if
  the retry fails.
- Export errors mapped by Media3 error code to plain English with
  a next step; raw messages and codes never shown.
- Picker: persistable read access requested where offered,
  metadata read off the main thread (long videos), stale job error
  cleared on pick. Activity progress rebuilds only on change.
- System toast replaced with an in-app pill above the tab bar,
  one at a time, generation-removed. Hero social icons bigger
  (24dp in up to 44dp circles), background triangle smaller and
  softer. Press scale cancels any running scale animator first.

Tests: 199/199 (165 previous + 34 Fix121Test: screen motion
policy, portrait encode size and labels, even dimensions, no
upscale, fallback chain order/dedupe/audio, error mapping).
APK dist/Zyro-Compress-v1.2.1.apk 3026282 bytes, versionCode 6,
SHA-256 b2131d23fb5755ae3705b1bc20899124ebc744f069a03eeff2ea92ec637977ec,
signing certificate identical to v1.2.0 (apksigner verified),
zipalign OK, permissions unchanged, no em/en dash, no green.
NOT TESTED on device: rapid tab switching feel, the user's exact
recording compressing end to end, fallback steps on his encoder,
toast pill position, both themes, update prompt from v1.2.0.
Nothing is called perfect, the device verdict is the user's.

Publish order: GitHub Release v1.2.1 with APK asset first
(browser), then push README.md + update.json (parent prepares
feed with exact size 3026282, versionCode 6), then verify live
README, download URL and raw update.json. Source without
README/update.json is pushed before the release so installed
v1.2.0 never sees a 404 update.

## v1.3.0 (versionCode 7): better than reference, foundation first

Approved plan UPDATE_PLAN_v1.3.md including revision (better, not
copy) and advanced developer review (foundation before features).
User screenshots: transparent reset sheet with text overlap,
Appearance preview tab labels clipped with empty space.

Phase 0 foundation: design tokens in Ui (radius, spacing, touch),
opaque sheetSurface with dimmed backdrop (Logic.SHEET_ALPHA 255,
SHEET_DIM 0.62), shared PlayerView component (play/pause, seek,
10s skip, time, fullscreen, releases on detach), nav guard and
estimate/guard logic unit tested, existing one-screen navigation,
job engine, fallback chain and error mapping kept and reused.
Phase 1 setup: real preview player hero, smart detection card with
one-tap Smart Best, Trim first entry, live estimate with percent
smaller, Quality Guard warnings, aspect ratio Original/16:9/9:16/
1:1/4:5 via Media3 Presentation LAYOUT_SCALE_TO_FIT_WITH_CROP with
exact even dimensions, advanced bitrate Auto/1/2/4/8 Mbps,
metadata stripped honesty row, sticky Compress action bar on an
opaque surface outside the scroll, Platform Pass measured PASS kept.
Phase 2 tools: same player hero in Trim, Resize, Convert, Extract
Audio, To GIF, Speed; honest formats only (H.264/H.265 MP4, AAC M4A,
real GIF). Compare keeps synced players and swap.
Phase 3: Batch summary card (count, total, estimated output),
result Send Ready report (measured size, percent smaller, PASS,
metadata stripped) and before/after blend slider.
Phase 4: Appearance preview labels centred and aligned, design
system card fills the empty space, sheets opaque everywhere.

Engine proof decisions: aspect crop proven by Media3 Presentation
API in deps. Strip metadata has no keep-original API in
Transformer; output is written fresh and metadata is never copied,
so instead of a fake toggle the UI states Metadata stripped as a
privacy fact. Convert/Extract formats limited to what the engine
truly writes, no invented format grid.

Tests: 230/230 (199 previous + 31 V130Test: sheet policy, nav
guard, smaller percent, aspect sizes, Smart Best, Quality Guard,
player time/seek).
APK dist/Zyro-Compress-v1.3.0.apk 3034474 bytes, versionCode 7,
SHA-256 853124d8b2215ab171e688bcfa3d80bb3a52afc8174a4d7233e7766f8d20538e,
signing certificate identical to v1.2.1 (apksigner verified),
zipalign OK, permissions unchanged, no em/en dash, Roman Urdu
scan clean, premium honesty unchanged.
NOT TESTED on device: player feel and fullscreen, Smart Best on
the user's recording, aspect crop output, sticky bar, sheet look,
both themes, update prompt from v1.2.1, rapid taps. Nothing is
called perfect, the device verdict is the user's.

Publish order: GitHub Release v1.3.0 with APK asset first
(browser), then push README.md + update.json (parent prepares
feed with exact size 3034474, versionCode 7), then verify live
README, download URL and raw update.json. Source without
README/update.json is pushed before the release so installed
v1.2.1 never sees a 404 update.

## v1.3.1 (versionCode 8): ghost/blink advanced fix, one issue only

User 2026-12-29 05:33 PKT: first fix the blink and ghost type
screen on tap, double tap and hold, everywhere in the app, then
move to other issues. Online research first (Android
ViewPropertyAnimator reference, RippleDrawable reference, double
tap guard practice), then full code audit.

Research applied: a cancelled ViewPropertyAnimator never runs its
end action and leaves partial alpha/scale behind, so content alpha
is never animated; ripple needs a mask layer or it draws outside
bounds, and wrapping a ripple in a ripple doubles the hold glow;
double tap protection is scoped per one-shot action with a
monotonic clock, while tab switching is guarded by state, not a
timer, so legitimate fast switching still works.

Root causes found and fixed:
- Navigation, sheet and message pill faded alpha 0 to 1 over the
  glowing backdrop: translucent double screen on every tap, worse
  on rapid taps restarting the fade. Now translation only at full
  opacity (Logic.CONTENT_ALPHA), cancel/end listeners reset the
  resting transform, old tree resetTree before synchronous removal.
- Press scale 0.975 on every surface: holding a large card shrank
  and blurred its text and revealed backdrop at the edges. Now
  size-aware (Logic.pressScaleFor): small controls 0.985, large
  surfaces no scale, ripple only; up/cancel/drag-out/detach all
  restore scale 1. Ripple double-wrap guarded.
- Double tap: same-tab tap rebuilt the screen, back could run
  twice, picker/dialog/job could open twice. State guard on tabs,
  pickerOpen/sheetOpen flags, jobRunning guard, 450ms monotonic
  debounce on back, 300ms on player toggle, fullscreen guard.
- Setup/tool option chips rebuilt the screen and recreated
  VideoView: black flash and playback restart per tap. Live
  PlayerView is now reused across rebuilds of the same video
  (reuseDetach), released on real navigation away.
- Scroll restore was posted after first draw: one frame at top,
  then jump. Now restored in OnPreDraw before first frame.
- Activity rebuilt whole screen per progress percent, and
  setScreen nulled the job card listener. Pending listener is
  promoted by setScreen, card paints in place, rebuild only when
  running flips. Progress bar animator cancels its predecessor.
- Thumbnails reloaded async per rebuild: placeholder flash. Now
  LruCache, cached thumbnails set synchronously.
- Theme: backdrop blended 220ms behind instantly rebuilt cards,
  half-dark half-light. Backdrop and content now switch same
  frame; backdrop animator end pins blend to 1.
- Result logo and splash could rest at partial alpha; logo is
  scale-only with reset, splash reduced-motion starts opaque and
  final alphas pinned before Home.

Tests: 257/257 (230 previous + 27 GhostTest: opaque policy, nav
travel bounds, press scale bounds, debounce windows, toggle guard).
APK dist/Zyro-Compress-v1.3.1.apk 3038570 bytes, versionCode 8,
SHA-256 f0267f22a4764c58de1ea14d89edc5b878860731ba1d7ae44a7284b342df1032,
signing certificate identical to v1.3.0 (apksigner verified),
zipalign OK, permissions unchanged, no em/en dash, no green.
NOT TESTED on device: tap/double-tap/hold feel everywhere, player
reuse across chips, rapid tabs, sheet look, both themes, update
prompt from v1.3.0. Nothing is called perfect, device verdict is
the user's.

Publish order: GitHub Release v1.3.1 with APK asset first
(browser), then push README.md + update.json (parent prepares
feed with exact size 3038570, versionCode 8), then verify live
README, download URL and raw update.json. Source without
README/update.json is pushed before the release so installed
v1.3.0 never sees a 404 update.

## v1.3.2 (versionCode 9): slim Files header + update prompt reliability

User screenshot Files screen: filter chips, big "0 finished jobs"
card below, half screen empty, and the v1.3.1 update prompt never
arrived although the raw feed was live. Two fixes only.

Research: Material 3 list pattern (filter chips directly under the
header, summary as supporting facts, empty state compact with one
action); Android HttpResponseCache guidance (force network response
with Cache-Control no-cache) plus CDN stale feed behaviour.

- Files header is one block: filters left, finished-jobs summary in
  a slim frame beside them in the space the second chip row leaves
  empty, frame height exactly the two chip rows (Logic policy,
  84dp), top and bottom aligned. Saved space and Newest first pill
  inside the frame. Narrow screens under 340dp stack the same slim
  frame under the chips. Empty state is a compact card right under
  the header with icon, one line and a Compress a video button;
  filter-empty wording differs from history-empty.
- Update prompt root causes: launch check throttled 15 minutes
  (last check also saved on failure), and the raw feed fetch had
  no cache bypass, so CDN/client layers could serve it stale.
  Fix: launch check fresh on every app open when auto check is on,
  manual check always fresh, metadata fetch uses cache busting
  query (UpdateLogic.freshUrl), Cache-Control no-cache, Pragma
  no-cache and setUseCaches(false) for both raw feed and API
  fallback. A pending newer release from the background job
  prompts immediately on launch, then the fresh check still runs.
  Prompt guard now actually returns when already prompted this
  session; explicit Settings taps force reopen. Background
  periodic job unchanged.

Tests: 274/274 (257 previous + 17 FilesUpdateTest: header height
alignment, side-by-side boundary, empty compactness, fresh URL,
launch check policy).
APK dist/Zyro-Compress-v1.3.2.apk 3038570 bytes, versionCode 9,
SHA-256 9620e3cc6144dc56d40a612a4c934d7700bd37c13e0ec9afd79301a30ee4a591,
signing certificate identical to v1.3.1 (apksigner verified),
zipalign OK, permissions unchanged, no em/en dash, no green.
NOT TESTED on device: Files header look dark/light, empty state,
update prompt from v1.3.1 on the user's phone. Nothing is called
perfect, device verdict is the user's.

Publish order: GitHub Release v1.3.2 with APK asset first
(browser), then push README.md + update.json (parent prepares
feed with exact size 3038570, versionCode 9), then verify live
README, download URL and raw update.json. Source without
README/update.json is pushed before the release so installed
v1.3.1 never sees a 404 update.

## v1.3.3 (versionCode 10): smooth premium update system

User: new release ka proper notification app ke andar aana chahiye,
smooth update, update related jo bhi ho smooth premium ho, kahin
koi error nahi aana chahiye. Mazeed hidayat: online se bhi dekho,
jahan bhi ho dekho, best nikalo aur apply karo.

Research, best taken from each:
- Android official in-app updates guidance (developer.android.com):
  flexible flow is the default, consent first, background download
  while the user keeps working, monitor state, then notify and ask
  once to install. Applied as banner, sheet consent, background
  download, ready banner/notification, install on tap.
- Material banner guidance (material.io): one banner at a time,
  persistent non-modal, requires user action to dismiss, up to two
  text buttons with dismissive left and confirming right, dismissal
  remembered per banner. Applied exactly: Later left, Update right,
  Later stored per versionCode, newer release shows again.
- Android 13+ notification permission guidance: ask in context when
  the user understands the benefit, never cold at launch, app keeps
  working if denied. Applied: permission asked when Download is
  tapped, in-app banner carries everything if denied.
- Android long-running download guidance: ongoing notification with
  progress and a cancel action. Applied: single notification morphs
  available, downloading with percent/MB/speed and Cancel action,
  ready with Install, failed with Retry. Cancel/Later actions go to
  a non-exported receiver, no app opening needed.
- HTTP Range resume practice: keep partial, send Range bytes=N-,
  append only on 206, restart cleanly on 200, drop partial on 416,
  verify the stitched file before install. Applied, plus storage
  check before download and friendly failure mapping (no internet,
  timeout, busy, not ready, storage, corrupt, cancelled) with no
  raw codes ever shown.
- Core app quality: notifications relevant, correct channel, timeout
  on stalled progress, state restored on return. Applied: App
  updates channel, 30 minute timeout on progress, banner survives
  screen changes, partial survives app close and Retry resumes.

Built: in-app premium banner (available/downloading/ready/failed/
updated) updated in place, opaque sheet with dimmed backdrop and
sheetOpen guard, Later remembered per version, system notification
with Update/Later, download cancel in banner, Settings and
notification, Range resume, download-once reuse, package/version/
signing verify, corrupt file removed, install double-tap guard,
"Updated to vX" once after install, Settings card shows current,
last checked, available version, progress and state action label.
No alpha animation anywhere in the new UI, v1.3.1 ghost rules kept.

Tests: 311/311 (274 previous + 37 Update133Test: banner/Later,
just-updated, short notes, friendly failures, HTTP mapping, resume
contract, storage guard, action labels).
APK dist/Zyro-Compress-v1.3.3.apk 3042666 bytes, versionCode 10,
SHA-256 2af7129354ce97f50b11829f4b2f6765b1fc2731920820ac53f8aee5d81a4775,
signing certificate identical to v1.3.2 (apksigner digest compared),
zipalign OK, permissions unchanged, no em/en dash in update code.
NOT TESTED on device: banner look dark/light, notification actions,
cancel/resume on the user's network, permission flow, install and
updated message, update prompt from v1.3.2. Nothing is called
perfect, device verdict is the user's.

Publish order: GitHub Release v1.3.3 with APK asset first (browser),
then push README.md + update.json (parent prepares feed with exact
size 3042666, versionCode 10), then verify live README, download URL
and raw update.json. Source without README/update.json is pushed
before the release so installed v1.3.2 never sees a 404 update.

## v1.3.4 (versionCode 11): Files redesign + compress actually works

User screenshot Files: summary text ellipsised ("0 finished...",
"Saved..."), PASS orphaned on a third chip row, oversized empty
card. Then critical: Quick Compress on 114247.mp4, 27.4 MiB,
1080x2340, 1:36, player black, "encoder rejected those settings"
in every mode.

Research: Material 3 filter chips and empty state guidance;
Media3 issue 2751 documents exactly 1080x2340 failing because the
decoder rejects the source size and rate combination, before
encoding, so output-size fallback and encoder fallback cannot
help. Media3 surfaces only "Video frame processing error" on top
of the cause chain, which hid the decoder rejection behind an
encoder message. Some Qualcomm encoders also reject Media3's
unbounded operating rate.

Root causes in our code:
- Fallback chain only changed codec and output size. Every retry
  kept the same bitrate, audio, crop, speed and hardware decoder,
  so a decoder-rejected source failed every attempt identically.
- No bitrate floor for resolution, no operating rate cap.
- Error mapping read only the top Media3 message.
- PlayerView had no poster, so preview was a black box before
  play and stayed black when the decoder could not read the file.
- Files summary squeezed beside chips ellipsised its text; flow
  chips left PASS orphaned; empty card oversized.

Fixes:
- Files: full-width slim summary strip (count, saved, Newest
  first, Clear all when history exists), equal 3x2 filter grid,
  auto-size text with tested floors, never ellipsised, compact
  horizontal empty card. Layout policy in Logic, measured in
  Files134Test at 320/360/412dp.
- Fallback chain: chosen, H.264, H.264 720p software decoder and
  encoder with HDR forced to SDR, same with mute and effects
  cleared, then 480p and 360p safest. Audio jobs get software
  decoder retry. Each step status shown, final failure states
  tries count and real stage.
- Engine: software decoder selector via DefaultDecoderFactory
  with decoder fallback, software encoder selector, Composition
  HDR mode, muxer delay timeout removed, video bitrate clamped
  to resolution floor and pixel ceiling, audio clamped 64-192k,
  operating rate capped at 30 non-realtime, flattened cause
  chain classified decoder/encoder/audio/muxer.
- Player: poster thumbnail until first rendered frame, seek to
  first frame on prepare, error keeps poster with plain message,
  no system error dialog.

Tests: 385/385 current suite (Files134Test 21, Compress134Test 48
new; Fix121Test expectations updated for the deeper chain).
APK dist/Zyro-Compress-v1.3.4.apk 3046762 bytes, versionCode 11,
SHA-256 4ab4f8cfe2491ff1cd03051844deb1cbae946b56b282823b7ca6c5884870b4c5,
signing certificate identical to v1.3.3 (apksigner digest
compared), zipalign OK, permissions unchanged, no em/en dash,
no green, Roman Urdu scan clean.
NOT TESTED on device: the user's exact 1080x2340 video end to
end, software codec speed, player poster, Files look dark/light,
update prompt from v1.3.3. Nothing is called perfect, device
verdict is the user's. If the software decoder also rejects the
source on his phone, the honest next step is a bundled software
engine, which is a size and licensing decision for the user.

Publish order: GitHub Release v1.3.4 with APK asset first
(browser), then push README.md + update.json (parent prepares
feed with exact size 3046762, versionCode 11), then verify live
README, download URL and raw update.json. Source without
README/update.json is pushed before the release so installed
v1.3.3 never sees a 404 update.

## v1.3.5 (versionCode 12): update feed freshness, both sources win

Evidence: repo update.json was v1.3.4 but raw.githubusercontent CDN
kept serving v1.3.3 even with cache busting query, so no update
banner and user stayed on old Files screen. Root cause in code:
fetchRelease stopped at a usable raw 200 and only used the Releases
API on failure, so a stale success was never detected.

Research: raw CDN caches aggressively (max-age=300 class behaviour)
and query busting is not guaranteed through every layer; GitHub
unauthenticated API is 60 requests/hour/IP, conditional ETag
requests save bandwidth, 403/429 carry X-RateLimit-Reset to back
off until.

Fix, updater feed logic only: both sources read every check,
UpdateLogic.pickNewer higher versionCode wins, unusable never beats
usable, tie keeps raw (concise notes, exact size). API answer ETag
cached in prefs and still competes during rate backoff; quota low
(remaining <= 2) or 403/429 stores reset and holds API queries
until then. One source failing never hides the other; both failing
reports one friendly error. Banner/notification flow, RUNNING and
UI prompt guards unchanged, no double prompt. app/build.gradle
version refs synced to 12 / 1.3.5.

Tests: 408/408 (385 previous + 23 Feed135Test: stale raw vs fresh
API incident shape, order, tie, nulls, unusable high code, cached
API during backoff, rate reset/quota policy, parsed end to end).
APK dist/Zyro-Compress-v1.3.5.apk 3046762 bytes, versionCode 12,
SHA-256 70845acb2fb00ea6cffdf4b1baa43a14a73664dd4037ed183660d291a4b18705,
signing certificate identical to v1.3.4 (apksigner digest compared),
zipalign OK, permissions unchanged, no em/en dash in changed files.
NOT TESTED on device: banner arrival from v1.3.3/v1.3.4 on the
user's phone, API ETag/304 and rate backoff on his network.
Nothing is called perfect, device verdict is the user's. Note the
installed old build still has the old feed logic, so this one
update may need the direct APK or Settings check; from v1.3.5 on,
stale feed cannot hide a release.

Publish order: GitHub Release v1.3.5 with APK asset first
(browser), then push README.md + update.json (parent prepares
feed with exact size 3046762, versionCode 12), then verify live
README, download URL and feed. Source without README/update.json
is pushed before the release so installed builds never see a 404
update.

## v1.3.6 (versionCode 13): back, toggles, equal buttons, player icons

User screenshots: Clear history sheet with small Cancel, Trim player
with Play text and teal seek thumb, Updates Auto check toggle full
gradient with knob left. Direction: back must not full-exit, compare
against top online coding practice, toggles readable on/off
everywhere, dialog pairs same size everywhere premium.

Research: Material 3 switch (52x32 track, 24 knob, on accent knob
right, off surface-variant knob left, state by position and colour,
optional check/cross in handle), Material stacked dialog actions
(confirming first, dismissive below, full width buttons), Android
back guidance (one handler per visible screen, dialogs and
fullscreen own back first, tabs to start destination, only root
exits).

Root causes: setup/tool/scan/batch/compare/result back all went
straight Home; toggle was pill plus knob child and setScreen
resetTree zeroed knob translation, leaving gradient track with knob
left; sheet Cancel/Later was wrap-content tonal beside full-width
54dp primary; player controls were text with default teal SeekBar.

Fixes: backRoute one level (Setup/Tool/Scan/Batch/Compare to
Compress, Result to Files, SettingsSub to Settings, tabs to Home,
Home exits), in-app back headers match; Ui.ToggleView drawn in one
view (gradient+check right on, muted+cross left off) immune to
reset; Ui.tonalButtonFull 54dp full width for Cancel/Later/job
cancel, banner actions equal weight, compare/result rows equal
height; player play/pause/rewind/forward/fullscreen icons, glass
bar, brand violet/pink seek bars everywhere.

Tests: 432/432 (408 previous + 24 Polish136Test; FixTest back
expectations updated). APK dist/Zyro-Compress-v1.3.6.apk 3046762
bytes, versionCode 13, SHA-256
c754132f7681310f0c4dc0ab4ee3f481aee0744d79b1125a79d45965ef849ed8,
signing certificate identical to v1.3.5, zipalign OK, permissions
unchanged, no em/en dash in changed files, no green/teal control.
NOT TESTED on device: back feel every screen, toggle look
dark/light, sheet button look, player icons, update banner from
v1.3.5. Nothing called perfect, device verdict is the user's.

Publish order: GitHub Release v1.3.6 with APK asset first (browser),
then push README.md + update.json (parent prepares feed exact size
3046762, versionCode 13), verify live. Source without
README/update.json pushed before release so installed builds never
see a 404 update.

## v1.4.0 (versionCode 14): top-level full audit and fix

User: every option/feature checked one by one against online top
best code/settings/premium lists, mismatch fixed to top level.
Research subagents: Android/Material 3 standards and Media3/top
compressor patterns. Full table in TOP_AUDIT_v1.4.md.

Already top, kept untouched: Home, Platform Pass measured PASS,
Quick, Custom, Smart Scan, Trim, Resize, Convert, Extract Audio,
GIF, Speed, Compare, Activity, all Settings sections, Appearance,
Updates, Premium honesty, About/Privacy, player, opaque sheets,
equal buttons, animation ghost rules, haptics, estimate, encoder
fallback, permissions and privacy.

Mismatch fixed: 48dp touch targets (tonal buttons, Files grid
chips, bell, back; chips 44dp with selected checkmark so selection
is not colour alone), toggle switch accessibility semantics and
whole settings row tappable, predictive back callback plus manifest
opt-in, compression progress/done notification, share SEND and
SEND_MULTIPLE video into setup/batch, Files history search with
clear no-match wording, batch remove item before start.

Tests: 450/450 current suite (TopAudit140Test 18 new; Files134Test
header bound updated for 48dp chips). APK
dist/Zyro-Compress-v1.4.0.apk 3050858 bytes, versionCode 14,
SHA-256 38529db16b2cc2ac3430c72ad5ba704713f5a7bdb390c306323892bd6eafb6ad,
signing certificate identical to v1.3.6 (apksigner digest compared),
zipalign OK, permissions unchanged, no em/en dash in changed files.
NOT TESTED on device: predictive back feel, compression
notification, share-from-gallery, Files search keyboard, batch
remove, toggle row tap, both themes at large font, core compress
on user exact video, update banner from v1.3.6. Nothing perfect.

Publish order: GitHub Release v1.4.0 with APK asset first (browser),
then push README.md + update.json (parent prepares feed exact size
3050858, versionCode 14), verify live. Source without
README/update.json pushed before release so installed builds never
see a 404 update.

## v1.5.0 Phase B (3-4): queue/FGS/ETA, wipe, trim, aspect, compare, player

Not published, no version bump (still 1.4.0 / versionCode 14 in
manifest and gradle). Phase A untouched.

- Activity queue: a second job (compress, tools, GIF, batch items,
  already-under copy) queues in order instead of being rejected;
  cap 20 waiting with a plain reason. Queue list in Activity with
  position, first waiting job shows starts-in from the running
  job ETA, Remove per job, Cancel all. Failed jobs kept with
  error, Retry with exact original settings, Dismiss. Batch items
  all join the queue up front. ETA from real progress speed
  (recent-sample speed, smoothed, Estimating until enough data)
  in the job card and notification. Pause is not claimed:
  Media3 Transformer cannot pause, note says so in Activity.
- Foreground service JobService with progress notification and
  Cancel / Cancel all actions (JobActionReceiver, not exported).
  Android 14 rules at targetSdk 34: FOREGROUND_SERVICE plus
  FOREGROUND_SERVICE_DATA_SYNC and foregroundServiceType dataSync.
  The mediaProcessing type and its permission only exist from
  API 35, so declaring them at compile/target 34 does not even
  build; switch both when targetSdk reaches 35. Notification
  permission asked in context when the first job starts.
- Before/after is a real wipe: same-timestamp frames from both
  files (half of the shorter duration), after frame clipped at a
  draggable divider, Before/After labels with measured size and
  real resolution, same-frame time line. Alpha blend removed.
- Trim: draggable start/end handles on the filmstrip, player
  seeks to the dragged handle (throttled), Play selection loops
  the chosen range, manual m:ss start/end fields with validation,
  Lossless copy (fast) or Exact re-encode mode. Lossless is a real
  MediaExtractor to MediaMuxer stream copy for MP4-family video
  with AAC audio; start snaps to the nearest keyframe and the UI
  and result note say so. When copy is not possible it re-encodes
  and the result says that instead. No fake lossless label.
- Aspect: 4:3 and 21:9 added. Live frame overlay on the player,
  drag to pan the crop (pan reaches the encoder as a Media3 Crop
  rectangle), Blur fit (GaussianBlurWithFrameOverlaid sharp frame
  over blurred fill) and Matte fit (whole frame in bars), output
  size line. Fallback sizing keeps the previewed aspect size and
  only scales down; clear-effects step clears aspect too.
- Compare: drift correction ticker (original is master, follower
  seeked past 350ms drift), shared seek bar, sound chips with
  compressed muted by default (never both tracks), size /
  resolution / length chips read from both files.
- Player: speed chip 0.5x to 2x (kept in fullscreen), double-tap
  left/right skip 10s and centre play/pause, single tap shows or
  hides controls, controls auto-hide after 3s while playing
  (instant visibility, no alpha fade), buffering spinner from
  MediaPlayer info codes.

Tests: Fix150BTest 104 new, full suite 636 passed (532 Phase A
baseline + 104). Compile checked with aapt2 link plus javac
against android-34 and Media3 deps; build-apk.sh not run so the
dist v1.4.0 APK is untouched. NOT TESTED on device: foreground
service survival and notification actions, lossless copy on the
user's files (keyframe snap, B-frame muxer refusal falls back to
re-encode), blur fit look, crop pan direction, wipe/trim/compare
feel, player gestures. Nothing called perfect.

## v1.5.0 Phase C (5-6): GIF/Convert/Files/Scan/Batch, splash/theme/touch

Not published, no version bump (still 1.4.0 / versionCode 14 in
manifest and gradle). Phase A+B untouched.

- GIF: Floyd-Steinberg dithering toggle, 32/64/128/256 colours with
  the real palette table size written per frame, exact start and
  end trim (frame count lands playback on the chosen end), 24fps
  added, target MB auto plan (colours, width, then fps step down;
  measured over-target file re-encodes smaller up to 3 times and
  the note says inside or still over), animated preview at up to
  320px with same timing, colours and dithering.
- Convert: only H.264/H.265 MP4 offered with the honest note that
  MKV/WebM/AVI cannot be written here, no fake chips. Quality
  Original/High/Balanced/Smallest, bitrate slider, resolution with
  exact WxH, same-codec original-size AAC stream-copy remux where
  possible, Convert more videos through the batch queue. Fallback
  result note names exact codec, size, audio and fps changes.
- Extract Audio: trim start/end, Fast copy (AAC stream copy) or
  exact re-encode, tags honestly not written because the Android
  M4A muxer has no tag API, filename carries the title.
- Files: sort Newest/Oldest/Biggest/Most saved, type filter
  Video/Audio/GIF, multi-select checkbox with Share selected
  (SEND_MULTIPLE with ClipData), Delete selected and Clear, search
  repaints only the list in place, no screen rebuild.
- Smart Scan: multi-select checkbox, size tier chips, selected
  count/total/estimate, Compress selected into Batch, sort
  Biggest/Smallest/Longest/Name, scroll kept on selection.
- Batch: Retry failed, Add more videos, Move up/down reorder,
  real per-item estimate from the actual plan (no flat 55 percent),
  run skips finished items so retry/add never redoes done work.
- Splash single: branded system splash (Logo A icon, light and
  night backgrounds, values-v31), custom splash and its delay
  removed, Home immediately.
- Theme default System (stored Auto) for new installs, existing
  stored choice kept; running app reacts to system light/dark
  change via onConfigurationChanged and rebuilds in the new
  palette, tabs keep scroll.
- 48dp touch targets: chips, toggle 60x48 hit area with 52x32
  track centred, sliders and player seek, back, hero platform
  circles, section actions, equal rows, preset tabs, sample and
  compare buttons. Dialog buttons stay same size.
- Predictive back preview on API 34 (translation and gentle scale
  at full opacity, cancel restores), API 33 invoke fallback.
  Haptic success CONFIRM and error REJECT are distinct, slider
  detent tick with dedupe.
- Speed 0.1x to 4x slider plus chips, preview player plays at the
  chosen speed live. Resize exact WxH display, preset and
  percentage sizes, custom W/H with exact canvas and no upscale.
- Share open-with ACTION_VIEW for content and file schemes,
  ClipData fallback for SEND/SEND_MULTIPLE/VIEW, tool chooser
  sheet for a single video, multiple still go to Batch.
- Home duplication removed (each tool once, Platform Pass hero
  only), Recent tap opens directly and Share button shares, tab
  scroll saved and restored per tab.
- Privacy date 29 December 2026 in app and PRIVACY.md, hosted
  GitHub PRIVACY.md link button. Settings section subtitles show
  current values. Updates shows What's new from the pending
  release notes and the exact auto-check interval line. About has
  Changelog and Open source licenses. Settings Audio mute disables
  volume with the reason, default bitrate aligned at 192k with
  Medium preset and Extract. Video helper explains the H.265
  tradeoff and missing-encoder fallback.

Tests: Fix150CTest 119 new, full suite 755 passed (636 Phase A+B
baseline + 119). Compile checked with aapt2 link plus javac
against android-34 and Media3 deps; build-apk.sh not run so the
dist v1.4.0 APK is untouched. NOT TESTED on device: GIF preview
and target retry on real files, remux and audio copy on the
user's files, predictive back feel, system theme switch while
open, share open-with from gallery, multi-select share targets.
Nothing called perfect.

## v1.5.0 (versionCode 15): poori fix list ek ek karke

User approved the full TOOL_COMPARE.md fix list. Done in three phases,
one final APK. Phase A: truth bugs (Extract 320k real with encoder cap
check, Custom clamp floor with planEncode resolution step-down,
Advanced bitrate effective line and disabled-in-target with reason,
decimal MB, fullscreen position resume, preset pipe sanitize and
duplicate validation, Speed fallback keeps speed), Platform bpp
step-down and Discord Nitro tiers, Smart Best real fps/source
bitrate/already-efficient, Quality Guard bpp with one-tap fix, 4s
sample preview real encode, Exact MB live debounce estimate, Send
Ready platform and spec row, Quick one-tap and never-bigger original
copy. Phase B: job queue with ETA, foreground service dataSync
(mediaProcessing needs targetSdk 35, documented), notification
Cancel, failed retry; real same-timestamp wipe; Trim handles, seek,
loop, manual time, lossless stream-copy with honest snap note; Aspect
overlay pan, Blur and Matte fit, 4:3 and 21:9; Compare drift, shared
seek, mute; player speed, double-tap skip, auto-hide, buffering.
Phase C: GIF dithering, colours, target MB, preview, exact end;
Convert quality/bitrate/exact size/remux, honest formats only;
Extract trim and fast copy (tags not possible with Android M4A muxer,
honest note); Files sort, type filter, multi-select, in-place search;
Smart Scan multi-select, tiers, sort; Batch retry, add, reorder, real
estimates; single branded splash, System theme default with live
react, 48dp targets, predictive back preview, success/error haptics,
Speed 0.1-4x, Resize exact W x H and custom, ACTION_VIEW open-with
with tool chooser, Home duplication removed, Recent direct open,
Privacy date and hosted link, Settings value summaries, Updates
whats-new and interval, About changelog and licenses.
Not done by decision: FFmpeg full formats and AV1 (separate big
decision), Extract tags (no muxer API).

Tests: 755/755 (450 previous + Fix150A 82 + Fix150B 104 + Fix150C
119). APK dist/Zyro-Compress-v1.5.0.apk 3108202 bytes, versionCode
15, SHA-256 da2aa3ae138539078a0d81493a70834fb06353bc948690a229eea1a9609ce2c0,
signing certificate identical to v1.3.6, zipalign OK, no em/en dash,
no green/teal control, English only scan clean. New permissions:
FOREGROUND_SERVICE and FOREGROUND_SERVICE_DATA_SYNC for the job queue.
NOT TESTED on device: queue and foreground survival, sample encode,
wipe/trim/aspect/compare feel, GIF target retry, remux on user files,
predictive back, theme switch, open-with, core compress on user exact
video, update banner. Nothing called perfect.
Publish order: Release v1.5.0 with APK first, then README/update.json
exact size 3108202 versionCode 15, verify live.

## v1.5.1 (versionCode 16): slim premium UI from user screenshots

User screenshots 2026-12-29 07:12 PKT (Files, General filename
builder, General save location): Files chips oversized, SORT/TYPE
labels glued to chip rows, tall empty finished-jobs card, filename
builder chosen tokens duplicated under Available, save location
chips stacked in a long list, tab bar covering bottom content.

Root cause: v1.4/v1.5 drew the full 48dp touch target as the chip
surface, so correct touch size read as oversized UI. Fix at the
design-system level: Ui.chip draws a 36dp slim surface inset inside
the 48dp touch box (Logic.CHIP_VISUAL_HEIGHT_DP), ripple clipped to
the slim shape, tonal buttons 40dp visual in 48dp touch, flow and
grid row gaps removed because the inset already carries spacing.
Section labels own top/bottom padding, and 34 redundant spacers
after section labels were removed app-wide. Files summary is one
64dp strip with icon, count and saved lines in a single row.
Save location is three equal short chips (Movies/DCIM/Download)
with the full path as helper text. Filename Available excludes
chosen tokens via Logic.availableNameTokens, with In the name and
Available headings and Prefix text/Suffix text input hints.
Page bottom padding raised to 112dp so content scrolls clear of
the floating tab bar on every padded screen. Whole-app scan also
compacted empty states, tool tiles (108 to 100dp), platform chips
(58 to 52dp), settings search and small inputs to slim surfaces.
Locked design untouched: Logo A, Liquid Glass, no green, English
only, ghost rules, equal dialog buttons, toggle states, back.

Tests: 780/780 (755 previous + Ui151Test 25; Files134Test header
formula and Fix150CTest changelog expectation updated).
APK dist/Zyro-Compress-v1.5.1.apk 3108202 bytes, versionCode 16,
SHA-256 f776f198d5a1bbae689edbc6517d494b512e97636be2585e6b15308b5d46c709,
signing certificate identical to v1.5.0 (apksigner digest compared),
zipalign OK, permissions unchanged, no em/en dash, no green/teal
control, Roman Urdu literal scan clean, premium honesty unchanged.
NOT TESTED on device: slim chip look dark/light, Files and General
screens on the user phone, filename builder flow, bottom scroll
clearance, update banner from v1.5.0. Nothing called perfect.
Publish order: Release v1.5.1 with APK first, then README/update.json
exact size 3108202 versionCode 16, verify live.

## v1.5.2 (versionCode 17): update bug root cause + Smart Scan states

Evidence: user phone v1.5.0, manual check 29 Dec 7:24 AM said
"You are on the latest version (1.5.0)" while v1.5.1 (16) was
published and the live raw feed already served it. Root cause in
code: fetchRelease received the manual flag and never used it.
A manual check obeyed the background API rate-limit backoff
(apiQuotaLow remaining <= 2 sets reset up to an hour; unauthenticated
quota is 60/hour per IP, shared on carrier NAT), so the API was
not queried and the cached API answer (1.5.0) competed with the
raw CDN feed (Cache-Control max-age=300, stale 200 seen before
even cache busted). Both stale sources agreed on the old version
and pickNewer returned it, so the app claimed latest. The equal
apkSize 3108202 for v1.5.0/v1.5.1 was a red herring: zipalign
padding quantizes size, hashes differ.

Fix: manual bypasses backoff, sends no ETag (no 304 resurrection),
cache busts API too; third source update.json via API contents
endpoint (raw Accept, no CDN cache) queried only when first two
show nothing newer; checkVerdict claims UP_TO_DATE only with
fresh proof (API/contents 200 or ETag 304), stale agreement is
UNCONFIRMED with an honest could-not-confirm message, newer from
any source still offered. Raw alone never confirms latest.

Smart Scan (user screenshot 07:14): Compress selected uses
Ui.primaryButtonDisabled (muted, same size, no click) when
nothing is ticked; checkbox unchecked is a clear bordered box,
checked gradient with tick; size text one clean palette colour,
gradient removed.

Tests: 798/798 (780 previous + Update152Test 18; Fix150CTest
changelog expectation moved to v1.5.2). APK
dist/Zyro-Compress-v1.5.2.apk 3108202 bytes, versionCode 17,
SHA-256 b4a3e1a6be377f920c98c7fefcf7ffdc578cf2dba9b40c2f916165b477fb58f7,
signing certificate identical to v1.5.1 (apksigner digest
compared), zipalign OK, permissions unchanged, no em/en dash in
changed files, no green/teal control.
NOT TESTED on device: manual check from v1.5.0/v1.5.1 phone,
contents source on carrier network, Smart Scan states dark/light,
update banner. Note: installed v1.5.0 has the old updater, so
this one update may still need the direct APK or a later check
once caches expire; from v1.5.2 the manual check is fresh.
Nothing called perfect.
Publish order: Release v1.5.2 with APK first, then README/update.json
exact size 3108202 versionCode 17, verify live.

## v1.5.3 (versionCode 18): chip text inside pill, no tick marks

User screenshots 2026-12-29 07:27 PKT (Smart Scan, Home, Files):
chip text spilling past the pill, tick marks on buttons, Home View
pill text outside, Platform Pass last social icon cut. User: UI
fix ke bajaye gatya hota ja raha hai, tick mark button se hatao.

Root cause: Ui.chip set side padding, then slimRipple called
setBackground, which applies the drawable padding (InsetDrawable
0,6,0,6) over the view padding and wiped the horizontal padding.
The pill shrank to exact text width, so text spilled past its
rounded ends. Same wipe in tonalButton, Home View pill, preset
card gradient, platformChip, actionArea, speedChip, bitChip.

Fix: padding applied after ripple in chip/tonal; new
Ui.setBackgroundKeepPadding used by ripple/slimRipple and direct
background swaps, so padding can never be wiped again. Tick mark
removed from chips, PASS badge and preset card; selected shows by
gradient alone (checkbox and toggle ticks stay, they are state
controls not buttons). Middle size: chip visual 36 to 40dp,
tonal 40 to 44dp, chip radius 20, side padding 16dp measured in
Logic.chipWidthDp. Hero icons sized by Logic.heroIconHitDp so
all social icons fit the card at 320/360/412dp, old minimum 48dp
hit overflowed and clipped the last icon.

Tests: 847/847 (798 previous + Ui153Test 49; Ui151Test size
expectations moved to middle size, Fix150CTest changelog to
v1.5.3). APK dist/Zyro-Compress-v1.5.3.apk 3108202 bytes,
versionCode 18, SHA-256
bc3aab3b658ce3df2d60c104fe132e6f5d994777e1f4dcf336eab147f6abdb9f,
signing certificate identical to v1.5.2 (apksigner digest
compared), zipalign OK, permissions unchanged, no em/en dash in
changed files, no tick glyph left in Ui.java.
NOT TESTED on device: Smart Scan, Files, Home screens on user
phone dark/light, update banner. Nothing called perfect.
Publish order: Release v1.5.3 with APK first, then
README/update.json exact size 3108202 versionCode 18, verify live.

## v1.6.0 Ultimate Upgrade (2026-12-29)

ChatGPT ultimate prompt par kaam. Correction: v1.5.3/vc18 pehle
publish thi, is liye target v1.6.0/vc19, versionCode reuse nahi.
minSdk 29 se 24 (Android 7), legacy storage route API 24-28,
PNG launcher icons, Smart Scan 100 cap khatam (all volumes,
dedupe, honest incomplete, cancel, paged render, own executor,
Android 14 limited access), durable queue (persist commit,
interrupted job failed+Retry, no duplicate Batch retry, cap
500), picker ACTION_OPEN_DOCUMENT durable grants, stale temp
sweep gif_ samet. Reports: ULTIMATE_AUDIT_v1.6.md,
COMPATIBILITY_v1.6.md. FFmpeg nahi ghusaya, size/licensing
faisla owner ka. Tests 872/872. APK 3,166,388 bytes, SHA-256
2fd6e260c029866c20b11a94649ff3212961c1c84b83de6b712c802b5470bfa4,
signing cert v1.5.3 wala hi. Device/emulator NOT TESTED, owner
verdict pending. Publish parent karega, README/update.json roke.

## v1.6.1 master prompt (2026-12-29)
Device evidence 8:05-8:06 PKT: 114038_compressed.mp4 5.4 MB
1080x1080 2:08 337 kbps 25fps, Quick 9:16 crop 404x720,
effective 150 kbps, all 5 tries codec rejected, sample failed,
estimate 8.4 MB bigger, Keep/Balanced/Smallest all ~8.4 MB.
Root causes in code: (1) aspectSize produced 404 width, not
16-aligned, hardware encoders reject; (2) fallback scaled by
cap/baseShort = 1.0 for 404 target, so all 5 tries encoded the
identical rejected size; clearEffects kept cropped target;
(3) clampVideoBitrate flat 400k floor at 720p raised estimates
above the 337k source and collapsed quality chips to one value.
Fix: aspect/fallback sizes align16 (400x720), fallback scales
100/85/70/55/40 percent with density bitrate, clearEffects
resets target, Engine.encoderSafeBitrate queries MediaCodecList
bitrate range, clamp floor pixel-rate based, smartSuggestions
distinct 90/65/40 percent of source, platformStatusLine honest
SIZE PASS + format + not guaranteed. Competitor documented vs
verified kept separate in TOOL_COMPARE.md, no marketing claim
treated as proof. Tests 892/892 (872 + Master161Test 20; V130,
Compress134, Fix150B, changelog expectations updated to aligned
sizes). APK dist/Zyro-Compress-v1.6.1.apk 3166388 bytes vc20
minSdk24, SHA-256
0107438cfebd2337fbe9f1e90216f693ae8536a63a73ca8213178bed2815b9b2.
Device NOT TESTED, owner verdict pending, nothing perfect.
Publish parent: Release v1.6.1 first, then README/update.json
exact size 3166388 vc20. Backup commit: v1.6.0 release commit
f2995d0 / feed c2516da.

## v1.6.2 ChatGPT audit (2026-12-29)
P0 Platform Pass truth: official limits checked 2026-12-29.
WhatsApp media 64 MB safe (100 fast), WhatsApp Document 2 GB
separate, Telegram Premium 4 GB, LinkedIn 5 GB, X 512 MB +
2:20 restriction, Shorts 3 min square/vertical, TikTok/
Instagram/Shorts/Email size NOT VERIFIED targets labelled,
size/format/restrictions separate, no acceptance guarantee.
P0 signing fail-closed in build-apk.sh: missing key or
credentials stops build, never creates replacement key.
Docs sync: README prepared v1.6.2 (parent pushes after
release), TOOL_COMPARE v1.4.0 historical note added.
P1 Smart Best encoder capability summary from MediaCodec
(size/fps/bitrate/performance points) shown in setup.
Queue: JobService onDestroy removes stale foreground
notification; queue already durable/restored, full
service-owned rewrite not done (risk, Activity-owned queue
with foreground service remains). Conversion: WebM/AAC/Ogg/
WAV muxers not in Media3 1.4.1 deps (checked classes.jar,
only Mp4/FragmentedMp4), so no fake formats added; needs
Media3 migration first. Media3 latest and target API 35/36
mediaProcessing assessed: only android-34 SDK here, so
migration NOT TESTED/not done, target stays 34 dataSync.
Tests 907/907 (892 + Audit162Test 15). APK 3166388 bytes
vc21 minSdk24 SHA-256
dcbc2f2a9ace0193659b71be2a562bf47e68635415551b4c4b4be8164c9c3f1c,
signing cert same as v1.6.1. Device NOT TESTED.
Publish parent: Release v1.6.2 first, then README/update.json
exact size 3166388 vc21.
