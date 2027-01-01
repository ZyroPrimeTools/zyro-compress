package com.zyro.compress;
import java.nio.file.*;
public class Tool01A1Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    // Preset mapping: High bitrate-only, Medium 1080p30, Low 720p30
    check(Logic.a1PresetResolutionChoice(Logic.A1_PRESET_HIGH)==0,"high orig res");
    check(Logic.a1PresetFpsChoice(Logic.A1_PRESET_HIGH)==0,"high orig fps");
    check(Logic.a1PresetResolutionChoice(Logic.A1_PRESET_MEDIUM)==1,"med 1080");
    check(Logic.a1PresetFpsChoice(Logic.A1_PRESET_MEDIUM)==2,"med 30");
    check(Logic.a1PresetResolutionChoice(Logic.A1_PRESET_LOW)==3,"low 720");
    check(Logic.a1PresetFpsChoice(Logic.A1_PRESET_LOW)==2,"low 30");
    // Target chips exact decimal MB
    check(Logic.A1_TARGET_NAMES.length==7,"7 chips");
    check(Logic.a1TargetBytes(0)==10_000_000L,"github 10");
    check(Logic.a1TargetBytes(1)==20_000_000L,"discord 20");
    check(Logic.a1TargetBytes(2)==25_000_000L,"email 25");
    check(Logic.a1TargetBytes(3)==50_000_000L,"stories 50");
    check(Logic.a1TargetBytes(5)==100_000_000L,"messenger 100");
    check(Logic.a1TargetBytes(-1)==0&&Logic.a1TargetBytes(99)==0,"chip oob");
    // Resolution choices never upscale
    check(Logic.a1ResolutionCap(0,1080)==0,"orig cap 0");
    check(Logic.a1ResolutionCap(1,2160)==1080,"1080 cap");
    check(Logic.a1ResolutionCap(1,720)==0,"no upscale 1080");
    check(Logic.a1ResolutionCap(2,1080)==810,"3/4 of 1080");
    check(Logic.a1ResolutionCap(3,1080)==720,"720 cap");
    check(Logic.a1ResolutionCap(3,480)==0,"no upscale 720");
    check(Logic.a1ResolutionCap(2,0)==0,"corrupt side");
    // Framerate capped at source
    check(Logic.a1Fps(0,60)==60,"orig fps");
    check(Logic.a1Fps(1,30)==30,"60 from 30 stays 30");
    check(Logic.a1Fps(1,120)==60,"60 cap");
    check(Logic.a1Fps(2,60)==30,"30 cap");
    check(Logic.a1Fps(2,0)==30,"unknown fps 30");
    // Audio bitrate choices + remove + no-audio
    check(Logic.a1AudioBitrate(0,128_000,true,false)==128_000,"orig audio");
    check(Logic.a1AudioBitrate(0,0,true,false)==192_000,"orig unknown 192");
    check(Logic.a1AudioBitrate(0,999_000,true,false)==320_000,"orig clamp hi");
    check(Logic.a1AudioBitrate(1,0,true,false)==160_000,"160");
    check(Logic.a1AudioBitrate(4,0,true,false)==64_000,"64");
    check(Logic.a1AudioBitrate(2,0,true,true)==0,"removed 0");
    check(Logic.a1AudioBitrate(2,0,false,false)==0,"no audio 0");
    // Volume clamp + gain
    check(Logic.a1VolumePercent(-5)==0,"vol floor");
    check(Logic.a1VolumePercent(250)==200,"vol ceil");
    check(Logic.a1VolumeGain(100)==1f,"gain 1");
    check(Logic.a1VolumeGain(50)==0.5f,"gain half");
    check(Logic.a1VolumeGain(200)==2f,"gain double");
    // Slider factors
    check(Logic.a1SliderFactor(0,false)<1.0,"less smaller");
    check(Logic.a1SliderFactor(1,false)==1.0,"balanced 1");
    check(Logic.a1SliderFactor(2,false)>1.0,"higher bigger");
    check(Logic.a1SliderFactor(0,true)<Logic.a1SliderFactor(1,true),"target less");
    check(Logic.a1SliderFactor(2,true)==1.0,"target higher full");
    // Quality plans: estimate live, dims/fps truth, never bigger plan
    Logic.A1Plan med=Logic.a1Plan(1920,1080,60,120_000,200_000_000L,
      13_000_000,128_000,true,Logic.A1_PRESET_MEDIUM,0,1,false,1,2,0,false);
    check(med.feasible&&med.estimateBytes>0,"med feasible");
    check(med.outWidth==1920&&med.outHeight==1080,"med dims");
    check(med.outFps==30,"med fps 30");
    check(med.estimateBytes<200_000_000L,"med smaller");
    Logic.A1Plan low=Logic.a1Plan(1920,1080,60,120_000,200_000_000L,
      13_000_000,128_000,true,Logic.A1_PRESET_LOW,0,1,false,3,2,0,false);
    check(low.outHeight==720,"low 720p");
    check(low.estimateBytes<med.estimateBytes,"low smaller than med");
    Logic.A1Plan high=Logic.a1Plan(3840,2160,30,120_000,800_000_000L,
      50_000_000,192_000,true,Logic.A1_PRESET_HIGH,0,1,false,0,0,0,false);
    check(high.outWidth==3840&&high.outHeight==2160,"high keeps res");
    // Slider changes estimate in quality mode
    Logic.A1Plan less=Logic.a1Plan(1920,1080,30,120_000,200_000_000L,
      13_000_000,128_000,true,Logic.A1_PRESET_MEDIUM,0,0,false,1,2,0,false);
    Logic.A1Plan higher=Logic.a1Plan(1920,1080,30,120_000,200_000_000L,
      13_000_000,128_000,true,Logic.A1_PRESET_MEDIUM,0,2,false,1,2,0,false);
    check(less.estimateBytes<med.estimateBytes,"less estimate smaller");
    check(higher.estimateBytes>less.estimateBytes,"higher estimate bigger");
    // Remove audio + no-audio plans carry zero audio
    Logic.A1Plan muted=Logic.a1Plan(1920,1080,30,120_000,200_000_000L,
      13_000_000,128_000,true,Logic.A1_PRESET_MEDIUM,0,1,false,1,2,0,true);
    check(muted.audioBitrate==0,"muted plan no audio");
    check(muted.estimateBytes<med.estimateBytes,"muted smaller");
    Logic.A1Plan silent=Logic.a1Plan(1920,1080,30,120_000,200_000_000L,
      13_000_000,0,false,Logic.A1_PRESET_MEDIUM,0,1,false,1,2,0,false);
    check(silent.audioBitrate==0&&silent.feasible,"no-audio source ok");
    // Target plan exact: estimate never above chip
    for(int chip=0;chip<Logic.A1_TARGET_MB.length;chip++){
      Logic.A1Plan p=Logic.a1Plan(1920,1080,30,60_000,100_000_000L,
        13_000_000,128_000,true,Logic.A1_PRESET_CUSTOM,
        Logic.a1TargetBytes(chip),1,false,0,0,0,false);
      if(p.feasible)check(p.estimateBytes<=p.targetBytes,
        "target fits chip "+chip);
    }
    // Impossible target honest + smallest sensible
    Logic.A1Plan impossible=Logic.a1Plan(1920,1080,30,3_600_000,
      2_000_000_000L,13_000_000,128_000,true,Logic.A1_PRESET_CUSTOM,
      1_000_000L,1,false,0,0,0,false);
    check(impossible.impossible&&!impossible.feasible,"impossible flagged");
    check(impossible.smallestMb>1,"smallest above chip");
    check(Logic.a1TargetWarning(impossible,30),"warning impossible");
    Logic.A1Plan stepped=Logic.a1Plan(1920,1080,30,3_600_000,
      2_000_000_000L,13_000_000,128_000,true,Logic.A1_PRESET_CUSTOM,
      10_000_000L,1,false,1,2,0,false);
    check(Logic.a1TargetWarning(stepped,30),"warning stepped down");
    check(!Logic.a1TargetWarning(med,30),"no warning quality");
    // Corrupt probe: no invented plan, no crash
    Logic.A1Plan corrupt=Logic.a1Plan(0,0,0,0,0,0,0,false,
      Logic.A1_PRESET_MEDIUM,0,1,false,1,2,0,false);
    check(corrupt.impossible&&corrupt.estimateBytes==0,"corrupt honest");
    Logic.A1Plan nullish=Logic.a1Plan(-1,-1,-1,-1,-1,-1,-1,false,
      -99,-5,-1,true,99,99,99,true);
    check(nullish.impossible,"negative inputs safe");
    // Collections label
    check("Camera".equals(Logic.a1CollectionLabel("Camera","DCIM/Camera")),"bucket");
    check("WhatsApp".equals(Logic.a1CollectionLabel("","Movies/WhatsApp/")),"relpath");
    check("Videos".equals(Logic.a1CollectionLabel(null,null)),"fallback");
    // Progress + complete labels honest
    check(Logic.a1ProgressSizeLabel(5_000_000L,10_000_000L)
      .contains("so far"),"measured so far");
    check(Logic.a1ProgressSizeLabel(0,10_000_000L)
      .startsWith("Estimated"),"estimate labelled");
    check(Logic.a1CompleteLine(100_000_000L,40_000_000L)
      .contains("-60%"),"complete -60");
    check(Logic.a1CompleteLine(40_000_000L,50_000_000L)
      .contains("+25%"),"complete bigger honest");
    // Screen wiring: frames, real controls, no donate
    String screen=read("app/src/main/java/com/zyro/compress/"
      +"CompressVideoScreen.java");
    for(String need:new String[]{"Select a video to compress",
        "\"Videos\", \"Collections\"","Preview","Done",
        "Original","Estimated","\"Presets\", \"Video\", \"Audio\"",
        "\"High\"","Optimized bitrate only","\"Medium\"",
        "\"Low\"","Target Size Presets","Advanced Options","H.264",
        "Compat","H.265","Efficient","Resolution",
        "Framerate","Remove Audio","Audio Bitrate","Volume",
        "Start Compression","COMPRESSING VIDEO","Cancel",
        "Compression Complete!","Share","Saved",
        "Delete Original Video","Compress Another Video",
        "MediaRepository.loadKindEx","deleteRequest",
        "requestMediaConsent","currentJobTempFile",
        "spec.volumePercent","spec.exactLimit",
        "Logic.a1Plan"})check(screen.contains(need),
        "screen has "+need);
    check(!screen.toLowerCase().contains("donate"),"no donate");
    String screens=read("app/src/main/java/com/zyro/compress/Screens.java");
    check(screens.contains("CompressVideoScreen.show(a, info)"),
      "seeded route A1");
    check(screens.contains("CompressVideoScreen.showEmpty(a)"),
      "tile route A1");
    String engine=read("app/src/main/java/com/zyro/compress/Engine.java");
    check(engine.contains("new VolumeProcessor(spec.volumePercent / 100f)"),
      "volume gain real processor");

    // Owner device fix: estimate never bigger for presets,
    // target never fills the limit.
    Logic.A1Plan ownerMed=Logic.a1Plan(1920,1080,30,551_000,
      21_700_000L,300_000,128_000,true,Logic.A1_PRESET_MEDIUM,
      0,1,false,1,2,0,false);
    check(ownerMed.estimateBytes<21_700_000L,
      "owner medium estimate smaller "+ownerMed.estimateBytes);
    Logic.A1Plan ownerTarget=Logic.a1Plan(1920,1080,30,551_000,
      20_500_000L,300_000,128_000,true,Logic.A1_PRESET_CUSTOM,
      100_000_000L,1,false,0,0,0,false);
    check(ownerTarget.estimateBytes<=20_500_000L,
      "target100 does not fill "+ownerTarget.estimateBytes);
    check(ownerTarget.alreadySmaller,"already smaller flagged");
    Logic.A1Plan higherQ=Logic.a1Plan(1920,1080,30,551_000,
      21_700_000L,300_000,128_000,true,Logic.A1_PRESET_MEDIUM,
      0,2,false,1,2,0,false);
    check(higherQ.feasible,"higher quality feasible honest");
    for(int preset=0;preset<3;preset++){
      Logic.A1Plan pp=Logic.a1Plan(1280,720,30,600_000,
        15_000_000L,200_000,96_000,true,preset,0,1,false,
        Logic.a1PresetResolutionChoice(preset),
        Logic.a1PresetFpsChoice(preset),0,false);
      check(pp.estimateBytes<15_000_000L,
        "preset "+preset+" never bigger estimate");
    }
    // Ghost/state wiring regressions
    check(screen.contains("attrs.windowAnimations = 0"),
      "picker no window animation");
    check(screen.contains("paintSelection"),
      "picker selection in place");
    check(screen.contains("previewBtn.setEnabled(has)"),
      "preview disabled truly");
    check(screen.contains("doneBtn.setEnabled(has)"),
      "done disabled truly");
    check(!screen.contains("Tap to choose from your videos"),
      "empty extra line removed");
    check(screen.contains("Already smaller than this target"),
      "already smaller note");
    check(screen.contains("Less Space")
      &&screen.contains("Higher Quality"),"slider full labels");
    // Round2 owner: already under target keeps quality
    for(long tgt:new long[]{25_000_000L,50_000_000L,100_000_000L}){
      Logic.A1Plan under=Logic.a1Plan(1920,1080,30,551_000,
        21_700_000L,300_000,0,false,Logic.A1_PRESET_MEDIUM,
        tgt,1,false,1,2,0,false);
      check(under.outWidth==1920&&under.outHeight==1080,
        "under target keeps 1080 "+tgt+" "+under.outWidth);
      check(!Logic.a1TargetWarning(under,30),
        "under target no warning "+tgt);
      check(under.estimateBytes<=21_700_000L,
        "under target estimate sane "+tgt);
    }
    long prev=-1;
    for(int sl=0;sl<3;sl++){
      Logic.A1Plan mp=Logic.a1Plan(1920,1080,30,551_000,
        21_700_000L,300_000,0,false,Logic.A1_PRESET_MEDIUM,
        25_000_000L,sl,false,1,2,0,false);
      check(mp.estimateBytes>=prev,"slider monotonic "+sl);
      check(mp.estimateBytes<=25_000_000L,"slider under target");
      prev=mp.estimateBytes;
    }
    check(Logic.exactCorrectionDirection(10_000_000L,25_000_000L,1,1)==0,
      "upward correction bounded one");
    check(screen.contains("Improving quality"),"overall retry label");
    check(screen.contains("0xFFD8DCE8"),"disabled grey obvious");
    check(screen.contains("Ui.dp(a, 72), Ui.dp(a, 72)"),"v77 thumb 72 card");
    check(screen.contains("\u2192")||screen.contains("→"),"v77 original arrow estimated");
    check(screen.contains("% smaller"),"v77 percent smaller");
    check(screen.contains("Ui.solid(a,\n                    Ui.SELECTION_BLUE, 999)"),"v77 blue filled tab");
    check(screen.contains("Ui.solid(a, Ui.ACCENT_DEEP, 22)"),"v77 preset blue filled");
    check(screen.contains("checkBg.setColor(Color.WHITE)"),"v77 white check circle");
    check(screen.contains("s.cancelling = true"),"cancel real state");
    check(screen.contains("a.cancelJob()"),"cancel real job");
    check(screen.contains("a.hapticTick(v)"),"haptic kept");
    // Owner 2027-01-01: picker handle drag was decorative.
    check(Logic.sheetDragOutcome(120f,0f)==Logic.SHEET_DISMISS,
      "drag past threshold dismisses");
    check(Logic.sheetDragOutcome(50f,0f)==Logic.SHEET_SETTLE,
      "short drag settles");
    check(Logic.sheetDragOutcome(50f,1200f)==Logic.SHEET_DISMISS,
      "downward fling dismisses");
    check(Logic.sheetDragOutcome(20f,2000f)==Logic.SHEET_SETTLE,
      "tiny drag never dismisses");
    check(Logic.sheetDragOutcome(0f,-2000f)==Logic.SHEET_SETTLE,
      "upward fling never dismisses");
    check(Logic.sheetDragHeightDp(400f,-100f,400f,600f)==500f,
      "drag up expands");
    check(Logic.sheetDragHeightDp(400f,-999f,400f,600f)==600f,
      "expand clamped");
    check(Logic.sheetDragHeightDp(600f,999f,400f,600f)==400f,
      "shrink clamped at collapsed");
    check(Logic.sheetDragTranslationDp(600f,100f,400f)==0f,
      "shrink eats drag first");
    check(Logic.sheetDragTranslationDp(600f,300f,400f)==100f,
      "leftover drag moves sheet");
    check(Logic.sheetDragTranslationDp(400f,80f,400f)==80f,
      "collapsed drag moves sheet");
    check(Logic.sheetSnapHeightDp(520f,0f,400f,600f)==600f,
      "snap expanded past half");
    check(Logic.sheetSnapHeightDp(450f,0f,400f,600f)==400f,
      "snap collapsed under half");
    check(Logic.sheetSnapHeightDp(450f,-1200f,400f,600f)==600f,
      "fling up expands");
    check(screen.contains("Ui.sheetHandle(a, a.palette)"),
      "picker real handle zone");
    check(screen.contains("attachPickerDrag(handle)"),
      "picker drag wired expandable");
    String uiSrc=read("app/src/main/java/com/zyro/compress/Ui.java");
    check(uiSrc.contains("attachSheetDrag"),"shared sheet drag");
    check(uiSrc.contains("getScrollY() <= 0"),
      "grid top pull hands to sheet");
    check(uiSrc.contains("setCanceledOnTouchOutside(true)"),
      "outside tap closes sheet");
    String screensSrc=read(
      "app/src/main/java/com/zyro/compress/Screens.java");
    check(screensSrc.contains("Ui.attachSheetDrag(dialog, card, null"),
      "all sheetDialog sheets drag");
    String fmSrc=read(
      "app/src/main/java/com/zyro/compress/FileManager.java");
    check(fmSrc.contains("Ui.attachSheetDrag(dialog, card, sheetScroll"),
      "select folder sheet drag");
    // Owner 99% Saving stuck 2027-01-01.
    check(Logic.a1SavingSizeLabel(9_500_000L,9_500_000L)
      .indexOf("Estimated")<0,"saving label real bytes");
    check(Logic.savingTimeoutMs(9_500_000L)>=25_000L
      && Logic.savingTimeoutMs(9_500_000L)<=180_000L,
      "saving watchdog bounded");
    check(Logic.savingTimeoutMs(10_000_000_000L)==180_000L,
      "saving watchdog cap");
    String mainSrc=read(
      "app/src/main/java/com/zyro/compress/MainActivity.java");
    check(mainSrc.contains("zyro-saver"),"watched saver thread");
    check(mainSrc.contains("saver.join(250)"),
      "cancel polled during saving");
    check(mainSrc.contains("currentJobTempFile = tmp;"),
      "live size finished file");
    String svSrc=read(
      "app/src/main/java/com/zyro/compress/SaveVerify.java");
    check(svSrc.contains("getStatSize"),
      "stat verify no full re-read");
    check(!svSrc.contains("long actual = readableBytes"),
      "no blocking re-read verify");
    check(svSrc.contains("zeroReads"),"zero-read guard");
    check(screen.contains("setProgressTintList"),
      "progress bar one blue");
        // Owner smoothness + frame audit 2027-01-01 23:07.
    check(screen.contains("NO alpha/translation/scale"),
      "tab content single-layer slide");
    check(!screen.contains("setDuration(230)"),
      "no travelling motion ghost");
    check(!screen.contains("OvershootInterpolator"),"no pop ghost");
    check(!screen.contains("tintBorder"),"no tint border ruined design");
    check(!screen.contains("optionRow"),"no radio option cards");
    check(!screen.contains("radioDot"),"no radio dot");
    check(screen.contains("Ui.solid(a, Ui.ACCENT_DEEP, 20)"),"v77 encoding blue filled");
    check(screen.contains("animateHeight(a, controls"),
      "audio collapse expand");
    check(screen.contains("\"Remove Audio\""),
      "remove audio row");
    check(screen.contains("new String[]{\"Original\", \"160\""),
      "audio chips v77 labels");
    check(screen.contains("sliderMax = 10000"),
      "target slider full control");
    check(!screen.contains("Custom chip"),
      "no separate custom button");
    // Owner screenshot: 20.6 MB value, thumb far left.
    // Thumb<->bytes are exact inverses over full range.
    long sMin=Logic.a1TargetSliderMinBytes(21_700_000L,551_000);
    check(sMin>0&&sMin<21_700_000L,"slider min feasible "+sMin);
    for(long b:new long[]{sMin,5_000_000L,10_000_000L,
        20_600_000L,21_700_000L}){
      int pr=Logic.a1TargetProgressForBytes(b,1000,sMin,21_700_000L);
      long back=Logic.a1TargetBytesForProgress(pr,1000,sMin,21_700_000L);
      check(Math.abs(back-b)<=Math.max(2000,b/200),
        "thumb matches MB "+b+" -> "+pr+" -> "+back);
    }
    int p206=Logic.a1TargetProgressForBytes(20_600_000L,1000,sMin,21_700_000L);
    check(p206>800,"20.6MB thumb near right not left "+p206);
    // Every video size: tiny, MB and multi-GB ranges adapt
    // and thumb<->bytes stay inverse at fine resolution.
    for(long src:new long[]{800_000L,18_400_000L,
        250_000_000L,5_000_000_000L,20_000_000_000L}){
      long mn=Logic.a1TargetSliderMinBytes(src,60_000);
      check(mn>0&&mn<src,"adaptive min "+src+" -> "+mn);
      for(long b:new long[]{mn,src/2,src}){
        int pr=Logic.a1TargetProgressForBytes(b,10000,mn,src);
        long back=Logic.a1TargetBytesForProgress(pr,10000,mn,src);
        check(Math.abs(back-b)<=Math.max(2000,b/500),
          "all-size thumb matches "+src+" "+b+" -> "+back);
      }
      Logic.A1Plan half=Logic.a1Plan(1920,1080,30,60_000,src,
        13_000_000,128_000,true,Logic.A1_PRESET_CUSTOM,
        src/2,1,false,0,0,0,false);
      check(half.estimateBytes>0&&half.estimateBytes<=src/2,
        "all-size estimate under target "+src);
    }
    check(Logic.a1TargetZone(0,1000)==0
      &&Logic.a1TargetZone(500,1000)==1
      &&Logic.a1TargetZone(1000,1000)==2,"slider zone labels");
    check(screen.contains("s.customTargetBytes = bytes"),
      "drag sets exact target");
    check(screen.contains("Target size not possible, tap for info"),
      "warning amber pill exact");
    check(screen.contains("Smallest sensible about"),
      "impossible estimate honest");
    check(screen.contains("\"Target too small\""),
      "start gated impossible");
    check(screen.contains("shownBytes[0] +="),
      "live MB counting eases");
    check(screen.contains("Ui.dp(a, 64), Ui.dp(a, 64)"),
      "progress thumb card v77");
    check(screen.contains("cancelBg.setStroke"),"red outline cancel v77");
    check(!screen.contains("0xFFC62828"),"no solid red cancel");
    check(screen.contains("closeSheet()"),"picker smooth close");
    check(screen.contains("tapping the chosen video"),
      "tap again direct setup");
    check(screen.toLowerCase().indexOf("coffee")<0,
      "no coffee donate");

    // Final polish: audit learnings, own implementation.
    check(impossible.suggestedTargetMb>1,"suggestion impossible");
    check(stepped.suggestedTargetMb>=15,
      "suggestion stepped meaningful jump "+stepped.suggestedTargetMb);
    check(Logic.a1SuggestedTargetMb(med)==0,"no suggestion quality");
    check(Logic.a1EditableTargetMb("25",10)==25,"editable mb");
    check(Logic.a1EditableTargetMb("0",10)==10,"editable floor fallback");
    check(Logic.a1EditableTargetMb("99999",10)==10,"editable ceil fallback");
    check(Logic.a1EditableTargetMb("abc",20)==20,"editable invalid");
    check(Logic.a1Filename("{name}_{preset}_{size}",
      "My Video.mp4","Medium",25_000_000L,1080,"20270101")
      .equals("My_Video_Medium_25MB.mp4"),"filename tokens");
    check(Logic.a1Filename("","a/b?.mp4","",0,0,"")
      .endsWith(".mp4"),"filename safe fallback");
    check(Logic.a1Filename("{unknown}","clip.mp4","",0,0,"")
      .equals("clip_compressed.mp4"),"filename unknown dropped");
    check(Logic.a1FailureReason("cancelled by user")
      .contains("cancelled"),"failure cancel plain");
    check(Logic.a1FailureReason("No space left")
      .contains("free space"),"failure space plain");
    check(Logic.a1FailureReason("java.lang.Exception: x")
      .contains("original video is safe"),"failure raw hidden");
    check(Logic.pressScale(true,false)==0.98f,"press scale soft");
    check(Logic.pressScale(true,true)==1f,"press reduced motion");
    check(Logic.pressScale(false,false)==1f,"press rest");
    check(Logic.PRESS_MOTION_MS>=150&&Logic.PRESS_MOTION_MS<=300,
      "press motion range");
    check(Logic.BORDER_MOTION_MS>=150&&Logic.BORDER_MOTION_MS<=300,
      "border motion range");
    check(screen.contains("enum Phase"),"single UiState phase");
    check(screen.contains("static final class UiState"),
      "single UiState object");
    check(screen.contains("s.plan = Logic.a1Plan"),
      "single CompressionPlan cached");
    check(screen.contains("cand.suggestedTargetMb"),
      "suggestion in custom sheet only");
    check(!screen.contains("Use \" + plan.suggestedTargetMb"),
      "no huge Use MB warning button");
    check(screen.contains("Compression Failed"),"failure screen");
    check(screen.contains("\"Try Again\"")
      &&screen.contains("\"Change Settings\""),
      "failure recovery");
    check(screen.contains("showToolSettings(a)"),"gear tool settings");
    check(screen.contains("Target size presets (MB)"),
      "editable presets gear");
    check(screen.contains("Filename pattern"),"filename gear");
    check(screen.contains("\"Save folder\""),"save folder gear");
    check(screen.contains("Haptic feedback"),"haptics gear");
    check(!screen.contains("Ui.pressScaleFeedback"),
      "no press scale ghost Tool1");
    check(!screen.contains("Ui.animateBorderIn"),
      "no border animation ghost Tool1");
    check(!screen.contains("Ui.softShadow"),
      "no elevation shadow ghost Tool1");
    check(screen.contains("a.hapticError()"),"error haptic");
    check(uiSrc.contains("pressScaleFeedback"),"ui press helper");
    check(uiSrc.contains("animateBorderIn"),"ui border helper");
    String storeSrc=read(
      "app/src/main/java/com/zyro/compress/Store.java");
    check(storeSrc.contains("a1TargetMb()"),"editable chips prefs");
    check(storeSrc.contains("a1FilenamePattern()"),
      "filename prefs");
    // Owner 2027-01-01 compact restore: previous proportions,
    // functional fixes kept, no truncation/oversized cards.
    check(screen.contains("a.prefs.a1TargetMb()[i] + \" MB\""),
      "target chip two line size");
    check(screen.contains("Logic.A1_TARGET_NAMES[i], 12"),
      "target chip two line name");
    check(!screen.contains("chip.setMinimumHeight(Ui.dp(a, 64))"),
      "target chip not tall card");
    check(screen.contains("\"1080p\","),
      "resolution reference pill row");
    check(screen.contains("\"60fps\", \"30fps\""),
      "framerate reference labels");
    check(screen.contains("styleReferenceTargetSeekBar(a, slider)"),
      "reference thick target slider");
    check(screen.contains("Ui.dp(a, 16)")&&screen.contains("Ui.dp(a, 44)"),
      "thick bar vertical handle");
    check(screen.contains("paintWarning.accept(live)"),
      "warning pill live while dragging");
    check(screen.contains("s.liveDetailText.setText(live.outWidth"),
      "live dims fps while dragging");
    check(screen.contains("\"H.264 (Compat)\""),
      "encoding reference chips");
    check(!screen.contains("0, Ui.dp(a, 72), 1f"),
      "option cards not oversized");
    check(screen.contains("seg.setBackground(Ui.glass(a, a.palette, 999))"),
      "v77 glass tab track");
    check(screen.contains("Ui.SELECTION_BLUE, 999)"),
      "picker selected blue visible");
    check(screen.contains("String detail = plan.outWidth"),
      "v77 estimate detail line");
    check(screen.contains("styleSlimSeekBar(a, volume)"),
      "volume slim slider");
    check(!screen.contains("LinearLayout dots"),
      "volume no oval dots");
    check(screen.contains("\"kbps\""),"audio kbps label");
    check(screen.contains("attachPickerDrag"),"drag kept");
    check(screen.contains("enum Phase"),"single state kept");
    // Android 7 API 24 startup guard: java.nio.file.Files is
    // API 26 and CrashReporter runs in onCreate, so no main
    // source may reference it; BackEvent (API 33) must not sit
    // in a MainActivity method signature either.
    String crashSrc=read(
      "app/src/main/java/com/zyro/compress/CrashReporter.java");
    check(!crashSrc.contains("java.nio.file"),
      "crash reporter API24 safe");
    check(crashSrc.contains("Logic.readFileBytes"),
      "crash reporter stream read");
    String mainActSrc=read(
      "app/src/main/java/com/zyro/compress/MainActivity.java");
    check(!mainActSrc.contains("BackEvent"),
      "no BackEvent signature API24");
    check(mainActSrc.contains("SDK_INT >= 30")
      &&mainActSrc.contains("HapticFeedbackConstants.CONFIRM"),
      "haptic confirm guarded");
    java.io.File tmpF=java.io.File.createTempFile("zyro","bin");
    Logic.writeFileBytes(tmpF,new byte[]{1,2,3});
    check(Logic.readFileBytes(tmpF).length==3,
      "API24 file bytes roundtrip");
    tmpF.delete();

    // Owner 2027-01-02: exact custom target typed MB/GB.
    check(Logic.a1ExactTargetBytes("12.5",false)==12_500_000L,"custom 12.5MB");
    check(Logic.a1ExactTargetBytes("0.5",true)==500_000_000L,"custom 0.5GB");
    check(Logic.a1ExactTargetBytes("1.5",true)==1_500_000_000L,"custom 1.5GB");
    check(Logic.a1ExactTargetBytes("12,5",false)==12_500_000L,"custom comma");
    check(Logic.a1ExactInputText(12_250_000L,false).equals("12.25"),"custom roundtrip text");
    check(Logic.a1ExactTargetBytes(Logic.a1ExactInputText(12_250_000L,false),false)==12_250_000L,"custom roundtrip bytes");
    check(Logic.a1ExactTargetBytes("",false)==-1,"custom empty");
    check(Logic.a1ExactTargetBytes("0",false)==-1,"custom zero");
    check(Logic.a1ExactTargetBytes("-1",false)==-1,"custom negative");
    check(Logic.a1ExactTargetBytes(".",false)==-1,"custom dot");
    check(Logic.a1ExactTargetBytes("1.2.3",false)==-1,"custom two dots");
    check(Logic.a1ExactTargetBytes("1e3",false)==-1,"custom exponent");
    check(Logic.a1ExactTargetBytes("NaN",false)==-1,"custom nan");
    check(Logic.a1ExactTargetBytes("101",true)==-1,"custom over cap");
    Logic.A1Plan cust=Logic.a1Plan(1920,1080,30,120_000,200_000_000L,
      13_000_000,128_000,true,Logic.A1_PRESET_MEDIUM,12_500_000L,1,false,1,2,0,false);
    check(cust.targetBytes==12_500_000L,"custom plan target exact");
    check(cust.impossible||cust.estimateBytes<=12_500_000L,"custom never above plan");
    check(screen.contains("customTargetBytes"),"custom bytes state");
    check(!screen.contains("customTargetMb"),"custom mb migrated");
    check(screen.contains("showCustomTargetSheet"),"custom sheet");
    check(screen.contains("sheetDialogValidated"),"custom validated sheet");
    check(screen.contains("Exact target size, tap to type MB or GB"),"target value tappable");
    check(screen.contains("opaque(a, page, col, scroll)"),"opaque setup surfaces");
    String engineSrc=read("app/src/main/java/com/zyro/compress/Engine.java");
    check(engineSrc.contains("postDelayed(again[0], 400)"),"cancel repeated real stop");
    check(mainActSrc.contains("Partial file must not survive"),"cancel partial delete");
    // Owner A-Z video v84: tick, ghost, warning, stuck screens.
    check(Logic.callbackMayNavigate("CompressVideoA1:setup:u","CompressVideoA1:progress"),"callback setup to progress");
    check(Logic.callbackMayNavigate("CompressVideoA1:setup:u","CompressVideoA1:complete"),"callback done complete");
    check(!Logic.callbackMayNavigate("CompressVideoA1:setup:u","Home"),"callback elsewhere toast");
    check(screen.contains("flatten(page)"),"flat opaque Tool1 layer");
    check(!screen.contains("Ui.ripple("),"no ripple ghost Tool1");
    check(screen.contains("boolean show = livePlan.impossible"),"warning impossible only");
    check(!screen.contains("s.tab != 1"),"no warning audio presets");
    check(screen.contains("Job already settled"),"cancel after done guard");
    // Owner v85 video: ghost was stacked dialogs + window
    // resize during picker drag, not paint. Architecture pins:
    check(screen.contains("dismissToolDialog(a)"),"one Tool1 dialog registry");
    check(screen.contains("registerToolDialog(a, dialog, null)"),"picker registered one dialog");
    check(screen.contains("toolPreviewSheet(a, bodyCol"),"preview stacked tracked");
    check(!screen.contains("preview.setOnDismissListener"),"preview never overwrites dismiss clear");
    check(screen.contains("Fixed full-screen window"),"picker window never resizes");
    check(screen.contains("ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f"),"picker scroll weighted footer visible");
    check(screen.contains("attachPickerDrag(handle)"),"picker local drag fixed window");
    check(!screen.contains("Ui.attachSheetDrag(dialog, sheet"),"picker no window-resize drag");
    check(screen.contains("scrollListTop()"),"picker tab list starts top");
    check(screen.contains("settleSheet(curDp, targetDp"),"picker settle one layer");
    check(screen.contains("toolSheet(a, \"Compress Video settings\""),"gear sheet registry");
    check(screen.contains("toolSheetValidated(a,"),"exact target sheet registry");
    check(screen.contains("new GridView(a)"),"picker recycling grid smooth scroll");
    check(screen.contains("new ListView(a)"),"collections recycling list smooth scroll");
    check(screen.contains("setScrollingCacheEnabled(false)"),"no bitmap scroll cache ghost");
    check(screen.contains("CellHolder"),"picker cell reuse holder");
    check(!screen.contains("Show more ("),"no show-more rebuild cap");
    System.out.println("Tool01A1Test PASS "+n);
  }
}
