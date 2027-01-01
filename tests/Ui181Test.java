package com.zyro.compress;
public final class Ui181Test {
 static int passed=0;
 static void check(boolean c,String n){if(!c)throw new AssertionError("FAIL: "+n);passed++;}
 static String read(String p)throws Exception{return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(p)),java.nio.charset.StandardCharsets.UTF_8);}
 public static void main(String[] a)throws Exception{
  String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
  String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
  String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
  String gradle=read("app/build.gradle");
  String manifest=read("app/src/main/AndroidManifest.xml");
  String bg=read("app/src/main/res/drawable/ic_launcher_background.xml");
  String fg=read("app/src/main/res/drawable/ic_launcher_foreground.xml");
  String bgNight=read("app/src/main/res/drawable-night/ic_launcher_background.xml");
  String fgNight=read("app/src/main/res/drawable-night/ic_launcher_foreground.xml");
  check(ui.contains("white type in light theme, dark type in"),"exact logo modes");
  check(ui.contains("0xFFFFFFFF, 0xFFEEF0F6"),"white logo surface");
  check(ui.contains("0xFF232842, 0xFF1D2240"),"dark logo surface");
  check(ui.contains("paint.setColor(ACCENT)"),"coral bars both");
  check(ui.contains("dark ? IVORY : INK"),"play ink white ivory dark");
  check(ui.contains("logo(Context c, Palette p, int sizeDp)"),"palette logo");
  check(main.contains("Ui.logo(this, palette, 38)"),"home header mode logo");
  check(!sc.contains("Ui.logo("),"no logo in screens v1.11.3");
  check(!sc.contains("Ui.logo(a, 48)"),"no fixed logo screens");
  check(bg.contains("#FFFFFF")&&bg.contains("#F3EDE3"),"launcher white surface");
  check(bgNight.contains("#232833")&&bgNight.contains("#101218"),"launcher dark surface");
  check(fg.contains("#FF5A3C")&&fg.contains("#14161A"),"launcher white mark");
  check(fgNight.contains("#FF5A3C")&&fgNight.contains("#FAF7F2"),"launcher dark mark");
  check(!bg.contains("#2F7BFF")&&!bgNight.contains("#E84FA3"),"old gradient icon gone");
  check(gradle.contains("versionCode 166")&&gradle.contains("1.14.86"),"gradle version");
  check(manifest.contains("versionCode=\"166\"")&&manifest.contains("1.14.86"),"manifest version");
  check(Logic.CHANGELOG_LINES[83].startsWith("v1.14.3"),"changelog first");
  // Vector-only launcher icon: adaptive v26 + legacy layer-list
  // in mipmap-anydpi for older Android, no binary PNGs in repo.
  // A values alias mipmap -> drawable fails lint ReferenceType.
  String legacy=read("app/src/main/res/mipmap-anydpi/ic_launcher.xml");
  String legacyRound=read("app/src/main/res/mipmap-anydpi/ic_launcher_round.xml");
  String adaptive=read("app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml");
  check(legacy.contains("<layer-list")
   &&legacy.contains("@drawable/ic_launcher_background")
   &&legacy.contains("@drawable/ic_launcher_foreground"),"legacy icon layers");
  check(legacyRound.contains("<layer-list")
   &&legacyRound.contains("@drawable/ic_launcher_foreground"),"legacy round icon layers");
  check(adaptive.contains("<adaptive-icon"),"adaptive icon v26");
  check(!java.nio.file.Files.exists(java.nio.file.Paths.get(
   "app/src/main/res/values/ic_launcher_alias.xml")),"no mipmap alias");
  check(manifest.contains("android:icon=\"@mipmap/ic_launcher\"")
   &&manifest.contains("android:roundIcon=\"@mipmap/ic_launcher_round\""),"manifest icons");
  System.out.println("Ui181Test: "+passed+" passed");
 }
}
