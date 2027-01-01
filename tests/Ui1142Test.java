package com.zyro.compress;
import java.nio.file.*;
public class Ui1142Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    check(read("app/build.gradle").contains("versionCode 156"),"vc82");
    check(Logic.CHANGELOG_LINES[73].startsWith("v1.14.3"),"changelog");
    // One motion system, Material 3 ranges.
    check(Logic.MOTION_ENTER_MS>=250&&Logic.MOTION_ENTER_MS<=350,"enter range");
    check(Logic.MOTION_EXIT_MS>=150&&Logic.MOTION_EXIT_MS<=220,"exit range");
    check(Logic.MOTION_SMALL_MS==200,"small 200");
    check(Logic.motionMs(true,300)==0,"reduce motion zero");
    check(Logic.motionMs(false,300)==300,"motion on");
    check(Logic.screenMotionMs(false,true)==0,"screen reduce");
    // Helpers exist, transform/alpha only.
    check(ui.contains("riseIn(Context c, View v, boolean motion)"),"riseIn");
    check(ui.contains("fadeOutThen(Context c, View v"),"fadeOutThen");
    check(ui.contains("settleIn(View v, boolean motion)"),"settleIn");
    check(ui.contains("smoothProgress("),"smoothProgress");
    check(ui.contains("emphasizedInterpolator()"),"emphasized");
    // Applied: toast, banner, dock, menu, segment, selection.
    check(main.contains("Ui.riseIn(this, pill, motionEnabled())"),"toast in");
    check(main.contains("Ui.fadeOutThen(this, pill, motionEnabled()"),"toast out");
    check(main.contains("Ui.riseIn(this, updateBanner, motionEnabled())"),"banner in");
    check(main.contains("dock/selection bar swaps instantly"),"dock ms");
    check(sc.contains("menu panel appears at rest"),"menu ms");
    check(sc.contains("Ui.settleIn(segBtns[i], a.motionEnabled())"),"segment settle");
    check(fm.contains("selection bar appears at"),"selection ms");
    check(sc.contains("Ui.smoothProgress(convertingBar[0]"),"converting smooth");
    // No bounce/gimmick interpolators anywhere in motion code.
    check(!ui.contains("OvershootInterpolator"),"no overshoot ui");
    check(!sc.contains("BounceInterpolator"),"no bounce screens");
    check(!main.contains("BounceInterpolator"),"no bounce main");
    // Files search full width like segment above (owner mark).
    check(fm.contains("int searchSide = browse ? 0 : Ui.dp(a, 8)"),"search edge to edge browse");
    check(fm.contains("searchLp.setMargins(searchSide, Ui.dp(a, 2),"),"search margins");
    check(sc.contains("head.setPadding(0, Ui.dp(a,10), 0, Ui.dp(a,6))"),"segment head no sides");
    System.out.println("Ui1142Test: "+n+" checks passed");
  }
}
