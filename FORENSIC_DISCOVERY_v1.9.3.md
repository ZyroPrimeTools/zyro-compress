# Zyro Compress v1.9.3 — Forensic Discovery Report (Phases 1–4)

**Date:** 2026-12-29 · **Standard:** Universal Permanent AI Engineering Constitution v2.0
**Scope of this run:** Phase 1 discovery + Phase 2 initial forensic audit + Phase 3 research verification + Phase 4 competitor gap analysis. **No code changed, no new version, nothing published, no design change.**
**Method:** 5 independent parallel audit slices (core engine/logic · UI/screens/strings/navigation · security/privacy/updater/services · tests/build/dependencies · research/competitors) + coordinator inventory. Independent audit over self-approval.
**Evidence classes:** CONFIRMED / LIKELY / HYPOTHESIS / BLOCKED. Tests only PASS / FAIL / BLOCKED / NOT TESTED.

## Roman Urdu summary (user ke liye)

Bhai, v1.9.3 ka pura forensic audit ho gaya hai — 5 alag independent checks, koi code change nahi, design bilkul same rakha hai audit mein. Sach ye hai: **app perfect nahi hai, aur main perfect claim nahi karunga.** Koi P0 (app-khatam karne wala) defect nahi mila, lekin **13 P1 defects CONFIRMED hain** jin mein sab se serious ye hain: (1) encode se pehle hi estimate par "PASS" badge dikh jata hai jabke PASS asal naapi hui file par hona chahiye; (2) kuch estimates encoder ki asal minimum bitrate se neeche dikhayi jati hain, yani size ka andaza jhoota ho sakta hai; (3) Settings mein ek toggle hai jo kuch karta hi nahi (fake control); (4) kuch screens par Back galat jagah le jata hai; (5) koi doosri app update download/installer prompt trigger kar sakti hai (silent install nahi ho sakta, lekin prompt spam ho sakta hai); (6) GitHub release workflow v1.9.3 ke liye toota hua hai. Achi baat: koi fake tool nahi mila — saare tools asal wired hain; koi ads/tracking/hardcoded secret nahi; APK signature/hash/zipalign PASS; 1,307 regression checks PASS (lekin un ki quality par bhi sawal hai, neeche dekho); Media3 1.11.2 latest stable hai. **Device par smooth feel ab bhi NOT TESTED hai — aap ka verdict pending hai.** Neeche har defect file:line evidence ke saath hai aur Phases 5–16 ka ordered fix plan acceptance criteria ke saath diya hai. Agla step: P1 batch fix karke naya version, design same.

## Executive verdict

Zyro Compress v1.9.3 is a genuinely wired, offline-first video compressor with a real measured-PASS mechanism, current platform baseline (Media3 1.11.2 = latest stable, targetSdk 36 behaviours handled in code), clean APK artifact, and no ads/tracking/secrets. It is **not** release-perfect: the audit confirms **0 P0, 13 P1, 31 P2, ~20 P3** findings (deduplicated register in §6). The most serious class is *truth*: pre-encode PASS badge, estimates below the encoder floor, fallback silently raising bitrate above the promised plan, a fake Settings toggle, and privacy text claiming a control that does not exist. Second class is *navigation/feedback*: two broken back routes and toasts deleted by the navigation that follows them. Third is *release engineering*: the signed-release CI workflow cannot pass for v1.9.3, and the regression suite compiles only 3 of 14 source files, verifying the rest by string-matching. Device visual/smooth behaviour remains **NOT TESTED**; no perfection claim is made.

## 1. Phase gate table (1–16)

| Phase | Name | Status | Evidence / gate note |
|---|---|---|---|
| 1 | Project discovery | **PASS (this report)** | Inventory §2, feature table §3 |
| 2 | Complete initial audit | **PASS (this report)** | Defect register §6; 5 independent slices |
| 3 | Online research | **PASS** | Official sources §9, accessed 2026-12-29 |
| 4 | Competitor analysis | **PASS** | Matrix §10; unverified cells marked NOT VERIFIED |
| 5 | Technical architecture | NOT STARTED | Fix plan §12 |
| 6 | UI/UX design system | NOT STARTED | Design locked by user; audit-only fixes, no redesign |
| 7 | Core implementation (fixes) | NOT STARTED | P1 truth batch first |
| 8 | Advanced functionality | NOT STARTED | AV1/sample-preview gaps are product decisions |
| 9 | Integrations | NOT STARTED | Updater hardening in P1/P2 batch |
| 10 | Security engineering | NOT STARTED | P1-1 exported-extras fix first |
| 11 | Performance optimization | BLOCKED | No device/emulator measurement available this run; no invented benchmarks (§8) |
| 12 | Functional testing | PARTIAL | 1,307 checks PASS; instrumented/device NOT TESTED (§7) |
| 13 | Independent forensic audit | NOT STARTED | Re-audit after fixes; this report is Phase 2, not Phase 13 |
| 14 | Full regression | PARTIAL | Suite PASS via `bash`, FAIL as documented `./run-tests.sh` (§7) |
| 15 | Production build | NOT STARTED | No new build this run by instruction |
| 16 | Final release verification | NOT STARTED | Blocked until fixes + user device verdict |

