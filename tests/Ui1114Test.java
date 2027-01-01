package com.zyro.compress;
/** v1.11.4 large-video seek + big target (user 2.52GB 3:52:24). */
public final class Ui1114Test {
 static int passed=0;
 static void check(boolean c,String n){if(!c)throw new AssertionError("FAIL: "+n);passed++;}
 static String read(String p)throws Exception{return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(p)),java.nio.charset.StandardCharsets.UTF_8);}
 public static void main(String[] a)throws Exception{
  String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
  String s=read("app/src/main/java/com/zyro/compress/Screens.java");
  long dur=13_944_000L; // 3:52:24
  // Overflow root cause: int maths wrapped, long maths exact.
  check(Logic.seekProgressMs(500,dur)==dur/2,"half seek exact");
  check(Logic.seekProgressMs(1000,dur)==dur,"end seek exact");
  check(Logic.seekProgressMs(1,dur)==13944,"early seek exact");
  check(Logic.seekBarProgress(dur/2,dur)==500,"bar half");
  check(Logic.seekBarProgress(dur,dur)==1000,"bar end");
  check(Logic.playerTime(dur).equals("3:52:24"),"full time label");
  check(Logic.displayPositionMs(6_000_000,0)==6_000_000,"pending wins over stale 0");
  check(Logic.displayPositionMs(-1,5000)==5000,"current when no pending");
  check(Logic.seekPreviewDue(0,400)&&!Logic.seekPreviewDue(0,399),"preview throttle 400ms");
  check(Logic.SEEK_SKIP_MS==10_000,"skip 10s");
  check(Logic.seekClamp(5000,-10000,(int)dur)==0,"skip back clamp");
  // Player wiring guards.
  check(ui.contains("SEEK_CLOSEST_SYNC"),"closest sync seek");
  check(ui.contains("pendingSeekMs"),"pending preserved");
  check(ui.contains("setOnSeekCompleteListener"),"seek complete clears pending");
  check(ui.contains("seekPreviewDue"),"scrub preview throttled");
  check(!ui.contains("progress * video.getDuration()"),"no int overflow seek");
  check(!ui.contains("pos * 1000 / dur"),"no int overflow bar");
  check(ui.contains("errorRetried"),"error recovery keeps position");
  check(s.contains("setAutoSizeTextTypeUniformWithConfiguration"),"platform name autoshrink");
  // Big targets.
  check(Logic.EXACT_TARGET_MAX_MB==500,"slider to 500");
  boolean has200=false,has250=false,has300=false;
  for(int mb:Logic.EXACT_TARGET_MB_CHIPS){if(mb==200)has200=true;if(mb==250)has250=true;if(mb==300)has300=true;}
  check(has200&&has250&&has300,"chips 200 250 300");
  check(s.contains("Logic.EXACT_TARGET_MAX_MB"),"slider max wired");
  // 2.52GB / 1920x800 / 3:52:24 plans: sane, inside, not extreme.
  for(long mb:new long[]{200,250,300}){
    Logic.TargetPlan p=Logic.planEncode(mb*1_000_000L,dur,192_000,false,1920,800,0,30,true);
    check(p.feasible,mb+"MB feasible");
    check(p.estimateBytes<=mb*1_000_000L,mb+"MB estimate inside "+p.estimateBytes);
    check(!p.extreme,mb+"MB not extreme");
    check(p.audioBitrate<=64_000,mb+"MB audio balanced "+p.audioBitrate);
    check(p.videoBitrate>=60_000,mb+"MB video keeps bits "+p.videoBitrate);
    check(p.outWidth>0&&p.outHeight>0&&p.outFps>=15,mb+"MB sane dims/fps "+p.outWidth+"x"+p.outHeight+" "+p.outFps);
    System.out.println(mb+"MB plan: "+p.outWidth+"x"+p.outHeight+" "+p.outFps+"fps video "+p.videoBitrate/1000+"k audio "+p.audioBitrate/1000+"k est "+p.estimateBytes/1_000_000+"MB");
  }
  // Normal target unchanged: WhatsApp 64MB/60s keeps 128k audio.
  Logic.TargetPlan wa=Logic.planEncode(64_000_000L,60_000,128_000,false,1280,720,0,30,true);
  check(wa.audioBitrate==128_000,"normal audio unchanged");
  // Extreme 210MB/45:04 to 5MB still works.
  Logic.TargetPlan ex=Logic.planEncode(5_000_000L,2_704_000,192_000,false,1280,720,0,30,true);
  check(ex.estimateBytes<=5_000_000L,"5MB extreme still inside "+ex.estimateBytes);
  System.out.println("Ui1114Test: "+passed+" checks passed");
 }
}
