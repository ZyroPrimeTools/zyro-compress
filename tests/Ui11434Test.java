package com.zyro.compress;
import java.nio.file.*;
public class Ui11434Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String gv=read("app/src/main/java/com/zyro/compress/GalleryViewer.java");
    String ap=read("app/src/main/java/com/zyro/compress/AudioPlayer.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    String upd=read("update.json");
    check(gradle.contains("versionCode 155")&&gradle.contains("1.14.75"),"gradle version");
    check(mf.contains("versionCode=\"155\"")&&mf.contains("1.14.75"),"manifest version");
    check(Logic.CHANGELOG_LINES[41].startsWith("v1.14.34"),"changelog first");
    check(Logic.CHANGELOG_LINES[42].startsWith("v1.14.33"),"scroll fix kept");
    check(Logic.CHANGELOG_LINES[41].contains("Zayed Ali"),"credit");
    check(upd.contains("\"versionName\": \"1.14.43\""),"feed untouched held");
    // bottom tool strip gone, video + image viewer
    check(!gv.contains("paintToolStrip"),"viewer strip painter gone");
    check(!gv.contains("toolScroll"),"viewer strip scroll gone");
    check(!gv.contains("toolRow"),"viewer strip row gone");
    // bottom tool strip gone, audio player
    check(!ap.contains("paintToolStrip"),"audio strip painter gone");
    check(!ap.contains("buildToolStrip"),"audio strip builder gone");
    check(!ap.contains("toolRow"),"audio strip row gone");
    // tools only in top menu, full names, per kind via host
    check(gv.contains("host.tools(e, posMs)"),"viewer menu tools");
    check(ap.contains("host.tools(track)"),"audio menu tools");
    check(gv.contains("menuRow(tool.icon, tool.label"),"viewer menu full label");
    check(ap.contains("menuRow(tool.icon, tool.label"),"audio menu full label");
    check(gv.contains("showMoreMenu(v)"),"viewer top menu button");
    check(ap.contains("showMoreMenu(v)"),"audio top menu button");
    check(gv.contains("Logic.menuPlacement"),"viewer menu at button");
    check(ap.contains("Logic.menuPlacement"),"audio menu at button");
    // menu rows: Details Share Open (+Delete viewer)
    check(gv.contains("menuRow(\"info\","),"viewer details row");
    check(gv.contains("menuRow(\"share\", \"Share\""),"viewer share row");
    check(gv.contains("menuRow(\"open\", \"Open\""),"viewer open row");
    check(gv.contains("menuRow(\"trash\", \"Delete\""),"viewer delete row");
    check(ap.contains("menuRow(\"info\", \"Audio info\""),"audio details row");
    check(ap.contains("menuRow(\"share\", \"Share\""),"audio share row");
    check(ap.contains("menuRow(\"open\", \"Open\""),"audio open row");
    // filmstrip stays; bottom action bar removed in v1.14.35
    check(gv.contains("stripScroll"),"filmstrip kept");
    check(gv.contains("buildStrip()"),"filmstrip build kept");
    check(!gv.contains("paintActionBar()"),"action bar gone v35");
    check(ap.contains("buildActionBar()"),"audio action bar kept");
    // no empty strip spacer left in audio layout
    check(!ap.contains("root.addView(buildToolStrip())"),"audio layout no strip");
    System.out.println("Ui11434Test PASS "+n);
  }
}