## 2. Inventory (Phase 1 discovery)

| Item | Confirmed state |
|---|---|
| Package / version | `com.zyro.compress` · 1.9.3 · versionCode 41 · minSdk 24 · targetSdk 36 · compileSdk 36 |
| Source | 14 main Java files, 19,417 lines; largest `Screens.java` 6,414, `MainActivity.java` 3,478, `Logic.java` 3,061, `Ui.java` 2,525, `Updater.java` 1,208, `Engine.java` 844, `Store.java` 654 |
| Architecture | Single-activity, programmatic Views (no XML layouts), one content screen swapped synchronously; pure-logic layer (`Logic`, `UpdateLogic`, `GifEncoder`) separated from Android-bound UI/engine — this split is why only 3 files are unit-compilable |
| Engine | AndroidX Media3 Transformer 1.11.2 (hardware MediaCodec encode), sequential queue, fallback ladder (codec → resolution caps → software decoder → mute), measured output verification, never-bigger retries keeping smallest |
| State/storage | SharedPreferences only, all `MODE_PRIVATE`: `zyro_compress` (settings/presets), `zyro_history` (≤200 entries), `zyro_queue` (durable job queue), `zyro_updates` (updater state). No database. `allowBackup=false` |
| Background | `JobService` foreground service (`mediaProcessing` API 35+, `dataSync` fallback, `onTimeout` implemented); `UpdateJobService` persisted JobScheduler check every 15 min + fresh check on launch |
| Permissions (12) | READ_MEDIA_VIDEO, READ_MEDIA_VISUAL_USER_SELECTED, WRITE_EXTERNAL_STORAGE (≤28), READ_EXTERNAL_STORAGE (≤32), INTERNET, ACCESS_NETWORK_STATE, REQUEST_INSTALL_PACKAGES, POST_NOTIFICATIONS, RECEIVE_BOOT_COMPLETED, FOREGROUND_SERVICE + _DATA_SYNC + _MEDIA_PROCESSING. Shipped APK matches manifest exactly |
| Exported components | MainActivity (launcher + SEND/SEND_MULTIPLE/VIEW video), UpdateJobService (BIND_JOB_SERVICE guard). Provider/receivers/FGS not exported. All 6 PendingIntents `FLAG_IMMUTABLE` |
| Network | GitHub only: raw `update.json`, Releases API, contents API, host-pinned APK download, PRIVACY.md browser link. No WebView, no analytics, no ads SDK |
| Dependencies | `deps/` 19 artifacts: Media3 1.11.2 ×10 modules, annotation 1.9.1 (+ duplicate annotation-jvm), guava 33.3.1, kotlin-stdlib 2.2.10, coroutines 1.9.0, exifinterface 1.3.6, concurrent-futures, failureaccess. Direct seeds identical in `app/build.gradle` and `tools/fetch_deps.py` |
| Build route | Verified: `./build-apk.sh` (SDK tools directly, local AARs). Gradle files exist for Android Studio import; **no Gradle wrapper**; AGP 8.13.2 pinned. CI: `verify.yml` + `release.yml` |
| Signing | Fail-closed: keystore + credentials outside repo, missing key/password/cert-pin aborts, refuses replacement key, post-sign cert-digest equality check. No secret values read in this audit |
| Update path | 3 metadata sources, higher versionCode wins → user-tap prompt → host-pinned manual-redirect download with resume → package + exact versionCode + signing-cert SHA-256 verification → system installer. Downgrade protection CONFIRMED |
| APK artifact | `dist/Zyro-Compress-v1.9.3.apk`, 4,395,583 bytes, SHA-256 `1e53cc0940aa6fd6ea58c20dfc34ae4a10b81679b3aaee1c2b37a9028b8dddf9`, single dex, no native libs |

## 3. Feature inventory

| Feature | Wired? | Evidence | Test status |
|---|---|---|---|
| Quick Compress | Yes, real | `Screens.java:3731`, never-bigger measured retries `MainActivity.java:2016` | Logic PASS; device NOT TESTED |
| Custom size / % | Yes | `Screens.java:3294` → `Logic.planEncode:1226` | Logic PASS; device NOT TESTED |
| Platform Pass | Yes, defects D-01/D-02/D-05 | Limits `Logic.java:56`, decimal MB, measured `isPass:690` | Logic PASS; platform acceptance NOT TESTED |
| Batch queue | Yes | `Screens.java:5602`, durable queue, FGS | String-check only; device NOT TESTED |
| Smart Scan | Yes | `Store.scanAllVideos:509`, cancel + incomplete flag | NOT TESTED on real MediaStore |
| Trim (+lossless) | Yes | `Screens.java:4715`, stream copy `Engine.java:648` | NOT TESTED functionally |
| Resize | Yes, exactness defect D-14 | `Logic.java:2766` | Logic PASS |
| Speed | Yes | Sonic + SpeedChangeEffect `Engine.java:265` | NOT TESTED |
| Extract Audio (M4A) | Yes | `Screens.java:4739`, AAC copy | NOT TESTED |
| Convert | Yes, MP4 H.264/H.265 only, honestly labelled | `Logic.java:2484` | NOT TESTED |
| To GIF | Yes, real median-cut + LZW encoder | `GifEncoder.java:36` | Encoder logic PASS; visual NOT TESTED |
| Compare | Yes, back-route defect D-08 | `Screens.java:6149` | String-check only |
| Files / History / Search | Yes, delete-honesty defect D-18 | `Screens.java:983` | String-check only |
| Settings (deep, search, presets, filename builder) | Yes, one fake toggle D-07 | `Screens.java:1241` | String-check only |
| In-app updater | Yes, defects D-11/D-21 | `Updater.java`, `UpdateLogic.java` | Logic PASS; download/install NOT TESTED |
| Share-into-Zyro / Open-with | Yes, unbounded intake D-24 | Manifest filters, `MainActivity.java:241` | NOT TESTED |
| Premium | Honest "Coming soon", no purchase button — not fake, but a dead-end screen | `Screens.java:2165` | n/a |

