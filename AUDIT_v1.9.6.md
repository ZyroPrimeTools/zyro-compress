# Zyro Compress v1.9.6 — Final Engineering Report

Standard: Universal Engineering Constitution v4.0.
User direction: add an Audio Tools section containing only
audio tools. Design identity, layout, logo, dock and Home
structure unchanged; polish within the approved design.
English-only UI, no tick marks on buttons/chips.

## Project / discovery
- Package com.zyro.compress, version 1.9.6, versionCode 44,
  minSdk 24, targetSdk 36, Media3 Transformer 1.11.2.
- Engine capability inspected first: Transformer with
  removeVideo, clipping, Sonic speed and PCM volume gain are
  already real; output audio mime is AAC in M4A only, so no
  MP3/WAV option is shown. Two independent audit slices
  (pipeline, UI/navigation) plus an independent re-audit.

## Audio Tools delivered
Entry: Compress hub tile "Audio Tools" (replaces the lone
Extract Audio tile, no duplicate destination) and the Files
Audio tab empty action. Hub contains only audio tools:
| Tool | Real behaviour | Status |
|---|---|---|
| Compress Audio | audio/* picker with probe, 32k-256k chips capped by encoder, default about half source rate, honest estimate, already-small warning, measured result, never-bigger smaller retry | IMPLEMENTED — VERIFICATION INCOMPLETE (device NOT TESTED) |
| Extract Audio | existing video-input flow reused, fast copy or exact re-encode with trim; volume/speed reset so fast copy cannot silently ignore them | IMPLEMENTED — VERIFICATION INCOMPLETE |
| Trim Audio | start/end sliders, exact m:ss fields, play-selection preview, AAC fast copy or exact re-encode | IMPLEMENTED — VERIFICATION INCOMPLETE |
| Convert Audio | to M4A AAC only, honest note, AAC fast copy or re-encode at chosen bitrate | IMPLEMENTED — VERIFICATION INCOMPLETE |
| Audio Speed | 0.1x-4x Sonic pitch-preserved, preview at chosen speed, new-length label | IMPLEMENTED — VERIFICATION INCOMPLETE |
| Volume | 10%-200% PCM gain, clipping warning above 100% | IMPLEMENTED — VERIFICATION INCOMPLETE |

Common: audio picker refuses unreadable or no-audio-track
files in plain English; player preview with honest source
meta (codec, kbps, size, duration, never 0x0); progress,
cancel, queue and one-level Back consistent with video
tools; free-space precheck and saved-file verification from
the shared pipeline; results saved to Music/ZyroCompress as
M4A, history in Files Audio tab, measured spec line
(M4A, AAC, duration, kbps) probed from the real output;
share/open from Result and Files; dark and light themes use
the existing palette and components; 48dp-class targets,
content descriptions on tiles and controls.

## Pipeline truth fixes in this release
- Never-bigger smaller-retry now fires only for compress
  modes; Trim, Convert, Speed and Volume honour the chosen
  bitrate exactly instead of silently degrading it.
- Fallback retries never raise the chosen audio bitrate and
  never reset the chosen volume on audio jobs.
- Audio result spec line is measured, never an H.265 claim;
  failure wording says audio, not video.
- Result headline is honest for edits that grow the file.

## Security / privacy
No new permissions (11 total, unchanged), no ads, tracking
or secrets. Audio files are processed on-device; internet
remains update-check only.

## Performance
No invented benchmarks. New screens reuse existing tiles,
chips, sliders and player; no new dependencies, APK growth
about 8 KB. Measured device performance: BLOCKED, no device.

## Testing
- ./run-tests.sh exit 0: 47 classes passed, failed none,
  approx 1,485 checks (80 new AudioTools196Test: bitrate
  plan, already-small, estimate, speed/volume maths, codec
  labels, trim bounds, Files routing, wiring guards).
- Full-source compile: 15/15 main sources PASS.
- Adversarial: NaN speed/estimate, reversed trim, unknown
  source bitrate, encoder cap below chips, no-audio-track
  refusal in code.
- Instrumented/device/API36 local: NOT TESTED / BLOCKED.
- Independent forensic re-audit (read-only child) found no
  Critical/High fake tool; its Medium/Low honesty findings
  were fixed before rebuild: audio-specific error advice,
  bitrate chips snapped/shown on Trim/Speed/Volume, float-PCM
  volume gain, result headline, Files Audio back tab,
  estimates on all audio tools, short-file trim bounds,
  slider accessibility labels, no dummy Convert chip, honest
  job status/retry count/notification, AAC filename token,
  picker probe guard, copy spec line.

## Build and CI
- dist/Zyro-Compress-v1.9.6.apk, 4,416,142 bytes.
- SHA-256 df7f0813074d950d73c0b0a46c361944d537b388aef953151f8786ddd0e21d54
- Badging com.zyro.compress 44/1.9.6, min 24, target 36,
  11 permissions. apksigner PASS v2+v3, 1 signer, original
  cert fail-closed gate. zipalign verification successful.
- README, update.json (apkSize + apkSha256), release notes
  and in-app changelog synced to v1.9.6/44.
- CI: NOT TESTED this run (parent publish route).

## Known limitations
Device visual, smooth feel, real MP3/M4A/WAV decode and AAC
encode, cancel latency, notification flow: NOT TESTED.
Volume gain applies to PCM16 and float-PCM decoder output;
other decoder encodings would pass audio unchanged (engine
caveat, device-dependent). Source kbps shown is container
bitrate, labelled "about". Multi-track audio: first track
only on re-encode. D-28 action SHA pinning, D-41 Gradle
wrapper, D-42 local API36 remain BLOCKED as documented in
AUDIT_v1.9.5.md. Publish not done here (parent browser route).

FINAL STATUS: IMPLEMENTATION COMPLETE — VERIFICATION INCOMPLETE
