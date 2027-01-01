package com.zyro.compress;
/** v1.11.0 clean premium + strong target compress. */
public final class Ui1110Test {
 static int passed=0;
 static void check(boolean c,String n){if(!c)throw new AssertionError("FAIL: "+n);passed++;}
 static String read(String p)throws Exception{return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(p)),java.nio.charset.StandardCharsets.UTF_8);}
 public static void main(String[] a)throws Exception{
  String s=read("app/src/main/java/com/zyro/compress/Screens.java");
  String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
  // Strong maths: user case 210 MB, 45:04, target 5 MB.
  long dur=(45*60+4)*1000L;
  Logic.TargetPlan p=Logic.planEncode(5_000_000,dur,256_000,false,
      1280,720,0,30,true);
  check(p.feasible,"5MB plan feasible maths");
  check(p.estimateBytes<=5_000_000,"5MB estimate inside "+p.estimateBytes);
  check(p.extreme,"5MB extreme flagged");
  check(p.audioBitrate==8_000,"5MB audio stepped to 8k "+p.audioBitrate);
  check(p.videoBitrate>=6_000&&p.videoBitrate<8_000,
      "5MB video tiny bitrate "+p.videoBitrate);
  check(p.outHeight==144,"5MB steps to 144p "+p.outWidth+"x"+p.outHeight);
  check(p.outFps==8,"5MB steps to 8fps "+p.outFps);
  check(p.videoBitrate==Logic.clampVideoBitrate(p.videoBitrate,
      p.outWidth,p.outHeight,p.outFps),"5MB bitrate survives clamp");
  check(p.estimateBytes==Logic.estimateBytes(p.videoBitrate,
      p.audioBitrate,dur),"5MB estimate from effective plan");
  // 1 MB and 200MB->5MB chips exist; exact parsing decimal.
  check(Logic.EXACT_TARGET_MB_CHIPS[0]==1
      &&Logic.EXACT_TARGET_MB_CHIPS[1]==5,"1MB 5MB chips");
  check(Logic.exactMbToBytes("5")==5_000_000L,"exact 5MB decimal");
  check(Logic.exactMbToBytes("1")==1_000_000L,"exact 1MB decimal");
  Logic.TargetPlan one=Logic.planEncode(1_000_000,60_000,128_000,
      false,1280,720,0,30,true);
  check(one.feasible&&one.estimateBytes<=1_000_000,"1MB short feasible");
  // Normal targets unchanged quality: WhatsApp 64MB 1min.
  Logic.TargetPlan wa=Logic.planEncode(64_000_000,60_000,128_000,
      false,1280,720,0,30,true);
  check(wa.feasible&&!wa.extreme&&wa.audioBitrate==128_000,
      "normal target keeps audio");
  check(wa.outFps==30,"normal target keeps fps");
  // Measured correction retries shrink to strong floors.
  int r1=Logic.retryVideoBitrate(400_000,32_000,20_000_000,5_000_000);
  int r2=Logic.retryVideoBitrate(r1,8_000,8_000_000,5_000_000);
  check(r1<400_000&&r2<r1,"corrections shrink "+r1+" "+r2);
  check(Logic.retryVideoBitrate(7_000,8_000,9_000_000,5_000_000)
      >=Logic.STRONG_MIN_VIDEO_BITRATE,"retry strong floor");
  check(Logic.MAX_PLATFORM_CORRECTIONS==5,"five measured corrections");
  check(Logic.clampAudioBitrate(8_000)==8_000,"audio 8k real floor");
  check(Logic.nextLowerCap(240)==144,"ladder reaches 144p");
  check(!Logic.isPass(5_000_001,5_000_000),"PASS measured only");
  // Clean premium layout guards.
  check(s.contains("static View compactHead"),"compact head exists");
  check(s.contains("\"Total video space\""),"scan summary headline");
  check(!s.contains("\"Large\\nvideos\""),"scan huge headline gone");
  check(!s.contains("\"Ready to shrink\""),"setup one-line headline");
  check(!s.contains("\"Ready to\\nshrink\""),"setup huge headline gone");
  check(s.contains("chipGrid(a, sortRow, 4)"),"scan sort straight grid");
  check(s.contains("scanMeta.setSingleLine(true)"),"scan meta one line");
  check(s.contains("sizeText.setMinWidth"),"scan size aligned column");
  check(s.contains("chipGrid(a, resolutions, 4)"),"resolution grid");
  check(s.contains("chipGrid(a, fpsRow, 4)"),"fps grid");
  check(s.contains("chipGrid(a, audioRow, 3)"),"audio grid");
  check(s.contains("chipGrid(a, aspectRow, 4)"),"aspect grid");
  check(s.contains("chipGrid(a, bitRow, 3)"),"bitrate grid");
  check(s.contains("static View exactTargetBlock"),"exact target block");
  check(s.contains("EXACT_TARGET_MB_CHIPS"),"exact chips wired");
  check(s.contains("sliderRange(a, 1f, sliderMb, Logic.EXACT_TARGET_MAX_MB"),"target slider");
  check(s.contains("exactTargetBlock(a, state, rebuild, false)"),
      "quick target block");
  check(s.contains("\"Quick\".equals(mode) && state.compressTab == 1"),
      "quick exact target numbers");
  check(s.contains("plan.outFps"),"plan fps wired");
  check(s.contains("spec.frameRate = finalFps"),"spec fps from plan");
  check(s.contains("Extreme target - quality"),"extreme warning");
  // Appearance crossed cards removed completely.
  int app=s.indexOf("static View settingsTheme");
  int upd=s.indexOf("static View settingsUpdates");
  String appearance=s.substring(app,upd);
  check(!appearance.contains("Preview"),"appearance preview card gone");
  check(!appearance.contains("Design system"),"design card gone");
  check(!appearance.contains("Ivory Ink Coral"),"design rows gone");
  check(!appearance.contains("LOCKED"),"locked badge gone");
  check(appearance.contains("settingsPage(a, \"Theme\")"),"theme control remains");
  check(s.contains("Haptic feedback"),"haptics remains");
  check(s.contains("Reduce motion"),"motion remains");
  // Retry wiring in job runner.
  check(main.contains("retryAudio > 8_000 ? 8_000"),"retry audio 8k");
  check(main.contains("else if (retryFps > 8) retryFps = 8"),
      "retry fps steps down");
  check(Logic.CHANGELOG_LINES[72].startsWith("v1.14.3"),"changelog first");
  System.out.println("Ui1110Test: "+passed+" passed");
 }
}
