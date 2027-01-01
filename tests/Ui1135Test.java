package com.zyro.compress;
import java.nio.file.*;
public class Ui1135Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String ma=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String mf=read("app/src/main/AndroidManifest.xml");
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    // Output Folder reference layout
    check(sc.contains("? \"Output Folder\" : \"Files\""),"output title");
    check(sc.contains("seg.setVisibility(View.VISIBLE)"),"segment always visible");
    check(sc.contains("\"Choose tool\""),"menu button");
    check(ui.contains("case \"menu\""),"menu icon");
    check(read("app/src/main/java/com/zyro/compress/Logic.java").contains("\"Video to Audio\"")&&read("app/src/main/java/com/zyro/compress/Logic.java").contains("\"Video Cutter\""),"reference chips");
    check(sc.contains("chipBar.addView(menuBtn)")&&sc.contains("chipBar.addView(hsv)"),"menu plus side scroll chips");
    check(sc.contains("empty.setGravity(Gravity.CENTER)"),"empty centred");
    check(sc.contains("\"No finished task.\""),"empty text");
    check(!sc.contains("Logic.filesCompressLabel(selected)"),"no empty action icon");
    check(sc.contains("\"Choose tool\""),"choose tool sheet");
    // Settings: no search, back, slim premium
    check(!sc.contains("Search settings"),"search removed");
    check(sc.contains("plainBackHeader(a, \"Settings\", () -> a.goBack())"),"settings plain back header");
    check(sc.contains("static void openSettings(MainActivity a)"),"settings stack step");
    check(ma.contains("Screens.openSettings(this)"),"gear opens stack settings");
    check(sc.contains("premiumGradient(a, 999)"),"premium gradient button");
    check(sc.contains("Ui.cardSurface(a, a.palette, 22)"),"premium card tint");
    check(sc.contains("settingsRow(a, \"Auto-save\""),"simple settings rows");
    check(read("app/build.gradle").contains("versionCode 158"),"vc75");
    check(mf.contains("versionCode=\"158\"")&&mf.contains("1.14.78"),"manifest");
    check(sc.contains("settingsHeading(a, \"Display\")"),"Theme under Display");
    check(sc.contains("settingsTheme(a)"),"Theme route");
    check(sc.contains("settingsPage(a, \"Theme\")"),"Theme page title");
    check(!sc.contains("\"Appearance\",")&&!sc.contains("\"PERSONALISE\""),"no Appearance/PERSONALISE user-facing");
    check(Logic.CHANGELOG_LINES[75].startsWith("v1.14.3"),"changelog");
    // Side fit: one 8dp edge everywhere, grid edge-to-edge
    check(ui.contains("SPACE_PAGE = 8"),"8dp page edge");
    check(sc.contains("Ui.dp(a, Ui.SPACE_PAGE)"),"screens 8dp");
    check(ma.contains("Ui.dp(this, Ui.SPACE_PAGE)"),"header/dock 8dp");
    check(sc.contains("titleRow.setPadding(Ui.dp(a,8)"),"files title 8dp v1.14.0");
    check(fm.contains("int searchSide = browse ? 0 : Ui.dp(a, 8)"),"search full width browse, 8dp picker");
    check(!fm.contains("managerChipScroll"),"old chip row removed");
    check(fm.contains("listCol.setPadding(0, 0, 0,"),"grid edge to edge");
    check(fm.contains("barLp.setMargins(Ui.dp(a, browse ? 12 : 14)"),"selection bar 14dp");
    System.out.println("Ui1135Test: "+n+" passed");
  }
}
