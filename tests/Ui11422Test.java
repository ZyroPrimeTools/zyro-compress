package com.zyro.compress;
import java.nio.file.*;
public class Ui11422Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String ma=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String gv=read("app/src/main/java/com/zyro/compress/GalleryViewer.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    String upd=read("update.json");
    check(gradle.contains("versionCode 157")&&gradle.contains("1.14.77"),"gradle version");
    check(mf.contains("versionCode=\"157\"")&&mf.contains("1.14.77"),"manifest version");
    check(Logic.CHANGELOG_LINES[55].startsWith("v1.14.22"),"changelog ghost kept");
    check(Logic.CHANGELOG_LINES[55].contains("ghost"),"changelog ghost");
    check(Logic.CHANGELOG_LINES[56].startsWith("v1.14.21"),"nested folders kept");
    check(upd.contains("1.14.76"),"feed untouched held");
    // No alpha animation anywhere in transitions (owner video:
    // slide+fade together read as double/ghost text).
    check(Logic.CONTENT_FADE_START_ALPHA==1f,"incoming opaque frame one");
    String[] all={fm,sc,ma,ui,gv};
    for(String src:all){
      check(!src.contains("setAlpha(0"),"no alpha zero start");
      check(!src.contains(".alpha(0"),"no alpha fade out");
      check(!src.contains(".alpha(1f)"),"no alpha fade in");
      check(!src.contains("sequentialFade"),"no sequential fade");
    }
    check(ui.contains("public static void sharedAxisIn"),"shared axis kept");
    check(ui.contains("public static void sharedAxisYIn"),"shared axis Y kept");
    check(ui.contains("public static void listSlideIn"),"list slide kept");
    check(ma.contains("contentHost.removeAllViews()"),"old screen removed same frame");
    check(fm.contains("listCol.removeAllViews()"),"old rows removed same frame");
    check(sc.contains("holder.removeAllViews()"),"manager output old removed");
    // Breadcrumb Samsung style: fixed home, no count in pill,
    // pill ends before search/menu, last part coloured.
    check(fm.contains("\"breadcrumbPill\""),"breadcrumb pill");
    check(fm.contains("\"breadcrumbHome\""),"breadcrumb fixed home");
    check(fm.contains("goFilesHome();"),"home tap wired");
    check(!fm.contains("pill.addView(countText)"),"no count inside pill");
    check(fm.contains("breadcrumbScroll"),"path side scroll");
    check(fm.contains("fullScroll(\n                                    View.FOCUS_RIGHT)")
        ||fm.contains("fullScroll(View.FOCUS_RIGHT)"),"last part fully visible");
    check(fm.contains("last ? Ui.accentText(p) : p.text"),"last part coloured blue step28");
    check(fm.contains("\"  >  \""),"path separators");
    check(fm.contains("Internal storage"),"path root label");
    // Collapsing title: no autosize fight, fixed row height.
    check(!sc.contains("fitSingleLine(filesTitle"),"no autosize title fight");
    check(sc.contains("title size never changes on"),"title stepped shrink");
    System.out.println("Ui11422Test "+n+" checks passed");
  }
}
