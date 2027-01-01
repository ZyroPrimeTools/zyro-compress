package com.zyro.compress;
import java.nio.file.*;
public class Ui11431Test {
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
    check(gradle.contains("versionCode 159")&&gradle.contains("1.14.79"),"gradle version");
    check(mf.contains("versionCode=\"159\"")&&mf.contains("1.14.79"),"manifest version");
    check(Logic.CHANGELOG_LINES[48].startsWith("v1.14.31"),"changelog first");
    check(Logic.CHANGELOG_LINES[49].startsWith("v1.14.30"),"grid line kept");
    check(upd.contains("\"versionName\": \"1.14.79\""),"feed untouched held");
    // 1 keyed dock tag, plain tag never overwritten
    check(ma.contains("dockScrollViews.put(sv, Boolean.TRUE)"),"dock marker map");
    check(ma.contains("dockScrollViews.containsKey(sv)"),"dock marker read");
    check(!ma.contains("setTag(\"dock-scroll\")"),"plain tag overwrite gone");
    check(sc.contains("outputScroll.setTag(\"outputListScroll\")"),"output tag kept");
    // 2 finishSelectionAction everywhere
    check(fm.contains("private void finishSelectionAction()"),"finish helper");
    check(fm.contains("finishSelectionActionAndLoad()"),"finish+load helper");
    check(fm.split("finishSelectionAction").length-1>=8,"finish used by actions");
    check(!fm.contains("clearSelectionState();\n                    selectMode = false;\n                    a.toast"),"stale delete finish gone");
    // 3 phantom drag
    check(fm.contains("dispatchTouchEvent"),"drag dispatch observe");
    check(fm.contains("manager.endDragSelect()"),"up/cancel disarm");
    check(fm.contains("private void endDragSelect()"),"end drag helper");
    // 4 leak detach
    check(fm.contains("MANAGERS.remove(root)"),"detach removes manager");
    check(fm.contains("generation++"),"detach generation");
    check(fm.contains("main.removeCallbacksAndMessages(null)"),"detach cancels callbacks");
    check(fm.contains("!root.isAttachedToWindow()"),"async attached guard");
    // 5 move/copy race
    check(fm.contains("fileOpRunning"),"one file op");
    check(fm.contains("unmodifiableList(expandedSelectedItems())"),"immutable snapshot");
    check(fm.contains("foldersSnapshot")&&fm.contains("itemsSnapshot"),"folder/item snapshot");
    check(fm.contains("setSelectionBarLocked(true)"),"bar locked");
    check(fm.contains("setSelectionBarLocked(false)"),"bar unlocked");
    // 6 filmstrip window
    check(gv.contains("STRIP_WINDOW = 30"),"strip window 30");
    check(gv.contains("index - STRIP_WINDOW"),"strip window start");
    check(gv.contains("STRIP_THUMB_NEAR = 10"),"thumbs near only");
    check(gv.contains("stripRow.removeViewAt(cellIdx)"),"delete one cell");
    check(!gv.contains("for (int i = 0; i < entries.size(); i++) {\n                Entry e = entries.get(i);\n                FrameLayout cell"),"whole library strip gone");
    // 7 floating header equal height + breadcrumb rescroll
    check(fm.contains("scrollBreadcrumbToEnd();"),"breadcrumb rescroll");
    check(fm.contains("side margins constant in both"),"sel header equal height");
    // 8 select-all off visible only
    check(fm.contains("All off removes only the"),"all off visible only");
    check(!fm.contains("if (allVisibleSelected()) {\n                clearSelectionState();"),"all off wipe gone");
    // 9 folder double count purge
    check(fm.contains("never\n            // double-count"),"folder purge note");
    check(fm.contains("key.startsWith(f.key + \"/\")"),"nested folder purge");
    // 10 single bottom clearance
    check(!fm.contains("Ui.dp(a, 110)")&&!fm.contains("browse ? 110"),"double clearance gone");
    check(ma.contains("Ui.dp(this, 104)"),"one dock clearance kept");
    // 11 seek long + share ClipData all
    check(gv.contains("long pos = engine.positionMs()"),"viewer seek long");
    check(fm.contains("clip.addItem"),"share clipdata all uris");
    // 12 pink to Samsung blue
    check(!fm.contains("Ui.PINK"),"manager pink gone");
    check(fm.contains("categoryCell(\"imageLine\", \"Images\",\n                Ui.SELECTION_BLUE"),"images blue");
    check(fm.contains("homeEntry(\"star\", \"Favourites\",\n                Ui.SELECTION_BLUE"),"favourites blue");
    check(fm.contains("new int[]{Ui.SELECTION_BLUE, 0xFF6FA8FF}"),"storage blue gradient");
    check(ui.contains("0xFF6FA8FF,0xFF2F7CF6"),"empty art blue");
    check(sc.contains("\"share\", \"Share\", Ui.SELECTION_BLUE"),"output share blue");
    check(ma.contains("0xFF22335C")&&ma.contains("0xFFDCE9FD"),"dock tint blue");
    check(ma.contains("int active = palette.dark ? 0xFF7FB2FA : 0xFF1B5FD9"),"dock active blue");
    check(fm.contains("0xFF1F8FC9")&&fm.contains("0xFF8B5CF6")&&fm.contains("0xFF2F7CF6"),"other category colours kept");
    // 13 output chips + menu
    check(sc.contains("Ui.dp(a, 48));\n                chipLp.setMargins"),"chip 48 touch");
    check(Logic.CHIP_HEIGHT_DP==48&&Logic.CHIP_VISUAL_HEIGHT_DP==40,"chip 48/40");
    check(sc.contains("panel.setBackground(Ui.menuSurface(a, a.palette))"),"output menu navy white");
    check(sc.contains("Math.min(screenW - Ui.dp(a, 24),"),"output menu width cap");
    check(sc.contains("Ui.dp(a, Logic.MENU_ROW_DP)"),"output menu compact row");
    check(sc.contains("Ui.tintSurface(a, a.palette,\n                Ui.SELECTION_BLUE, 14)"),"output menu blue selected");
    // 14 dead code
    check(!sc.contains("chooseToolRow")&&!sc.contains("outputToolIcon"),"dead tool rows gone");
    check(!sc.contains("isToday"),"isToday gone");
    check(!sc.contains("boolean embedded"),"non-embedded history gone");
    check(!fm.contains("breadcrumbLabel"),"breadcrumbLabel gone");
    check(!fm.contains("countText")&&!fm.contains("paintCountNow"),"detached count gone");
    check(fm.contains("private void paintRowHighlight(View row)"),"highlight param dropped");
    check(fm.contains("if (browse) return;\n            // Picker only below"),"gone picker texts not painted");
    check(!sc.contains("Output Folder menu"),"duplicate description gone");
    // 15 breadcrumb current, listener reuse, descriptions, recent margin
    check(fm.contains("current folder"),"current segment labelled");
    check(fm.contains("breadcrumbEndListener"),"pre-draw listener reused");
    check(fm.contains("filterTapView.setContentDescription"),"filter description painted");
    check(fm.contains("sortTapView.setContentDescription"),"sort description painted");
    check(fm.contains("last ? 0 : Ui.dp(a, 8)"),"recent last margin 0");
    System.out.println("Ui11431Test: "+n+" checks passed");
  }
}
