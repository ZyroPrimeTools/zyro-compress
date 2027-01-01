package com.zyro.compress;
import java.nio.file.*;
public class Ui11435Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  static int count(String s,String sub){int c=0,i=0;while((i=s.indexOf(sub,i))>=0){c++;i+=sub.length();}return c;}
  public static void main(String[]a)throws Exception{
    String gv=read("app/src/main/java/com/zyro/compress/GalleryViewer.java");
    String ap=read("app/src/main/java/com/zyro/compress/AudioPlayer.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    String upd=read("update.json");
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String ma=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    check(gradle.contains("versionCode 158")&&gradle.contains("1.14.78"),"gradle version");
    check(mf.contains("versionCode=\"158\"")&&mf.contains("1.14.78"),"manifest version");
    check(Logic.CHANGELOG_LINES[43].startsWith("v1.14.35"),"changelog first");
    check(Logic.CHANGELOG_LINES[44].startsWith("v1.14.34"),"strip removal kept");
    check(Logic.CHANGELOG_LINES[43].contains("Zayed Ali"),"credit");
    check(upd.contains("\"versionName\": \"1.14.77\""),"feed untouched held");
    // bottom Share/Open/Delete bar gone, video + image viewer
    check(!gv.contains("actionBar"),"viewer action bar gone");
    check(!gv.contains("paintActionBar"),"viewer action painter gone");
    check(!gv.contains("actionItem"),"viewer action item gone");
    // audio player unchanged: bottom Share/Open bar stays
    check(ap.contains("buildActionBar"),"audio action bar kept");
    check(ap.contains("rootCol.addView(buildActionBar())"),"audio layout bar kept");
    // top info button gone, one round menu button each
    check(!gv.contains("pillAction"),"viewer pill actions gone");
    check(ap.contains("pillBtn"),"audio pill button kept");
    check(gv.contains("topBar.addView(moreButton())"),"viewer one menu button");
    check(count(gv,"\"More actions\"")==1,"viewer one more desc");
    check(count(ap,"\"More actions\"")==1,"audio one more desc");
    check(gv.contains("circleButton(\"back\", \"Back\""),"viewer back kept");
    check(ap.contains("circleBtn(\"back\", \"Back\""),"audio back kept");
    // Share/Open/Delete/Details exactly once: menu rows only
    check(count(gv,"menuRow(\"info\",")==1,"viewer details once");
    check(count(gv,"menuRow(\"share\", \"Share\"")==1,"viewer share once");
    check(count(gv,"menuRow(\"open\", \"Open\"")==1,"viewer open once");
    check(count(gv,"menuRow(\"trash\", \"Delete\"")==1,"viewer delete once");
    check(count(ap,"menuRow(\"info\", \"Audio info\"")==1,"audio details once");
    check(count(ap,"menuRow(\"share\", \"Share\"")==1,"audio share once");
    check(count(ap,"menuRow(\"open\", \"Open\"")==1,"audio open once");
    check(!gv.contains("showDetails()));"),"no info button details call");
    // tools only in menu, per kind, menu at its button
    check(gv.contains("host.tools(e, posMs)"),"viewer menu tools");
    check(ap.contains("host.tools(track)"),"audio menu tools");
    check(gv.contains("menuRow(tool.icon, tool.label"),"viewer menu full label");
    check(ap.contains("menuRow(tool.icon, tool.label"),"audio menu full label");
    check(gv.contains("Logic.menuPlacement"),"viewer menu at button");
    check(ap.contains("Logic.menuPlacement"),"audio menu at button");
    // filmstrip, seek, controls stay
    check(gv.contains("stripScroll"),"filmstrip kept");
    check(gv.contains("buildStrip()"),"filmstrip build kept");
    check(gv.contains("seekBar"),"viewer seek kept");
    check(gv.contains("videoRow"),"viewer controls kept");
    check(ap.contains("buildSeek()"),"audio seek kept");
    check(ap.contains("buildControls()"),"audio controls kept");
    // no black strip: edge-to-edge windows everywhere
    check(ui.contains("edgeToEdgeWindow"),"edge helper");
    check(ui.contains("setNavigationBarContrastEnforced(false)"),"no nav scrim");
    check(ui.contains("setDecorFitsSystemWindows(false)"),"decor edge");
    check(ap.contains("Ui.fullScreenDialogWindow(dialog.getWindow()"),"audio edge");
    check(ui.contains("fullScreenDialogWindow(dialog.getWindow(),"),"fullscreen edge");
    check(ma.contains("setDecorFitsSystemWindows(false)"),"main edge kept");
    check(gv.contains("setNavigationBarColor(Color.TRANSPARENT)"),"viewer edge kept");
    System.out.println("Ui11435Test PASS "+n);
  }
}
