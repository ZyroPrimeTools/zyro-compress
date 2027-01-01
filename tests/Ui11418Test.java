package com.zyro.compress;
import java.nio.file.*;
import java.util.*;
public class Ui11418Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String store=read("app/src/main/java/com/zyro/compress/Store.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    String upd=read("update.json");
    check(gradle.contains("versionCode 160")&&gradle.contains("1.14.80"),"gradle version");
    check(mf.contains("versionCode=\"160\"")&&mf.contains("1.14.80"),"manifest version");
    check(Logic.CHANGELOG_LINES[62].startsWith("v1.14.18"),"changelog first");
    check(Logic.CHANGELOG_LINES[62].contains("Files has a new clean home"),"changelog files home");
    check(Logic.CHANGELOG_LINES[63].startsWith("v1.14.17"),"chip fix kept");
    check(Logic.CHANGELOG_LINES[64].startsWith("v1.14.16"),"crash relay kept");
    // Pure helpers: storage, downloads, favourites, route, sort
    check(Logic.storageUsedPercent(136900000000L,256000000000L)==53,"storage 53 percent");
    check(Logic.storageUsedPercent(0,256)==0,"storage zero");
    check(Logic.storageUsedPercent(300,256)==100,"storage capped");
    check(Logic.storageUsedPercent(10,0)==0,"storage no total");
    check("136.9 GB".equals(Logic.formatGb(136900000000L)),"gb decimal");
    check("256 GB".equals(Logic.formatGb(256000000000L)),"gb whole");
    check(Logic.isDownloadPath("Download","Download/"),"download bucket");
    check(Logic.isDownloadPath("Camera","Download/Camera/"),"download path segment");
    check(!Logic.isDownloadPath("Camera","DCIM/Camera/"),"camera not download");
    List<String> keys=Logic.decodeFavourites("content://a\ncontent://b\ncontent://a\n");
    check(keys.size()==2,"favourites decode dedupe");
    check(Logic.toggleFavourite(keys,"content://c"),"favourite add");
    check(!Logic.toggleFavourite(keys,"content://c"),"favourite remove");
    check("content://a\ncontent://b".equals(Logic.encodeFavourites(keys)),"favourites encode");
    check("batchVideo".equals(Logic.filesCompressRoute(3,0,0)),"route batch video");
    check("video".equals(Logic.filesCompressRoute(1,0,0)),"route video");
    check("batchAudioCompress".equals(Logic.filesCompressRoute(0,2,0)),"route audio batch step16");
    check("image".equals(Logic.filesCompressRoute(0,0,1)),"route image");
    check("mixedFirst".equals(Logic.filesCompressRoute(1,1,0)),"route mixed first");
    check("none".equals(Logic.filesCompressRoute(0,0,0)),"route none");
    check("Name".equals(Logic.filesSortLabel(3)),"sort name");
    check("Date".equals(Logic.filesSortLabel(0)),"sort date");
    check("Size".equals(Logic.filesSortLabel(1)),"sort size");
    check("Type".equals(Logic.filesSortLabel(4)),"sort type");
    // Screens shell: big Files once, PRO pill, segment kept
    check(sc.contains("filesTitle = Ui.text(a, \"Files\", 30,"),"big Files title");
    check(sc.contains("Ui.text(a, \"PRO\""),"PRO pill label");
    check(sc.contains("outputPro.setBackground(Ui.proPillSurface(a));"),"PRO pink");
    check(sc.contains("{\"Manager\", \"Output Folder\"}"),"segment labels kept");
    // Files home wiring
    check(fm.contains("renderFilesHome"),"files home render");
    check(fm.contains("\"Downloads\"")&&fm.contains("\"Images\"")
        &&fm.contains("\"Audio\"")&&fm.contains("\"Videos\""),"categories");
    check(fm.contains("0xFF1F8FC9")&&fm.contains("0xFF8B5CF6")
        &&fm.contains("0xFF2F7CF6"),"category colours teal violet coral");
    check(fm.contains("StatFs")&&fm.contains("getTotalBytes")
        &&fm.contains("getAvailableBytes"),"real storage StatFs");
    check(fm.contains("\"Internal storage\"")&&fm.contains("% used"),"storage card");
    check(fm.contains("Ui.SELECTION_BLUE, 0xFF6FA8FF"),"storage blue bar");
    check(fm.contains("\"Recent files\"")&&fm.contains("\"See all\""),"recent row");
    check(fm.contains("recentCell")&&fm.contains("loadThumb(holder)"),"recent real thumbs");
    check(fm.contains("\"Folders\"")&&fm.contains("\"Favourites\""),"folders favourites entries");
    check(fm.contains("homeMode")&&fm.contains("goFilesHome"),"home navigation");
    // Folder list: breadcrumb, filter, sort menu, yellow rows
    check(fm.contains("breadcrumbRowView")&&fm.contains("breadcrumbText"),"breadcrumb pill");
    check(fm.contains("Ui.accentText(p)"),"breadcrumb blue place step28");
    check(fm.contains("\"All\", \"Essentials\", \"Videos\", \"Audio\""),"all filter menu");
    check(fm.contains("\"Name\", \"Date\", \"Size\", \"Type\""),"sort menu");
    check(fm.contains("sortReverse"),"sort direction toggle");
    check(fm.contains("browseFolderRow")&&fm.contains("folderYellow"),"yellow folder rows");
    check(fm.contains("folderDateLabel")&&fm.contains(" items\""),"folder date count");
    check(fm.contains("toggleFolderSelect"),"folder selection real items");
    // Selection: count pill, Cancel, pink checks, dark bar, More
    check(fm.contains("selHeaderText.setText(n + \" selected\")"),"count pill");
    check(fm.contains("\"Cancel selection\""),"cancel pill");
    check(fm.contains("CheckCircleView"),"pink circle check");
    check(fm.contains("0xFF2B3049"),"liquid selection bar");
    check(fm.contains("\"Compress\", Ui.SELECTION_BLUE, Ui.SELECTION_BLUE"),"compress blue highlight");
    check(fm.contains("\"Share\"")&&fm.contains("\"Open\"")
        &&fm.contains("\"Delete\"")&&fm.contains("\"More\""),"selection bar actions");
    check(fm.contains("showMoreMenu")&&fm.contains("\"Details\"")
        &&fm.contains("\"Favourites\""),"more menu");
    check(fm.contains("showDetails")&&fm.contains("detailRow(\"Path\"")
        &&fm.contains("detailRow(\"Dimensions\"")
        &&fm.contains("detailRow(\"Duration\""),"details real fields");
    check(read("app/src/main/java/com/zyro/compress/MediaRepository.java").contains("MediaStore.MediaColumns.WIDTH"),"dimensions queried");
    check(fm.contains("Screens.batch(a, infos)"),"compress batch videos");
    check(fm.contains("Screens.setup(a, infos.get(0), \"Quick\")"),"compress video setup");
    check(fm.contains("Screens.audioTool(a, infos.get(0)"),"compress audio setup");
    check(fm.contains("a.compressImage(first.uri"),"compress image tool");
    check(fm.contains("compressing the first file only"),"mixed honest toast");
    check(store.contains("favouriteKeys"),"favourites persisted");
    check(fm.contains("toggleFavouritesSelected"),"favourite toggle");
    check(fm.contains("Remove favourite"),"unfavourite reachable");
    // Preserved rules
    check(!fm.contains("managerChipScroll")&&!fm.contains("browseChipScrollX"),"old chip row gone");
    check(fm.contains("managerListScroll")&&fm.contains("browseListScrollY"),"dedicated list scroll");
    check(fm.contains("captureBrowseScroll"),"capture on switch");
    check(fm.contains("showGalleryPreview"),"gallery viewer manager");
    check(fm.contains("showMiniPreview"),"picker mini preview kept");
    check(fm.contains("\"Clear\"")||fm.contains("clearBtn"),"picker clear kept");
    check(ui.contains("\"download\"")&&ui.contains("\"more\"")
        &&ui.contains("\"folderYellow\"")&&ui.contains("\"phone\""),"new icons");
    check(!fm.contains("String.valueOf(order)"),"no numbered badges");
    // Held: published feed untouched (released v1.14.18)
    check(upd.contains("\"versionName\": \"1.14.79\""),"update.json released v1.14.79, held untouched");
    System.out.println("Ui11418Test: "+n+" checks passed");
  }
}
