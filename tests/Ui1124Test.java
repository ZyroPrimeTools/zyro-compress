package com.zyro.compress;
import java.nio.file.*;
public class Ui1124Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String s=read("app/src/main/java/com/zyro/compress/Screens.java");
    String m=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String hub=s.substring(s.indexOf("static View compressHub"),s.indexOf("// ------------------------------------------------------------ Activity"));
    check(!hub.contains("heroRow")&&!hub.contains("180"),"no duplicate hero");
    check(!hub.contains("sectionTitle(a,\"COMPRESS\")")&&!hub.contains("\"VIDEO\"")&&!hub.contains("\"AUDIO\"")&&!hub.contains("\"MORE\""),"compress shortcuts only");
    for(String t:new String[]{"Compress Video","Platform","Custom","Smart Scan","Batch","Compress Audio","Image"})
      check(hub.contains("\""+t+"\""),"tile "+t);
    check(hub.indexOf("\"SAVED\"")>hub.indexOf("\"Image\""),"saved after tools");
    check(m.contains("Samsung Gallery style")&&m.contains("dockRow"),"floating dock reserved");
    check(m.contains("selBg")&&m.contains("dotLp")&&m.contains("dock/selection bar swaps instantly"),"selected pill dot");
    check(!m.contains("flat full-width bottom bar"),"no flat bar");
    check(read("app/build.gradle").contains("versionCode 155"),"vc6x");
    check(Logic.CHANGELOG_LINES[68].startsWith("v1.14."),"changelog");
    System.out.println("Ui1124Test: "+n+" passed");
  }
}