**No fake or placeholder tool was found.** Every tool connects to real engine logic. The fake-control class exists only at control level (D-07 toggle, D-19 disabled-look controls).

## 4. What is verified sound (credit where due)

- Measured PASS/OVER with decimal-MB limits and unverified platform targets honestly flagged; never-bigger measured retries keeping the smallest file.
- Updater trust chain: host pin re-checked every download hop, size caps, package + exact versionCode + cert verification before install, downgrade/replay protection, fail-closed signing.
- No hardcoded secrets (pattern scan: 0 hits), no ads/tracking/analytics SDK, no advertising ID, generic User-Agent.
- English-only UI: PASS scan, no Roman Urdu in string literals. No tick marks on buttons/chips. Close+Cancel duplicate class verified fixed in v1.9.3 (`Screens.java:314` — Cancel only when a positive action exists).
- Ghost/blink code state: content alpha never animated, screen swap instant with synchronous old-tree removal, opaque sheets, press-scale disabled, persistent backdrop.
- Cursor/retriever/extractor release in finally blocks; durable queue escaping; interrupted-job honesty.

## 5. Security & privacy findings (summary; register §6)

Sound core: offline tools, GitHub-only network, HTTPS everywhere, cleartext off by targetSdk default, no custom TrustManager, read-only update FileProvider restricted to `cache/updates/*.apk`, sanitized output names (one exception D-23), MediaStore `IS_PENDING` publish with failure cleanup, originals never modified.

Gaps: exported MainActivity trusts unauthenticated notification extras (D-11, P1); update *metadata* redirects not host-pinned while download redirects are (D-21); PRIVACY.md claims a "Clear history" control that does not exist and does not disclose automatic launch + 15-minute checks or GitHub IP/UA visibility; in-app privacy text has drifted from PRIVACY.md (two sources of truth); legacy image-save path traversal on API 24–28 (D-23); unbounded share intake + persistable URI grants never released (D-24); dependency fetch without checksum verification (D-28); `ACCESS_NETWORK_STATE` unused; `file://` VIEW filter should be removed; filename in lock-screen notification without visibility control; `dataExtractionRules` missing so device-to-device transfer may carry data despite `allowBackup=false` (LIKELY). Metadata is unsigned — trust rests on GitHub TLS + host pin + APK cert gate; a compromised repo can phish prompts but cannot pass the cert check. Acceptable for this distribution model, recorded honestly.

## 6. Defect register (deduplicated, prioritized)

Severity: P0 = release-blocking/data-loss · P1 = correctness/trust/security, fix before next release · P2 = robustness/honesty/UX, fix in next batch · P3 = cleanup. **P0: none found.**

### P1 — 13 confirmed

