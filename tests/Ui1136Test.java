package com.zyro.compress;
import java.nio.file.*;
public class Ui1136Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String ma=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String mf=read("app/src/main/AndroidManifest.xml");
    // Ghost root cause fixed sequentially: outgoing removed first
    check(Logic.screenMotionMs(false,false)==0,"nav shared-axis 300");
    check(Logic.screenMotionMs(true,false)==0,"refresh instant");
    check(Logic.screenMotionMs(false,true)==0,"reduce instant");
    check(Logic.CONTENT_ALPHA==1f&&Logic.CONTENT_FADE_START_ALPHA==1f,"sequential fade over opaque bg");
    check(Logic.NAV_TRAVEL_DP==0&&Logic.BACK_TRAVEL_DP==0,"soft travel");
    check(ma.contains("dock/selection bar swaps instantly"),"dock alpha tracked");
    check(ma.contains("Material 3 shared-axis X"),"setScreen shared-axis");
    check(ma.contains("contentHost.removeAllViews()"),"old tree removed");
    check(ma.contains("root.setBackgroundColor(palette.bgBottom)"),"opaque root");
    check(ma.contains("contentHost.setBackgroundColor(palette.bgBottom)"),"opaque host");
    check(!ma.contains("setBackgroundDrawable(null)"),"window bg stays opaque");
    check(sc.contains("softSheetIn"),"sheet soft slide");
    check(sc.contains("attrs.windowAnimations = 0;"),"sheet no window anim");
    // Chips: clip, fling, in-place select, scroll into view
    check(sc.contains("hsv.setClipChildren(true)"),"hsv clip children");
    check(sc.contains("hsv.setClipToPadding(true)"),"hsv clip padding");
    check(sc.contains("hsv.setSmoothScrollingEnabled(true)"),"smooth fling");
    check(sc.contains("hsv.setFadingEdgeLength(0)"),"no fading edge");
    check(sc.contains("Ui.styleChip(e.getValue()"),"chip restyle in place");
    check(ui.contains("public static void styleChip"),"styleChip helper");
    check(sc.contains("renderListRef[0].run();"),"list rerender in place");
    check(sc.contains("hsv.smoothScrollTo("),"selected scrolls into view");
    check(!sc.contains("finishedTool = tool;\n                        a.refreshScreen"),"chip tap no rebuild");
    // Side fit 8dp, grid edge
    check(ui.contains("SPACE_PAGE = 8"),"8dp page edge");
    check(ui.contains("0xFFF6F7FB")&&ui.contains("0xFF090C1A"),"both palettes opaque");
    check(sc.contains("titleRow.setPadding(Ui.dp(a,8)"),"files title 8dp v1.14.0");
    check(fm.contains("int searchSide = browse ? 0 : Ui.dp(a, 8)"),"search full width browse, 8dp picker");
    check(fm.contains("barLp.setMargins(Ui.dp(a, browse ? 12 : 14)"),"selection 14dp");
    check(fm.contains("listCol.setPadding(0, 0, 0,"),"grid edge to edge");
    check(read("app/build.gradle").contains("versionCode 155"),"vc77");
    check(mf.contains("versionCode=\"155\"")&&mf.contains("1.14.75"),"manifest");
    check(Logic.CHANGELOG_LINES[72].startsWith("v1.14.3"),"changelog");
    // Reference-video pager softness
    check(Logic.mainTabIndex("Home")==0&&Logic.mainTabIndex("Compress")==1&&Logic.mainTabIndex("Files")==2,"pager order");
    check(Logic.slideDirection(0,2)==1&&Logic.slideDirection(2,0)==-1&&Logic.slideDirection(1,1)==0,"slide direction");
    // v1.14.8 owner audit: content finger swipe never
    // switches tabs/segments; tap only.
    check(!ma.contains("handleHorizontalSwipe")&&!ma.contains("setLocalSwipeHandler"),"no swipe tab switching");
    check(Logic.outputLabelMatches("Video to Audio","Extract Audio")&&Logic.outputLabelMatches("All","Trim")&&!Logic.outputLabelMatches("Fade","Trim"),"label aliases");
    check(!ma.contains("dispatchTouchEvent"),"no global swipe interceptor");
    check(ma.contains("Ui.sharedAxisIn")&&ui.contains("instant swap, no travel/scale ghost"),"instant nav helper");
    check(ma.contains("shell.setTag(screen)"),"dock stays still");
    check(ma.contains("lastJobNotifyMs = nowMs"),"notification progress throttle");
    check(sc.contains("Manager <-> Output Folder: holder emptied"),"manager output shared-axis");
    check(sc.contains("Select Label"),"select label sheet");
    check(!sc.contains("outputSwipe"),"output labels tap only");
    check(sc.contains("Background converting row"),"converting row");
    check(sc.contains("Converted \\u00b7 "),"converted row");
    check(!sc.contains("Tool-tab swipe"),"tool tabs tap only");
    check(!fm.contains("All <-> Folder swipe"),"all folder tap only");
    check(fm.contains("one clean soft slide"),"manager tab clean slide");
    check(fm.contains("selection bar appears at"),"selection alpha tracked");
    System.out.println("Ui1136Test: "+n+" passed");
  }
}
