# Zyro Compress — har tool ka online top tools se one-by-one compare

> **Update 2026-12-29 (v1.6.2):** ye report v1.4.0 ki hai aur
> historical hai. Us ke baad Smart Scan cap, durable queue,
> Platform Pass limits, signing fail-closed aur Smart Best
> capability fix ho chuke hain. Current sach BUILD_NOTES.md aur
> RELEASE_NOTES_v1.6.2.md mein hai. Is report ko current defect
> list na samjho.

Date: 2026-12-29. Version checked: v1.4.0 code in
`~/workspace/zyro-compress/app/src`. Koi build, koi code change, koi
publish nahi hua. Ye sirf check aur result hai; kaam user ke kehne par
hoga.

## Sachai ka rule

- Hamari app ka asal code parha gaya hai, file/class evidence ke sath.
- Competitor ke options unki official listing, website ya official docs
  se verified hain. Source link har row mein hai.
- Competitor ki internal coding, smoothness, animation, asal speed aur
  output quality device par test nahi hui, is liye woh **NOT VERIFIED**
  hai. Listing ke "fast / high quality" daaway ko sach nahi mana gaya.
- Hamari smoothness/animation code se verified hai, device benchmark is
  check mein **NOT VERIFIED** hai.
- "Top" selection feature-set aur dedicated tool hone ki bunyaad par hai;
  independent ranking benchmark **NOT VERIFIED** hai.

Hamara common engine: Jetpack Media3 Transformer, hardware encoder,
H.264/H.265 + AAC (`Engine.java`), encoder fallback chain
(`Logic.fallbackSteps`), over-limit par ek auto-retry corrected bitrate
par, final file measure karke PASS/FAIL (`Logic.isPass`). Kamzori:
AV1 nahi, foreground service nahi, CRF/2-pass/SSIM nahi.

## Table

