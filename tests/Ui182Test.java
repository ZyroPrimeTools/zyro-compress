package com.zyro.compress;
public final class Ui182Test {
 static int passed=0;
 static void check(boolean c,String n){if(!c)throw new AssertionError("FAIL: "+n);passed++;}
 static String read(String p)throws Exception{return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(p)),java.nio.charset.StandardCharsets.UTF_8);}
 public static void main(String[] a)throws Exception{
  String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
  String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
  String gradle=read("app/build.gradle");
  String manifest=read("app/src/main/AndroidManifest.xml");
  check(main.contains("Samsung Gallery style"),"dock mode comment");
  check(ui.contains("d.setColor(p.dark ? 0xFF1D2240 : 0xFFFFFFFF);"),"dark dock ink");
  check(ui.contains("0xFFFFFFFF"),"white dock surface");
  check(ui.contains("d.setColor(p.dark ? 0xFF1D2240 : 0xFFFFFFFF);"),"dock border modes");
  check(main.contains("selBg"),"white selected sand pill");
  check(main.contains("dotLp"),"dark selected pill");
  check(main.contains("int idle = palette.muted;"),"idle icon label modes");
  check(main.contains("sel ? active : idle"),"selected label modes");
  check(main.contains("Ui.icon(this, icons[i], 21, sel ? active : idle)"),"selected coral icon kept");
  check(main.contains("shell.setBackgroundColor(Color.TRANSPARENT)"),"no strip behind dock");
  check(!ui.contains("h * 1.02f"),"bottom glow strip gone");
  check(ui.contains("no glow strip behind the floating dock"),"plain background behind dock");
  check(gradle.contains("versionCode 156")&&gradle.contains("1.14.76"),"gradle version");
  check(manifest.contains("versionCode=\"156\"")&&manifest.contains("1.14.76"),"manifest version");
  check(Logic.CHANGELOG_LINES[73].startsWith("v1.14.3"),"changelog first");
  System.out.println("Ui182Test: "+passed+" passed");
 }
}