| ID | Finding | Evidence | Class | Impact / root cause |
|---|---|---|---|---|
| D-01 | Pre-encode "PASS" badge from estimate, not measurement | `Screens.java:3383` shows literal PASS when `plan.feasible`; badge `Ui.java:646` | CONFIRMED | Headline promise is measured PASS; user told PASS before encode, final file may be over. Feasible-estimate reused as verdict |
| D-02 | Never-bigger estimate below encoder clamp floor | Estimate cap `Screens.java:3352` vs floor 400 kbps at 720p/1080p `Logic.java:483`, applied `Engine.java:283`; same class `Logic.java:1404,1495` | CONFIRMED | Worked example: 134 kbps source → estimate ≈120 kbps, real encode ≈442 kbps (~3.3×). Estimate is not the encode bitrate |
| D-03 | Fallback step 0 silently raises bitrate above target plan | `MainActivity.java:1862` applies `Logic.fallbackBitrate:465` = max(chosen, w·h·fps·0.04) → 1.11 Mbps @720p30 regardless of a 400 kbps plan | CONFIRMED | First encode blows the promised limit; wastes a full encode, PASS depends on one retry |
| D-04 | Cancel/timeout abandons live Transformer + poller | `Engine.java:159` throws without cancelling/nulling transformer; 400 ms poller `Engine.java:319` keeps reposting | CONFIRMED code, LIKELY device impact | Next job starts a second Transformer concurrently — codec contention, orphan file, battery burn |
| D-05 | Platform correction is exactly one retry, then PASS can fail | `MainActivity.java:1948` single corrected encode; honest "Still over" note `:2139` | CONFIRMED | Combined with D-01/D-03, promised PASS frequently depends on one shot. Retry bitrate may use D-03-inflated value |
| D-06 | Copy-original silently discards user edits | `Screens.java:3366,3625` already-under copy ignores aspect/mute/height/fps/volume; `MainActivity.java:2087` cropped output ≥ input returns uncropped original; spec line `MainActivity.java:2182` is spec-derived, never probed from output | CONFIRMED | Result is not what was previewed; spec line can claim H.265 for an AV1 copy |
| D-07 | Fake toggle: "Space saved on Home" | `Screens.java:1425`; `showSavedHome` read nowhere else; Home stats always built `:618` | CONFIRMED | Dummy control — zero-compromise violation |
| D-08 | Compare-from-Result Back goes to Setup, not Result | `result()` `Screens.java:6090` never updates `currentScreenRebuild`; push at `:6351`, stack `MainActivity.java:99` | CONFIRMED | Back-one-level broken; lands on finished job's setup |
| D-09 | Presets-from-Setup: header back ≠ system back + phantom back press | `Screens.java:3053,3203` vs header `settingsPage:1396`; stack push `MainActivity.java:103` | CONFIRMED | Loses video/setup; next Back press swallowed. Milder same class: hub Presets/History tiles |
| D-10 | Toasts deleted by following navigation | `setScreen` clears toast `MainActivity.java:687`; callers toast-then-navigate `Screens.java:5117,2287,6014`, `MainActivity.java:1220` | CONFIRMED | No confirmation for reset/save/remove/cancel |
| D-11 | Exported MainActivity trusts notification extras | `MainActivity.java:2943,2980,2960`; manifest exported=true | CONFIRMED | Any app can trigger update download or installer prompt. Silent install impossible (cert gate + system confirm); prompt spam/social engineering possible |
| D-12 | Signed-release CI workflow cannot pass for v1.9.3 | `release.yml:54` expects `RELEASE_NOTES_1.9.3.md` (actual: `RELEASE_NOTES_v1.9.3.md`) and `versionName:`/`versionCode:` lines the notes lack | CONFIRMED | Release automation FAIL; only manual path ships; workflow's other gates never execute |
| D-13 | Regression suite compiles 3/14 source files; rest string-matched | `run-tests.sh` compiles Logic/UpdateLogic/GifEncoder only; 20/44 tests use `contains(...)` on uncompiled files | CONFIRMED | Proves text presence, not behaviour. Behaviour break keeping the string passes |

### P2 — 31 confirmed/likely (grouped)

