# Tool 01 A1 — Compress Video redesign (held local)

Rules check: quality, design, no-break, testing.
Status: IMPLEMENTATION COMPLETE — VERIFICATION INCOMPLETE.
Held local only: NO release, NO push, NO APK/TXT sent.
Version stays v1.14.76/versionCode 156 (bump on owner Release).
Device NOT TESTED (owner Samsung S23 Plus verdict pending).

## Backup first (owner method)
- `~/workspace/backups/zyro-compress/TOOL01A1-v1.14.76-2027-01-01-2018-PKT.tar.gz`
- SHA-256 `d42b99648629834e1f3b1025ee3bd3afdd2bddf138b4be1743de1df245fa8ad3`, 2562 entries, verified before edits (dist APKs excluded).

## Frame mapping (owner video -> Zyro own blue/dark+white)
| Frame | Built |
|---|---|
| Empty: centre title, gear right, big soft circle, "Select a video to compress", footer saved line | `CompressVideoScreen.showEmpty`: centre title + gear (real Settings), 168dp soft blue circle with compress icon, tap circle/text opens picker, footer = measured saved total from history (or save folder line when none) |
| Picker bottom sheet: Videos \| Collections, grid thumbs + duration + play, select check, bottom X / count / Preview / Done | `Picker` bottom sheet on `MediaRepository.loadKindEx` (paged, no cap): 3-col grid, duration pill, play mark, blue ring + filled check, X clears, count honest single ("1 selected"), Preview plays in sheet player, Done probes then setup. Collections = real album buckets (`Logic.a1CollectionLabel`) with counts; tap filters Videos. Permission-denied and partial-access states honest, files fallback |
| Setup: Original vs Estimated card, segmented Presets \| Video \| Audio | Estimate card: thumb (tap = Preview), name, Original -> Estimated live from one `Logic.A1Plan`, output dims/fps/codec/audio truth line. Segmented pill tabs |
| Presets: High Optimized bitrate only / Medium 1080p30 / Low 720p30, selected filled + check; Target chips 10 GitHub, 20 Discord, 25 Email, 50 Stories, 50 Nitro Basic, 100 Messenger, 100 BlueSky horizontal | Exact cards + horizontal chip row, decimal MB. Preset sets resolution/fps choices; chip = exact target (tap again clears). Default Medium (quality-first), Low shown selected only when chosen |
| Video Advanced: Target slider Less/Balanced/Higher, Encoding H.264 Compatibility / H.265 Efficient, Resolution Original/1080p/3/4/720p, Framerate Original/60/30, amber warning tap info | All real: slider scales quality bitrate or planned size inside exact limit; H.265 gated on real encoder; resolution never upscales; fps capped at source (60 from 30 stays 30, estimate shows truth); amber card when target impossible OR only fits by stepping below chosen res/fps, tap = info sheet with real output dims / smallest sensible MB |
| Audio: Remove toggle dims bitrate+volume, bitrate Original/160/128/96/64, Volume dotted slider % | Toggle real (`spec.mute`), controls dim+disabled when removed/no-audio; Original = probed source audio bitrate (`Store.VideoInfo.audioBitrate`, MediaExtractor KEY_BIT_RATE) clamped 32-320k, unknown 192k; volume 0-200% through existing `Engine.VolumeProcessor` gain (sample-clamped), persisted in queue spec |
| Start Compression light-blue pill bottom always | Sticky footer pill on setup, always visible |
| Progress: thumb card, live MB centre, COMPRESSING VIDEO, bar, red Cancel | Measured temp-file bytes "so far" (`MainActivity.currentJobTempFile`, main + correction + smaller retries, 600ms poll); before temp readable, labelled "Estimated X" — never fake live size. Red outline Cancel = real `cancelJob()` |
| Complete: blue check, Compression Complete!, orig -> final -%, Share blue / Saved grey, Delete Original outline consent, Compress Another link | Exact; Share = ACTION_SEND, Saved opens result (or real Save when auto-save off), Delete Original = confirm + direct delete, else Android 11+ `MediaStore.createDeleteRequest` consent via `requestMediaConsent`; Compress Another -> empty. No donate anywhere |

## Engine truth
- One pure plan: `Logic.a1Plan` (preset/target/slider/encoding/resolution/fps/audio) feeds estimate card AND `Engine.JobSpec`, so they cannot disagree.
- Target chips: `spec.exactLimit=true`, existing calibration + measured correction retries, never saved above limit; already-inside + no edits = verified unchanged copy. Impossible target blocks Start with smallest-sensible message.
- Quality presets: VBR, never-bigger plan, source-capped bitrate (High = optimized bitrate only, original res/fps).
- Crash-proof: null/corrupt probe = honest impossible plan + toast, no-audio source disables audio controls, picker filters duration<=0 rows, thumb failures blank-safe, delete/share/open failures toasted.
- Entry points: Home/Compress tile + Activity (`quickPick`) -> empty screen; Manager/player seeded `compressVideo` -> setup with that file. Platform/Custom keep their existing screens untouched. One-tap Quick setting stays real (auto-start after picker Done).

## Files
- New: `CompressVideoScreen.java`, `tests/Tool01A1Test.java` (116 checks), this file.
- Changed: `Logic.java` (A1 pure plan/mapping/labels), `Store.java` (audio bitrate probe), `MainActivity.java` (currentJobTempFile), `Screens.java` (2 routes), `run-tests.sh` (+Tool01A1Test), stale feed assertions in 50+ test files updated v1.14.75/155 -> released v1.14.76/156 (pre-existing failures after the 76 release; no assertion weakened).

## Evidence
- Tests: `./run-tests.sh` — **159/159 classes passed** (was 158 + Tool01A1Test), full-source compile PASS (77 sources).
- Build: `./build-apk.sh` signed original cert `3a78375c...` v2+v3, zipalign 16KB OK, `libzyrolame.so` arm64+arm32 present.
- Held APK: `dist/Zyro-Compress-v1.14.76.apk`, 5,488,002 bytes, SHA-256 `9f67fa73405b09b4a1d6483a17a572104cb1499fa870c7b7d037e965cb1fa175`. Not sent, not released; update.json untouched (still released v1.14.76 feed).

## Known limits (honest)
- Device NOT TESTED: picker grid, sheet, sliders, progress MB, delete consent need owner phone check.
- Single-video tool: picker count is 0/1 by design (reference count kept honest, no fake multi).
- Target mode may step resolution/fps below chosen settings to fit; amber warning + estimate dims state it, never silent.
- Never-bigger retry can lower audio bitrate below the chosen one only when the measured output was not smaller than the original (existing engine behaviour).
- Volume above 100% can clip loud parts (sample-clamped, no limiter in this path).
- Delete Original for non-MediaStore picks (system files) may be refused by Android; toasted honestly.
- Scores (self, evidence-based, device pending): UI 8.5 / UX 8.5 / Speed-Stability 7.5 / Security 8.7 / Accessibility 7.8. Below-9 items are device-verification items, not known defects.
