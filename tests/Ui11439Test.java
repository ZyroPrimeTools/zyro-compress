package com.zyro.compress;
import java.nio.file.*;
public class Ui11439Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String ma=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String ap=read("app/src/main/java/com/zyro/compress/AudioPlayer.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    String upd=read("update.json");
    check(gradle.contains("versionCode 157")&&gradle.contains("1.14.77"),"gradle version");
    check(mf.contains("versionCode=\"157\"")&&mf.contains("1.14.77"),"manifest version");
    check(Logic.CHANGELOG_LINES[38].startsWith("v1.14.39"),"changelog first");
    check(Logic.CHANGELOG_LINES[39].startsWith("v1.14.38"),"player kept");
    check(Logic.CHANGELOG_LINES[38].contains("Zayed Ali"),"credit");
    check(upd.contains("\"versionName\": \"1.14.77\""),"feed untouched held");
    // instant navigation policy
    check(Logic.screenMotionMs(false,false)==0,"nav instant");
    check(Logic.screenMotionMs(true,false)==0,"refresh instant");
    check(Logic.SHARED_AXIS_DP==0&&Logic.SHARED_AXIS_MS==0,"no page travel");
    check(Logic.LIST_SLIDE_DP==0&&Logic.BROWSE_LIST_SLIDE_DP==0,"no list travel");
    check(Logic.LIST_SLIDE_MS==0&&Logic.LIST_CHUNK_DELAY_MS==16,"chunks next frame");
    check(Logic.NAV_TRAVEL_DP==0&&Logic.BACK_TRAVEL_DP==0,"no y travel");
    check(Logic.backPreviewTranslationDp(1f,0)==0f,"back preview no travel");
    check(Logic.backPreviewTranslationDp(1f,1)==0f,"back preview no travel right");
    check(Logic.backPreviewScale(1f)==1f,"back preview no scale");
    check(Logic.SHEET_FADE_THROUGH_SCALE==1f&&Logic.SHEET_FADE_THROUGH_MS==0,"menu no scale");
    // helpers rest instantly, never translate/scale
    check(ui.contains("instant swap, no travel/scale ghost"),"helpers instant");
    check(!ui.contains("v.setTranslationX(startX)"),"no page x travel code");
    check(!ui.contains("v.setTranslationY(startY)"),"no page y travel code");
    check(!ui.contains("SHEET_FADE_THROUGH_SCALE -"),"no menu scale code");
    // predictive back plain callback only
    check(!ma.contains("OnBackAnimationCallback"),"no animated back preview");
    check(ma.contains("plain back callback only"),"plain back noted");
    check(ma.contains("registerOnBackInvokedCallback"),"back callback kept");
    // light contrast
    check(ui.contains("0xFFF2F4F7, 0xFFF2F4F7, 0xFF14161D, 0xFF4E5566"),"light page text muted");
    check(ui.contains("0xFFFFFFFF, 0xFFD8DEE9, 0xFFE8ECF3"),"light card border chip");
    check(ui.contains("0xFF0F1329, 0xFF090C1A"),"dark unchanged");
    check(fm.contains("pill.setBackground(Ui.cardSurface(a, p, 999))"),"breadcrumb border");
    check(fm.contains("backBtn.setBackground(Ui.cardSurface(a, p, 999))"),"floating back border");
    // audio menu instant + queue animator cancelled
    check(ap.contains("Ui.fadeThroughIn(card, a.motionEnabled())"),"audio menu helper");
    check(ap.contains("queuePanel.animate().cancel()"),"queue animator cancel");
    System.out.println("Ui11439Test: "+n+" checks passed");
  }
}
