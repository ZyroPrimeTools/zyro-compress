package com.zyro.compress;
import java.nio.file.*;
public class Step09Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    // Choice titles / availability gates
    check(Logic.codecChoiceTitle(0).equals("Compatible · H.264"),"title264");
    check(Logic.codecChoiceTitle(1).equals("Smaller · H.265"),"title265");
    check(Logic.codecChoiceTitle(2).equals("Smallest · AV1"),"titleav1");
    check(Logic.codecChoiceAvailable(0,false,false),"264 always");
    check(!Logic.codecChoiceAvailable(1,false,true),"265 no encoder");
    check(Logic.codecChoiceAvailable(1,true,false),"265 encoder");
    check(!Logic.codecChoiceAvailable(2,true,false),"av1 no hw");
    check(Logic.codecChoiceAvailable(2,false,true),"av1 hw");
    check(Logic.codecChoiceSub(2,false).contains("no hardware AV1"),"av1 honest");
    check(Logic.codecChoiceSub(1,false).contains("no H.265 encoder"),"265 honest");
    check(Logic.codecCompatibilityWarning(0).contains("old phones"),"compat264");
    check(Logic.codecCompatibilityWarning(2).contains("will not play"),"compatav1");
    // Remux gate matrix
    check(Logic.codecRemuxGate("video/avc",0,"audio/mp4a-latm",true,true,false,true),"remux264");
    check(Logic.codecRemuxGate("video/hevc",1,null,true,true,false,true),"remux265 noaudio");
    check(Logic.codecRemuxGate("video/av01",2,"audio/mp4a-latm",true,true,false,true),"remuxav1");
    check(!Logic.codecRemuxGate("video/hevc",0,"audio/mp4a-latm",true,true,false,true),"codec mismatch");
    check(!Logic.codecRemuxGate("video/avc",0,"audio/opus",true,true,false,true),"opus blocks");
    check(!Logic.codecRemuxGate("video/avc",0,"audio/ac3",true,true,false,true),"ac3 blocks");
    check(!Logic.codecRemuxGate("video/avc",0,null,false,true,false,true),"resize blocks");
    check(!Logic.codecRemuxGate("video/avc",0,null,true,false,false,true),"quality blocks");
    check(Logic.codecRemuxGate("video/hevc",1,null,true,true,true,true),"hdr copy keep");
    check(!Logic.codecRemuxGate("video/hevc",1,null,true,true,true,false),"hdr tonemap transcode");
    check(!Logic.codecRemuxGate("video/avc",0,null,true,true,true,true),"264 hdr never copy");
    check(!Logic.codecRemuxGate(null,0,null,true,true,false,true),"unknown codec no remux");
    // 10-bit profiles
    check(Logic.isTenBitSource("video/hevc",2,false),"hevc main10");
    check(Logic.isTenBitSource("video/hevc",8192,false),"hevc hdr10");
    check(!Logic.isTenBitSource("video/hevc",1,false),"hevc main 8bit");
    check(Logic.isTenBitSource("video/x-vnd.on2.vp9",2,false),"vp9 p2");
    check(Logic.isTenBitSource("video/avc",110,false),"avc high10");
    check(Logic.isTenBitSource("video/hevc",1,true),"hdr implies 10bit");
    check(!Logic.isTenBitSource(null,-1,false),"unknown not 10bit");
    // Plan errors
    check(Logic.codecPlanError(60000,2,true,false,0,1080)!=null,"av1 error");
    check(Logic.codecPlanError(60000,1,false,false,0,1080)!=null,"265 error");
    check(Logic.codecPlanError(60000,0,false,false,0,1080)==null,"264 ok no encoders");
    check(Logic.codecPlanError(60000,0,true,true,1080,1080)!=null,"upscale error");
    check(Logic.codecPlanError(0,0,true,true,0,1080)!=null,"unreadable");
    // Estimate
    check(Logic.codecEstimateBytes(true,50000000,0,0,60000,true)==50000000,"remux estimate source");
    long est=Logic.codecEstimateBytes(false,0,8000000,128000,60000,true);
    check(est>61000000&&est<64000000,"transcode estimate "+est);
    check(Logic.codecEstimateBytes(false,0,0,128000,60000,true)==-1,"estimate unknown");
    check(Logic.codecSuggestedBitrate(1080,30,2,"High")
      <Logic.codecSuggestedBitrate(1080,30,1,"High"),"av1 smaller bitrate");
    check(Logic.codecSuggestedBitrate(1080,30,1,"High")
      <Logic.codecSuggestedBitrate(1080,30,0,"High"),"265 smaller bitrate");
    // Warnings plain words
    String w=Logic.codecPlanWarning(0,false,true,false,true,"audio/opus",2,1);
    check(w.contains("converted to AAC"),"opus warning");
    check(w.contains("tone-mapped"),"hdr tonemap warning");
    check(w.contains("10-bit"),"10bit warning");
    check(w.contains("not kept"),"extra tracks warning");
    String wr=Logic.codecPlanWarning(1,true,false,true,false,"audio/mp4a-latm",1,0);
    check(wr.contains("Copy, no quality loss"),"copy label");
    check(Logic.audioNeedsTranscode("audio/opus"),"opus transcode");
    check(!Logic.audioNeedsTranscode("audio/mp4a-latm"),"aac copy");
    check(!Logic.audioNeedsTranscode(null),"no audio");
    // Wiring guards
    String engine=read("app/src/main/java/com/zyro/compress/CodecConvertEngine.java");
    check(engine.contains("implements ToolEngine"),"engine ToolEngine");
    check(engine.contains("\"codec\""),"engine id");
    check(engine.contains("probeSource"),"engine probe");
    check(engine.contains("KEY_PROFILE"),"profile probe");
    check(engine.contains("codecRemuxGate"),"remux gate");
    check(engine.contains("expectedOutputBytes"),"estimate gate");
    check(engine.contains("sourceInfoLine"),"source card line");
    String screens=read("app/src/main/java/com/zyro/compress/Screens.java");
    check(screens.contains("\"Video Codec\""),"header video codec");
    check(screens.contains("codecChoiceTitle"),"large choices");
    check(screens.contains("Copy · no quality loss"),"copy button");
    check(screens.contains("retainedCodecUri"),"retained state");
    check(screens.contains("retainedCodecScrollY"),"retained scroll");
    check(screens.contains("Always probe the"),"seeded probe fix");
    check(screens.contains("Convert more videos"),"batch preserved");
    check(screens.contains("Keep HDR"),"hdr chips");
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    check(main.contains("AV1 was refused"),"av1 fallback named");
    check(main.contains("actually"),"output codec mismatch note");
    check(main.contains("spec.remux"),"queue remux path");
    // Held version, feed untouched
    String gradle=read("app/build.gradle");
    check(gradle.contains("versionCode 166")&&gradle.contains("1.14.86"),"held version");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(mf.contains("versionCode=\"166\"")&&mf.contains("1.14.86"),"manifest held");
    check(read("update.json").contains("\"versionName\": \"1.14.85\""),"feed v1.14.85");
    check(Logic.CHANGELOG_LINES[30].startsWith("v1.14.56:"),"changelog top");
    System.out.println("Step09Test: "+n+" passed");
  }
}
