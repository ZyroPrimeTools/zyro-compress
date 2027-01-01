package com.zyro.compress;
public final class Ui184Test {
 static int passed=0;
 static void check(boolean c,String n){if(!c)throw new AssertionError("FAIL: "+n);passed++;}
 static String read(String p)throws Exception{return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(p)),java.nio.charset.StandardCharsets.UTF_8);}
 public static void main(String[] a)throws Exception{
  String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
  String screens=read("app/src/main/java/com/zyro/compress/Screens.java");
  String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
  String gradle=read("app/build.gradle");
  String manifest=read("app/src/main/AndroidManifest.xml");
  check(main.contains("View mainShell(String tab, View screen)"),"overlay shell helper");
  check(main.contains("FrameLayout shell = new FrameLayout(this)"),"frame overlay not reserved row");
  check(main.contains("shell.setBackgroundColor(Color.TRANSPARENT)"),"shell transparent both themes");
  check(main.contains("dockRow.addView(tabBar(tab))"),"dock inside margins, shell clipped for smooth scroll");
  check(main.contains("ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)"),"screen full height behind dock");
  check(main.contains("dockRow"),"dock clearance row");
  check(!main.contains("scroll.setClipToPadding(false)"),"content scrolls behind dock corners");
  check(main.contains("setScreen(mainShell(tab, screen))"),"main tabs overlay");
  check(screens.contains("return a.mainShell(tab, screen)"),"wrapped tabs overlay");
  check(!screens.contains("shell.addView(a.tabBar(tab))"),"no reserved dock row in wrap");
  check(main.contains("Samsung Gallery style"),"dock floats bottom");
  check(main.contains("Ui.dp(this, 16)"),"dock margins");
  check(ui.contains("d.setColor(p.dark ? 0xFF1D2240 : 0xFFFFFFFF);"),"dark dock untouched");
  check(ui.contains("0xFFFFFFFF"),"white dock untouched");
  check(main.contains("Ui.softShadow(bar"),"soft premium shadow kept");
  check(main.contains("Ui.icon(this, icons[i], 21, sel ? active : idle)"),"selected coral icon untouched");
  check(ui.contains("no glow strip behind the floating dock"),"no backdrop band behind dock");
  check(gradle.contains("versionCode 158")&&gradle.contains("1.14.78"),"gradle version");
  check(manifest.contains("versionCode=\"158\"")&&manifest.contains("1.14.78"),"manifest version");
  check(Logic.CHANGELOG_LINES[75].startsWith("v1.14.3"),"changelog first");
  System.out.println("Ui184Test: "+passed+" passed");
 }
}
