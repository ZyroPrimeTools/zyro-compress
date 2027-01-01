package com.zyro.compress;
import java.nio.file.*;
public class Ui11419Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    String upd=read("update.json");
    check(gradle.contains("versionCode 157")&&gradle.contains("1.14.77"),"gradle version");
    check(mf.contains("versionCode=\"157\"")&&mf.contains("1.14.77"),"manifest version");
    check(Logic.CHANGELOG_LINES[58].startsWith("v1.14.19"),"changelog first");
    check(Logic.CHANGELOG_LINES[58].contains("no old and new mix"),"changelog clean files");
    check(Logic.CHANGELOG_LINES[59].startsWith("v1.14.18"),"files home kept");
    // Old chip patti and its code fully gone
    check(!fm.contains("managerChipScroll"),"no manager chip scroll view");
    check(!fm.contains("browseChipScrollX"),"no chip position slot");
    check(!fm.contains("browseChipRow"),"no chip row field");
    check(!fm.contains("tabChips"),"no tab chips field");
    check(!fm.contains("chipRow("),"no chip row builder");
    check(!fm.contains("paintTabChips"),"no chip painter");
    check(!fm.contains("visibleTabs"),"no visible tabs table");
    check(fm.contains("breadcrumbScroll")&&!fm.contains("managerChipScroll"),"scroll view is breadcrumb, no chip strip");
    // New system stays: categories, folders, favourites, storage, recent
    check(fm.contains("\"Downloads\"")&&fm.contains("\"Images\"")
        &&fm.contains("\"Audio\"")&&fm.contains("\"Videos\""),"categories stay");
    check(fm.contains("openBrowseList(TAB_RECENT, true, false)"),"downloads opens");
    check(fm.contains("openBrowseList(TAB_IMAGES, false, false)"),"images opens");
    check(fm.contains("openBrowseList(TAB_AUDIO, false, false)"),"audio opens");
    check(fm.contains("openBrowseList(TAB_VIDEOS, false, false)"),"videos opens");
    check(fm.contains("openBrowseList(TAB_FOLDERS, false, false)"),"folders opens");
    check(fm.contains("openBrowseList(TAB_RECENT, false, true)"),"favourites opens");
    check(fm.contains("openBrowseList(TAB_RECENT, false, false)"),"recent opens");
    check(fm.contains("StatFs")&&fm.contains("\"Recent files\"")
        &&fm.contains("\"See all\""),"storage and recent stay");
    // List chrome: breadcrumb, All filter, Sort, search
    check(fm.contains("breadcrumbRowView")&&fm.contains("browseSortRow"),"breadcrumb and sort row");
    check(fm.contains("\"All\", \"Essentials\", \"Videos\", \"Audio\""),"all filter stays");
    check(fm.contains("\"Name\", \"Date\", \"Size\", \"Type\""),"sort menu stays");
    check(fm.contains("searchOpen"),"search stays");
    // Dedicated scroll, selection, viewer scope preserved
    check(fm.contains("managerListScroll")&&fm.contains("browseListScrollY"),"manager list dedicated");
    check(sc.contains("outputChipScrollX")&&sc.contains("outputListScrollY"),"output dedicated separate");
    check(fm.contains("selHeaderText.setText(n + \" selected\")"),"selection count pill");
    check(fm.contains("\"Compress\", Ui.SELECTION_BLUE, Ui.SELECTION_BLUE"),"selection compress bar");
    check(fm.contains("showGalleryPreview"),"full viewer manager");
    check(fm.contains("showMiniPreview"),"picker mini preview");
    check(fm.contains("pickerTabsRow"),"tool picker segment kept");
    // Held: published feed untouched (released v1.14.18)
    check(upd.contains("\"versionName\": \"1.14.77\""),"update.json released v1.14.77, held untouched");
    System.out.println("Ui11419Test: "+n+" checks passed");
  }
}
