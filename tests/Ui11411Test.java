package com.zyro.compress;
import java.nio.file.*;
public class Ui11411Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String ma=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(gradle.contains("versionCode 159")&&gradle.contains("1.14.79"),"gradle version");
    check(mf.contains("versionCode=\"159\"")&&mf.contains("1.14.79"),"manifest version");
    check(Logic.CHANGELOG_LINES[67].startsWith("v1.14.12"),"changelog first");
    check(Logic.CHANGELOG_LINES[68].startsWith("v1.14.11"),"graphite entry kept in history");
    check(Logic.CHANGELOG_LINES[69].startsWith("v1.14.10"),"held 1.14.10 kept");
    check(Logic.CHANGELOG_LINES[67].contains("Previous colours are back"),"changelog revert");
    check(ui.contains("0xFF0F1329, 0xFF090C1A, 0xFFF4F5FA, 0xFFBFC5DC"),"dark bg text muted");
    check(ui.contains("0xFF212747, 0xFF3D4470, 0xFF2E3558"),"dark card border chip");
    check(ui.contains("0xFFF2F4F7, 0xFFF2F4F7, 0xFF14161D, 0xFF4E5566"),"light bg text muted");
    check(ui.contains("0xFFFFFFFF, 0xFFD8DEE9, 0xFFE8ECF3"),"light card border chip");
    check(ui.contains("ACCENT = SELECTION_BLUE")&&!ui.contains("0xFFE84FA3"),"blue accent no pink step28");
    check(!ui.contains("0xFFC93318"),"coral gone step28");
    check(ui.contains("ACCENT_TEXT_DARK = 0xFF7FB0FF"),"blue text dark step28");
    check(!ui.contains("0xFF101318")&&!ui.contains("0xFF1B222C"),"no graphite bg/card");
    check(!ui.contains("0xFFF5F6F8")&&!ui.contains("0xFF171C24"),"no soft white/ink");
    check(ui.contains("glowShader("),"backdrop glow back");
    check(ui.contains("new int[]{0xFF2F7CF6, ACCENT_DEEP, 0xFF1557B8}"),"premium blue gradient step28");
    check(ui.contains("p.dark ? Color.WHITE : INK"),"selected chip inverse");
    check(ma.contains("int active = palette.dark ? 0xFF7FB2FA : 0xFF1B5FD9;"),"dock active blue");
    check(fm.contains("pickerSegPill.setBackground(Ui.solid(a, Color.WHITE, 999));"),"picker segment white");
    check(sc.contains("Ui.solid(a, Color.WHITE, 999)"),"files segment white preview");
    check(ui.contains("0xFF252B4A : 0xFFFFFFFF"),"icon tile slate back");
    check(Logic.toggleTrackColor(true,true)==0xFF6C5CE7,"toggle violet back");
    check(read("app/src/main/res/values/themes.xml").contains("#F6F7FB"),"window light");
    check(read("app/src/main/res/values-night/themes.xml").contains("#0B0E20"),"window dark");
    System.out.println("Ui11411Test: "+n+" checks passed");
  }
}
