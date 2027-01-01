package com.zyro.compress;
import java.nio.file.*;
public class Step01Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    // Planner budget: target - overhead - audio = video
    long[] b=Logic.bitrateBudget(10_000_000L,60_000,128_000);
    check(b[0]>0&&b[1]>0&&b[2]>0,"budget parts positive");
    check(b[1]==b[0]-128_000,"video = total - audio");
    check(b[2]==500_000L,"overhead reserve 5% normal");
    check(Logic.bitrateBudget(0,60_000,128_000)[1]==0,"zero target");
    check(Logic.bitrateBudget(10_000_000L,0,128_000)[1]==0,"zero dur");
    check(Logic.bitrateBudget(1_000_000L,60_000,10_000_000)[1]==0,
      "audio over budget floors video 0");
    // Matrix: feasible plan estimate never above target
    long[] targets={10_000_000L,25_000_000L,100_000_000L};
    int[][] dims={{1920,1080},{3840,2160},{1080,2400}};
    for(long t:targets)for(int[] d:dims)for(boolean h:new boolean[]{true,false}){
      Logic.TargetPlan p=Logic.planEncode(t,120_000,128_000,false,
        d[0],d[1],0,30,h);
      if(p.feasible)check(p.estimateBytes<=t,
        "plan fits "+t+" "+d[0]+"x"+d[1]+" h265="+h);
      check(p.outWidth>0&&p.outHeight>0,"plan dims");
      check(p.outWidth%2==0&&p.outHeight%2==0,"plan even dims");
    }
    // Portrait keeps portrait, aspect preserved
    Logic.TargetPlan port=Logic.planEncode(10_000_000L,60_000,
      128_000,false,1080,2400,0,30,true);
    check(port.outHeight>port.outWidth,"portrait stays portrait");
    // Tiny target steps resolution down from 1080p
    Logic.TargetPlan tiny=Logic.planEncode(2_000_000L,300_000,
      128_000,false,1920,1080,0,30,true);
    check(Logic.shortSide(tiny.outWidth,tiny.outHeight)<1080,
      "tiny target steps down");
    // Infeasible honest, smallest sensible MB
    Logic.TargetPlan no=Logic.planEncode(100_000L,3_600_000,
      128_000,false,1920,1080,0,30,true);
    check(!no.feasible,"impossible target infeasible");
    check(Logic.smallestSensibleMb(no.minEstimateBytes)>=1,
      "smallest sensible at least 1MB");
    check(Logic.smallestSensibleMb(10_000_001L)==11,"ceil MB");
    check(Logic.smallestSensibleMb(0)==1,"zero floor 1MB");
    // Exact never-above logic
    check(Logic.exactLimitKept(10_000_000L,10_000_000L),"equal kept");
    check(!Logic.exactLimitKept(10_000_001L,10_000_000L),"+1 fail");
    check(!Logic.exactLimitKept(0,10_000_000L),"empty fail");
    check(Logic.exactFailMessage(11_000_000L,10_000_000L)
      .contains("nothing over the limit was saved"),"fail msg");
    check(Logic.isPass(10_000_000L,10_000_000L),"pass equal");
    check(!Logic.isPass(10_000_001L,10_000_000L),"pass +1 no");
    // Calibration never raises, correction strictly lowers
    check(Logic.calibratedVideoBitrate(1_000_000,128_000,2_000_000,
      1_000,60_000,10_000_000L)<=1_000_000,"calib never raises");
    check(Logic.retryVideoBitrate(1_000_000,128_000,12_000_000L,10_000_000L)
      <1_000_000,"retry lowers");
    // AV1 gate: hardware + API29 only
    check(Logic.av1Offered(34,true),"av1 hw offered");
    check(!Logic.av1Offered(34,false),"av1 sw never");
    check(!Logic.av1Offered(28,true),"av1 old api no");
    // HDR transfer PQ/HLG only
    check(Logic.isHdrTransfer(6)&&Logic.isHdrTransfer(7),"hdr pq hlg");
    check(!Logic.isHdrTransfer(3)&&!Logic.isHdrTransfer(0),"sdr no hdr");
    // Thermal thresholds + messages
    check(!Logic.thermalBlocksEncode(2),"warm allowed");
    check(Logic.thermalBlocksEncode(3),"severe blocks");
    check(Logic.thermalBlocksEncode(6),"shutdown blocks");
    check(Logic.thermalWarning(0)==null,"cool no warn");
    check(Logic.thermalWarning(2).contains("warm"),"warm msg");
    check(Logic.thermalWarning(4).contains("too hot"),"hot msg");
    // Encode time estimate: monotonic, codec order, label
    long t1=Logic.estimateEncodeSeconds(60_000,1920,1080,30,0);
    long t2=Logic.estimateEncodeSeconds(120_000,1920,1080,30,0);
    check(t2>t1,"time grows with duration");
    check(Logic.estimateEncodeSeconds(60_000,1920,1080,30,2)>=t1,
      "av1 not faster claim");
    check(Logic.estimateEncodeSeconds(0,1920,1080,30,0)==0,"no dur 0");
    check(Logic.encodeTimeLabel(30).startsWith("about"),"about label");
    check(Logic.encodeTimeLabel(180).contains("min"),"min label");
    // Quality VBR, target CBR
    check(Logic.compressUsesVbr(false),"quality vbr");
    check(!Logic.compressUsesVbr(true),"target cbr");
    // No audio / mute: full budget to video
    Logic.TargetPlan mute=Logic.planEncode(10_000_000L,60_000,0,
      true,1920,1080,0,30,true);
    check(mute.audioBitrate==0&&mute.videoBitrate>0,"mute plan");
    // Source wiring
    String eng=read("app/src/main/java/com/zyro/compress/CompressVideoEngine.java");
    check(eng.contains("implements ToolEngine"),"engine contract");
    check(eng.contains("\"compressVideo\""),"tool id");
    check(eng.contains("planTarget")&&eng.contains("exactLimitKept"),
      "engine planner verify");
    check(eng.contains("thermalStatus")&&eng.contains("av1Offered"),
      "engine gates");
    String e=read("app/src/main/java/com/zyro/compress/Engine.java");
    check(e.contains("hasAv1HardwareEncoder")
      &&e.contains("isHardwareAccelerated")
      &&e.contains("VIDEO_AV1"),"av1 hardware check");
    check(e.contains("HDR_MODE_KEEP_HDR")
      &&e.contains("HDR_MODE_TONE_MAP"),"hdr modes");
    check(e.contains("BITRATE_MODE_VBR")
      &&e.contains("BITRATE_MODE_CBR"),"vbr cbr");
    check(e.contains("setEnableCodecDbLite(true)"),"codecdb lite");
    check(!e.contains("1.12"),"no rc note in engine code path");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    check(sc.contains("\"Quality\", \"Exact size\", \"For app\""),
      "three tabs");
    check(sc.contains("advancedOpen")
      &&sc.contains("Advanced options"),"advanced collapsed");
    check(sc.contains("CompressVideoEngine.av1Offered()")
      &&sc.contains("AV1 Smallest"),"av1 chip gated");
    check(sc.contains("Keep HDR")&&sc.contains("Tone map SDR"),
      "hdr chips");
    check(sc.contains("Before / after sample"),"sample wipe");
    check(sc.contains("Use smallest sensible"),"smallest sensible ui");
    check(sc.contains("spec.exactLimit")&&sc.contains("spec.vbr")
      &&sc.contains("spec.av1")&&sc.contains("spec.hdrKeep"),
      "spec fields set");
    check(sc.contains("new CompressVideoEngine"),"engine wired ui");
    String ma=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    check(ma.contains("SaveVerify.saveMedia"),"verified save");
    check(ma.contains("exactFailMessage"),"exact fail before save");
    check(ma.contains("thermalBlocksEncode"),"thermal gate job");
    check(ma.contains("attempt.av1 = false"),"av1 fallback clears");
    check(ma.contains("s_av1")&&ma.contains("s_exact"),
      "durable queue fields");
    String st=read("app/src/main/java/com/zyro/compress/Store.java");
    check(st.contains("isHdrTransfer")&&st.contains("audioTracks++")
      &&st.contains("subtitleTracks++"),"probe tracks hdr");
    // Held version, feed stays published, changelog top
    String gradle=read("app/build.gradle");
    check(gradle.contains("versionCode 158")
      &&gradle.contains("1.14.78"),"held version");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(mf.contains("versionCode=\"158\"")
      &&mf.contains("1.14.78"),"manifest held");
    String feed=read("update.json");
    check(feed.contains("\"versionName\": \"1.14.77\""),
      "feed still published");
    check(Logic.CHANGELOG_LINES[30].startsWith("v1.14.48"),"changelog");
    check(Logic.CHANGELOG_LINES[30].contains("Zayed Ali"),"credit");
    check(!gradle.contains("1.12.0"),"media3 stable not rc");
    System.out.println("Step01Test OK ("+n+" checks)");
  }
}
