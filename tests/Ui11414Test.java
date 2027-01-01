package com.zyro.compress;
import java.nio.file.*;
public class Ui11414Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(gradle.contains("versionCode 162")&&gradle.contains("1.14.82"),"gradle version");
    check(mf.contains("versionCode=\"162\"")&&mf.contains("1.14.82"),"manifest version");
    check(Logic.CHANGELOG_LINES[68].startsWith("v1.14.14"),"changelog first");
    check(Logic.CHANGELOG_LINES[69].startsWith("v1.14.13"),"one-name kept");
    check(Logic.CHANGELOG_LINES[68].contains("scroll on their own"),"changelog dedicated scroll");
    // Manager chips: own horizontal scroll row, remembered
    check(!fm.contains("managerChipScroll"),"old manager chip row removed");
    check(!fm.contains("browseChipScrollX"),"old chip position slot removed");
    check(!fm.contains("chipScroll"),"old chip scroll gone");
    check(!fm.contains("Equal weights across the exact screen width"),"manager chips no longer locked fit");
    // Manager list: own vertical position, tab rides along
    check(fm.contains("managerListScroll"),"manager list tag");
    check(fm.contains("browseListScrollY"),"manager list position slot");
    check(fm.contains("applyPendingRestore"),"manager restore after chunks");
    check(fm.contains("m.tab = browseTab"),"manager tab remembered");
    check(fm.contains("captureBrowseScroll"),"manager capture on switch");
    // Output: separate slots, never the Manager ones
    check(sc.contains("outputChipScrollX = -1"),"output chip slot separate");
    check(sc.contains("outputListScrollY"),"output list slot separate");
    check(sc.contains("outputListScroll"),"output list tag");
    check(sc.contains("captureFilesScroll(holder)"),"capture before holder empties");
    check(sc.contains("onViewDetachedFromWindow"),"capture leaving Files");
    check(sc.contains("outputScroll.scrollTo(0, y)"),"output list restore");
    // First Output entry still reveals selected chip
    check(sc.contains("revealChip.accept(initialSel, false)"),"first entry reveal kept");
    // Picker/tool rows audit: only the two dedicated rows scroll sideways in Files
    check(sc.contains("outputChipScroll"),"output chip tag kept");
    System.out.println("Ui11414Test: "+n+" checks passed");
  }
}
