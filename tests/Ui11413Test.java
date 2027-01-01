package com.zyro.compress;
import java.nio.file.*;
public class Ui11413Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(gradle.contains("versionCode 165")&&gradle.contains("1.14.85"),"gradle version");
    check(mf.contains("versionCode=\"165\"")&&mf.contains("1.14.85"),"manifest version");
    check(Logic.CHANGELOG_LINES[72].startsWith("v1.14.13"),"changelog first");
    check(Logic.CHANGELOG_LINES[73].startsWith("v1.14.12"),"palette revert kept");
    check(Logic.CHANGELOG_LINES[72].contains("No name is written twice"),"changelog duplicate title");
    // Compress tab: header once, no COMPRESS section label, SAVED stays
    check(sc.contains("a.header(\"Compress\""),"compress header title");
    check(!sc.contains("sectionTitle(a,\"COMPRESS\")"),"no duplicate COMPRESS label");
    check(sc.contains("sectionTitle(a,\"SAVED\")"),"SAVED label stays");
    // Tool screens: name in header only, no big duplicate title
    check(sc.contains("page.addView(a.backHeader(toolName"),"tool header name");
    check(!sc.contains("\"VIDEO TOOL\""),"no video tool duplicate head");
    check(!sc.contains("\"AUDIO TOOL\""),"no audio tool duplicate head");
    check(!sc.contains("editorialHead(a, \"VIDEO TOOL\""),"video editorial gone");
    check(!sc.contains("editorialHead(a, \"AUDIO TOOL\""),"audio editorial gone");
    // Job screen, Fade, Ringtone one-name rule
    check(!sc.contains("col.addView(Ui.text(a, title, 20"),"job duplicate title gone");
    check(!sc.contains("\"Fade in and out\", 20"),"fade duplicate title gone");
    check(!sc.contains("\"Set ringtone\", 20"),"ringtone duplicate title gone");
    String fade=read("app/src/main/java/com/zyro/compress/FadeScreen.java");
    check(fade.contains("a.backHeader(\"Fade\""),"fade header one name step18");
    String ring=read("app/src/main/java/com/zyro/compress/RingtoneScreen.java");
    check(ring.contains("a.backHeader(\"Ringtone\""),"ringtone header stays step20");
    // Previous palette untouched
    check(ui.contains("0xFF0F1329, 0xFF090C1A"),"dark navy kept");
    check(ui.contains("0xFFF6F7FB"),"light page kept");
    check(!ui.contains("0xFFE84FA3"),"pink gone step28");
    System.out.println("Ui11413Test: "+n+" checks passed");
  }
}
