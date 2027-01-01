package com.zyro.compress;
import java.nio.file.*;
public class Ui11430Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    String upd=read("update.json");
    check(gradle.contains("versionCode 159")&&gradle.contains("1.14.79"),"gradle version");
    check(mf.contains("versionCode=\"159\"")&&mf.contains("1.14.79"),"manifest version");
    check(Logic.CHANGELOG_LINES[49].startsWith("v1.14.30"),"changelog grid line");
    check(Logic.CHANGELOG_LINES[49].contains("full width"),"changelog grid");
    check(Logic.CHANGELOG_LINES[50].startsWith("v1.14.29"),"header kept");
    check(upd.contains("\"versionName\": \"1.14.79\""),"feed untouched held");
    // Root cause gone: browse folder view no side padding on
    // the list column, so direct-files grid is edge-to-edge.
    check(fm.contains("listCol.setPadding(browse ? 0 : Ui.dp(a, 16),"),"browse listCol no side pad");
    check(!fm.contains("browse ? 8 : 16"),"old 8dp side pad gone");
    // Folder rows/headers carry their own inset instead.
    check(fm.contains("row.setPadding(Ui.dp(a, 16), Ui.dp(a, 12),"),"folder row own inset");
    check(fm.contains("head.setPadding(Ui.dp(a, 16), Ui.dp(a, 16),"),"Files head inset");
    check(fm.contains("headRow.setPadding(Ui.dp(a, 16), Ui.dp(a, 16),"),"date head left aligned");
    check(fm.contains("gridRow.setPadding(Ui.dp(a, 12), 0,"),"folder grid inset kept");
    // Grid rows themselves: browse zero side padding.
    check(fm.contains("gridRow.setPadding(browse ? 0 : Ui.dp(a, 14), 0,"),"browse grid row edge");
    // Gap only between cells, last column touches right edge.
    check(fm.contains("Ui.dp(a, gridCount >= 3 ? 0 : 2)"),"manager last col no margin");
    check(fm.contains("(i >= cols - 1 ? 0 : 2)"),"manager pads same rule");
    check(sc.contains("Ui.dp(a, gridCount >= 3 ? 0 : 2)"),"output last col no margin");
    check(sc.contains("Ui.dp(a, i >= 3 ? 0 : 2)"),"output pads same rule");
    // Equal square cells: weight 1, height from width/4.
    check(fm.contains("int cols = browse ? 4 : 3;"),"4 columns browse");
    check(fm.contains("(w - Ui.dp(a, 6)) / 4"),"square cell height");
    check(fm.contains("padGridRow(cols);"),"lone cell padded equal");
    // Picker checked: balanced 14dp sides (14 left, 6+8 right).
    check(fm.contains("browse ? 0 : Ui.dp(a, 6),"),"picker grid sides balanced");
    // Header/breadcrumb unchanged.
    check(fm.contains("breadcrumbScroll.fullScroll("),"breadcrumb kept");
    check(fm.contains("paintFloatingChrome"),"floating header kept");
    System.out.println("Ui11430Test: "+n+" checks passed");
  }
}
