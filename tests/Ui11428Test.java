package com.zyro.compress;
import java.nio.file.*;
public class Ui11428Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    String upd=read("update.json");
    check(gradle.contains("versionCode 157")&&gradle.contains("1.14.77"),"gradle version");
    check(mf.contains("versionCode=\"157\"")&&mf.contains("1.14.77"),"manifest version");
    check(Logic.CHANGELOG_LINES[49].startsWith("v1.14.28"),"changelog first");
    check(Logic.CHANGELOG_LINES[49].contains("Samsung blue"),"changelog blue");
    check(Logic.CHANGELOG_LINES[50].startsWith("v1.14.27"),"music kept");
    check(upd.contains("\"versionName\": \"1.14.76\""),"feed untouched held");
    // Samsung blue everywhere in selection, pink gone there.
    check(ui.contains("SELECTION_BLUE = 0xFF2F7CF6"),"samsung blue constant");
    check(ui.contains("paint.setColor(SELECTION_BLUE)"),"tick circle blue");
    check(ui.contains("return solid(c, ACCENT_DEEP, 999)"),"pro pill deep blue step28");
    check(sc.contains("Ui.solid(a, Ui.ACCENT_DEEP, 7)"),"settings pro pill deep blue step28");
    check(fm.contains("\"Compress\", Ui.SELECTION_BLUE, Ui.SELECTION_BLUE"),"compress blue");
    check(fm.contains("od.setStroke(Ui.dp(a, 3), Ui.SELECTION_BLUE)"),"grid overlay blue");
    check(fm.contains("browse ? Ui.SELECTION_BLUE : Ui.ACCENT"),"badge blue");
    check(!fm.contains("0x2EE84FA3")&&!fm.contains("0x1FE84FA3"),"pink row fill gone");
    check(fm.contains("row itself")&&fm.contains("stays clean"),"clean row rule");
    // Samsung header: All circle + All under, big count, plain Cancel.
    check(fm.contains("Samsung selection header"),"samsung header");
    check(fm.contains("Ui.text(a, \"All\", 12, p.muted"),"all label under circle");
    check(fm.contains("Ui.text(a, \"\", 22, p.text, true)"),"big selected text");
    check(fm.contains("Ui.text(a, \"Cancel\", 17, p.text"),"plain cancel text");
    check(!fm.contains("countPill"),"count pill gone");
    // Title/PRO/segment hide, breadcrumb + sort stay.
    check(fm.contains("selectionConsumer"),"selection feed");
    check(sc.contains("head.setVisibility(selecting"),"head hides selecting");
    check(fm.contains("boolean list = !homeMode;"),"breadcrumb sort stay");
    // Thin liquid bottom bar, both themes.
    check(fm.contains("p.dark ? 0xFF2B3049 : 0xFFFFFFFF"),"liquid bar surface");
    check(!fm.contains("Ui.solid(a, 0xFF14172B, 999)"),"thick black bar gone");
    check(fm.contains("Ui.dp(a, browse ? 54 : 58)"),"thin bar");
    check(fm.contains("\"move\", \"Move\"")&&fm.contains("p.text, p.text"),"bar actions text colour");
    // Selection behaviour unchanged.
    check(fm.contains("beginDragSelect"),"drag select kept");
    check(fm.contains("showMoveCopySheet(true)"),"move kept");
    check(fm.contains("selectionEntryCount"),"count kept");
    System.out.println("Ui11428Test: "+n+" checks passed");
  }
}
