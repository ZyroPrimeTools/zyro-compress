# Dev Learnings Top 10 (2027-01-02, owner: khud ke liye best free se seekho)

Free official sources only. Principles seekhe hain, kisi ka code/assets/branding copy nahi.
Scope: Zyro Compress Tool 1 Compress Video pehle, baqi tools owner ke bolne par.
App abhi Java + Views hai (Compose nahi); Compose wali seekh Views par translate hogi,
framework badalna is seekh ka matlab nahi.

## 1. Material Design 3 (Google, official)
- Seekha: colour roles/tokens, type scale (sp), 4/8dp spacing, shape scale,
  tonal surface depth (shadow nahi), component states har ek ke:
  default/pressed/selected/disabled/loading/error.
- Tool 1 apply: ek blue role system dono themes; ad-hoc size/colour band;
  selected chip/tab dono themes mein saaf; disabled asal grey + tap band;
  card depth tonal, elevation shadow scroll mein ghost banata hai is liye nahi.

## 2. Samsung One UI Design (Samsung Developer, official)
- Source: https://developer.samsung.com/one-ui/index.html
- Seekha: 4 principles — focus on task, interact naturally, visibly comfortable,
  responsive. Screen viewing area (upar, sirf dekho) + interaction area
  (neeche, thumb reach). Focus blocks: grouped rounded card, ek nazar mein samajh.
- Tool 1 apply: title/estimate upar viewing, controls neeche interaction,
  Start Compression hamesha neeche thumb par; Original vs Estimated ek focus
  block; journey chhoti: video chuno -> size chuno -> compress -> done.

## 3. Material 3 Motion (easing/duration tokens)
- Seekha: duration bands short 50-200ms, medium 250-400, long 450-600;
  standard easing on-screen change, decelerate enter, accelerate exit,
  linear sirf progress. Motion continuity samjhaye, sajawat na ho.
  Reduced-motion setting ki izzat.
- Tool 1 apply: tab/chip selection 150-200ms se zyada nahi; sheet enter
  decelerate, exit accelerate; progress bar linear; koi bounce/travelling
  animation nahi jo ghost chhode; animation scale off ho to instant swap.

## 4. Android Accessibility (Android Developers, official)
- Source: https://developer.android.com/design/ui/mobile/guides/foundations/accessibility?authuser=4&amp%3Bhl=th
- Seekha: text sp mein, body 12sp se chhota nahi, contrast text 4.5:1,
  icon/surface 3:1, touch target kam az kam 48dp, TalkBack labels,
  decorative image description null, gesture hi wahid rasta na ho, haptic madad.
- Tool 1 apply: har chip/tab/slider 48dp; gear/back/picker icons par label;
  selected sirf rang se nahi, check/border se bhi; large font par text kata na ho;
  drag sheet ke saath tap se band karne ka rasta bhi ho.

## 5. Android App Quality / Measuring Performance (official)
- Source: https://developer.android.com/topic/performance/measuring-performance?auto_signin=false
- Seekha: cold start <500ms, warm <200, hot <150 goal; jank = frame time miss;
  90/120Hz devices par frame budget aur chhota; tab transition smooth, flicker
  nahi; measure karo guess nahi (Perfetto, Macrobenchmark, gfxinfo).
- Tool 1 apply: scroll/tab/slider par main thread par bhaari kaam nahi;
  thumbnail/probe background par; progress repaint sirf changed value par;
  ghost/lag ka ilzaam pehle frame evidence se, phir fix.

## 6. Jetpack Compose Performance + Views Rendering (official guidance)
- Seekha: chhota state change poori screen dobara na banaye; state wahi parho
  jahan zaroorat; release build par measure karo, debug par nahi;
  baseline profile critical journey ko pehle launch se tez karta hai.
- Tool 1 apply (Views translation): estimate badle to sirf estimate text
  update, poora setup rebuild nahi; slider drag par har frame full layout nahi;
  picker grid cells recycle/reuse, thumbnail cache; progress numbers tabular,
  layout hilay nahi.

## 7. Now in Android (Google official sample, Apache 2.0)
- Source: https://github.com/android/nowinandroid
- Seekha: official architecture, single UiState/unidirectional flow, design
  system module, screenshot tests (known-good screenshot se compare),
  test doubles mocks se behtar, benchmark + baseline profile module.
- Tool 1 apply: ek UiState + Phase (Empty/Setup/Running/Complete/Failed)
  pehle se hai, usi ko sakhti se rakho; har state ka known-good screenshot
  owner device se; UI change ke baad screenshot diff; fake mock PASS nahi.

## 8. Android Media3 Transformer (official docs + demo)
- Source: https://developer.android.com/media/media3/transformer/getting-started
- Seekha: EditedMediaItem + Transformer + Listener pattern; progress query
  poll; cancel export par hardware codec free karna zaroori; ek Transformer
  par concurrent export nahi, sequential; ExportResult asal size/bitrate deta hai.
- Tool 1 apply: Cancel asal Transformer.cancel + callback tak wait, partial
  delete, doosra encode tab tak block; complete screen measured MB
  ExportResult/file se, estimate kabhi asal keh kar nahi; ek waqt ek encode.

## 9. Android Testing: Macrobenchmark + Baseline Profiles (official)
- Sources: https://developer.android.com/topic/performance/benchmarking/macrobenchmark-overview
  aur baseline profile guide (developer.android.com).
- Seekha: startup/scroll/animation Macrobenchmark se measure; baseline profile
  ART ko critical path pehle AOT compile karwata hai; screenshot test regression
  pakarta hai; unit test logic, instrumented asal device behaviour.
- Tool 1 apply: plan/estimate/custom-size maths unit test; cancel/ghost/sheet
  device evidence owner Samsung par; har release se pehle same journey:
  select -> custom size -> start -> cancel, aur select -> compress -> complete.

## 10. Core App Quality Guidelines (Android Developers)
- Seekha: standard patterns ki izzat (Back, dialogs dismissable), minimum
  permissions, notifications sirf ongoing kaam ke liye, rotation/recents par
  state bache, light+dark dono readable, koi clipped text nahi.
- Tool 1 apply: Back hamesha expected kaam; permission sirf video parhne ki;
  progress notification sirf encode ke doran, cancel par khatam; theme badalne
  ya app background jaane par setup state na khoye.

## Distilled dev law (Tool 1)
1. Tokens pehle, ad-hoc size/colour baad mein kabhi nahi.
2. Viewing upar, interaction neeche, primary action thumb par hamesha.
3. Motion chhoti, token duration, ghost-free, reduced-motion safe.
4. 48dp, 4.5:1, sp text, TalkBack label, selected rang ke ilawa bhi dikhe.
5. Frame budget ki izzat: main thread halka, changed-only repaint, measure phir fix.
6. Ek UiState, ek plan, ek encode; estimate aur measured kabhi mix nahi.
7. Cancel asal band + partial delete + codec free, UI jhooti tasalli nahi.
8. Known-good screenshot diff har UI change par; last good design regress nahi.
9. Journey test har release: cancel wala aur complete wala, dono.
10. Standard Android behaviour ki izzat: Back, permission minimum, state bache.
