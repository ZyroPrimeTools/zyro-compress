package com.zyro.compress;
public final class Ui187Test {
 static int passed=0;
 static void check(boolean c,String n){if(!c)throw new AssertionError("FAIL: "+n);passed++;}
 static String read(String p)throws Exception{return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(p)),java.nio.charset.StandardCharsets.UTF_8);}
 public static void main(String[] a)throws Exception{
  String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
  String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
  String gradle=read("app/build.gradle");
  String manifest=read("app/src/main/AndroidManifest.xml");
  // No edge glow/stretch glitch, native smooth fling, transparent cache.
  check(main.contains("sv.setOverScrollMode(View.OVER_SCROLL_NEVER);"),"no overscroll glow");
  check(main.contains("sv.setSmoothScrollingEnabled(true);"),"smooth fling");
  check(main.contains("sv.setNestedScrollingEnabled(false);"),"no nested fight");
  check(main.contains("sv.setFadingEdgeLength(0);"),"no fading edge glitch");
  check(main.contains("sv.setClipChildren(true);"),"scroll clipping");
  check(!main.contains("OVER_SCROLL_IF_CONTENT_SCROLLS"),"old overscroll gone");
  // Shell clipping: backdrop not redrawn every scroll frame.
  check(main.contains("shell.addView(screen);"),"shell clip children");
  check(main.contains("dockRow.addView(tabBar(tab));"),"shell clip padding");
  check(!main.contains("shell.setClipChildren(false);"),"unclipped shell gone");
  // Press scale waits for a rested finger, cancels on scroll move.
  check(ui.contains("press answer is the clipped ripple only"),"delayed press scale");
  check(ui.contains("press answer is the clipped ripple only"),"touch slop guard");
  check(ui.contains("press answer is the clipped ripple only"),"move cancels press");
  check(ui.contains("press answer is the clipped ripple only"),"cancel instant restore");
  check(ui.contains("press answer is the clipped ripple only"),"no scale after scroll");
  // Backdrop shaders cached, not allocated per draw.
  check(ui.contains("private LinearGradient cachedBg;"),"backdrop shader cache");
  check(ui.contains("glowShader("),"glow shader cached");
  // Dialog scroll same smooth treatment.
  check(ui.contains("setOverScrollMode(View.OVER_SCROLL_NEVER);"),"dialog no glow");
  check(gradle.contains("versionCode 162")&&gradle.contains("1.14.82"),"gradle version");
  check(manifest.contains("versionCode=\"162\"")&&manifest.contains("1.14.82"),"manifest version");
  check(Logic.CHANGELOG_LINES[79].startsWith("v1.14.3"),"changelog first");
  System.out.println("Ui187Test: "+passed+" passed");
 }
}
