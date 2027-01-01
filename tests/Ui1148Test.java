package com.zyro.compress;
import java.nio.file.*;
public class Ui1148Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String ma=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String gv=read("app/src/main/java/com/zyro/compress/GalleryViewer.java");
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(gradle.contains("versionCode 162")&&gradle.contains("1.14.82"),"gradle version");
    check(mf.contains("versionCode=\"162\"")&&mf.contains("1.14.82"),"manifest version");
    check(Logic.CHANGELOG_LINES[74].startsWith("v1.14.8"),"changelog first");
    check(Logic.CHANGELOG_LINES[75].startsWith("v1.14.7"),"changelog second kept");
    check(Logic.CHANGELOG_LINES[74].contains("no ghost"),"changelog clean chips");
    // Owner video: folder filter survived chip taps, giving a
    // false No matches in Camera/Screenshots and wrong counts.
    check(!fm.contains("managerChipScroll"),
        "old chip row removed, categories open lists");
    int chipTap=fm.indexOf("private void openBrowseList");
    int clear=fm.indexOf("bucketFilter = null;",chipTap);
    int render=fm.indexOf("renderList(true);",chipTap);
    check(chipTap>=0&&clear>chipTap&&clear<render,
        "filter cleared before list render");
    check(!fm.contains("paintCountNow"),"detached count painter gone");
    check(!fm.contains("countText"),"detached count sink gone");
    check(fm.contains("visible = filteredItems();"),"list renders same frame");
    check(fm.contains("currentFolders = list;"),"folder list renders same frame");
    // Empty state replaces the list, never overlays it: the
    // render empties the column in the same frame first.
    check(fm.contains("listCol.removeAllViews();"),
        "old list removed same frame");
    check(fm.contains("sectionCircles.clear();"),
        "stale section circles dropped");
    // One soft slide, alpha 1, shorter travel for the
    // edge-to-edge browse grid.
    check(Logic.BROWSE_LIST_SLIDE_DP==0,"browse slide short travel");
    check(Logic.BROWSE_LIST_SLIDE_DP==Logic.LIST_SLIDE_DP,
        "browse slide shorter than picker");
    check(fm.contains("Logic.BROWSE_LIST_SLIDE_DP"),
        "manager uses browse slide");
    check(ui.contains("boolean motionEnabled, int slideDp)"),
        "slide dp overload");
    check(ui.contains("v.setAlpha(Logic.REST_ALPHA);"),
        "slide alpha stays 1");
    check(!fm.contains("Ui.sharedAxisIn(a, listCol"),
        "no alpha fade on manager list");
    // Chips: selected state instant and clear, never two
    // white/faded chips from a leftover press state.
    check(ui.contains("resetView(b);\n        b.setPressed(false);"),
        "chip press state cleared on paint");
    // Rapid switching: generation guard + chunks after slide.
    check(fm.contains("renderGen++;"),"render generation bumped");
    check(fm.contains("if (gen != renderGen) return;"),
        "stale chunks dropped");
    check(fm.contains("appendRows(direction != 0)"),
        "grid chunks wait for slide");
    check(fm.contains("renderFolders(direction != 0)"),
        "folder chunks wait for slide");
    check(Logic.LIST_CHUNK_DELAY_MS==16,
        "chunks join after slide ends");
    check(fm.contains("appendChunk(browse ? 16 : 18)"),
        "light first browse screenful");
    check(fm.contains("main.removeCallbacks(pendingSearch)"),
        "stale search repaint cancelled");
    check(fm.contains("main.removeCallbacks(pendingChunk)"),
        "stale chunk cancelled on switch");
    // Output audit, same class: no alpha fade on the Output
    // grid or the whole Manager/Output content.
    check(!sc.contains("Ui.sharedAxisIn(a, listHolder"),
        "output grid no alpha fade");
    check(!sc.contains("Ui.sharedAxisIn(a, content"),
        "files content no alpha fade");
    check(sc.contains("Ui.listSlideIn(a, listHolder, direction,"),
        "output grid clean slide");
    check(sc.contains("Ui.listSlideIn(a, content, showDirection[0],"),
        "manager output clean slide");
    check(sc.contains("Ui.styleChip(e.getValue(), a.palette,"),
        "output chips restyled in place");
    // Finger-swipe audit (owner): content swipe never
    // switches tabs/segments/chips; tap only. Swipe stays
    // only where natural (viewer, wipe, seek, Sort row).
    check(!ma.contains("dispatchTouchEvent"),"no global swipe interceptor");
    check(!ma.contains("setLocalSwipeHandler"),"no local swipe handlers");
    check(!fm.contains("setLocalSwipeHandler"),"all folder tap only");
    check(!sc.contains("setLocalSwipeHandler"),"segments and tool tabs tap only");
    check(!sc.contains("outputSwipe"),"output labels tap only");
    check(Logic.CHANGELOG_LINES[74].contains("tap only"),"changelog tap only");
    check(gv.contains("onSwipe"),"viewer media swipe kept");
    check(sc.contains("Swipe left or right"),"output sort swipe kept");
    check(sc.contains("wipeFraction"),"before after wipe kept");
    check(sc.contains("Trim handles"),"trim drag kept");
    System.out.println("Ui1148Test: "+n+" checks passed");
  }
}