| ID | Finding | Evidence | Class |
|---|---|---|---|
| D-14 | "Exact" resize silently align-16-down (1000×562 → 992×560, no note); `encodeSize` only even-aligns; small sizes distorted | `Logic.java:338,456`, `MainActivity.java:1862` | CONFIRMED |
| D-15 | Fallback mutates settings partly unreported: audio forced 128k can blow limit, fps/volume resets not in note, crop-clear overwritten, "speed reset" note false, Extract-Audio "software decoder" step fake | `Logic.java:400,2525,626`, `Engine.java:407`, `MainActivity.java:1824` | CONFIRMED |
| D-16 | Encoder capability maths invents composite encoder: range intersection across all encoders, AAC floor seeded 192k, summary merges maxes from different encoders | `Engine.java:459,498,543` | CONFIRMED |
| D-17 | Stream-copy silent losses: extra audio/subtitle tracks dropped, PTS clamp duplicate-0, no output track/duration verification, rotation likely lost | `Engine.java:684,755,771` | CONFIRMED code, LIKELY impact |
| D-18 | Files Delete can lie: resolver failure swallowed, history removed, "Deleted." toast; Share/Open error conflation; Result Share no try/catch (crash risk LIKELY) | `Screens.java:1152,1184,6028` | CONFIRMED |
| D-19 | Disabled-look silent controls: Setup primary clickable-toast not marked disabled, advanced chips toast, sample button silent, Batch Move-at-ends no visual change, single-item batch unremovable, "Compress 0 videos" live, volume slider live while muted | `Screens.java:2760,2822,3482,3750,5439,5549` | CONFIRMED |
| D-20 | Duplicate actions on same screen: Home primary + Quick row identical; Setup two Trim buttons; Result PASS badge ×2 and "% smaller" ×3 | `Screens.java:636,646,2999,3599,5884,5904,5937` | CONFIRMED |
| D-21 | Update metadata redirects not host-pinned (download redirects are) | `Updater.java:853` followRedirects true vs `:871` manual pin | CONFIRMED code |
| D-22 | Privacy text inaccurate: non-existent "Clear history", undisclosed auto-check cadence, in-app copy drifted | `PRIVACY.md:52`, `Screens.java:2406` | CONFIRMED |
| D-23 | Legacy image-save path traversal via unsanitized display name (API 24–28) | `MainActivity.java:852,975`, `Store.java:344` | CONFIRMED code path |
| D-24 | Unbounded share intake; persistable grants never released (512-grant ceiling) | `MainActivity.java:241,1054` | CONFIRMED |
| D-25 | GIF keyframe-snapped frames, silent truncation reported as full success, retry overwrites good GIF, retriever per frame | `Store.java:450`, `GifEncoder.java:57`, `MainActivity.java:2486` | CONFIRMED |
| D-26 | Save path never verifies saved file length or IS_PENDING publish; PASS from pre-save tmp length; no free-space precheck (~3× output needed) | `Store.java:382`, `MainActivity.java:2131` | CONFIRMED |
| D-27 | Queue persistence edges: restore auto-runs on open, death-after-save duplicates output, synchronous commit of ≤500 records on main thread, corrupt history entry empties list | `MainActivity.java:1473,1687`, `Store.java:609` | CONFIRMED/LIKELY |
| D-28 | Dependency fetch no checksum/signature, no lockfile, silent POM-skip; CI actions unpinned by SHA | `tools/fetch_deps.py:31,76`, `release.yml` | CONFIRMED |
| D-29 | FGS start-failure keeps service alive non-foreground; `update()` never re-asserts foreground | `JobService.java:88,192` | LIKELY, device test needed |
| D-30 | Theme/config change ejects user to hub/Files/Settings-list, losing Setup/Tool/Batch state | `MainActivity.java:209` | CONFIRMED |
| D-31 | Activity "Compress a video" goes Home instead of picker; headline always "In progress." | `Screens.java:833,967` | CONFIRMED |
| D-32 | Edit-preset validation destroys input: sheet dismisses before validating, error toast then cleared (D-10) | `Screens.java:314,1735` | CONFIRMED |
| D-33 | Predictive-back preview translates+scales whole screen 28dp/0.96 — the travel-over-backdrop class previously read as ghost; dock moves too | `MainActivity.java:190`, `Ui.java:904` | CONFIRMED code, feel NOT TESTED |
| D-34 | Update banner/toast overlap dock/action area by design (104dp pin); banner buttons keep old palette after theme switch | `MainActivity.java:605,3192,3260` | CONFIRMED |
| D-35 | Accessibility: banner buttons 44dp, trim handles 18dp, wipe 38dp (<48dp targets) | `MainActivity.java:3234`, `Screens.java:4855,5807` | CONFIRMED |
| D-36 | Contrast: coral small text on light card 3.03:1, white on coral 3.10:1, gradient end 2.83:1 — fail WCAG small-text 4.5:1 (dark theme passes) | Hex values `Ui.java:245,297`, `Screens.java:70` | CONFIRMED (computed) |
| D-37 | Missing/ambiguous content descriptions: repeated Share/Open/Delete without file context, toggle double-stops, selection by colour only, unlabelled sliders, toast no live region | `Screens.java:1131,2505,3030,5009`, `MainActivity.java:587` | CONFIRMED |
| D-38 | `./run-tests.sh` permission denied (exit 126, mode 660 both scripts); CI chmod masks it | File modes, run evidence §7 | CONFIRMED |
| D-39 | README Technical stale: "Version 1.9.1 (versionCode 40)" vs actual 1.9.3/41 | `README.md:81` | CONFIRMED |
| D-40 | `build-apk.sh:165` hardcoded 41/1.9.3 gate — next bump fails after signing | `build-apk.sh:165` | CONFIRMED |
| D-41 | No Gradle wrapper; AGP 8.13.2 vs local Gradle 8.7/8.10.2; README build command not reproducible | Repo listing, `README.md:85` | CONFIRMED |
| D-42 | No API 36 test anywhere; instrumented API 30 only, API 24 launch-smoke only | `.github/workflows/verify.yml` | CONFIRMED |
| D-43 | SmartScan dedupe by URI string double-counts same file via two volumes; dead selected-estimate code | `Store.java:577`, `Screens.java:5213` | CONFIRMED |
| D-44 | Edge inputs: trim forced ≥1000 ms past EOF, NaN accepted in time/MB parse, fake 1280×720 plans for audio-only/unknown dims via Batch/Scan | `Logic.java:338,1784,2093` | CONFIRMED |

### P3 — cleanup batch (~20, all CONFIRMED unless noted)

