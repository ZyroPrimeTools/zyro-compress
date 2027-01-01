package com.zyro.compress;
import java.nio.file.*;
public class Ui11442Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String ma=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String ap=read("app/src/main/java/com/zyro/compress/AudioPlayer.java");
    String gv=read("app/src/main/java/com/zyro/compress/GalleryViewer.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    String upd=read("update.json");
    check(gradle.contains("versionCode 158")&&gradle.contains("1.14.78"),"gradle version");
    check(mf.contains("versionCode=\"158\"")&&mf.contains("1.14.78"),"manifest version");
    check(Logic.CHANGELOG_LINES[36].startsWith("v1.14.42"),"changelog first");
    check(Logic.CHANGELOG_LINES[37].startsWith("v1.14.41"),"previous kept");
    check(Logic.CHANGELOG_LINES[35].contains("Zayed Ali"),"credit");
    check(upd.contains("\"versionName\": \"1.14.77\""),"feed untouched held");
    // no travelling view animation anywhere in the app
    String[] all={ui,ma,fm,sc,ap,gv};
    String[] names={"Ui","MainActivity","FileManager","Screens","AudioPlayer","GalleryViewer"};
    for(int i=0;i<all.length;i++){
      String s=all[i].replace(".animate().cancel()","")
        .replace(".animate().setListener(null)","");
      check(!s.contains(".animate()"),names[i]+" no view animator travel");
      check(!s.contains("setAlpha(0"),names[i]+" alpha never below 1 by setter");
    }
    check(!ui.contains("pressScaleFor("),"press scale gone");
    check(ui.contains("press answer is the clipped ripple only"),"ripple only press");
    check(!ui.contains("motionAnimator("),"dead motion animator gone");
    check(ui.contains("entrance/exit/settle are"),"instant entrance");
    check(ma.contains("dock/selection bar swaps instantly"),"dock instant");
    check(!ma.contains("MOTION_DOCK_MS"),"dock slide gone");
    check(fm.contains("segment pill jumps instantly"),"segment instant");
    check(fm.contains("selection bar appears at"),"sel bar instant");
    check(fm.contains("count text never scales"),"count no scale");
    check(fm.contains("tick badge appears at full"),"badge instant");
    check(fm.contains("backBtn.setVisibility(View.VISIBLE)"),"breadcrumb back visible");
    check(fm.contains("side margins constant in both"),"sel header margins constant");
    check(sc.contains("title size never changes on"),"title fixed on scroll");
    check(!sc.contains("collapseFraction(y,"),"no per-frame title resize");
    check(sc.contains("menu panel appears at rest"),"menu instant");
    check(ap.contains("queue appears/disappears at rest"),"queue instant");
    check(gv.contains("media swaps at rest"),"viewer stage instant");
    // theme window animation off in every variant
    String[] themes={"values","values-night","values-v31","values-night-v31"};
    for(String t:themes){
      String th=read("app/src/main/res/"+t+"/themes.xml");
      check(th.contains("android:windowAnimationStyle\">@null"),t+" no window animation");
      check(th.contains("windowDisablePreview"),t+" no snapshot preview");
    }
    // opaque surfaces kept
    check(ui.contains("0xFF232842"),"sheet opaque navy dark");
    check(ui.contains("PixelFormat.OPAQUE"),"fullscreen opaque");
    System.out.println("Ui11442Test: "+n+" checks passed");
  }
}
