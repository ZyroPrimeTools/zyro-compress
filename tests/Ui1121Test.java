package com.zyro.compress;
import java.nio.file.*;
public class Ui1121Test {
  static int n=0;
  static void check(boolean c,String m){ n++; if(!c) throw new AssertionError("FAIL: "+m); }
  static String read(String p) throws Exception { return new String(Files.readAllBytes(Paths.get(p)),"UTF-8"); }
  public static void main(String[] args) throws Exception {
    String s=read("app/src/main/java/com/zyro/compress/Screens.java");
    String m=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String inv=s.substring(s.indexOf("static void addToolInventory"),s.indexOf("static void openResetTone"));
    String[] tools={"Video Converter","Compress Video","Smart Scan","Batch","Platform","Custom","Video Cutter","Video Merger","Video Speed","Video Codec","Resize","Audio Cutter","Audio Merger","To M4A","Audio Speed","Compress Audio","Volume","Fade","Cover","Ringtone","Reset Tone","Batch Audio","GIF","Image","Compare","Presets","Activity"};
    for(String t:tools) check(inv.contains("\""+t+"\""),"visible tile "+t);
    check(tools.length==27,"inventory count"); check(!inv.contains("\"To Audio\"")&&!inv.contains("\"History\""),"no duplicate tiles");
    check(inv.contains("\"VIDEO\"")&&inv.contains("\"AUDIO\"")&&inv.contains("\"MORE\""),"sections");
    check(!inv.contains("audioToolsHub")&&!inv.contains("Pick a video. Choose a size."),"no hub hidden or hero subtitle");
    check(inv.contains("KIND_IMAGE")&&inv.contains("ImageScreen.show"),"image real route");
    check(inv.contains("ResetToneScreen.show(a)")&&!s.contains("resetRingtoneDirect"),"reset screen route");
    String hub=s.substring(s.indexOf("static View compressHub"),s.indexOf("// ------------------------------------------------------------ Activity")); check(!hub.contains("addToolInventory")&&!hub.contains("sectionTitle(a,\"COMPRESS\")")&&hub.contains("Store.loadHistory"),"compress distinct");
    check(m.contains("title, 18"),"title 18sp");
    check(m.contains("String[] tabs = {\"Home\", \"Compress\", \"Files\"}"),"bottom tabs");
    check(read("app/build.gradle").contains("versionCode 164"),"vc65");
    check(Logic.CHANGELOG_LINES[81].startsWith("v1.14.3"),"changelog");
    System.out.println("Ui1121Test: "+n+" passed");
  }
}
