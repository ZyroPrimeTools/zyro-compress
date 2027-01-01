# Zyro Compress — Real Tools List (owner confirm ke liye)

Version checked: v1.13.6 (versionCode 76, LOCAL HELD), 2026-12-31. Published Latest v1.13.5 hai.
Checker: har tool ka route → picker → options → engine → progress/cancel → save verify → result code mein trace kiya.
**Pro ka matlab abhi sirf badge hai. Testing mein sab tools khule hain, koi lock nahi.**
Device par har tool ka final test owner ke phone par hoga — neeche "code PASS" ka matlab hai code ka rasta asal hai, nakli button nahi.

## Home aur Compress tabs (ab alag hain)
- **Home:** har tool ek hi jagah. Hero Video Converter + Smart Scan/Batch side, VIDEO 8, AUDIO 10, MORE 6 (Activity samet).
- **Compress:** sirf compress shortcuts: Compress Video, Platform, Custom, Smart Scan, Batch, Compress Audio, Image, phir asal saved stats. VIDEO/AUDIO/MORE dohraai hata di.
- **Files:** Zyro Compress ka apna gallery-grade Files manager (name exactly Files). Segmented Manager (Recent/Videos/Audio/Images/Folders, compact search/sort, date sections Today/Yesterday/date, edge-to-edge 4-column thumbnail grid, duration+play badge, audio tiles, tap preview, long-press multi-select, icon share/open/delete) | Finished (history outputs, horizontal tool chips, same grid, tap par icon-only Share/Open/Delete sheet, PASS badge, No finished task empty art).
- **Dock:** Samsung Gallery style floating pill. Scroll down par smooth hide, scroll up par wapas show, top par hamesha show, peeche koi strip nahi, selected pill + dot.
- **Developer:** Zayed Ali.
- **Home hero:** Video Converter. Tap par Files manager se video pick, phir Video to Audio convert, honest M4A. Compress Video tile Compress grid aur Home VIDEO section mein hai.

## Tools table

| # | Tool | Kaam / kis liye use hota hai | Features | Engine | Input → Output | Free/Pro | Checked |
|---|---|---|---|---|---|---|---|
| 1 | Compress Video | Video chhota karna | High/Balanced/Smallest, exact MB, Smart Best, sample, codec/resolution/fps/audio/aspect crop-blur-matte/volume | Media3 Transformer + MediaCodec hardware, CBR, calibration sample | Video → MP4 | Free | Code PASS, device NOT TESTED |
| 2 | Platform (Platform Pass) | WhatsApp/Discord waghera ki limit mein fit karna | 13 platform targets, measured PASS sirf asal file naap kar, 5 tak correction retry | Media3 + Logic.planEncode | Video → MP4 | Free | Code PASS (size PASS; duration/aspect limit text hai), device NOT TESTED |
| 3 | Custom | Apni exact MB size dena | 1–300 MB chips, slider, type karna, saare compress options | Media3 + planEncode | Video → MP4 | Pro badge, open | Code PASS, device NOT TESTED |
| 4 | Smart Scan | Phone ki bari videos dhoondhna | Biggest/Smallest/Longest/Name sort, multi-select, thumbnails | MediaStore scan | Library → list | Free | Code PASS, device NOT TESTED |
| 5 | Batch | Bohat si videos ek saath compress | Ek platform/quality sab par, per-item PASS/Over, retry, cancel-all | Media3 queue + foreground service | Videos → MP4s | Free | Code PASS, device NOT TESTED |
| 6 | Video Cutter | Video ka hissa kaatna | Filmstrip handles, m:ss time, play selection, lossless copy ya exact re-encode | Media3 clipping / stream copy | Video → MP4 clip | Free | Code PASS, device NOT TESTED |
| 7 | Video Merger | Videos jodna ek file mein | Order arrows, progress, cancel | Media3 EditedMediaItemSequence | Videos → MP4 | Pro badge, open | Code PASS, device NOT TESTED |
| 8 | Video Speed | Video slow/fast karna | 0.1x–4x, preview speed par, awaz pitch theek | Media3 SpeedChange + Sonic | Video → MP4 | Free | Code PASS, device NOT TESTED |
| 9 | Video Codec | Codec/format badalna imaandari se | H.264/H.265 MP4, quality, bitrate, resolution, same-codec remux copy | Media3 / stream copy | Video → MP4 | Free | Code PASS, device NOT TESTED |
| 10 | Resize | Video ka size (pixels) chhota karna | 2160–360p presets, 75/50/25%, custom W×H | Media3 Presentation | Video → MP4 | Free | Code PASS, device NOT TESTED |
| 11 | Video Converter (hero) | Video se awaz nikalna, ek hi jagah hero | Bitrate chips, fast-copy AAC, trim | Media3 removeVideo / stream copy | Video → M4A | Free | Code PASS, device NOT TESTED |
| 12 | Audio Cutter | Audio ka hissa kaatna | Sliders, m:ss, play selection loop, copy/re-encode | Media3 / stream copy | Audio → M4A | Free | Code PASS, device NOT TESTED |
| 13 | Audio Merger | Audio files jodna | Order arrows, mixed codec/rate chalti hai | PCM decode + resample + AAC encode | Audios → M4A | Pro badge, open | Code PASS, device NOT TESTED |
| 14 | To M4A | Audio ko M4A banana (nakli MP3 nahi) | Bitrate chips, AAC copy jab mumkin | Media3 AAC | Audio → M4A | Free | Code PASS, device NOT TESTED |
| 15 | Audio Speed | Awaz slow/fast, pitch theek | 0.1x–4x, preview | Sonic processor | Audio → M4A | Free | Code PASS, device NOT TESTED |
| 16 | Compress Audio | Audio file chhoti karna | Bitrate chips, estimate, never-bigger retry | Media3 AAC | Audio → M4A | Free | Bug mila aur fix hua v1.12.3, device NOT TESTED |
| 17 | Volume | Awaz tez/halki karna | 10–200%, clip warning | PCM gain | Audio → M4A | Free | Code PASS, device NOT TESTED |
| 18 | Fade | Awaz ahista shuru/khatam | Fade in/out 0–15s sliders | PCM gain ramp + AAC | Audio → M4A | Pro badge, open | Code PASS, device NOT TESTED |
| 19 | Cover | M4A par picture lagana | Picture pick, asal cover verify dobara parh kar | MP4 covr box edit | M4A + image → M4A | Pro badge, open | Code PASS, device NOT TESTED |
| 20 | Ringtone | Audio ko ringtone banana | Purani ringtone yaad rakhta hai, set verify | MediaStore + RingtoneManager | Audio → system ringtone | Free | Code PASS, device NOT TESTED |
| 21 | Reset Tone | Purani ringtone wapas | Ek tap restore | RingtoneManager | — | Pro badge, open | Code PASS, device NOT TESTED |
| 22 | Batch Audio | Bohat si videos ko audio banana | Per-file result, fail alag ginay jate hain | PCM/AAC, stream-copy jab mumkin | Videos → M4As | Pro badge, open | Bug mila aur fix hua v1.12.3, device NOT TESTED |
| 23 | GIF | Video se GIF banana | Trim, fps, width, colours, dither, target MB, preview | Frame grab + asal GIF89a encoder | Video → GIF | Free | Code PASS, device NOT TESTED |
| 24 | Image | Photo chhoti karna | 1920 cap, quality ladder, chhoti na ho to mana | Bitmap decode + JPEG | Image → JPG | Free | Code PASS, device NOT TESTED |
| 25 | Compare | Original aur compressed saath dekhna | Do player, saath play/seek, size/res chips, wipe | VideoView dual | 2 videos → view | Free | Code PASS, device NOT TESTED |
| 26 | Presets | Apni settings save karna | Quality presets, target MB presets, add/edit/delete | SharedPreferences | — | Pro badge, open | Code PASS, device NOT TESTED |
| 27 | Activity | Chal raha/queue/failed job dekhna | Progress card, queue, retry | Job queue + foreground service | — | Free | Code PASS, device NOT TESTED |
| — | Files > Finished | Finished files, share/open/delete (History tile duplicate hata) | Video/Audio/Image/GIF tabs, asal size, PASS badge | History store + MediaStore | — | Free | Code PASS, device NOT TESTED |

