package com.zyro.compress;
import java.nio.file.*;
public class Ui1143Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    int i=ui.indexOf("case \"heroConverter\"");
    check(i>=0,"hero icon exists");
    String hero=ui.substring(i,ui.indexOf("case \"videoSpeed\"",i));
    check(hero.contains("clean white clapperboard | music square, side by side"),"clean side by side design");
    check(hero.contains("frr(canvas,1.6f,8.6f,11f,19.4f,1.8f,0xFFFFFFFF)"),"left white clapperboard body");
    check(hero.contains("fpoly(canvas,0xFF1A63D9,5f,11.2f,8.7f,14f,5f,16.8f)"),"cut-out play triangle");
    check(hero.contains("frr(canvas,13f,4.6f,22.4f,19.4f,2.6f,0xFFFFFFFF)"),"right white rounded square clear gap");
    check(hero.contains("foval(canvas,15.2f,13.8f,19.2f,17f,0xFF1A63D9)"),"cut-out music note head");
    check(!hero.contains("arcPath")&&!hero.contains("note(canvas")&&!hero.contains("fc(canvas"),"no convert arrows badge or floating parts");
    check(read("app/build.gradle").contains("versionCode 156"),"gradle vc85");
    check(read("app/build.gradle").contains("1.14.76"),"gradle 1.14.8");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(mf.contains("versionCode=\"156\"")&&mf.contains("1.14.76"),"manifest version");
    check(Logic.CHANGELOG_LINES[73].startsWith("v1.14.3"),"changelog first");
    System.out.println("Ui1143Test: "+n+" passed");
  }
}
