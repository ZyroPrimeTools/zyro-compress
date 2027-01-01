package com.zyro.compress;
import java.nio.file.*;
public class Ui11425Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    String upd=read("update.json");
    check(gradle.contains("versionCode 158")&&gradle.contains("1.14.78"),"gradle version");
    check(mf.contains("versionCode=\"158\"")&&mf.contains("1.14.78"),"manifest version");
    check(Logic.CHANGELOG_LINES[53].startsWith("v1.14.25"),"changelog first");
    check(Logic.CHANGELOG_LINES[53].contains("4 selected"),"changelog count");
    check(Logic.CHANGELOG_LINES[54].startsWith("v1.14.24"),"cards kept");
    check(upd.contains("\"versionName\": \"1.14.78\""),"feed untouched held");
    // Folder = one entry, never its contents in the count.
    check(Logic.selectionEntryCount(0,4)==4,"4 folders = 4");
    check(Logic.selectionEntryCount(3,2)==5,"files+folders");
    check(fm.contains("selectedFolders"),"folder entries");
    check(fm.contains("expandedSelectedItems()"),"expand only in actions");
    check(fm.contains("toggleSelectAllVisible()"),"all circle entries");
    check(!fm.contains("visible.addAll(folderItems(f))"),"no expanded visible");
    // Soft tick: fill + drawn tick, row highlight, count settle.
    check(ui.contains("class CheckCircleView"),"check circle view");
    check(ui.contains("tick draws itself"),"tick draw");
    check(fm.contains("paintRowHighlight"),"row highlight");
    check(fm.contains("lastCountShown"),"count soft change");
    // Drag select grid+list.
    check(fm.contains("class DragScrollView"),"drag scroll");
    check(fm.contains("beginDragSelect"),"drag arm");
    check(fm.contains("registerDragTarget"),"drag targets");
    check(fm.contains("onDragTouch"),"drag range");
    // Bottom bar six equal actions.
    check(fm.contains("\"Move\"")&&fm.contains("\"Copy\""),"move copy bar");
    check(fm.contains("showMoveCopySheet(true)"),"move sheet");
    check(fm.contains("showMoveCopySheet(false)"),"copy sheet");
    check(fm.contains("\"Select folder\""),"select folder sheet");
    check(fm.contains("\"Create folder\""),"create folder");
    check(fm.contains("\"Move here\"")&&fm.contains("\"Copy here\""),"here actions");
    check(fm.contains("RELATIVE_PATH"),"real mediastore move");
    check(fm.contains("refused by Android"),"honest refusal");
    check(!fm.contains("fake success"),"no fake claim text");
    // Details contains/range/total.
    check(Logic.containsLabel(300,4).equals("300 files, 4 folders"),"contains label");
    check(fm.contains("Logic.containsLabel"),"details contains");
    check(fm.contains("\"Last modified\""),"details range");
    check(fm.contains("\"Total size\""),"details total");
    // Three real views.
    check(Logic.filesViewLabel(2).equals("List"),"view list");
    check(Logic.filesViewLabel(3).equals("Detailed list"),"view detailed");
    check(Logic.filesViewLabel(1).equals("Grid"),"view grid");
    check(fm.contains("\"View: Detailed list\""),"menu detailed");
    check(fm.contains("Logic.filesViewIsList(viewChoice)"),"detailed renders list");
    // Rename real.
    check(Logic.validRenameBase("My Video"),"rename valid");
    check(!Logic.validRenameBase("a/b"),"rename path invalid");
    check(Logic.splitFileName("clip.mp4")[1].equals(".mp4"),"rename ext");
    check(fm.contains("showRename()"),"rename action");
    check(fm.contains("\"Rename\""),"rename menu");
    check(Logic.moveTargetRelPath("Download/Zyro").equals("Download/Zyro/"),"move rel path");
    System.out.println("Ui11425Test "+n+" checks passed");
  }
}
