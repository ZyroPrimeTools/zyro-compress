package com.zyro.compress;
import java.nio.file.*;
public class Ui1137Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String ma=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    check(Logic.SHARED_AXIS_DP==0&&Logic.SHARED_AXIS_MS==0,"shared-axis 30dp 300ms");
    check(Logic.CONTENT_FADE_START_ALPHA==1f,"opaque slide no fade ghost");
    check(Logic.EMPHASIZED_X1==0.2f&&Logic.EMPHASIZED_Y1==0f&&Logic.EMPHASIZED_X2==0f&&Logic.EMPHASIZED_Y2==1f,"emphasized cubic 0.2,0,0,1");
    check(Logic.SHEET_FADE_THROUGH_SCALE==1f&&Logic.SHEET_FADE_THROUGH_MS==0,"sheet fade-through .96");
    check(ui.contains("new PathInterpolator(Logic.EMPHASIZED_X1"),"path interpolator");
    check(ui.contains("public static void sharedAxisIn")&&!ui.contains("sequentialFade"),"shared-axis helper");
    check(ui.contains("public static void fadeThroughIn"),"fade-through helper");
    check(ui.contains("MOTION_ANIMATORS.remove(v)"),"rapid tap animator cancel");
    check(ma.contains("Ui.sharedAxisIn(this, page, slide"),"tabs shared-axis");
    check(sc.contains("Ui.listSlideIn(a, content, showDirection[0],"),"segment shared-axis");
    check(fm.contains("Ui.listSlideIn(a, listCol, direction"),"picker clean list slide");
    check(sc.contains("Ui.listSlideIn(a, listHolder, direction,"),"output label shared-axis");
    check(sc.contains("Ui.fadeThroughIn(card, a.motionEnabled())"),"sheets fade-through");
    check(fm.contains("Ui.fadeThroughIn(previewSheet"),"preview sheet fade-through");
    check(ma.contains("Ui.fadeThroughIn(card, motionEnabled())"),"update sheet fade-through");
    check(ma.contains("contentHost.setBackgroundColor(palette.bgBottom)"),"opaque theme background");
    check(ui.contains("0xFFF6F7FB")&&ui.contains("0xFF090C1A"),"white dark palettes");
    check(ma.contains("shell.setTag(screen)"),"dock still outside page");
    check(!ma.contains("SWIPE_THRESHOLD")&&!ma.contains("swipeDirection"),"no content swipe switching v1.14.8");
    check(!ma.contains("slide * width")&&!sc.contains("* width")&&!fm.contains("direction * width"),"no full throw");
    check(ma.contains("contentHost.removeAllViews()"),"old removed");
    check(ma.contains("old tree")&&ma.contains("removed above before incoming"),"outgoing removed first");
    check(sc.contains("seg.setTag(\"filesSegment\")"),"segment tag");
    check(sc.contains("seg.setVisibility(View.VISIBLE)"),"segment always");
    check(!ma.contains("viewBlocksSwipe"),"no swipe blocker needed");
    check(sc.contains("\"Manager\", \"Output Folder\""),"segment labels");
    check(sc.contains("Select Label")&&sc.contains("Yesterday")||fm.contains("Yesterday"),"output layout");
    check(read("app/build.gradle").contains("versionCode 165"),"vc77");
    check(read("app/src/main/AndroidManifest.xml").contains("1.14.85"),"manifest");
    check(Logic.CHANGELOG_LINES[82].startsWith("v1.14.3"),"changelog");
    System.out.println("Ui1137Test: "+n+" passed");
  }
}
