package com.zyro.compress;
public final class Ui193Test {
 static int passed=0;
 static void check(boolean c,String n){if(!c)throw new AssertionError("FAIL: "+n);passed++;}
 static String read(String p)throws Exception{return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(p)),java.nio.charset.StandardCharsets.UTF_8);}
 public static void main(String[] a)throws Exception{
  String s=read("app/src/main/java/com/zyro/compress/Screens.java");
  String m=read("app/src/main/java/com/zyro/compress/MainActivity.java");
  String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
  // Same design, smoother: no sheet/banner/toast travel animation.
  check(s.contains("softSheetIn"),"sheet soft slide");
  check(!s.contains("resultLogo.animate()"),"no result logo scale");
  check(!m.contains("pill.animate()"),"no toast travel");
  check(!m.contains("updateBanner.animate()"),"no banner travel");
  check(m.contains("Ui.fadeOutThen"),"toast alpha exit resets");
  // Backdrop theme switch instant, no full-screen crossfade.
  check(ui.contains("Theme switch is instant"),"backdrop instant");
  check(!ui.contains("animator.setDuration(220)"),"no backdrop crossfade");
  // Info sheets: one Close, no duplicate Cancel.
  check(s.contains("if (onPositive != null) {"),"cancel only with confirm");
  check(Logic.CHANGELOG_LINES[74].startsWith("v1.14.3"),"changelog current first");
  check(Logic.screenMotionMs(false,false)==0,"screen soft");
  System.out.println("Ui193Test: "+passed+" passed");
 }
}
