package com.zyro.compress;
import java.nio.file.*;
public class Ui11433Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String ma=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    String upd=read("update.json");
    check(gradle.contains("versionCode 158")&&gradle.contains("1.14.78"),"gradle version");
    check(mf.contains("versionCode=\"158\"")&&mf.contains("1.14.78"),"manifest version");
    check(Logic.CHANGELOG_LINES[45].startsWith("v1.14.33"),"changelog first");
    check(Logic.CHANGELOG_LINES[46].startsWith("v1.14.32"),"players kept");
    check(Logic.CHANGELOG_LINES[45].contains("Zayed Ali"),"credit");
    check(upd.contains("\"versionName\": \"1.14.78\""),"feed untouched held");
    // clearance inside content, not ScrollView padding
    check(ma.contains("child.setPadding(child.getPaddingLeft()"),"clearance inside child");
    check(ma.contains("Ui.dp(this, 122)"),"122 clearance");
    check(!ma.contains("sv.setPadding(sv.getPaddingLeft()"),"no sv padding clearance");
    check(ma.contains("CappedScrollView"),"menu capped excluded");
    check(ma.contains("setOnScrollChangeListener"),"dock listener kept");
    // Manager short-list scroll guarantee
    check(fm.contains("listCol.setPadding(0, 0, 0, Ui.dp(a, 122))"),"manager content clearance");
    check(!fm.contains("listCol.setPadding(0, 0, 0, Ui.dp(a, 18))"),"old 18 gone");
    check(fm.contains("setMinimumHeight("),"manager min height");
    check(fm.contains("h + Ui.dp(a, 120)"),"manager viewport+120");
    check(fm.contains("managerListScroll"),"dedicated manager tag");
    // Output restored pieces
    check(sc.contains("menuBtn.addView(menuIcon, menuLp)"),"hamburger icon added");
    check(sc.contains("chipBarRef[0] = chipBar"),"chip bar fixed ref");
    check(sc.contains("page.addView(chipBarRef[0])"),"chip bar above scroll");
    check(!sc.contains("col.addView(chipBar)"),"chips not in scroll col");
    check(sc.contains("col.setPadding(0, 0, 0, Ui.dp(a, 122))"),"output clearance");
    check(sc.contains("col.setMinimumHeight(want)"),"output min height");
    check(sc.contains("outputListScroll"),"dedicated output tag");
    check(sc.contains("outputChipScroll"),"dedicated chip tag");
    check(sc.contains("No finished task."),"empty state kept");
    check(sc.contains("convertingBar"),"converting row kept");
    check(sc.contains("\"Sort:\""),"sort in menu kept");
    check(sc.contains("Choose tool"),"menu kept");
    // players untouched markers
    check(sc.contains("AudioPlayer")||fm.contains("AudioPlayer"),"audio player kept");
    System.out.println("Ui11433Test PASS "+n);
  }
}
