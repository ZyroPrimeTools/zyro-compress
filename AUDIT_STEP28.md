# AUDIT — Step 28 Fixes / Shared Base (Zyro Compress)

Rules check: quality, design, no-break, testing
Date: 2027-01-01. Held local only: v1.14.44/versionCode 124.
No release, no GitHub push, update.json stays on published
v1.14.43, no APK/TXT sent to owner. Backup before work:
`~/workspace/backups/zyro-compress/ORIGINAL-v1.14.43-2027-01-01-0504-PKT/`
(SHA-verified, untouched). Quality first (owner 2027-01-01):
APK size is information only, never a reason to cut quality.

Team: Product Manager (scope/order), UX Designer (share/player
flows), UI Designer (tokens/accent/touch), Brand Designer (logo
options), Developer (base + integration), QA Tester (tests),
Critic (no-break review). Audit + design subagents reported;
integration, build and tests by coordinator.

## Shared base (new files)
- `ToolRegistry.java` — CONFIRMED: all 27 tools, step order
  01-27, id/name/icon/accepted kinds/single-multi/Pro/file-tool.
  Batch Audio registered as video-input multi (checked in
  `Screens.openBatchConvert`: it picks videos to convert to
  audio). Smart Scan/Reset Tone/Presets/Activity are file-less
  and never appear in file menus.
- `ToolEngine.java` — CONFIRMED: probe/estimate/run/cancel/
  verify contract for steps 01-27 engines; estimate unknown is
  -1 (honest), verify carries measured bytes + pass.
- `JobQueue.java` — CONFIRMED: FIFO capped queue, now the one
  queue in MainActivity (was a synchronized list).
- `SaveVerify.java` — CONFIRMED: save via Store's proven
  MediaStore paths, then read back and count real bytes;
  verified only when storage bytes match. Wired into image
  compress + image resize/convert saves.
- `HistoryStore.java` — CONFIRMED: one history door (add,
  newest first, cap 200) over Store's existing JSON format;
  all MainActivity load/add/save triples + Screens
  recordToolHistory now go through it.
- `ToolError.java` — CONFIRMED: one error style
  "<Tool> failed: <plain reason> Your original file is safe.";
  wired into job failure, image tools, Batch Audio.
- Design tokens in `Ui` — CONFIRMED: colour (Palette already
  matched spec exactly), type/spacing/shape tokens added,
  TOUCH_MIN 48.

