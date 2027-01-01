package com.zyro.compress;
import java.nio.file.*;
public class Ui1126Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  static int count(String s,String t){int c=0,i=0;while((i=s.indexOf(t,i))>=0){c++;i+=t.length();}return c;}
  public static void main(String[]a)throws Exception{
    String s=read("app/src/main/java/com/zyro/compress/Screens.java");
    String inv=s.substring(s.indexOf("static void addToolInventory"),s.indexOf("static void openVideoConverter"));
    String hub=s.substring(s.indexOf("static View compressHub"),s.indexOf("// ------------------------------------------------------------ Activity"));
    check(count(inv,"\"Extract Audio\"")==0,"hero is only video-to-audio entry on Home");
    check(inv.contains("\"Video Converter\"")&&inv.contains("\"Video Codec\"")&&inv.contains("\"To M4A\"")&&inv.contains("\"Batch Audio\""),"clear distinct names");
    check(!inv.contains("\"Converter\"")&&!inv.contains("\"To Audio\"")&&!inv.contains("\"Batch Conv.\"")&&!inv.contains("\"History\""),"no ambiguous duplicate labels");
    check(inv.contains("\"Activity\""),"activity surfaced on Home");
    check(!hub.contains("sectionTitle(a,\"COMPRESS\")")&&hub.contains("\"SAVED\""),"compress shortcuts plus stats");
    check(!hub.contains("\"VIDEO\"")&&!hub.contains("\"AUDIO\"")&&!hub.contains("\"MORE\""),"compress no repeat sections");
    for(String t:new String[]{"Video Cutter","Audio Merger","GIF","Presets","History","To Audio"})
      check(!hub.contains("\""+t+"\""),"hub no duplicate "+t);
    check(!s.contains("audioToolsHub")&&!s.contains("homeLegacy")&&!s.contains("settingsPremium"),"dead hidden routes removed");
    check(s.contains("openPremium(a);"),"one premium screen");
    check(read("app/src/main/java/com/zyro/compress/Logic.java").contains("\"Video to Audio\"")&&read("app/src/main/java/com/zyro/compress/Logic.java").contains("\"Video Codec\""),"chooser clear labels");
    check(read("app/build.gradle").contains("versionCode 166"),"vc67");
    check(Logic.CHANGELOG_LINES[100].startsWith("v1.12.6"),"changelog");
    System.out.println("Ui1126Test: "+n+" passed");
  }
}
