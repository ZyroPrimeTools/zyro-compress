package com.zyro.compress;
import java.nio.file.*;
import java.util.*;
public class Step25Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    // Modes
    check(Logic.COMPARE_MODE_NAMES.length==3,"three modes");
    check(Logic.COMPARE_MODE_NAMES[0].equals("Side by side")
      &&Logic.COMPARE_MODE_NAMES[1].equals("Wipe")
      &&Logic.COMPARE_MODE_NAMES[2].equals("Toggle"),"mode names");
    check(Logic.clampCompareMode(-1)==Logic.COMPARE_MODE_SIDE
      &&Logic.clampCompareMode(9)==Logic.COMPARE_MODE_SIDE
      &&Logic.clampCompareMode(1)==Logic.COMPARE_MODE_WIPE,"mode clamp");
    // One absolute shared clock; shorter side holds last frame
    check(Logic.compareClockMs(60000,45000)==60000,"clock longer A");
    check(Logic.compareClockMs(45000,60000)==60000,"clock longer B");
    check(Logic.compareClockMs(0,0)==0&&Logic.compareClockMs(-5,10)==10,"clock safe");
    check(Logic.compareSideMs(30000,45000)==30000,"side same moment");
    check(Logic.compareSideMs(50000,45000)==45000,"side clamps to own end");
    check(Logic.compareSideMs(-100,45000)==0,"side never negative");
    check(Logic.compareSideMs(5000,0)==5000,"unknown duration follows clock");
    check(!Logic.compareSideEnded(44999,45000)
      &&Logic.compareSideEnded(45000,45000)
      &&Logic.compareSideEnded(60000,45000),"ended truth");
    check(!Logic.compareSideEnded(60000,0),"unknown never ended");
    // Drift: aligned / soft speed ease / seek
    check(Logic.compareSyncDecision(10000,10000)==Logic.COMPARE_SYNC_OK,"sync aligned");
    check(Logic.compareSyncDecision(10000,10080)==Logic.COMPARE_SYNC_OK,"sync soft edge ok");
    check(Logic.compareSyncDecision(10000,10200)==Logic.COMPARE_SYNC_SLOW,"follower ahead slows");
    check(Logic.compareSyncDecision(10000,9800)==Logic.COMPARE_SYNC_FAST,"follower behind speeds");
    check(Logic.compareSyncDecision(10000,10350)==Logic.COMPARE_SYNC_SLOW,"seek edge still soft");
    check(Logic.compareSyncDecision(10000,10351)==Logic.COMPARE_SYNC_SEEK,"big drift seeks");
    check(Logic.compareSyncDecision(10000,9000)==Logic.COMPARE_SYNC_SEEK,"big behind seeks");
    check(Logic.compareSyncSpeed(Logic.COMPARE_SYNC_SLOW)==0.98f,"slow speed");
    check(Logic.compareSyncSpeed(Logic.COMPARE_SYNC_FAST)==1.02f,"fast speed");
    check(Logic.compareSyncSpeed(Logic.COMPARE_SYNC_OK)==1f
      &&Logic.compareSyncSpeed(Logic.COMPARE_SYNC_SEEK)==1f,"normal speed");
    // Frame step at faster fps, clamped to clock
    long step=Logic.compareFrameStepMs(10000,24,60,1,60000);
    check(step>10000&&step<=10017,"frame step 60fps "+step);
    long back=Logic.compareFrameStepMs(10000,30,30,-1,60000);
    check(back<10000&&back>=9966,"frame step back "+back);
    check(Logic.compareFrameStepMs(0,30,30,-1,60000)==0,"frame step floor");
    check(Logic.compareFrameStepMs(60000,30,30,1,60000)==60000,"frame step ceiling");
    // Synced zoom/pan clamps
    check(Logic.clampCompareZoom(0.5f)==1f&&Logic.clampCompareZoom(9f)==4f
      &&Logic.clampCompareZoom(Float.NaN)==1f,"zoom clamp");
    check(Logic.clampComparePan(2f,1f)==0f,"no pan at 1x");
    check(Logic.clampComparePan(2f,2f)==0.5f,"pan clamp 2x");
    check(Logic.clampComparePan(-2f,4f)==-1.5f,"pan clamp 4x");
    check(Logic.clampComparePan(Float.NaN,2f)==0f,"pan nan safe");
    check(Logic.compareZoomLabel(1f).equals("1.0x")
      &&Logic.compareZoomLabel(2.5f).equals("2.5x"),"zoom label");
    // Toggle + time + labels
    check(Logic.compareToggleSide(0)==1&&Logic.compareToggleSide(1)==0,"toggle flips");
    check(Logic.compareTimeTenths(0).endsWith(".0"),"time tenths zero");
    check(Logic.compareTimeTenths(61234).contains(".2"),"time tenths value");
    check(Logic.compareTimeTenths(-500).endsWith(".0"),"time tenths safe");
    check(Logic.compareBitrateLabel(0).equals("Not known"),"bitrate unknown");
    check(Logic.compareBitrateLabel(8500000).equals("8.5 Mb/s"),"bitrate mb");
    check(Logic.compareBitrateLabel(128000).equals("128 kb/s"),"bitrate kb");
    check(Logic.compareResolutionLabel(1920,1080).equals("1920x1080"),"res label");
    check(Logic.compareResolutionLabel(0,1080).equals("Not known"),"res unknown");
    // Measured summary honesty
    String same=Logic.compareSummary(1000000,1000000,1920,1080,1920,1080,60000,60000);
    check(same.contains("same size")&&same.contains("Same resolution"),"summary same");
    String smaller=Logic.compareSummary(10000000,5000000,1920,1080,1280,720,60000,45000);
    check(smaller.contains("B is")&&smaller.contains("smaller"),"summary smaller");
    check(smaller.contains("1920x1080")&&smaller.contains("1280x720"),"summary resolutions");
    check(smaller.contains("holds its last frame"),"summary shorter holds");
    String shapes=Logic.compareSummary(1000,1000,1920,1080,1080,1920,10000,10000);
    check(shapes.contains("Different shapes"),"summary shapes");
    check(Logic.compareSummary(0,0,0,0,0,0,0,0)
      .equals("Pick two videos to compare them."),"summary empty");
    // Side error never claims sync
    String err=Logic.compareSideError("B","Decoder not available.");
    check(err.startsWith("B could not open."),"error side named");
    check(err.contains("nothing is claimed in sync"),"error no sync claim");
    check(Logic.compareSideError(null,null).contains("could not open"),"error defaults");
    // Sound: one side only, mute both
    check(!Logic.compareSideMuted(Logic.COMPARE_SOUND_ORIGINAL,true)
      &&Logic.compareSideMuted(Logic.COMPARE_SOUND_ORIGINAL,false),"sound A only");
    check(Logic.compareSideMuted(Logic.COMPARE_SOUND_COMPRESSED,true)
      &&!Logic.compareSideMuted(Logic.COMPARE_SOUND_COMPRESSED,false),"sound B only");
    check(Logic.compareSideMuted(Logic.COMPARE_SOUND_MUTE,true)
      &&Logic.compareSideMuted(Logic.COMPARE_SOUND_MUTE,false),"mute both");
    // Controller: two real engines, one clock, no VideoView
    String ctl=read("app/src/main/java/com/zyro/compress/CompareController.java");
    check(ctl.contains("new VideoPlayerEngine(context)"),"controller engines");
    check(ctl.indexOf("engineA = new VideoPlayerEngine")
      <ctl.indexOf("engineB = new VideoPlayerEngine"),"two engines");
    check(!ctl.contains("android.widget.VideoView")&&!ctl.contains("new VideoView"),"controller no VideoView");
    check(ctl.contains("compareSyncDecision"),"controller drift correction");
    check(ctl.contains("compareSideMs"),"controller absolute clock");
    // Screen: modes, info table, entries, no new file
    String scr=read("app/src/main/java/com/zyro/compress/CompareScreen.java");
    check(scr.contains("COMPARE_MODE_NAMES"),"screen modes");
    check(scr.contains("\"Sound A\"")&&scr.contains("\"Sound B\"")
      &&scr.contains("\"Mute\""),"screen sound choice");
    check(scr.contains("Not known"),"info unknown honest");
    check(!scr.contains("android.widget.VideoView")&&!scr.contains("new VideoView"),"screen no VideoView");
    check(!scr.contains("SaveVerify")&&!scr.contains("JobQueue"),
      "compare makes no file");
    String screens=read("app/src/main/java/com/zyro/compress/Screens.java");
    check(screens.contains("CompareScreen.show(a, original, compressed)"),
      "delegate wired");
    check(screens.contains("\"Original\", \"Result\""),"result labels");
    check(!screens.contains("renderCompare"),"old compare retired");
    check(screens.contains("setCompareMode"),"image wipe modes");
    check(screens.contains("clampCompareZoom"),"image synced zoom");
    String image=read("app/src/main/java/com/zyro/compress/ImageScreen.java");
    check(image.contains("compareMode")&&image.contains("compareZoom"),
      "image compare retained state");
    check(image.contains("COMPARE_MODE_NAMES"),"image mode chips");
    boolean imgCmp=false;
    for(String[] r:Logic.selectionTools("image",2))
      if(r[0].equals("imageCompare")) imgCmp=true;
    check(imgCmp,"manager two images compare");
    boolean imgCmp3=false;
    for(String[] r:Logic.selectionTools("image",3))
      if(r[0].equals("imageCompare")) imgCmp3=true;
    check(!imgCmp3,"compare exactly two images");
    // Audio A/B same position preserved (Step 30)
    String audio=read("app/src/main/java/com/zyro/compress/AudioPlayer.java");
    check(audio.contains("showAB"),"audio AB preserved");
    // Held version + feed untouched
    String gradle=read("app/build.gradle");
    check(gradle.contains("versionCode 165")&&gradle.contains("1.14.85"),"held version");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(mf.contains("versionCode=\"165\"")&&mf.contains("1.14.85"),"manifest held");
    check(Logic.CHANGELOG_LINES[13].startsWith("v1.14.72:"),"changelog top");
    check(Logic.CHANGELOG_LINES[13].endsWith("Developer Zayed Ali."),"changelog credit");
    check(Logic.CHANGELOG_LINES[14].startsWith("v1.14.71:"),"changelog previous kept");
    String feed=read("update.json");
    check(feed.contains("\"versionCode\": 165"),"feed v1.14.85 published");
    check(feed.contains("1.14.85"),"feed v1.14.85 v1.14.85");
    System.out.println("Step25Test PASS "+n+" checks");
  }
}
