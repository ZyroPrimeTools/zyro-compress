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
        "Compatibility","H.265","Efficient","Resolution",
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
    check(!screen.contains("thumbBox.setLayoutParams(new LinearLayout.LayoutParams(\n            Ui.dp(a, 72)"),"no heavy thumb card");
    System.out.println("Tool01A1Test PASS "+n);
  }
}
