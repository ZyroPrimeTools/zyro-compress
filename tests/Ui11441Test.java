package com.zyro.compress;
import java.nio.file.*;
public class Ui11441Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String gv=read("app/src/main/java/com/zyro/compress/GalleryViewer.java");
    String ap=read("app/src/main/java/com/zyro/compress/AudioPlayer.java");
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    String upd=read("update.json");
    check(gradle.contains("versionCode 157")&&gradle.contains("1.14.77"),"gradle version");
    check(mf.contains("versionCode=\"157\"")&&mf.contains("1.14.77"),"manifest version");
    check(Logic.CHANGELOG_LINES[36].startsWith("v1.14.41"),"changelog first");
    check(Logic.CHANGELOG_LINES[37].startsWith("v1.14.40"),"previous kept");
    check(Logic.CHANGELOG_LINES[34].contains("Zayed Ali"),"credit");
    check(upd.contains("\"versionName\": \"1.14.76\""),"feed untouched held");
    // compact size system
    check(Logic.MENU_ROW_DP==48,"row 48dp touch");
    check(Logic.MENU_ICON_DP==19,"icon 19dp");
    check(Logic.MENU_TEXT_SP==14f,"text 14sp");
    check(Logic.MENU_CARD_PAD_DP==6,"card pad 6dp");
    check(Logic.MENU_RADIUS_DP==20,"gentle corner");
    check(Logic.menuWidthDp(0,true,false)==Logic.MENU_MIN_WIDTH_DP,"min width");
    check(Logic.menuWidthDp(400,true,false)==Logic.MENU_MAX_WIDTH_DP,"max width");
    check(Logic.menuWidthDp(100,true,false)==176,"short names hug");
    check(Logic.menuWidthDp(130,true,false)>176
      &&Logic.menuWidthDp(130,true,false)<228,"long name wider");
    check(Logic.menuWidthDp(100,false,false)<
      Logic.menuWidthDp(100,true,false)+1,"icon adds room");
    check(Logic.menuMaxHeightDp(800)==496,"62 percent cap");
    check(Logic.menuMaxHeightDp(400)==252,"small screen floor");
    check(Logic.menuMaxHeightDp(200)==200,"never over screen");
    // measured width helper
    check(ui.contains("public static int menuWidthPx"),"width helper");
    check(ui.contains("paint.measureText(label)"),"measured labels");
    check(ui.contains("public static int menuMaxHeightPx"),"height helper");
    check(ui.contains("public static GradientDrawable menuSurface"),"menu surface");
    // video/image viewer menu compact, actions intact
    check(gv.contains("Ui.menuWidthPx(a,"),"viewer fitted width");
    check(gv.contains("Ui.menuMaxHeightPx(a)"),"viewer height cap scroll");
    check(gv.contains("Logic.MENU_ROW_DP"),"viewer row compact");
    check(gv.contains("Logic.MENU_ICON_DP"),"viewer icon compact");
    check(gv.contains("menuRow(\"info\","),"viewer details kept");
    check(gv.contains("menuRow(\"share\", \"Share\""),"viewer share kept");
    check(gv.contains("menuRow(\"open\", \"Open\""),"viewer open kept");
    check(gv.contains("menuRow(\"trash\", \"Delete\""),"viewer delete kept");
    check(gv.contains("host.tools(e, posMs)"),"viewer tools kept");
    check(!gv.contains("Ui.dp(a, 252)"),"viewer no wide card");
    // audio menu compact, actions intact
    check(ap.contains("Ui.menuWidthPx(a,"),"audio fitted width");
    check(ap.contains("Ui.menuMaxHeightPx(a)"),"audio height cap");
    check(ap.contains("Logic.MENU_ROW_DP"),"audio row compact");
    check(ap.contains("menuRow(\"info\", \"Audio info\""),"audio details kept");
    check(ap.contains("host.tools(track)"),"audio tools kept");
    check(!ap.contains("Ui.dp(a, 252)"),"audio no wide card");
    // Files menus compact + scroll inside
    check(fm.contains("Ui.menuWidthPx(a, labels,"),"files fitted width");
    check(fm.contains("Ui.menuMaxHeightPx(a)"),"files height cap");
    check(fm.contains("Ui.menuSurface(a, p)"),"files menu surface");
    check(fm.contains("Logic.MENU_ROW_DP"),"files row compact");
    check(!fm.contains("Ui.dp(a, 252)"),"files no wide card");
    check(fm.contains("\"Remove favourite\""),"more menu kept");
    check(fm.contains("\"Sort by\""),"sort menu kept");
    // Output choose-tool menu compact
    check(sc.contains("Ui.menuSurface(a, a.palette)"),"output menu surface");
    check(sc.contains("Ui.dp(a, 216)"),"output menu narrower");
    check(sc.contains("Ui.cappedScroll(a, toolList, 210)"),"output list scroll cap");
    check(sc.contains("Logic.MENU_ROW_DP"),"output row compact");
    check(!sc.contains("Ui.dp(a, 252)"),"output no wide card");
    System.out.println("Ui11441Test: "+n+" checks passed");
  }
}
