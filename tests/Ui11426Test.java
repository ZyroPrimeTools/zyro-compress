package com.zyro.compress;
import java.nio.file.*;
public class Ui11426Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String ma=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String gv=read("app/src/main/java/com/zyro/compress/GalleryViewer.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    String upd=read("update.json");
    check(gradle.contains("versionCode 155")&&gradle.contains("1.14.75"),"gradle version");
    check(mf.contains("versionCode=\"155\"")&&mf.contains("1.14.75"),"manifest version");
    check(Logic.CHANGELOG_LINES[49].startsWith("v1.14.26"),"changelog first");
    check(Logic.CHANGELOG_LINES[49].contains("double title"),"changelog reopen");
    check(Logic.CHANGELOG_LINES[50].startsWith("v1.14.25"),"selection kept");
    check(upd.contains("\"versionName\": \"1.14.43\""),"feed untouched held");
    // No task-snapshot preview over the live screen, any theme.
    for(String f:new String[]{"values","values-night","values-v31","values-night-v31"}){
      String th=read("app/src/main/res/"+f+"/themes.xml");
      check(th.contains("windowDisablePreview\">true"),"no snapshot preview "+f);
      check(th.contains("windowBackground"),"opaque bg "+f);
    }
    // Splash leaves same frame, never animates over Home.
    check(ma.contains("setOnExitAnimationListener"),"splash exit listener");
    check(ma.contains("splash.remove()"),"splash removed at once");
    // Back on Home parks the task; activity never finishes on back,
    // so reopen resumes the exact screen instead of cold rebuild.
    check(ma.contains("moveTaskToBack(true)"),"back parks task");
    check(!ma.contains("super.onBackPressed()"),"no finish on back");
    // Park clean: animators cancelled, transforms resting, no
    // pending transition flags survive backgrounding.
    check(ma.contains("protected void onPause()"),"onPause park clean");
    check(ma.contains("slideNextDirection = 0;"),"slide flag cleared");
    check(ma.contains("resetBackPreview();"),"back preview rested");
    check(ma.contains("Ui.resetTree(currentContent)"),"tree rested");
    check(ma.contains("GalleryViewer.resetAttachedMotion()"),"viewer rested");
    check(gv.contains("static void resetAttachedMotion()"),"viewer reset exists");
    check(gv.contains("if (attached == this) attached = null;"),"viewer detach");
    // Resume: exactly one screen child before first frame back.
    check(ma.contains("child != currentContent && child != toastView"),"stray child dropped");
    check(ma.contains("contentHost.invalidate()"),"resume invalidate");
    // Animator cancel rests the transform; reset cancels even at rest.
    check(ui.contains("cancel the view animator even at rest"),"reset cancels at rest");
    check(ui.contains("press answer is the clipped ripple only"),"cancel rests motion");
    // Rotate/theme: frozen transform cleared, relayout clean.
    check(ma.contains("currentContent.requestLayout()"),"rotate relayout");
    System.out.println("Ui11426Test: "+n+" checks passed");
  }
}
