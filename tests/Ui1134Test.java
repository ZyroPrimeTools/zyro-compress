package com.zyro.compress;
import java.nio.file.*;
public class Ui1134Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String mf=read("app/src/main/AndroidManifest.xml");
    // Compact Files head
    check(sc.contains("filesTitle = Ui.text(a, \"Files\", 30,"),"title 30sp preview");
    check(sc.contains("head.setPadding(0, Ui.dp(a,10), 0, Ui.dp(a,6))"),"head full width v1.14.0");
    check(sc.contains("Ui.dp(a, 34), 1f"),"segment btn 34, total 40");
    check(sc.contains("{\"Manager\", \"Output Folder\"}"),"rename segment");
    check(!sc.contains("{\"Manager\", \"Finished\"}"),"no Finished segment");
    check(sc.contains("sheetDialog(a, \"Output Folder\""),"sheet renamed");
    check(sc.contains("\"No finished task.\""),"empty text");
    check(sc.contains("Ui.dp(a, 250), Ui.dp(a, 230)"),"empty art centred");
    check(sc.contains("Ui.dp(a, 48));\n                chipLp.setMargins"),"output chips 48 touch 40 drawn");
    // Manager compact header
    check(fm.contains("browseSortRow()"),"sort text row");
    check(fm.contains("Logic.filesSortLabel(sort)"),"sort menu label");
    check(fm.contains("Ui.dp(a, 40))"),"sort row 40dp");
    check(!fm.contains("sortChips = chipRow(SORTS"),"no big sort chips");
    check(!fm.contains("managerChipScroll"),"old type chip row removed");
    check(!fm.contains("pill.addView(countText)"),"count not in breadcrumb pill");
    check(!fm.contains("countText"),"detached count sink gone");
    check(read("app/build.gradle").contains("versionCode 156"),"vc74");
    check(mf.contains("versionCode=\"156\"")&&mf.contains("1.14.76"),"manifest");
    check(Logic.CHANGELOG_LINES[73].startsWith("v1.14.3"),"changelog");
    System.out.println("Ui1134Test: "+n+" passed");
  }
}
