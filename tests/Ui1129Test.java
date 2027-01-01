package com.zyro.compress;
import java.nio.file.*;
public class Ui1129Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String s=read("app/src/main/java/com/zyro/compress/Screens.java");
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    check(ui.contains("iconColorFor")&&ui.contains("fillDuo")&&ui.contains("iconAction"),"duotone colourful icon actions");
    check(ui.contains("\"music\"")&&ui.contains("\"open\"")&&ui.contains("\"select\"")&&ui.contains("\"sort\""),"new premium icons");
    check(main.contains("dock-scroll")&&main.contains("screen.post")&&s.contains("attachDockScroll(content"),"dock every dynamic screen");
    check(main.contains("Ui.iconColorFor(\"bell\")")&&main.contains("Ui.iconColorFor(\"settings\")"),"header colourful icons");
    check(fm.contains("Select Files")&&fm.contains("\"All\", \"Folder\"")&&fm.contains("Sort by: "),"picker tabs sort");
    check(fm.contains("browse ? 4 : 3")&&fm.contains("pickerCell")&&fm.contains("setMaxLines(2)"),"picker 3 col filename 2 lines");
    check(fm.contains("folderYellow")&&fm.contains("browseFolderRow")&&fm.contains("items\")"),"folder yellow date count");
    check(fm.contains("Ui.iconAction(a, p, \"search\"")&&fm.contains("Ui.iconAction(a, p, \"select\""),"picker header icons");
    check(fm.contains("selBar.setVisibility(n == 0")&&fm.contains("Ui.floatingBarSurface(a, p)"),"next floating pill only selected");
    check(!fm.contains("tonalButtonFull(a, p, \"Close\"")&&!s.contains("tonalButtonFull(a, a.palette,\n                        \"Share\""),"no big share close");
    check(s.contains("HorizontalScrollView")&&s.contains("finishedTool")&&s.contains("outputTools"),"finished tool chips scroll");
    check(s.contains("No finished task.")&&ui.contains("FilesEmptyArtView"),"finished empty folder music");
    check(s.contains("Ui.iconAction(a, a.palette,\n                        \"share\"")&&s.contains("\"trash\", \"Delete\""),"finished icon toolbar");
    check(read("app/build.gradle").contains("versionCode 165"),"vc69");
    check(Logic.CHANGELOG_LINES[82].startsWith("v1.14.3"),"changelog");
    System.out.println("Ui1129Test: "+n+" passed");
  }
}
