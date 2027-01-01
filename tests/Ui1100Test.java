package com.zyro.compress;
/** Ui1100Test: superseded legacy Home removed in v1.12.6 duplicate audit; current clean inventory asserted. */
public final class Ui1100Test {
 static int passed=0;
 static void check(boolean c,String n){if(!c)throw new AssertionError("FAIL: "+n);passed++;}
 static String read(String p)throws Exception{return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(p)),java.nio.charset.StandardCharsets.UTF_8);}
 public static void main(String[] a)throws Exception{
  String s=read("app/src/main/java/com/zyro/compress/Screens.java");
  check(!s.contains("homeLegacy")&&!s.contains("homeQuickActionsCard")&&!s.contains("homeSocialPlatforms"),"dead legacy home gone");
  check(s.contains("\"Video Converter\"")&&s.contains("\"VIDEO\"")&&s.contains("\"AUDIO\"")&&s.contains("\"MORE\""),"current home inventory");
  check(!s.contains("\"QUICK ACTIONS\"")&&!s.contains("\"SOCIAL PLATFORMS\""),"no legacy duplicate sections");
  check(read("app/build.gradle").contains("versionCode 163"),"vc66");
  check(Logic.CHANGELOG_LINES[80].startsWith("v1.14.3"),"changelog");
  System.out.println("Ui1100Test: "+passed+" passed");
 }
}