## Spec items
- Share/Open-with audio+image — CONFIRMED (code/manifest/test):
  manifest SEND/SEND_MULTIPLE/VIEW now video/*+audio/*+image/*;
  `Logic.shareActionAccepted` accepts the trio, rejects others;
  MainActivity routing is kind-aware (first file decides kind,
  other kinds left out with a plain toast; single file opens
  matching-tool chooser; many files open multi-tool chooser;
  2 images compare; many images get an honest toast, no fake
  batch image tool). Device share sheet NOT TESTED.
- Player menus from registry — CONFIRMED (test): video menu now
  Compress Video, Platform, Custom, Batch, Video Cutter, Video
  Merger, Video Speed, Video Codec, Resize, Video Converter,
  Batch Audio, GIF, Compare. Audio: Audio Cutter, Audio Merger,
  To M4A, Audio Speed, Compress Audio, Volume, Fade, Cover,
  Ringtone. Image: Resize, Image, Convert, Compare. Dispatch
  by tool id, not label. Mergers/Batch Audio open seeded with
  the player file; Compare seeds the pair screen.
- Audio focus + headphone unplug — CONFIRMED code, device
  NOT TESTED: official method (developer.android.com
  audio-focus guide): AudioFocusRequest (API 26+, legacy form
  24/25), USAGE_MEDIA/CONTENT_TYPE_MUSIC,
  setWillPauseWhenDucked(true), pause on LOSS / LOSS_TRANSIENT
  / LOSS_TRANSIENT_CAN_DUCK, abandon on pauseAll,
  ACTION_AUDIO_BECOMING_NOISY receiver registered while
  playing. Lives in Ui.PlaybackGuard claim/pauseAll so every
  current player (tool, fullscreen, Gallery, Compare, audio
  preview) gets it and Media3 players in steps 29/30 inherit
  it. ExoPlayer migration itself NOT done here (steps 29/30),
  no half-migration. Media3 stays 1.11.2 stable, no RC.
- One accent — CONFIRMED (grep+test): coral and pink hex gone
  from all main Java; ACCENT = #2F7CF6, ACCENT_DEEP = #1A63D9
  behind small white text, accent text #7FB0FF on dark /
  #1A63D9 on light; tool tile + icon colours are blue shades
  only; premium/hero gradients blue. Other platforms' brand
  marks keep their own colours (not app accent). Error red
  #D92D20 is semantic only.
  Contrast (calculated): white on #1A63D9 = 5.48:1 (was
  white on #2F7CF6 = 3.94:1); light text/page 16.4, muted 6.77;
  dark text 16.84, muted 8.46, accent text dark 6.61.
- Premium "Remove ads" — CONFIRMED fixed: now "Unlock all Pro
  tools / No ads, ever" (app has no ads, Premium testing-open
  unchanged).
- Privacy/update text — CONFIRMED: update screen now says
  internet is used only for updates and crash reports,
  matching Privacy Policy/manifest comment.
- 48dp + Pro badge — CONFIRMED (code/test): header bell and
  gear 40dp -> 48dp touch, Files output gear 48dp, header Pro
  10sp/40x24 -> 11sp/44x28, tile Pro badge 7sp/22x13 ->
  9sp/28x16 on deep blue.
- Launcher logo — CONFIRMED preview only: 3 original options
  in `~/workspace/zyro-compress-work/step28-logo-options/`
  (A Z-fold dark, B compression-arrows Z light, C layered
  play-compress blue) + README. Launcher icon NOT replaced;
  owner picks first, then adaptive + themed vectors are built.
- Large files — CONFIRMED scope kept: only the shared base was
  extracted; no giant split of Screens/FileManager/Logic/
  MainActivity/Ui in this step. One engine class per tool
  comes in steps 01-27.

## Tests / build
- `./run-tests.sh` — CONFIRMED PASS: full-source compile PASS,
  127 test classes passed, failed none. New `Step28Test`:
  191 checks (registry completeness, menus, share gate/queue/
  error/engine, manifest, accent, focus, touch, held feed).
  Baseline note: before Step 28 the suite was 98 passed /
  28 failed (stale feed assertions in Ui11416-43 tests);
  superseded assertions (version, changelog index, coral/pink,
  share-image-refused, player menu lists, Remove ads, Pro
  colours) were updated to the Step 28 truth, not weakened.
- Build: CONFIRMED PASS — `./build-apk.sh` exit 0, signed with
  the original key (fail-closed cert check in script passed,
  zipalign OK), dist/Zyro-Compress-v1.14.44.apk,
  SHA-256 14abb3b15c0f31be7442b117a081a5e95b5b419232352d0dc1fb19b139825c0b.
- APK size (information only, quality first): 4,625,038 bytes
  (v1.14.43 published 4,616,846; +8,192 from the shared base
  classes, no new library).
- Screenshots white+dark: NOT TESTED — no emulator/adb in this
  environment (SDK has build-tools/cmdline-tools/platforms
  only). No fabricated screenshots.
- Device: NOT TESTED — owner Samsung S23 Plus / Android 17 /
  One UI 9.0 check pending. Share sheet, call interruption,
  headphone unplug, every tool opening from Home on device:
  NOT TESTED (registry completeness test covers the list;
  Home runnables unchanged except tile colours).

## Known limits / next
- NewTools/image jobs still run outside the main JobQueue
  (second async system); merging them is per-tool work in
  steps 01-27 on the ToolEngine contract, not a risky big-bang
  merge in Step 28. LIKELY safe: existing behaviour preserved.
- SaveVerify read-back adds one full read of image outputs;
  correctness over speed, quality-first rule.
- Next step: 29 Video Player (Media3 ExoPlayer).
