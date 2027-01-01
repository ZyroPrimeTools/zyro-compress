package com.zyro.compress;
import java.nio.file.*;
public class Ui11429Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    String upd=read("update.json");
    check(gradle.contains("versionCode 160")&&gradle.contains("1.14.80"),"gradle version");
    check(mf.contains("versionCode=\"160\"")&&mf.contains("1.14.80"),"manifest version");
    check(Logic.CHANGELOG_LINES[51].startsWith("v1.14.29"),"changelog first");
    check(Logic.CHANGELOG_LINES[51].contains("free space"),"changelog free space");
    check(Logic.CHANGELOG_LINES[52].startsWith("v1.14.28"),"blue selection kept");
    check(upd.contains("\"versionName\": \"1.14.79\""),"feed untouched held");
    // Logic helpers behave.
    check(!Logic.floatingHeaderVisible(0,160),"floating off at top");
    check(!Logic.floatingHeaderVisible(160,160),"floating off at threshold");
    check(Logic.floatingHeaderVisible(161,160),"floating on deep");
    check(Logic.freeSpaceLabel(119L*1024*1024*1024).endsWith(" free"),"free label");
    check(Logic.freeSpaceLabel(-5).endsWith(" free"),"free label clamped");
    // Free space under big title, real StatFs, no jump.
    check(sc.contains("filesFreeSpace"),"free space view");
    check(sc.contains("stat.getAvailableBytes()"),"real free bytes");
    check(sc.contains("Logic.freeSpaceLabel("),"free label used");
    check(sc.contains("View.INVISIBLE : View.VISIBLE"),"reserved both states");
    // Floating pill header on scroll.
    check(fm.contains("paintFloatingChrome"),"floating chrome painter");
    check(fm.contains("Logic.floatingHeaderVisible(scrollY,"),"floating threshold");
    check(fm.contains("\"floatingBack\""),"round back circle");
    check(fm.contains("\"floatingActions\""),"search menu pill holder");
    check(fm.contains("crumbActions.addView(searchBtn)"),"search in pill");
    check(fm.contains("crumbActions.addView(menuBtn)"),"menu in pill");
    check(fm.contains("paintFloatingChrome(y)"),"scroll feeds floating");
    check(fm.contains("handleBack();"),"back circle real back");
    check(fm.contains("backBtn.setVisibility(View.VISIBLE)"),"back always visible at top");
    check(!fm.contains("crumbBackBtn.setVisibility(floating"),"back never scroll-hidden");
    // Breadcrumb sticky + side scroll kept.
    check(fm.contains("breadcrumbScroll.fullScroll("),"breadcrumb rest end");
    check(fm.contains("boolean list = !homeMode;"),"breadcrumb stays");
    // Selection floating pill + total size under count.
    check(fm.contains("selHeaderSize"),"selection size view");
    check(fm.contains("Logic.formatBytes(total)"),"real selection total");
    check(fm.contains("p.dark ? 0xFF2B3049 : 0xFFFFFFFF, 999)"),"selection floating pill");
    check(fm.contains("Samsung selection header"),"samsung header kept");
    check(fm.contains("beginDragSelect"),"drag select kept");
    check(fm.contains("showMoveCopySheet(true)"),"move kept");
    check(fm.contains("selectionEntryCount"),"count kept");
    System.out.println("Ui11429Test: "+n+" checks passed");
  }
}