| Tool | Online top benchmark + source | Verdict | Exact missing / fix |
|---|---|---|---|
| Platform Pass | Compress Video - Resize Video https://play.google.com/store/apps/details?id=com.psoffritti.compress.video&hl=en_US ; ProMedia https://pro-media.io/video-compressor/ | Barabar, thoda peeche | Measured PASS + retry + already-under copy top hai. Missing: MB definition MiB hai (16 MB = 16.78 MB asal), platform decimal MB ginta hai, PASS ke bawajood reject ho sakta hai; default resolution auto step-down nahi, 4K bhi starved bitrate par encode hoga; Discord Nitro tiers nahi; TikTok/Instagram/YT limits source se NOT VERIFIED. Fix: decimal MB, bits-per-pixel auto resolution, tiers, limits date ke sath verify. |
| Quick Compress | Compress Video - Resize Video (upar wala); Video Compressor: Shrink Video listing | Barabar, naam ke hisab se peeche | Asal mein one-tap nahi, setup screen aati hai; output bara ho jaye to original wapas nahi milta; 70% ratio har video par zabardasti. Fix: pick karte hi auto-start option, never-bigger guard, source bitrate dekh kar ratio. |
| Custom Size | Compressor https://play.google.com/store/apps/details?id=compress.joshattic.us&hl=en-us&gl=us ; Panda https://play.google.com/store/apps/details?id=com.pandavideocompressor&hl=en_IN | Peeche | Clamp floor bug: 720p+ par kam se kam 400 kbps, lambi video + chhota target ho to output estimate se ~4x bara, retry bhi atka rahega. Slider aur KB/GB units nahi. Fix: floor ko resolution step-down se joro, estimate mein asal clamped bitrate, slider + units, boht under ho to quality-up retry. |
| Smart Scan | Batch Cleaner: Photos & Videos https://play.google.com/store/apps/details?id=com.filemendapp.recovery | Peeche | Sirf top 100, multi-select nahi, size-tier filter nahi, sort nahi, total reclaimable nahi, per-video saving estimate nahi, delete nahi, list virtualized nahi (RecyclerView nahi). Fix: checkbox + tier chips + selected total + Compress selected se Batch, pagination. |
| Batch | Video Converter & Compressor https://play.google.com/store/apps/details?id=com.androho.simplevideoconverter&hl=en&gl=us | Core barabar, options peeche | Per-item platform PASS plan hamari taqat hai. Missing: per-video settings, reorder, Add more, pause/resume, retry-failed, per-item progress, estimate crude 55% hai. Fix: Retry Failed + Add + reorder, asal per-item estimate, per-item override. Parallel encode nahi, sequential safe hai. |
| Smart Best | Video Compressor: Shrink MP4 https://play.google.com/store/apps/details?id=vn.fighttech.videocompressor | Peeche, clear | Sirf short-side dekhta hai; fps caller hamesha 0 bhejta hai, 60fps cap kabhi trigger nahi; size/duration parameters use hi nahi hote; source bitrate/codec/HDR nahi dekhta; encoder capability pehle check nahi. Fix: asal fps, source bitrate, already-efficient suggestion, capability check, 2-3 one-tap suggestions size ke sath. |
| Quality Guard | Video Compressor: Shrink MP4 (upar wala) | Peeche, clear | Sirf 3 text warnings; 250 kbps flat threshold resolution ke hisab se nahi; upscale warning dead code hai, kabhi aa hi nahi sakti; warning par bhi button chalta hai; sample/SSIM nahi. Fix: bits-per-pixel guard + one-tap fix button, 3-5s sample preview, bigger-than-input par Save copy. |
| Aspect Ratio | RatioCut https://apps.apple.com/ci/app/video-ratio-desk/id6843838317?l=en-GB | Peeche | Sirf center crop, 4 ratios; live crop preview nahi, pan/zoom nahi, blur/matte fit nahi, 4:3/21:9/custom nahi. Subject side par ho to kat jata hai. Fix: player par frame overlay + drag pan, Blur/Matte fit, zyada ratios. |
| Advanced Bitrate | HandBrake https://handbrake.fr/docs/en/latest/technical/video-cq-vs-abr.html | Peeche | Sirf 4 chips; Platform/Custom target mode mein chuna bitrate silently ignore hota hai, chip selected dikhta rehta hai; clamp silently badal deta hai; custom kbps/slider nahi. Fix: slider + numeric, effective bitrate display, target mode mein disable+wajah ya override+warning. Fake CRF label nahi. |
| Live Estimate | Compress Video - Resize Video (snippet encode); Compresso https://play.google.com/store/apps/details?id=com.technest.video.compressor.resize.video.video_compressor&hl=en&gl=us | Formula barabar, live/real peeche | Exact MB type karne par live update nahi, Apply dabana padta hai; clamp floor estimate mein nahi dikhta; ETA nahi; sample-measured nahi. Fix: typing par debounce live update, asal bitrate, sample calibration, ETA. |
| Player | VLC for Android https://www.videolan.org/vlc/download-android.html | Preview barabar, dedicated se peeche | Poster + reuse anti-blink acha hai. Bug: fullscreen se wapas position purani jagah reset. Speed, double-tap skip, auto-hide, buffering indicator nahi. Fix: pehle position bug, phir speed chip, double-tap, auto-hide. |
| Send Ready Report | Video Compressor: Shrink MP4 | Barabar, thoda peeche | Measured PASS honest hai. Report mein platform naam/limit nahi, output resolution/codec/fps/bitrate nahi, output re-read verify nahi, recipe save nahi. Fix: platform+limit line, spec row, integrity verify, compress again sharper/smaller. |
| Before/After Slider | JustCompare https://justcompare.app/video-compare | Peeche, bara gap | Asal wipe nahi, do static thumbnails ka alpha fade hai, same timestamp guarantee nahi. Fix: same-timestamp frames, draggable wipe divider, labels size/resolution ke sath. |
| Trim | LosslessCut https://github.com/mifi/lossless-cut/?tab=readme-ov-file | Peeche | Drag handles nahi, play-selection loop nahi, drag par player seek nahi, manual time nahi, frame step nahi, multi-segment nahi, hamesha re-encode. Fix: filmstrip handles + seek + loop, manual time, fast lossless trim jahan mumkin, trim+compress ek flow. |
| Resize | Video Resizer https://play.google.com/store/apps/details?id=com.swiperylab.videoresizer | Downscale barabar, options peeche | Exact output WxH nahi dikhta, estimate nahi, custom W/H nahi, percentage nahi, recent nahi, quality row nahi, batch nahi. No-upscale guard sahi hai. Fix: WxH + size display, custom fields, percentage, recent, options reuse. |
| Convert | Video Converter, Compressor (Inverse.AI) https://www.creatorforce.co/blog/best-video-converter-software-for-android/ | Peeche | Sirf H.264/H.265 MP4; MKV/MOV/WebM/AVI nahi, quality/bitrate/resolution control nahi, batch nahi, remux nahi; fallback codec/resolution chup chaap badal deta hai. Fix: sach label, quality options, same codec par remux, result note. Full formats = FFmpeg alag bara faisla. |
| Extract Audio | Video to MP3 Converter Cutter https://androidfit.com/best-android-app-to-convert-video-into-audio-for-free | Peeche + fake option bug | 320/256k chip hai lekin clamp max 192k, output cap ho jata hai. MP3/WAV/FLAC nahi, trim nahi, tags nahi, batch nahi. Fix: pehle clamp sach karo, phir MP3, trim, tags, stream-copy. |
| To GIF | GifLab https://www.yodabi.app/apps/giflab | Peeche | Apna encoder plus hai. Dithering nahi, exact end trim nahi, 24/30 fps nahi, colors option nahi, target MB nahi, preview nahi, reverse/boomerang nahi, frame timing exact nahi. Fix: dithering + colors, target-size auto, frame-accurate, preview, end handle. |
| Speed | Slow motion - slow mo, fast mo https://www.appbrain.com/app/slow-motion-slow-mo-fast-mo/slowmotion.speedup.slowdown.fastmotion | Peeche | Sirf 0.5-2x chips; preview chosen speed par nahi; fallback speed reset karke normal speed save kar sakta hai. Fix: 0.1-4x slider, preview usi speed par, fallback mein speed kabhi reset nahi. |
| Compare | Split Screen Player https://splitscreenplayer.com/ | Peeche | Drift correction nahi, seek nahi, mute nahi dono audio ek sath, metadata nahi, frame step nahi. Fix: shared seek, mute default ek ka, size/resolution chips, drift check. |
| Files Search/Filters | Files by Google https://play.google.com/store/apps/details?id=com.google.android.apps.nbu.files | Domain barabar, general peeche | PASS filter + saved summary hamari unique taqat hai. Sort nahi, type filter alag nahi, multi-select nahi, search har keystroke par poori screen rebuild. Fix: sort, Video/Audio/GIF filter, multi-select, in-place search. |
| Activity | HandBrake Queue https://handbrake.fr/docs/en/1.3.0/advanced/queue.html ; Media3 https://developer.android.com/media/media3/transformer/getting-started | Peeche | Queue nahi, doosra job reject; ETA nahi; foreground service nahi, app band ho to job risk; notification Cancel nahi; failed retry nahi. Fix: queue + ETA + foreground service + notification Cancel. Pause Media3 deta hi nahi, daawa mat karo. |
| Settings General | Android Developers https://developer.android.com/develop/ui/views/components/settings/customize-your-settings | Depth behtar, summary peeche | Filename builder + live preview + search aam settings se aage hai. Section subtitle mein current value nahi, search deep-link nahi, custom folder nahi. Fix: live summary, setting-level search, SAF folder. |
| Presets | Android Developers https://developer.android.com/develop/ui/views/components/settings/components-and-attributes | Barabar | Quality preset Add/Delete nahi; naam mein pipe likha jaye to encode tootega; duplicate naam allowed; validation message nahi. Fix: Add/Delete, sanitize, inline validation. |
| Settings Video | Material 3 https://m3.material.io/components/chips/accessibility | Barabar | Chip/slider 44dp, M3 48dp se kam; radio role nahi; H.265 tradeoff explain nahi; 360/240 nahi. Fix: 48dp, radio checked state, helper text. |
| Settings Audio | Material 3 https://m3.material.io/components/sliders/guidelines | Barabar | Wahi 44dp/radio; mute ON par bhi volume slider enabled; default 128k vs High preset 320k inconsistency. Fix: dependency disable, default align. |
| Appearance | Android Developers https://developer.android.com/develop/ui/views/theming/darktheme | Preview behtar, system sync peeche | Default Dark hai, recommended System nahi; Auto mein system theme badle to running app react nahi karta; Light user ko dark flash. Fix: default Auto/System, configuration handler, DayNight splash background. |
| Updates | Android Developers https://developer.android.com/guide/playcore/in-app-updates/kotlin-java | GitHub flow behtar | Banner, Later memory, resume, signature verify, dono feed sources top hain. What's new screen par nahi, auto-check interval vague hai. Fix: release notes dikhao, exact interval line. |
| Premium | Android Developers https://developer.android.com/google/play/billing/lifecycle/subscriptions | Honesty behtar, monetization peeche | Koi plan/price/purchase/restore nahi, lekin fake button bhi nahi. Fix jab live ho: Play Billing + restore + manage ek sath; us se pehle notify-me bhi nahi. |
| About | Official benchmark NOT VERIFIED | Barabar | Changelog, licenses, contact nahi. Fix: changelog + licenses row; contact tabhi jab real channel ho. |
| Privacy | Android Developers https://developer.android.com/privacy-and-security/declare-data-use | Detail behtar, formal peeche | 9 sections in-app top hain. Date nahi, contact nahi, hosted URL nahi. Fix: date + contact + GitHub Pages host. |
| Share Into App | Android Developers https://developer.android.com/develop/ui/compose/sharing/receive | Core barabar, polish peeche | SEND/SEND_MULTIPLE sahi hai. Open-with (ACTION_VIEW) nahi, ClipData fallback nahi, tool chooser nahi, Direct Share nahi. Fix: VIEW intent, ClipData, tool sheet. Chota kaam bara faida. |
| Home | Material 3 https://m3.material.io/components/navigation-bar/guidelines | Barabar | Nav sahi hai. Tool duplication 2-3 jagah, Recent tap sirf Files kholta hai, tab scroll save nahi, floating bar M3 full-width se deviation (brand choice). Fix: ek tool ek jagah, Recent direct open/share, scroll save. |
| Splash | Android Developers https://developer.android.com/develop/ui/views/launch/splash-screen | Peeche | Double splash: Android 12+ system splash ke baad custom splash ~1180ms artificial delay. Fix: system splash brand karo, custom hatao ya usi mein rakho, Home foran. |
| Back | Android Developers https://developer.android.com/guide/navigation/custom-back/predictive-back-gesture | Routing barabar, preview peeche | One-level sahi hai. Gesture ke dauran predictive preview animation nahi; targetSdk 34, Android 16 par onBackPressed band hoga; ek route origin bhool jata hai. Fix: progress preview, migration, origin yaad. |
| Toggles | Material 3 https://m3.material.io/components/switch/specs | Barabar | 52x32 exact, check/cross, Switch semantics. Pill touch target 32dp height, drag nahi, pressed handle nahi, TalkBack do focus stops mumkin. Fix: 48dp hit area, merge accessibility. |
| Animation | Material 3 https://m3.material.io/styles/motion/easing-and-duration | Safety behtar, expressiveness peeche | No-alpha ghost rule, reduce-motion, player reuse top soch hai. 160ms M3 range se tez, tab/forward/back ek jaisa travel. Fix: tab fade, forward slide, back reverse alag. Competitor animation NOT VERIFIED. |
| Haptics | AOSP https://source.android.com/docs/core/interaction/haptics/haptics-ux-foundation?authuser=5 | Discipline behtar, range peeche | Dedupe + do-level + toggle top hai. Success/error alag haptic nahi, slider tick nahi, job complete haptic nahi. Fix: CONFIRM/REJECT type, slider detent tick. |

