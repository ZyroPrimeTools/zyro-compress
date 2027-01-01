package com.zyro.compress;
import java.nio.file.*;
public class Ui11443Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String ap=read("app/src/main/java/com/zyro/compress/AudioPlayer.java");
    String gv=read("app/src/main/java/com/zyro/compress/GalleryViewer.java");
    String cr=read("app/src/main/java/com/zyro/compress/CrashReporter.java");
    String st=read("app/src/main/java/com/zyro/compress/Store.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    String upd=read("update.json");
    check(gradle.contains("versionCode 159")&&gradle.contains("1.14.79"),"gradle version");
    check(mf.contains("versionCode=\"159\"")&&mf.contains("1.14.79"),"manifest version");
    check(Logic.CHANGELOG_LINES[36].startsWith("v1.14.43"),"changelog first");
    check(Logic.CHANGELOG_LINES[37].startsWith("v1.14.42"),"previous kept");
    check(Logic.CHANGELOG_LINES[36].contains("Zayed Ali"),"credit");
    check(upd.contains("\"versionName\": \"1.14.78\""),"feed untouched held");
    // Samsung eye-safe white, soft navy dark, navy sheets
    check(ui.contains("0xFFF2F4F7, 0xFFF2F4F7, 0xFF14161D"),"white page");
    check(ui.contains("0xFFFFFFFF, 0xFFD8DEE9, 0xFFE8ECF3"),"white card border chip");
    check(ui.contains("0xFF0F1329, 0xFF090C1A"),"soft navy dark");
    check(ui.contains("0xFF252B4A : 0xFFFFFFFF"),"icon tile white light");
    check(!ui.contains("0xFF1A1D24"),"no graphite sheet");
    check(!sc.contains("0xFFFF3D5A")&&!sc.contains("0xFFFF7A45"),"no pink orange hero");
    check(ui.contains("ACCENT_DEEP = 0xFF1A63D9"),"pro deep blue contrast step28");
    check(!ui.contains("SAND =")&&ui.contains("ACCENT_TEXT_DARK"),"tokens step28");
    // fit + smooth
    check(sc.contains("Math.min(72,(cellDp-76)/4)"),"tile fits narrow");
    check(ap.contains("Ui.dp(a, 72)"),"audio play fits");
    check(ap.contains("inSampleSize"),"cover sampled decode");
    check(ap.contains("postDelayed(this, 100)"),"audio seek smooth");
    check(gv.contains("postDelayed(this, 100)"),"video seek smooth");
    check(gv.contains("oldRatio"),"zoom ratio kept");
    check(!gv.contains("cell.setAlpha(sel ? 0.72f"),"filmstrip no fade shrink");
    // crash safety
    check(cr.contains("UPLOADING.compareAndSet"),"crash single flight");
    check(st.contains("putBoolean(\"crashReports\", crash)"),"reset keeps crash choice");
    System.out.println("Ui11443Test: "+n+" checks passed");
  }
}
