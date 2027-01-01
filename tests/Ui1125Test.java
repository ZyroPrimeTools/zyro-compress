package com.zyro.compress;
import java.nio.file.*;
public class Ui1125Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String s=read("app/src/main/java/com/zyro/compress/Screens.java");
    String m=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String inv=s.substring(s.indexOf("static void addToolInventory"),s.indexOf("static void openVideoConverter"));
    check(inv.contains("\"Video Converter\"")&&inv.contains("heroConverter"),"hero video converter");
    check(!inv.contains("ht = Ui.text(a,\"Compress Video\""),"hero not compress");
    check(inv.contains("{\"compressVideo\",\"Compress Video\""),"compress tile in video section");
    check(s.contains("openPickerVideo(a, \"Video Converter\"")&&s.contains("tool(a, info, \"Extract Audio\")"),"hero files manager to audio");
    check(ui.contains("case \"videoToAudio\""),"film music icon");
    check(ui.contains("case \"heroConverter\""),"hero clapperboard convert icon");
    check(m.contains("case \"Files\": screen = Screens.files(this)"),"files tab manager");
    check(s.contains("static View files(MainActivity a)")&&s.contains("\"Manager\"")&&s.contains("\"Output Folder\""),"segmented files");
    check(s.contains("FileManager.createBrowse(a, y ->"),"browse embed");
    check(fm.contains("createBrowse")&&fm.contains("shareSelected")&&fm.contains("openSelected")&&fm.contains("deleteSelected"),"browse actions");
    check(fm.contains("\"Recent\", \"Videos\", \"Audio\", \"Images\", \"Folders\""),"manager tabs");
    check(read("app/build.gradle").contains("versionCode 163"),"vc65");
    check(Logic.CHANGELOG_LINES[80].startsWith("v1.14.3"),"changelog");
    System.out.println("Ui1125Test: "+n+" passed");
  }
}
