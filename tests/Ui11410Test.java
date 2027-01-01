package com.zyro.compress;
import java.nio.file.*;
public class Ui11410Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String ma=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(gradle.contains("versionCode 160")&&gradle.contains("1.14.80"),"gradle version");
    check(mf.contains("versionCode=\"160\"")&&mf.contains("1.14.80"),"manifest version");
    check(Logic.CHANGELOG_LINES[70].startsWith("v1.14.10"),"changelog first");
    check(Logic.CHANGELOG_LINES[71].startsWith("v1.14.9"),"changelog second kept");
    check(Logic.CHANGELOG_LINES[70].contains("same pink"),"changelog pro pink");
    check(Logic.CHANGELOG_LINES[70].contains("Compress tab now says Compress only"),"changelog compress title");
    // 1. Pro pill same pink everywhere.
    check(ui.contains("public static GradientDrawable proPillSurface"),"pro pill helper");
    check(ui.contains("return solid(c, ACCENT_DEEP, 999);"),"pro pill deep blue step28");
    check(ma.contains("pro.setBackground(Ui.proPillSurface(this));"),"home/compress pro pink");
    check(sc.contains("outputPro.setBackground(Ui.proPillSurface(a));"),"files pro pink");
    check(!sc.contains("outputPro.setBackground(Ui.gradient"),"files pro not coral gradient");
    check(sc.contains("p.setBackground(Ui.proPillSurface(a));"),"tile pro badge pink");
    check(sc.contains("proPill.setBackground(Ui.solid(a, Ui.ACCENT_DEEP, 7));"),"settings pro pill blue");
    // 2. Titles: Home Zyro Compress, Compress only, Files.
    check(ma.contains("return header(\"Zyro Compress\", subtitle, showLogo);"),"home title kept");
    check(sc.contains("a.header(\"Compress\", \"\", true)"),"compress title only");
    check(sc.contains("? \"Output Folder\" : \"Files\""),"files title kept");
    // 3. Slim premium dock both themes.
    check(ma.contains("Ui.dp(this, 64)"),"dock 64dp slim");
    check(!ma.contains("ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 72)"),"dock not 72dp");
    check(ma.contains("dockRow.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), 0);"),"dock 14dp sides");
    check(ma.contains("registerFloatingBar(dockRow, 12);"),"dock bottom 12");
    check(ma.contains("itemLp.setMargins(Ui.dp(this, 3), Ui.dp(this, 2),"),"selected inset pill");
    check(ma.contains("0xFFDCE9FD"),"light selected blue tint");
    check(ui.contains("d.setColor(p.dark ? 0xFF1D2240 : 0xFFFFFFFF);"),"light floating border clear");
    check(ma.contains("Ui.softShadow(bar, palette, 8, 999);"),"dock soft shadow");
    // 4. Slim premium selection bar, refined Next.
    check(fm.contains("Ui.dp(a, browse ? 54 : 58)"),"selection bar 58dp");
    check(fm.contains("barLp.setMargins(Ui.dp(a, browse ? 12 : 14)"),"selection bar 14dp sides");
    check(fm.contains("int baseBottom = browse ? 10 : 12;"),"selection bar bottom 12");
    check(fm.contains("Ui.dp(a, browse ? 72 : 82), Ui.dp(a, 46)"),"next refined size");
    check(fm.contains("p.dark ? Color.WHITE : Ui.INK"),"next ink/white pill");
    check(!fm.contains("Ui.gradient(a, 999));\n                nextBtn"),"next not orange blob");
    check(fm.contains("selText = Ui.text(a, \"0 selected\", 13,"),"count left kept");
    check(fm.contains("\"\\u00D7 Clear\""),"clear kept");
    System.out.println("Ui11410Test: "+n+" checks passed");
  }
}