## Saath wale hisse
| Hissa | Kaam | Engine |
|---|---|---|
| File Manager | Recent/Videos/Audio/Images/Folders, search, sort, multi-select, preview, real thumbnails | MediaStore |
| Notifications | Chal raha job + finished history | History store |
| Premium | Pro tools ki list, testing mein sab khula, redeem baad mein owner confirm par | Display only abhi |
| Settings | General/Presets/Video/Audio/Theme/Updates/Premium/About, search | SharedPreferences |
| Updater | GitHub se naya version check/download/install | GitHub Releases + update.json |

## Checker mein mile aur v1.12.3 mein fix hue bugs
1. **Compress Audio** Home/Compress se khulta tha lekin andar "Save at 150% volume" button aur koi control nahi tha — naam ka mismatch tha. Fix ho gaya.
2. **Batch Convert** gallery save fail ho to bhi "saved" gin leta tha. Ab fail ginay jata hai.
3. **Merge/Fade/Cover/Batch outputs** Files/History mein ate hi nahi thay. Ab history mein likhe jate hain.
4. **Audio copy fast-path** size limit par planned audio rate ko hara deta tha, correction retry bhi kaam nahi karti thi. Ab limit par audio asal plan rate par encode hota hai.
5. **Platform** never-bigger retry se bahar tha. Ab shamil hai.
6. **Merger** "Drag" likha tha lekin drag tha nahi, sirf arrows thay. Text theek kar diya.
7. **Home aur Compress** ek jaisay thay. v1.12.6 duplicate audit mein Compress par sirf compress shortcuts reh gaye, baqi har tool sirf Home par ek jagah; hero/To Audio, History/Finished, hidden Audio Tools hub, do Premium screens aur dead homeLegacy hata diye. Activity Home MORE mein bahar aya.

## Sachi limits (chhupai nahi)
- PASS sirf size naap kar hai; platform ki duration/aspect shart text mein hai.
- Audio converter sirf M4A hai, MP3 encoder phone mein nahi, nakli MP3 nahi banaya.
- Cover sirf M4A par hai.
- Premium abhi khula hai; lock/redeem owner confirm ke baad lagega.
- Har tool device par owner test baqi hai.


## v1.13.0 manager + back audit
- Har tool route trace: Compress Video/Platform/Custom/Video Cutter/Video Speed/Video Codec/Resize/GIF/Video Converter/Compare/Batch/Add-more = manager videos only. Audio Cutter/To M4A/Audio Speed/Compress Audio/Volume/Fade/Ringtone/Cover audio = manager audio only. Image/Cover picture = manager images only. Audio Merger = audio multi, Video Merger/Batch Convert = video multi.
- System/device picker sirf picker top "Device" folder option se, sahi MIME type ke sath; default koi tool app se bahir nahi jata.
- Back step-by-step: dialog/preview, manager search/selection/folder/tab, Files Finished→Manager, Settings search/sub-page/Privacy/Presets, Setup/Tool/Result/Compare unique stack routes. Sirf Home exits.
- Tests: 73 classes PASS (Ui1130Test 30 checks). Device NOT TESTED.
