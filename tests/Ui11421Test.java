package com.zyro.compress;
import java.nio.file.*;
public class Ui11421Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    String upd=read("update.json");
    check(gradle.contains("versionCode 157")&&gradle.contains("1.14.77"),"gradle version");
    check(mf.contains("versionCode=\"157\"")&&mf.contains("1.14.77"),"manifest version");
    check(Logic.CHANGELOG_LINES[56].startsWith("v1.14.21"),"changelog first");
    check(Logic.CHANGELOG_LINES[56].contains("Essentials"),"changelog essentials");
    check(Logic.CHANGELOG_LINES[57].startsWith("v1.14.20"),"chip strip kept");
    // Nested path maths: real MediaStore relative paths only
    check(Logic.normalizeFolderPath("DCIM/Camera/").equals("DCIM/Camera"),"normalize slash");
    check(Logic.normalizeFolderPath("/Download/").equals("Download"),"normalize root");
    check(Logic.normalizeFolderPath(null).equals(""),"normalize null");
    check(Logic.folderSegments("DCIM/Camera").size()==2,"segments");
    check(Logic.folderSegments("").isEmpty(),"segments empty");
    check("DCIM".equals(Logic.childFolderName("DCIM/Camera","")),"child at root");
    check("Camera".equals(Logic.childFolderName("DCIM/Camera","DCIM")),"child nested");
    check("".equals(Logic.childFolderName("DCIM","DCIM")),"direct file");
    check(Logic.childFolderName("Movies","DCIM")==null,"outside null");
    check("Camera".equals(Logic.childFolderName("dcim/Camera","DCIM")),"case-insensitive prefix");
    check("".equals(Logic.childFolderName("","")),"root direct");
    check("Download".equals(Logic.childFolderName("Download","")),"root folder");
    // Essentials scope
    check(Logic.isEssentialFolder("DCIM","DCIM"),"essential dcim");
    check(Logic.isEssentialFolder("Camera","DCIM/Camera"),"essential by top");
    check(Logic.isEssentialFolder("ZyroCompress","ZyroCompress"),"essential zyro");
    check(Logic.isEssentialFolder("Ringtones","Ringtones"),"essential ringtone");
    check(!Logic.isEssentialFolder("MxPlayerAd","MxPlayerAd"),"not essential ad folder");
    check(!Logic.isEssentialFolder("Android","Android"),"not essential android");
    // Collapsing title + back-to-top maths
    check(Logic.collapseFraction(0,120)==0f,"collapse top");
    check(Logic.collapseFraction(60,120)==0.5f,"collapse half");
    check(Logic.collapseFraction(999,120)==1f,"collapse clamp");
    check(Logic.collapseFraction(50,0)==0f,"collapse no range");
    check(!Logic.backToTopVisible(900,900),"top hidden at threshold");
    check(Logic.backToTopVisible(901,900),"top shows deep");
    // Wiring: nested nav, breadcrumb strip, menu, view, sizes
    check(fm.contains("folderPath"),"nested folder state");
    check(fm.contains("Logic.childFolderName("),"nested grouping wired");
    check(fm.contains("openFolder(f)"),"folder tap steps inside");
    check(fm.contains("breadcrumbScroll"),"breadcrumb side scroll");
    check(fm.contains("Internal storage"),"breadcrumb root");
    check(fm.contains("\"Essentials\""),"essentials filter");
    check(fm.contains("Logic.isEssentialFolder("),"essentials wired");
    check(fm.contains("showFilesMenu"),"clean menu");
    check(fm.contains("\"Select\""),"menu select");
    check(fm.contains("View: List")&&fm.contains("View: Grid"),"menu view toggle");
    check(fm.contains("Screens.openSettings(a)"),"menu settings");
    check(!fm.contains("Recycle bin"),"no recycle faltu");
    check(fm.contains("Create folder")&&fm.contains("Android did not allow"),"create folder real or honest");
    check(fm.contains("browseFolderCell"),"folder grid view");
    check(fm.contains("fileListRow"),"file list view");
    check(fm.contains("Logic.formatBytes(f.totalBytes)"),"folder size shown");
    check(fm.contains("Logic.formatBytes(item.sizeBytes)"),"file size shown");
    check(fm.contains("Back to top"),"back to top button");
    check(fm.contains("selectMode"),"select mode");
    check(sc.contains("title size never changes on"),"collapsing title wired");
    check(sc.contains("createBrowse(a, y ->"),"scroll feed wired");
    check(!fm.contains("managerChipScroll"),"old chip patti stays removed");
    check(upd.contains("\"versionName\": \"1.14.77\""),"update.json released v1.14.77, held untouched");
    System.out.println("Ui11421Test: "+n+" checks passed");
  }
}
