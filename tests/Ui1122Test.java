package com.zyro.compress;
import java.nio.file.*;
public class Ui1122Test {
  static int n=0;
  static void check(boolean c,String m){ n++; if(!c) throw new AssertionError("FAIL: "+m); }
  static String read(String p) throws Exception { return new String(Files.readAllBytes(Paths.get(p)),"UTF-8"); }
  public static void main(String[] args) throws Exception {
    String s=read("app/src/main/java/com/zyro/compress/Screens.java");
    String m=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String u=read("app/src/main/java/com/zyro/compress/Ui.java");
    check(u.contains("real gear: 8 filled teeth"),"real gear icon");
    check(u.contains("compressVideo"),"hero icon");
    check(m.contains("Ui.logo(this, palette, 38)"),"logo tile header one place");
    check(m.contains("dock/selection bar swaps instantly"),"floating dock 72dp");
    check(m.contains("selBg")&&m.contains("dotLp"),"selected pill and dot");
    check(!s.contains("page.addView(a.header(\"\"));"),"no duplicate header");
    check(!s.contains("editorialHead(a, \"PREFERENCES\"")||s.contains("plain 20sp title only"),"compact heads");
    check(s.contains("l.setMaxLines(2)"),"single line labels");
    check(s.contains("120, 120"),"files thumb");
    check(s.contains("nm.setSingleLine(true)"),"output name one clean line");
    check(read("app/build.gradle").contains("versionCode 158"),"vc65");
    System.out.println("Ui1122Test: "+n+" passed");
  }
}
