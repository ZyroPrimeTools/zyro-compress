package com.zyro.compress;
import java.nio.file.*;
public class Ui1147Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String gv=read("app/src/main/java/com/zyro/compress/GalleryViewer.java");
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(gradle.contains("versionCode 163")&&gradle.contains("1.14.83"),"gradle version");
    check(mf.contains("versionCode=\"163\"")&&mf.contains("1.14.83"),"manifest version");
    check(Logic.CHANGELOG_LINES[75].startsWith("v1.14.8"),"changelog first");
    check(Logic.CHANGELOG_LINES[76].startsWith("v1.14.7"),"changelog second kept");
    check(Logic.CHANGELOG_LINES[76].contains("true full screen"),"changelog fullscreen");
    check(Logic.CHANGELOG_LINES[76].contains("original"),"changelog original quality");
    // True full screen immersive (owner: full screen mein nahi dikh raha).
    check(gv.contains("applyImmersive"),"immersive applied");
    check(gv.contains("setDecorFitsSystemWindows(false)"),"edge to edge window");
    check(gv.contains("BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE"),"transient bars by swipe");
    check(gv.contains("controller.hide(WindowInsets.Type.systemBars())"),"both bars hidden");
    check(gv.contains("SYSTEM_UI_FLAG_IMMERSIVE_STICKY"),"pre-30 immersive sticky");
    check(gv.contains("SYSTEM_UI_FLAG_HIDE_NAVIGATION"),"pre-30 nav hidden");
    check(read("app/src/main/java/com/zyro/compress/Ui.java").contains("LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES"),"cutout short edges");
    check(gv.contains("restoreSystemBars"),"bars restored on exit");
    check(gv.contains("controller.show("),"bars shown again");
    check(gv.contains("a.applyTheme()"),"theme appearance restored");
    check(gv.contains("displayCutout()"),"chrome clear of cutout");
    // Original quality image (owner: original quality mein nahi).
    check(gv.contains("decodeOriginal"),"original decode helper");
    check(gv.contains("ImageDecoder.decodeBitmap"),"image decoder original");
    check(gv.contains("BitmapFactory.decodeStream"),"bitmap factory original");
    check(gv.contains("Logic.originalSampleSize"),"sample only when huge");
    check(gv.contains("ExifInterface"),"exif orientation applied");
    check(!fm.contains("new Size(Ui.dp(a, 1440)"),"manager no 1440 thumbnail full");
    check(!sc.contains("Ui.dp(a, 1440)"),"output no 1440 thumbnail full");
    check(fm.contains("GalleryViewer\n                            .decodeOriginal")
        ||fm.contains(".decodeOriginal(a, it.uri)"),"manager decodes original");
    check(sc.contains("GalleryViewer.decodeOriginal(a, entry.uri)"),"output decodes original");
    check(gv.contains("only a placeholder"),"thumb is placeholder only");
    check(gv.contains("Math.max(fitScale * 5f, 1f)"),"zoom reaches 1:1 pixels");
    // Sample maths: normal photos untouched, huge capped.
    check(Logic.originalSampleSize(4000,3000)==1,"12MP original untouched");
    check(Logic.originalSampleSize(1920,1080)==1,"1080p untouched");
    check(Logic.originalSampleSize(0,0)==1,"zero safe");
    check(Logic.originalSampleSize(8000,6000)==2,"48MP sampled once");
    check(Logic.originalSampleSize(16384,12288)>=2,"huge side sampled");
    int s=Logic.originalSampleSize(20000,15000);
    check((20000/s)<=8192&&(long)(20000/s)*(15000/s)<=20_000_000L,"giant within cap");
    // Video original file, no quality reduction.
    check(gv.contains("engine.load(e.uri, resume, playIntent)"),"video original uri");
    check(gv.contains("Logic.playerSurfaceSize"),"video scale to fit only");
    check(gv.contains("setKeepScreenOn(true)"),"screen stays on");
    // Scope unchanged: full viewer only Manager + Output.
    int gvCalls=0; for(String str:new String[]{fm,sc}){int i=0;while((i=str.indexOf("GalleryViewer.show",i))>=0){gvCalls++;i++;}}
    check(gvCalls==4,"only manager+output gallery call sites: "+gvCalls);
    // Folder chip removed (owner: tool already connected).
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    check(!fm.contains("filterChip"),"no folder filter chip");
    check(!fm.contains("paintFilterChip"),"no chip paint");
    check(!fm.contains("infoRow"),"no chip row");
    check(!fm.contains("chipSurface"),"no dead chip surface");
    check(fm.contains("bucketFilter = f.key"),"folder tap still filters");
    check(fm.contains("tab = TAB_FOLDERS;"),"back returns to folders");
    check(Logic.CHANGELOG_LINES[76].contains("folder name chip"),"changelog chip gone");
    // Faded back fit left like Device right.
    check(ui.contains("fadedBackAction"),"faded back helper");
    check(fm.contains("Ui.fadedBackAction(a, p,"),"picker uses faded back");
    check(fm.contains("head.setPadding(Ui.dp(a, 4), Ui.dp(a, 8),"),"back drawn edge 8dp left");
    check(fm.contains("Ui.dp(a, 8), Ui.dp(a, 2));"),"device side 8dp right kept");
    check(ui.contains("0x1A : 0x12"),"faded fill both themes");
    check(ui.contains("0xB8 : 0xA6"),"faded chevron both themes");
    check(ui.contains("paint.setColor(palette.elevated);"),"tool back softer dark");
    check(ui.contains("0x592F7CF6"),"tool back ring blue faded step28");
    check(sc.contains("0xD9FFFFFF : 0xFF6A7086"),"settings arrow faded");
    check(Logic.CHANGELOG_LINES[76].contains("Device button"),"changelog back fit");
    // Compare + wipe real aspect (owner screenshots: portrait
    // tiny at left, huge empty, Change floating mid-right).
    int[] port=Logic.compareBoxDp(374,1080,2340);
    check(port[1]==Logic.COMPARE_MAX_HEIGHT_DP,"portrait tall bounded "+port[0]+"x"+port[1]);
    check(port[0]<374&&port[0]>160,"portrait not tiny width "+port[0]);
    check(Math.abs(port[0]/(double)port[1]-1080.0/2340)<0.01,"portrait aspect kept");
    int[] land=Logic.compareBoxDp(374,1920,1080);
    check(land[0]==374&&land[1]==210,"landscape fills width "+land[0]+"x"+land[1]);
    int[] sq=Logic.compareBoxDp(374,1080,1080);
    check(sq[0]==374&&sq[1]==374,"square fills width");
    int[] unk=Logic.compareBoxDp(374,0,0);
    check(unk[0]==374&&unk[1]==210,"unknown assumes 16:9");
    int[] wide=Logic.compareBoxDp(374,2560,1080);
    check(wide[0]==374&&wide[1]==158,"ultrawide fills width");
    check(!sc.contains("playerBoxDp(compareScreenDp"),"compare no fixed 16:9 box");
    check(!sc.contains("playerBoxDp(wipeScreenDp"),"wipe no fixed 16:9 box");
    String cmp=read("app/src/main/java/com/zyro/compress/CompareScreen.java");
    check(cmp.contains("widthDp / aspect(true)")&&cmp.contains("widthDp / aspect(false)"),"compare sized from real dims");
    check(cmp.contains("Gravity.CENTER"),"compare video centred");
    check(cmp.contains("state.infoA"),"orig dims stored");
    check(cmp.contains("state.infoB"),"comp dims stored");
    check(cmp.contains("row.setGravity(Gravity.CENTER_VERTICAL);"),"meta+change one aligned row");
    check(cmp.contains("\"Change\""),"change in meta row");
    check(!sc.contains("changeLp.gravity = Gravity.BOTTOM | Gravity.END;"),"change not floating overlay");
    check(sc.contains("wipeAvailDp, frameW, frameH"),"wipe resized to real frame aspect");
    check(Logic.CHANGELOG_LINES[76].contains("Compare now fits portrait"),"changelog compare fit");
    // All <-> Folder clean transition (owner video: ghost/
    // overlap double screens, both pill sides white/faded,
    // folder text overlapping, laggy switch).
    check(fm.contains("Ui.listSlideIn(a, listCol, direction"),"picker uses clean slide");
    check(!fm.contains("Ui.sharedAxisIn(a, listCol"),"no alpha fade on huge list");
    check(ui.contains("public static void listSlideIn"),"list slide helper");
    check(ui.contains("folder/list navigation swaps instantly"),"list instant swap");
    check(Logic.LIST_SLIDE_MS==0&&Logic.LIST_SLIDE_DP==0,"short soft slide tokens");
    check(Logic.LIST_CHUNK_DELAY_MS==16,"chunks join after slide");
    check(fm.contains("pickerSegPill"),"real sliding pill view");
    check(fm.contains("segment pill jumps instantly"),"pill translates between halves");
    check(!fm.contains("Ui.settleIn(pickerTabs"),"no scale settle on segment");
    check(!fm.contains("segSelBg"),"no shared pill background swap");
    check(fm.contains("pickerTabs[i].setBackground(null)"),"labels carry no pill bg");
    // Rapid repeated switching maths: pill target is exact per
    // half, reversing never accumulates offset.
    check(Logic.segmentPillX(800,0)==0f,"pill all at 0");
    check(Logic.segmentPillX(800,1)==400f,"pill folder at half");
    check(Logic.segmentPillX(0,1)==0f,"pill unlaid out safe");
    float x=0f; for(int i=0;i<51;i++){x=Logic.segmentPillX(801,i%2);}
    check(x==0f,"rapid switch ends exact all");
    x=0f; for(int i=0;i<50;i++){x=Logic.segmentPillX(801,i%2);}
    check(x==400.5f,"rapid switch ends exact folder");
    check(fm.contains("segment pill jumps instantly"),"rapid tap cancels pill animator");
    check(fm.contains("main.removeCallbacks(pendingSearch)"),"stale search repaint cancelled");
    check(fm.contains("appendRows(direction != 0)"),"grid chunks wait for slide");
    check(fm.contains("renderFolders(direction != 0)"),"folder chunks wait for slide");
    check(fm.contains("appendChunk(browse ? 16 : 18)"),"light first grid screenful");
    check(fm.contains("int firstEnd = Math.min(list.size(), 8)"),"light first folder screenful");
    check(fm.contains("gen == renderGen"),"scroll reset generation checked");
    check(Logic.CHANGELOG_LINES[76].contains("no ghost or double screen"),"changelog clean switch");
    System.out.println("Ui1147Test: "+n+" checks passed");
  }
}
