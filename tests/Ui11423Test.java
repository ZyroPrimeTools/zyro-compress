package com.zyro.compress;
import java.nio.file.*;
public class Ui11423Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String gv=read("app/src/main/java/com/zyro/compress/GalleryViewer.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    String upd=read("update.json");
    check(gradle.contains("versionCode 157")&&gradle.contains("1.14.77"),"gradle version");
    check(mf.contains("versionCode=\"157\"")&&mf.contains("1.14.77"),"manifest version");
    check(Logic.CHANGELOG_LINES[54].startsWith("v1.14.23"),"changelog first");
    check(Logic.CHANGELOG_LINES[54].contains("beside the button"),"changelog anchored");
    check(Logic.CHANGELOG_LINES[55].startsWith("v1.14.22"),"ghost kept");
    check(upd.contains("1.14.76"),"feed untouched held");
    // Placement: below top-right button, right aligned.
    int[] r=Logic.menuPlacement(900,200,100,100,700,500,1080,2400,30,15,true);
    check(r[0]==300&&r[1]==315&&r[2]==1,"files menu below dots right");
    // Below does not fit -> above (selection More bottom bar).
    r=Logic.menuPlacement(900,2200,100,120,700,500,1080,2400,30,15,true);
    check(r[1]==1685&&r[2]==0,"selection more above button");
    // Left filter menu below, clamped left.
    r=Logic.menuPlacement(20,600,180,90,700,800,1080,2400,30,15,false);
    check(r[0]==30&&r[1]==705&&r[2]==1,"filter below clamped");
    // Never off screen right/bottom.
    r=Logic.menuPlacement(1000,2300,80,80,700,900,1080,2400,30,15,false);
    check(r[0]>=30&&r[0]+700<=1050&&r[1]>=30&&r[1]+900<=2370,"clamped on screen");
    // Anchors wired, no bottom-sheet menu in FileManager.
    check(fm.contains("v -> showFilesMenu(v)"),"files anchor");
    check(fm.contains("showMenuCard(v, \"Show\""),"filter anchor");
    check(fm.contains("showMenuCard(v, \"Sort by\""),"sort anchor");
    check(fm.contains("v -> showMoreMenu(v))"),"selection more anchor");
    check(fm.contains("Logic.menuPlacement(loc[0], loc[1]"),"fm placement");
    check(fm.contains("attrs.gravity = Gravity.TOP | Gravity.LEFT"),"fm top-left gravity");
    check(fm.contains("Select folder")&&fm.contains("attrs.gravity = Gravity.BOTTOM"),"select folder real sheet, menus anchored");
    check(fm.contains("setCanceledOnTouchOutside(true)"),"outside tap closes");
    check(sc.contains("Logic.menuPlacement(loc[0], loc[1]"),"output placement");
    check(gv.contains("showMoreMenu(v);"),"viewer anchor");
    check(gv.contains("Logic.menuPlacement(loc[0]"),"viewer placement");
    check(!gv.contains("attrs.y = Ui.dp(a, 70)"),"viewer not fixed y");
    // Real sheets stay sheets.
    check(sc.contains("sheetDialog(a, \"Sample preview\""),"sample sheet kept");
    System.out.println("Ui11423Test "+n+" checks passed");
  }
}
