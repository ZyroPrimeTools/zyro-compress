package com.zyro.compress;
/** v1.11.7 actual-error fix batch. */
public final class Ui1117Test {
 static int passed=0;
 static void check(boolean c,String n){if(!c)throw new AssertionError("FAIL: "+n);passed++;}
 static String read(String p)throws Exception{return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(p)),java.nio.charset.StandardCharsets.UTF_8);}
 public static void main(String[] a)throws Exception{
  long dur=13944000L; // 3:52:24 user file
  // Audio cap every budget: 256k chosen never survives a target
  // where it is >30% of budget.
  check(Logic.targetAudioCapBps(64_000_000L,dur,256000)<=11000,"whatsapp64 audio cap "+Logic.targetAudioCapBps(64_000_000L,dur,256000));
  check(Logic.targetAudioCapBps(250_000_000L,dur,256000)<=39000,"250 audio cap");
  check(Logic.targetAudioCapBps(300_000_000L,dur,256000)<=47000,"300 audio cap");
  // Budget >=1Mbps also capped (old exemption removed):
  // 900MB/3:52:24 budget ~465k, cap ~139k < 256k.
  check(Logic.targetAudioCapBps(900_000_000L,dur,256000)<256000,"no 1mbps exemption");
  // Normal short target unchanged.
  check(Logic.targetAudioCapBps(64_000_000L,60000L,128000)==128000,"short whatsapp audio kept");
  // Plans estimate inside limit, first attempt.
  for(long mb:new long[]{64,250,300}){
   Logic.TargetPlan plan=Logic.planEncode(mb*1000000L,dur,256000,false,1920,800,240,24,true);
   check(plan.estimateBytes<=mb*1000000L,mb+"MB estimate inside "+plan.estimateBytes);
   check(plan.audioBitrate<=48000,mb+"MB plan audio "+plan.audioBitrate);
   check(plan.feasible,mb+"MB feasible");
  }
  check(Logic.planMargin(250_000_000L,dur)==0.93,"long margin");
  check(Logic.planMargin(64_000_000L,60000L)==Logic.SAFE_MARGIN,"short margin");
  // ETA / elapsed labels.
  check(Logic.elapsedLabel(42000).equals("0:42 elapsed"),"elapsed label");
  check(Logic.jobTimeLabel(-1,42000).contains("Estimating"),"eta estimating");
  check(Logic.jobTimeLabel(120000,42000).contains("elapsed"),"eta+elapsed");
  String ma=read("app/src/main/java/com/zyro/compress/MainActivity.java");
  String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
  String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
  String mf=read("app/src/main/AndroidManifest.xml");
  // Retry ETA reset together with progress.
  check(ma.contains("void beginAttempt"),"beginAttempt exists");
  check(ma.contains("beginAttempt(direction > 0"),"over-limit reset");
  check(ma.contains("attemptStartedMs"),"per-attempt eta clock");
  check(!ma.contains("etaMs(now - jobStartedMs"),"eta not total clock");
  // Player direct play/stop in crop edit.
  check(ui.contains("editStop"),"edit stop button");
  check(ui.contains("aspectEdit || !video.isPlaying()"),"centre play in edit");
  check(!ui.contains("centerPlay.setVisibility(GONE);\n            aspectOverlay"),"centre not hidden");
  // Smart Scan in place, calm ink, no orange selected button.
  check(sc.contains("renderScanOrder")&&sc.contains("rowByUri"),"scan row reuse");
  check(sc.contains("paintCheckBox(a, boxRef[0], now)"),"tick in place");
  check(sc.contains("Ui.paintChip"),"sort chip in place");
  check(!sc.contains("\"Compress \" + selected.size() + \" selected\",\n                v -> batch"),"no orange primary selected");
  check(Logic.SCAN_SELECTED_BAR_HEIGHT_DP==44,"slim selected bar");
  check(Logic.CHECK_CIRCLE_DP==22,"small tick");
  check(ma.contains("palette.chip, 14"),"thumb placeholder neutral");
  // Single loading card + shimmer + eta/elapsed.
  check(sc.contains("ONE card only"),"single card note");
  check(sc.contains("shimmer"),"loading shimmer");
  check(sc.contains("jobTimeLabel"),"loading eta elapsed");
  String strip=sc.substring(sc.indexOf("static View jobStrip"),sc.indexOf("static void openJobProgress"));
  check(!strip.contains("Ui.glass"),"strip no nested glass card");
  // Permissions: exact list, nothing sensitive beyond updater.
  String[] perms={"READ_MEDIA_VIDEO","READ_MEDIA_VISUAL_USER_SELECTED","WRITE_EXTERNAL_STORAGE","READ_EXTERNAL_STORAGE","INTERNET","REQUEST_INSTALL_PACKAGES","POST_NOTIFICATIONS","RECEIVE_BOOT_COMPLETED","FOREGROUND_SERVICE\"","FOREGROUND_SERVICE_DATA_SYNC","FOREGROUND_SERVICE_MEDIA_PROCESSING"};
  for(String perm:perms)check(mf.contains(perm),"perm "+perm);
  for(String bad:new String[]{"ACCESSIBILITY","READ_SMS","SEND_SMS","RECORD_AUDIO","ACCESS_FINE_LOCATION","READ_CONTACTS","SYSTEM_ALERT_WINDOW","QUERY_ALL_PACKAGES"})
   check(!mf.contains(bad),"no "+bad);
  check(read("app/build.gradle").contains("versionCode 158"),"gradle vc65");
  check(Logic.CHANGELOG_LINES[75].startsWith("v1.14.3"),"changelog first");
  System.out.println("Ui1117Test: "+passed+" passed");
 }
}