## Overall sach

- Koi tool overall dedicated top se behtar nahi hai. Barabar/behtar
  hisse: Platform Pass measured PASS, Batch per-item PASS plan, Files
  PASS filter, Updates GitHub flow, Privacy detail, General filename
  builder, animation ghost safety, haptics discipline.
- Sab se peeche: Convert formats, Activity queue/foreground, Smart
  Best, Quality Guard, Before/After wipe, Trim, Extract Audio fake
  chip, Custom Size clamp floor, Splash double splash.
- Speed/quality/animation ka device benchmark dono taraf NOT VERIFIED
  hai, is liye in par jeet ka daawa nahi.

## Fix order tajweez (kaam user ke kehne par)

1. Sachai bugs: Extract 320k clamp, Advanced bitrate silent ignore,
   Speed fallback reset, decimal MB, Custom clamp floor, player
   fullscreen position, preset pipe naam.
2. Platform Pass resolution planning + Smart Best asal + Quality Guard
   bits-per-pixel + sample preview + live estimate.
3. Activity queue + ETA + foreground service; Share Open-with.
4. Before/After wipe + Compare sync; Trim handles/loop; Aspect preview.
5. GIF dithering/target; Convert quality/remux; Files sort/multi-select;
   Smart Scan select; Batch retry/add.
6. Splash system merge, Appearance System default, 48dp targets,
   predictive back preview, haptics success/error.
7. Bara faisla alag: FFmpeg full formats, AV1, Premium billing.