Dead screens/components (`heroCard`, `videoCard`, `emptyState`, `bigVideoCard`, `WaveView`, `iconTile`, `primaryButtonDisabled`, ~110 dead lines in `Ui.pressable`), dead scan logic (`if (true)` filter, unused tier/sort branches), duplicate info (Version ×3 in Settings, Batch count ×3, title+eyebrow repeat), player duplicate play controls + speed-chip desync, bell no-op on Activity itself, nested-scroll traps with invisible scrollbars, Scan actions at top of 60-row list with no sticky bar, Batch/Tool primary inside scroll vs Setup fixed bar, compare sound-chip rebuild loses position, changelog skips released versions and carries unverifiable claims ("smooth 60fps on every screen"), British/US spelling mix, tick instances remaining (scan checkbox, toggle knob, premium list, shield — flagged against user rule, not redesigned), `ACCESS_NETWORK_STATE` unused, cert compare first signer only, no exact apkSize/hash enforcement, FileProvider no canonical-path assertion, `file://` VIEW filter, lock-screen filename visibility, missing `dataExtractionRules` (LIKELY), Gradle-merge would add `WAKE_LOCK` (route divergence), `minifyEnabled false`, annotation+annotation-jvm duplicate dexing, manifest-vs-Gradle version split unchecked, stale v1.7.x strings in workflows/`ci-fix/`, LICENSE_LINES credits absent AndroidX Core/Lifecycle and omits shipped Kotlin/coroutines, suite aborts on first failure with no summary, back-debounce 450 ms may swallow fast second Back (LIKELY), banner "Later" during download doesn't say download continues.

## 7. Test evidence

| Check | Command / method | Result |
|---|---|---|
| Regression as documented | `cd ~/workspace/zyro-compress && ./run-tests.sh` | **FAIL** exit 126 permission denied (D-38) |
| Regression via interpreter | `bash ./run-tests.sh` | **PASS** exit 0 — 44/44 classes, **1,307 checks passed, 0 failed** (LogicTest 30, UpdateLogicTest 40, Fix150A/B/C 82/104/119, Ui193Test 10, DialogFixTest 5, …) |
| APK badging | `aapt2 dump badging` (build-tools 36.0.0) | **PASS** com.zyro.compress 41/1.9.3, min 24, target 36 |
| APK permissions | `aapt2 dump permissions` | **PASS** 12 permissions = manifest |
| Signature | `apksigner verify --verbose --print-certs` | **PASS** v2+v3, 1 signer, RSA 2048, cert SHA-256 `3a78375c…58a9d` |
| Cert = original key | Compare vs expected pin | **BLOCKED** this run (expected value in credentials outside repo, not read); build script enforces equality at build time |
| Zipalign | `zipalign -c -v 4` | **PASS** 53 entries |
| Size / SHA-256 | `ls -l`, `sha256sum` | **PASS** 4,395,583 bytes = update.json apkSize; hash §2 |
| Version consistency | update.json / gradle / manifest / changelog / release notes / README | **PASS** except README Technical stale (D-39) and release-notes format vs workflow (D-12) |
| Instrumented tests | 3 tests exist (2 engine transcodes, 1 theme screenshot count/size only) | **NOT TESTED** locally; CI API 30 only |
| Gradle build | — | **NOT TESTED** (read-only scope; no wrapper D-41) |
| Device install / smooth feel / encode on user videos | — | **NOT TESTED** — user verdict pending |

Coverage gaps (CONFIRMED): Engine H.265/audio/trim/speed/batch/cancel/retry/never-bigger untested functionally; Updater download/resume/verify/install untested; Store round-trip untested; JobService/FGS zero test references; UI flows string-check only; theme screenshots assert count/size, not content.

## 8. Performance — knowns and unknowns

Known (code): hardware encode path, sequential queue (correct per official Transformer guidance — concurrent exports on one instance unsupported, cancel promptly to free codecs), instant screen swap, no alpha animation, thumbnail cache, scroll restore pre-draw. Unknown (NOT TESTED, no invented numbers): startup time, frame times/jank on user device, memory/CPU/battery during encode, predictive-back preview feel (D-33), banner overlap feel (D-34), Home empty-scroll range (104dp forced bottom padding, LIKELY short empty scroll), synchronous queue commit jank (D-27). Phase 11 is BLOCKED until device/emulator measurement exists.

## 9. Research verification (Phase 3) — official primary sources, accessed 2026-12-29

| Question | Source | Conclusion |
|---|---|---|
| Media3 1.11.2 status | developer.android.com/jetpack/androidx/versions/stable-channel | **CONFIRMED latest stable** (2026-12-21 listing; no higher stable). Zyro is current, not behind. 1.12.0-rc02 referenced in androidx/media issue — LIKELY preview, no action |
| targetSdk 36 edge-to-edge | developer.android.com/about/versions/16/behavior-changes-16 | **CONFIRMED** opt-out deprecated and disabled; Zyro handles WindowInsets in code, device result NOT TESTED |
| Predictive back | Same + /guide/navigation/custom-back/predictive-back-gesture | **CONFIRMED** system animations default-on at target 36, `onBackPressed` not called; Zyro registers `OnBackInvokedCallback` — correct direction; progress-preview quality NOT VERIFIED (see D-33) |
| Large screens ≥600dp | behavior-changes-16 | **CONFIRMED** orientation/resizability restrictions ignored at target 36; Zyro large-screen behaviour NOT VERIFIED |
| FGS mediaProcessing | developer.android.com/develop/background-work/services/fgs/timeout + service-types | **CONFIRMED** correct type for transcoding, 6h/24h background limit, `onTimeout` must stopSelf; Zyro declares both types + handler — aligned (failure path D-29) |
| Notifications | developer.android.com notification-permission guide | **CONFIRMED** runtime permission since Android 13 incl. FGS; Zyro declares + requests in context — aligned |
| Photo picker | developer.android.com/about/versions/14/changes/partial-photo-video-access | **CONFIRMED** guidance: system photo picker needs no permission; Zyro picks via `ACTION_OPEN_DOCUMENT` and holds READ_MEDIA_VIDEO for Smart Scan — defensible for scan, behind for main pick flow |
| Transformer limits | developer.android.com/media/media3/transformer/supported-formats + troubleshooting | **CONFIRMED** output bounded by device MediaCodec encoders, no bundled software decoders, MP4 default muxer, HDR needs Android 13+ + device support, concurrent exports unsupported. Validates sequential queue + fallback design; AV1/format breadth is device-dependent |

