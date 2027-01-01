package com.zyro.compress;
/** v1.11.2 Smart Scan + Activity progress clean premium. */
public final class Ui1112Test {
 static int passed=0;
 static void check(boolean c,String n){if(!c)throw new AssertionError("FAIL: "+n);passed++;}
 static String read(String p)throws Exception{return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(p)),java.nio.charset.StandardCharsets.UTF_8);}
 public static void main(String[] a)throws Exception{
  String s=read("app/src/main/java/com/zyro/compress/Screens.java");
  String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
  check(Logic.SCAN_CHIPS_LIST_GAP_DP>=14&&Logic.SCAN_CHIPS_LIST_GAP_DP<=18,"chips-list gap 14-18");
  check(Logic.SCAN_SELECTED_BAR_HEIGHT_DP==44,"slim selected bar 48");
  check(Logic.SCAN_ROW_GAP_DP>=10,"row breathing gap");
  check(Logic.CHECK_CIRCLE_DP==22,"small circular tick");
  check(s.contains("GradientDrawable.OVAL"),"checkbox circle shape");
  check(s.contains("Ui.gradient(a, 999)"),"selected coral circle");
  check(!s.contains("setCornerRadius(Ui.dp(a, 10))"),"big square tick gone");
  check(s.contains("\"Total video space\""),"duplicate SMART SCAN label gone");
  check(s.contains("Logic.SCAN_CHIPS_LIST_GAP_DP"),"scan gap wired");
  check(s.contains("Ui.floatingBarSurface(a, a.palette)"),"slim bar wired");
  check(!s.contains("\"Compress \" + selected.size() + \" selected\",\n                v -> batch(a, new ArrayList<>(selected)));\n            compressSelected.setLayoutParams(new LinearLayout.LayoutParams(\n                0, Ui.dp(a, Logic.DIALOG_BUTTON_HEIGHT_DP)"),"huge selected buttons gone");
  check(s.contains("cell.setPadding(Ui.dp(a, 4), 0,"),"grid chip slim padding Smallest fits");
  check("720p \u00b7 3:52:24".equals(Logic.scanRowMeta("720p",(3*3600+52*60+24)*1000L)),"clean row meta no Ov");
  check(s.contains("Logic.scanRowMeta(item.info.resolutionLabel()"),"row meta wired");
  check(!s.contains("Logic.scanTier(info.sizeBytes)"),"tier truncation gone from rows");
  // Activity tap route.
  check("Setup".equals(Logic.jobCardTapRoute("Setup",true)),"running returns Setup");
  check("Batch".equals(Logic.jobCardTapRoute("Batch",true)),"running returns Batch");
  check("Files".equals(Logic.jobCardTapRoute("Setup",false)),"finished opens Files");
  check("Setup".equals(Logic.jobCardTapRoute(null,true)),"restored fallback Setup");
  check(s.contains("static void openJobProgress"),"open progress helper");
  check(s.contains("card.setOnClickListener(v -> {\n            a.hapticTick(v);\n            openJobProgress(a);"),"whole card tap navigates");
  check(s.contains("\"Open job progress\""),"card a11y label");
  check(s.contains("TextView chevron"),"chevron hint");
  check(main.contains("Runnable returnRebuild;"),"origin rebuild field");
  check(main.contains("q.returnRebuild = currentScreenRebuild;"),"origin captured at enqueue");
  check(s.contains("q.returnRebuild.run();"),"tap runs origin rebuild");
  // Activity clean.
  check(read("app/src/main/java/com/zyro/compress/ActivityScreen.java").contains("compactHead(a, \"ACTIVITY\""),"activity compact head");
  check(!s.contains("Runs in background. Cancel anytime."),"activity guide removed");
  check(!s.contains("\"Jobs, queue and finished work.\""),"activity subtitle removed");
  check(Logic.CHANGELOG_LINES[73].startsWith("v1.14.3"),"changelog first");
  System.out.println("Ui1112Test: "+passed+" passed");
 }
}
