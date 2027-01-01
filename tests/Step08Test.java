package com.zyro.compress;
import java.nio.file.*;
public class Step08Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    // Presets exact spec order
    float[] pre=Logic.videoSpeedPresets();
    check(pre.length==6&&pre[0]==0.25f&&pre[1]==0.5f&&pre[2]==1f
      &&pre[3]==1.5f&&pre[4]==2f&&pre[5]==4f,"presets");
    check(Logic.clampSpeed(0.01f)==0.1f&&Logic.clampSpeed(99f)==4f,"range 0.1-4");
    // Whole duration math
    check(Logic.speedOutputDurationMs(60000,0.1f,false,0,0)==600000,"0.1x duration");
    check(Logic.speedOutputDurationMs(60000,4f,false,0,0)==15000,"4x duration");
    check(Logic.speedOutputDurationMs(60000,1f,false,0,0)==60000,"1x duration");
    check(Logic.speedOutputDurationMs(60000,0.5f,false,0,0)==120000,"0.5 duration");
    // Ramp segments before/part/after
    long[][] seg=Logic.speedSegments(60000,2f,true,10000,20000);
    check(seg.length==3,"ramp 3 segments");
    check(seg[0][0]==0&&seg[0][1]==10000&&seg[0][2]==1000,"before 1x");
    check(seg[1][0]==10000&&seg[1][1]==20000&&seg[1][2]==2000,"part 2x");
    check(seg[2][0]==20000&&seg[2][1]==60000&&seg[2][2]==1000,"after 1x");
    check(Logic.speedOutputDurationMs(seg)==55000,"ramp 2x total 55s");
    check(Logic.speedOutputDurationMs(60000,0.5f,true,10000,20000)==70000,"ramp 0.5 total 70s");
    check(Logic.speedMilliAtMs(seg,5000)==1000,"speed before");
    check(Logic.speedMilliAtMs(seg,10000)==2000,"speed at part start");
    check(Logic.speedMilliAtMs(seg,19999)==2000,"speed in part");
    check(Logic.speedMilliAtMs(seg,20000)==1000,"speed after");
    check(Logic.speedMilliAtMs(seg,60000)==1000,"speed at end");
    check(Logic.speedNextChangeMs(seg,0)==10000,"next change 10s");
    check(Logic.speedNextChangeMs(seg,10000)==20000,"next change 20s");
    check(Logic.speedNextChangeMs(seg,20000)==-1,"no next change");
    // Ramp edges merge/clamp
    check(Logic.speedSegments(60000,2f,true,0,60000).length==1,"full part merges whole");
    check(Logic.speedSegments(60000,2f,true,0,10000).length==2,"part at start 2 seg");
    check(Logic.speedSegments(60000,2f,true,50000,60000).length==2,"part at end 2 seg");
    check(Logic.speedSegments(60000,1f,true,10000,20000).length==1,"ramp 1x merges");
    long[][] cl=Logic.speedSegments(60000,2f,true,-5000,999999);
    check(cl.length==1&&cl[0][1]==60000,"ramp clamp bounds");
    // Validation edge cases
    check(Logic.speedPlanError(200,2f,false,0,0,false)!=null,"very short blocked");
    check(Logic.speedPlanError(60000,1f,false,0,0,false)!=null,"1x no-op blocked");
    check(Logic.speedPlanError(60000,1f,false,0,0,true)==null,"1x mute allowed");
    check(Logic.speedPlanError(60000,1f,true,10000,20000,false)!=null,"ramp 1x blocked");
    check(Logic.speedPlanError(60000,2f,true,10000,10100,false)!=null,"tiny part blocked");
    check(Logic.speedPlanError(60000,2f,true,10000,20000,false)==null,"ramp ok");
    check(Logic.speedPlanError(60000,0.1f,false,0,0,false)==null,"0.1 ok");
    check(Logic.speedPlanError(60000,4f,false,0,0,false)==null,"4 ok");
    // FPS honesty
    check(Logic.speedEffectiveMotionFps(30,0.5f)==15f,"30@0.5=15");
    check(Logic.speedEffectiveMotionFps(240,0.25f)==60f,"240@0.25=60");
    check(Logic.speedEffectiveMotionFps(120,0.5f)==60f,"120@0.5=60");
    check(Logic.speedEffectiveMotionFps(0,0.5f)==0f,"unknown fps 0");
    check(Logic.speedFpsLine(30,0.5f,false).contains("frames repeat"),"30 repeat line");
    check(Logic.speedFpsLine(240,0.25f,false).contains("stays smooth"),"240 smooth line");
    check(Logic.speedFpsLine(120,0.1f,false).contains("12 unique"),"120@0.1=12");
    check(Logic.speedFpsLine(0,0.5f,false).contains("unknown"),"unknown line");
    check(Logic.speedFpsLine(30,4f,false).contains("frames are dropped"),"4x drop line");
    check(Logic.speedFpsLine(30,0.5f,true).contains("selected part"),"ramp fps line");
    // Duration text tenths, never fake 0:00
    check(Logic.speedDurationText(3000).equals("0:03.0"),"3s tenths");
    check(Logic.speedDurationText(750).equals("0:00.8"),"0.75 tenths");
    check(Logic.speedDurationText(60000).equals("1:00"),"60s normal");
    check(!Logic.speedDurationText(100).equals("0:00"),"short not 0:00");
    // Estimate + mute
    long est=Logic.speedEstimateBytes(8000000,192000,60000,false);
    check(est>61000000&&est<64000000,"estimate with audio "+est);
    long estMute=Logic.speedEstimateBytes(8000000,192000,60000,true);
    check(estMute<est,"mute estimate smaller");
    check(Logic.speedEstimateBytes(0,192000,60000,false)==-1,"estimate unknown honest");
    check(Logic.speedFrameRateCap(240,4f)==60,"240@4 cap60");
    check(Logic.speedFrameRateCap(30,4f)==60,"30@4 cap60");
    check(Logic.speedFrameRateCap(30,2f)==0,"30@2 no cap");
    check(Logic.speedFrameRateCap(240,0.25f)==0,"240 slow no cap");
    check(Logic.speedFrameRateCap(0,4f)==0,"unknown fps no cap");
    check(Logic.speedOutputSuffix(0.5f,false).equals("_speed_0.5x.mp4"),"name suffix");
    check(Logic.speedOutputSuffix(2f,true).equals("_ramp_2x.mp4"),"ramp suffix");
    long[][] rt=Logic.decodeSpeedSegments(
      Logic.encodeSpeedSegments(seg));
    check(rt.length==3&&rt[1][2]==2000&&rt[2][1]==60000,"segments roundtrip");
    check(Logic.decodeSpeedSegments("")==null,"segments empty null");
    check(Logic.decodeSpeedSegments("bad")==null,"segments bad null");
    // Source wiring guards
    String engine=read("app/src/main/java/com/zyro/compress/VideoSpeedEngine.java");
    check(engine.contains("implements ToolEngine"),"engine ToolEngine");
    check(engine.contains("\"videoSpeed\""),"engine id");
    check(engine.contains("speedSegments"),"engine segments");
    check(engine.contains("expectedOutputBytes"),"engine estimate gate");
    check(engine.contains("resultNote"),"engine note");
    String eng=read("app/src/main/java/com/zyro/compress/Engine.java");
    check(eng.contains("new SpeedParameters(provider, true)"),"SpeedParameters pitch kept");
    check(eng.contains("SpeedProvider"),"SpeedProvider segments");
    check(eng.contains("TIME_UNSET"),"provider end unset");
    String screens=read("app/src/main/java/com/zyro/compress/Screens.java");
    check(screens.contains("\"Video Speed\""),"header video speed");
    check(screens.contains("Whole video")&&screens.contains("Selected part"),"ramp chips");
    check(screens.contains("Play selected part at"),"part preview");
    check(screens.contains("This video has no audio."),"no audio honest");
    check(screens.contains("setPreviewMuted"),"mute preview wired");
    check(screens.contains("VideoSpeedEngine.specFor"),"screen engine spec");
    check(!screens.contains("speedBar.setContentDescription(\"Audio speed\")\n                col.addView(speedBar);\n                LinearLayout row = Ui.row(a);\n                for (float s"),"old audio desc gone in video");
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    check(ui.contains("toolSpeedLocked"),"preview chip locked");
    check(ui.contains(".setPitch(pitch)")&&ui.contains("setPreviewSpeedPitch(value, 0)"),"preview pitch explicit");
    check(ui.contains("setPreviewMuted"),"preview mute");
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    check(main.contains("expectedOutputBytes > expected"),"free space estimate gate");
    check(main.contains("spec.speedSegments == null"),"no audio passthrough on speed");
    // Held version, feed untouched
    String gradle=read("app/build.gradle");
    check(gradle.contains("versionCode 161")&&gradle.contains("1.14.81"),"held version");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(mf.contains("versionCode=\"161\"")&&mf.contains("1.14.81"),"manifest held");
    check(read("update.json").contains("\"versionName\": \"1.14.80\""),"feed v1.14.80");
    check(Logic.CHANGELOG_LINES[26].startsWith("v1.14.55:"),"changelog top");
    System.out.println("Step08Test: "+n+" passed");
  }
}