BLOCKED/NOT VERIFIED: exact 1.11.2 per-fix changelog (version status verified, contents not); competitor internals (listing claims only). Note: `TOOL_COMPARE.md` is a v1.4.0-era historical report — several defects it lists are already fixed in v1.9.3; do not treat it as a current defect list.

## 10. Competitor gap analysis (Phase 4)

Sources: user reference notes (Compressor v1.6.5, CompressYourVideo v4.2.0 screenshots) + Play/official pages fetched 2026-12-29. Listing claims marked as claims; unverified cells NOT VERIFIED.

| App | Core | Platform presets | Batch | Tools | Offline proof | Ads/watermark | Size |
|---|---|---|---|---|---|---|---|
| **Zyro v1.9.3** | H.264/H.265+AAC Media3, fallback chain, **measured PASS/OVER + retry**, decimal MB | Platform Pass incl. WhatsApp 64MB/2GB doc, Discord+Nitro, X, Telegram, LinkedIn | Sequential queue, per-item PASS, FGS | Trim/Resize/Speed/Audio/Convert/GIF/Compare/Image/SmartScan/Files/deep Settings | On-device, no account/analytics; **declares INTERNET** (updater) — policy claim | None / none | **4.2 MB CONFIRMED** |
| Compressor | Hardware, presets, **AV1*** claim | 10MB GitHub … 8GB X Premium target presets | NOT VERIFIED | Deep settings/filename builder; tools NOT VERIFIED | **No internet permission** claim — OS-enforced | Ad-free claim | NOT VERIFIED |
| CompressYourVideo | H.264/H.265, Media3 **+ FFmpegKit** | 11 platforms with max sizes | Yes | Trim/Resize/Convert/Audio MP3·AAC·WAV/GIF/Speed/Compare/Scan | **No internet permission** claim — OS-enforced | None / none claim | NOT VERIFIED |
| Compress Video (psoffritti) | Quick/target/resolution, **snippet preview** claim | Gmail/WhatsApp/Outlook one-tap | Yes claim | Trim+mute | On-device claim; permission NOT VERIFIED | NOT VERIFIED | NOT VERIFIED (4.68★, 20K ratings fetched) |
| Panda | Codec change incl. **VP9** claim | Email/social positioning | Free 3 simultaneous claim | 9 containers, metadata preserve | Claim only | **Ads+promo free**, Premium removes | NOT VERIFIED (4.64★, 662K ratings) |
| Shrink MP4 (fighttech) | Constant-quality 1–10, **AV1**, HDR 10-bit, **test-run preview**, visual-match score claims | 18 presets, limit check, send-as-parts claims | Yes, batch report | Merge/crop/filters/captions/MP3/lossless trim | Internet for ads/analytics (admitted) | Free ≤720p, credits/ads above | NOT VERIFIED |

**Behind (evidence-classed):** AV1 encode (CONFIRMED gap — app scope, hardware permitting); format breadth MP4-only vs FFmpeg-class rivals (CONFIRMED; closing needs size/licensing decision); pre-commit sample/snippet preview + quality score (CONFIRMED feature absence); OS-enforced offline proof — both references claim no INTERNET permission, Zyro trades it for in-app updates (CONFIRMED); photo-picker primary flow (CONFIRMED vs guidance); distribution proof — no Play presence vs 20K–662K-rating incumbents (CONFIRMED); constant-quality mode/lossless trim/merge/crop (CONFIRMED absence, product call whether to chase); large-screen + predictive-progress verification (HYPOTHESIS until device check).

**Ahead:** measured PASS/OVER + auto-retry — no fetched competitor claims post-encode measured pass/fail with retry (CONFIRMED differentiator); no ads/watermark/credits/premium gate (CONFIRMED vs Panda/Shrink); tool breadth vs Compressor and Files/PASS + settings depth vs CompressYourVideo (CONFIRMED); platform currency vs official baseline (CONFIRMED; rival versions NOT VERIFIED, so no named-rival claim); 4.2 MB APK small in absolute terms (competitor sizes NOT VERIFIED, no comparative claim); signed in-app updater no-INTERNET rivals structurally cannot have (CONFIRMED, flip side of offline-proof gap).

## 11. Known limitations & blocked items

