package com.zyro.compress;
import java.nio.file.*;
public class Ui1123Test {
  static int n=0;
  static void check(boolean c,String m){ n++; if(!c) throw new AssertionError("FAIL: "+m); }
  static String read(String p) throws Exception { return new String(Files.readAllBytes(Paths.get(p)),"UTF-8"); }
  public static void main(String[] args) throws Exception {
    String s=read("app/src/main/java/com/zyro/compress/Screens.java");
    String inv=s.substring(s.indexOf("static void addToolInventory"),s.indexOf("static void openResetTone"));
    String hub=s.substring(s.indexOf("static View compressHub"),s.indexOf("// ------------------------------------------------------------ Activity"));
    check(inv.contains("\"VIDEO\"")&&inv.contains("\"AUDIO\"")&&inv.contains("\"MORE\""),"home full grid");
    check(!hub.contains("addToolInventory"),"compress not duplicate grid");
    check(!hub.contains("Video Merger")&&!hub.contains("Audio Cutter")&&!hub.contains("\"GIF\""),"no duplicate remaining tools");
    for(String t:new String[]{"Compress Video","Smart Scan","Batch","Platform","Custom","Compress Audio","Image"})
      check(hub.contains("\""+t+"\""),"compress tile "+t);
    check(hub.contains("Store.loadHistory")&&hub.contains("savedPercent"),"real saved stats");
    check(read("app/build.gradle").contains("versionCode 155"),"vc65");
    check(Logic.CHANGELOG_LINES[72].startsWith("v1.14.3"),"changelog");
    System.out.println("Ui1123Test: "+n+" passed");
  }
}
