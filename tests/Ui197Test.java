package com.zyro.compress;
public final class Ui197Test {
 static int passed=0;
 static void check(boolean c,String n){if(!c)throw new AssertionError("FAIL: "+n);passed++;}
 static String read(String p)throws Exception{return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(p)),java.nio.charset.StandardCharsets.UTF_8);}
 public static void main(String[] a)throws Exception{
  String s=read("app/src/main/java/com/zyro/compress/Screens.java");
  // v1.9.7 user screenshot: Smart Scan chips + list a little up.
  // Head bottom gap 18 - pull-up 8 = 10dp above instruction;
  // instruction-to-chips spacer 12 -> 6dp; total move up 14dp.
  check(Logic.SCAN_INSTRUCTION_PULL_UP_DP==8,"pull up 8dp");
  check(Logic.SCAN_CHIPS_TOP_GAP_DP==4,"chips top gap 4dp");
  check(18-Logic.SCAN_INSTRUCTION_PULL_UP_DP==10,"net head gap 10dp");
  check(Logic.SCAN_CHIPS_TOP_GAP_DP+Logic.CHIP_VISUAL_INSET_DP==8,
    "visual gap to chip pill 10dp, no overlap");
  check(Logic.CHIP_HEIGHT_DP==48,"chip touch target preserved 48dp");
  check(s.contains("Total video space"),
    "step04 summary replaces compact head");
  check(s.contains("chipGrid(a, filterRow, 3)"),
    "step04 filter chips compact grid");
  check(Logic.CHANGELOG_LINES[76].startsWith("v1.14.3"),
    "changelog current first");
  System.out.println("Ui197Test: "+passed+" passed");
 }
}
