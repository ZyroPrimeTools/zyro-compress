package com.zyro.compress;
import java.nio.file.*;
public class Ui1133Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String mf=read("app/src/main/AndroidManifest.xml");
    // Shared floating bar
    check(ui.contains("floatingBarSurface"),"shared surface");
    check(main.contains("registerFloatingBar(dockRow, 12)"),"dock registered");
    check(fm.contains("a.registerFloatingBar(bar, baseBottom)"),"selection registered");
    check(fm.contains("Ui.floatingBarSurface(a, p)"),"selection dock surface");
    check(fm.contains("Ui.dp(a, browse ? 54 : 58)"),"selection slim 58dp");
    check(fm.contains("barLp.setMargins(Ui.dp(a, browse ? 12 : 14)"),"selection side inset 14dp");
    check(fm.contains("Ui.dp(a, 54),\n                Ui.dp(a, 48)"),"clear slim aligned");
    check(fm.contains("Ui.dp(a, browse ? 72 : 82), Ui.dp(a, 46)"),"next slim aligned");
    check(main.contains("setFloatingHidden(true)"),"scroll hides all bars");
    check(main.contains("floatingBars.isEmpty()"),"picker no-dock hide");
    check(sc.contains("Ui.floatingBarSurface(a, a.palette)"),"scan bar surface");
    // Edge to edge, no bottom strip
    check(main.contains("contentHost.setPadding(safe.left, safe.top, safe.right,\n                    imeBottom)"),"no bottom safe padding");
    check(main.contains("systemBottomInsetPx = safe.bottom"),"bottom inset tracked");
    check(main.contains("applyFloatingBarInsets()"),"bars carry inset");
    check(read("app/src/main/res/values/themes.xml").contains("@android:color/transparent"),"transparent bars light");
    check(read("app/src/main/res/values-night/themes.xml").contains("@android:color/transparent"),"transparent bars dark");
    // Images permission full/partial
    check(mf.contains("READ_MEDIA_IMAGES"),"manifest images");
    check(mf.contains("READ_MEDIA_VISUAL_USER_SELECTED"),"manifest visual");
    check(fm.contains("private boolean limitedVisual()"),"partial state");
    check(fm.contains("visual.add(\"android.permission.READ_MEDIA_IMAGES\")"),"upgrade images");
    check(fm.contains("visual.add(\"android.permission.READ_MEDIA_VIDEO\")"),"upgrade video");
    check(fm.contains("requestBatch(visual"),"visual batch first");
    check(fm.contains("refreshIfPermissionChanged"),"settings grant refresh");
    check(main.contains("FileManager.refreshAttached()"),"onResume refresh");
    check(fm.contains("showLimitedState()"),"limited empty state");
    check(!fm.contains("only videos you allowed"),"no video-only limited text");
    check(read("app/build.gradle").contains("versionCode 166"),"vc73");
    check(mf.contains("versionCode=\"166\"")&&mf.contains("1.14.86"),"manifest v1.13.5");
    check(Logic.CHANGELOG_LINES[83].startsWith("v1.14.3"),"changelog");
    System.out.println("Ui1133Test: "+n+" passed");
  }
}