- Device visual/smooth feel, encode success/quality per codec, fallback efficacy, cancel latency, FGS behaviour API 35/36, rotation/HDR/odd dimensions, GIF quality, platform acceptance of PASS files: **NOT TESTED**.
- Cert-equals-original: **BLOCKED** this run (credentials outside repo not read; build-time pin exists).
- Performance benchmarks: **BLOCKED** — no measurement environment; none invented.
- Competitor sizes/quality/speed: **NOT VERIFIED** beyond fetched listing claims.
- FFmpeg/AV1-full-format decision (size/licensing) remains the user's product decision.
- Play Store presence / Play Protect friction: distribution decision, not code.

## 12. Ordered fix plan — Phases 5–16 with acceptance criteria

Design rule for every fix: **previous design/UI unchanged, no redesign** (user direction). Each fix ships with a regression test that fails before and passes after; string-matching tests are not acceptance evidence for behaviour fixes (D-13).

**Phase 5 — Architecture:** single back-route owner (header and system call same runnable per entry point); toast layer survives `setScreen` like banner; estimate pipeline single source = clamped encoder bitrate. *Accept:* D-08/D-09/D-10 route tests; estimate==encode-bitrate unit tests.
**Phase 6 — UI/UX system (audit fixes only):** wire or remove fake toggle (D-07); remove duplicate actions (D-20); real disabled states (D-19); banner 48dp + palette refresh (D-34/D-35). *Accept:* every visible control changes real state or is removed; no duplicate action pair on any screen (scan + manual list).
**Phase 7 — Core truth fixes:** PASS badge only from measured file, pre-encode label "Fits estimate" (D-01); estimates from clamp floor (D-02); density floor never above plan on attempt 0 (D-03); up to 3 measured Platform corrections keeping smallest (D-05); copy-original only when no edit requested, spec line probed or labelled "settings" (D-06); exact resize aligned at plan time and shown (D-14). *Accept:* worked-example tests (134 kbps source, 720p target plan, 1000×562 resize) pass; PASS never displayed pre-encode (code scan + test).
**Phase 8 — Robustness:** cancel watchdog force-cancel + poller removal + engine quarantine (D-04); fallback notes match behaviour, no fake software-decoder claim (D-15); per-encoder capability maths (D-16); stream-copy track/PTS/rotation verification (D-17); GIF closest-frame, actual-frame note, retry to separate tmp (D-25); saved-file length verification + free-space precheck (D-26); queue/history hardening (D-27); honest Delete/share errors (D-18); preset validation in place (D-32); theme-flip rebuilds current screen (D-30). *Accept:* cancel-then-next-job test; truncated-save simulation rejected; corrupt-history recovery test.
**Phase 9 — Integrations:** notification actions via non-exported trampoline or prompt-only extras (D-11); metadata redirect host pin (D-21); share intake cap + grant release/prune (D-24); legacy image name sanitization + canonical-path assert (D-23). *Accept:* external-intent trigger test shows prompt only, no download; redirect-to-foreign-host test rejected.
**Phase 10 — Security/privacy:** privacy text corrected + auto-check disclosure + single source for in-app copy (D-22); remove `ACCESS_NETWORK_STATE` and `file://` filter; `dataExtractionRules`; lock-screen notification visibility; deps SHA-256 manifest verified on fetch/build, CI actions pinned by SHA (D-28). *Accept:* PRIVACY.md claims each map to a real control/behaviour; tampered dep file fails build.
**Phase 11 — Performance:** measure on device/emulator first (startup, frame times, encode memory/battery), then optimize only measured bottlenecks; predictive-back preview feel decision from measurement (D-33). *Accept:* recorded numbers with environment; no claim without measurement. BLOCKED until device access.
**Phase 12 — Functional testing:** compile all 14 files in suite (javac against android.jar + deps) and replace string-matching with behaviour tests where feasible (D-13); instrumented coverage for H.265/audio/trim/batch/cancel/retry; API 36 emulator job (D-42); fix script exec bits (D-38). *Accept:* `./run-tests.sh` exit 0 as documented; coverage table per feature.
**Phase 13 — Independent forensic audit:** re-run 5-slice audit on fixed build; every D-item verified closed or explicitly carried. *Accept:* zero P1 open; P2 closed or user-accepted with reason.
**Phase 14 — Full regression:** complete suite + instrumented + upgrade-from-v1.9.3 data-intact test. *Accept:* all PASS, counts recorded.
**Phase 15 — Production build:** fix `release.yml` notes filename/format (D-12) or formally retire it for manual route; derive version gate from manifest (D-40); Gradle wrapper or documented canonical route (D-41); README version corrected (D-39). *Accept:* one canonical signed route produces APK; badging/apksigner/zipalign/SHA-256 recorded.
**Phase 16 — Final release verification:** publish only after Phases 13–15 PASS and user device check of smooth feel; update.json/README/changelog consistency scan. *Accept:* live feed + asset verified from outside; user verdict recorded. Never "perfect" before that verdict.

**Recommended next fix batch (one release):** P1 truth + navigation + security batch — D-01, D-02, D-03, D-05, D-06, D-07, D-08, D-09, D-10, D-11 — plus D-12/D-38/D-39/D-40 release-engineering quick wins. D-04 and D-13 in the same release if test harness allows, else immediately after. Design unchanged throughout.
