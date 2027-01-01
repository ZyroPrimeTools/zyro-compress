package com.zyro.compress;
/** v1.11.9 calibration + CBR + smooth progress. */
public final class Ui1118Test {
 static int passed=0;
 static void check(boolean c,String n){if(!c)throw new AssertionError("FAIL: "+n);passed++;}
 static String read(String p)throws Exception{return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(p)),java.nio.charset.StandardCharsets.UTF_8);}
 public static void main(String[] a)throws Exception{
  long dur=13944000L;
  // Stronger headroom short+long.
  check(Logic.SAFE_MARGIN==0.95,"short margin");
  check(Logic.planMargin(250_000_000L,dur)==0.93,"long margin");
  check(Logic.planMargin(5_000_000L,2704000L)==0.95,"extreme margin");
  // Plans inside limit short and long.
  for(long mb:new long[]{64,250,300}){
   Logic.TargetPlan p=Logic.planEncode(mb*1000000L,dur,256000,false,1920,800,240,24,true);
   check(p.estimateBytes<=mb*1000000L*0.95,mb+" long estimate headroom "+p.estimateBytes);
  }
  Logic.TargetPlan shortP=Logic.planEncode(10_000_000L,60000L,128000,false,1280,720,0,30,true);
  check(shortP.estimateBytes<=10_000_000L,"short estimate inside");
  // Calibration: sample overshoots 1.5x -> bitrate lowered enough.
  int cal=Logic.calibratedVideoBitrate(100000,32000,198000,4000,dur,250_000_000L);
  check(cal<100000&&cal>=6000,"calibration lowers "+cal);
  // Sample inside -> plan unchanged, never raised.
  check(Logic.calibratedVideoBitrate(100000,32000,50000,4000,dur,250_000_000L)==100000,"calibration keeps plan");
  check(Logic.calibratedVideoBitrate(100000,32000,0,4000,dur,250_000_000L)==100000,"calibration no sample");
  // Short video calibration.
  int calS=Logic.calibratedVideoBitrate(800000,128000,900000,4000,60000L,10_000_000L);
  check(calS<800000,"short calibration lowers "+calS);
  // Progress cap.
  check(Logic.displayProgress(100,false)==99,"cap 99");
  check(Logic.displayProgress(100,true)==100,"done 100");
  check(Logic.displayProgress(45,false)==45,"mid progress");
  String engine=read("app/src/main/java/com/zyro/compress/Engine.java");
  check(engine.contains("BITRATE_MODE_CBR"),"CBR mode");
  check(!engine.contains("setIFrameIntervalSeconds"),"no unsupported iframe setter in bundled media3");
  check(engine.contains("setEnableFallback(true)"),"hardware fallback kept");
  String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
  check(main.contains("calibratedVideoBitrate"),"calibration wired");
  check(main.contains("\"Preparing\""),"preparing status");
  check(main.contains("displayProgress(percent, false)"),"progress capped in ui");
  String gradle=read("app/build.gradle");
  check(gradle.contains("versionCode 158")&&gradle.contains("1.14.78"),"gradle version");
  check(Logic.CHANGELOG_LINES[75].startsWith("v1.14.3"),"changelog first");
  System.out.println("Ui1118Test PASS "+passed);
 }
}
