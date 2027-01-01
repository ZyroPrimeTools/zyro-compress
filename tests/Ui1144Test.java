package com.zyro.compress;
import java.nio.file.*;
public class Ui1144Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String base="app/src/main/java/com/zyro/compress/";
    String ui=read(base+"Ui.java"), screens=read(base+"Screens.java");
    String engine=read(base+"Engine.java"), fm=read(base+"FileManager.java");
    String nt=read(base+"NewTools.java"), store=read(base+"Store.java");
    String logic=read(base+"Logic.java"), upd=read(base+"Updater.java");
    check(!engine.contains("encoderCapabilitySummary"),"dead encoder summary gone");
    check(!engine.contains("wasCancelled"),"dead wasCancelled gone");
    check(!fm.contains("rowSurface")&&!fm.contains("limitedVideo"),"dead FileManager helpers gone");
    check(!logic.contains("platformNameTextSp"),"dead platform text gone");
    check(!nt.contains("embedCoverInMp4Bytes")&&!nt.contains("changeCoverBytes"),"dead cover helpers gone");
    check(!store.contains("scanLargeVideos"),"dead scan wrapper gone");
    check(!screens.contains("simpleWatcher")&&!screens.contains("TextCallback"),"dead watcher gone");
    check(!ui.contains("Old\":")&&!ui.contains("case \"plus\""),"dead old icons gone");
    check(!ui.contains("setSqueeze")&&!ui.contains("previewSpeed"),"dead Ui helpers gone");
    check(!upd.contains("isRunning")&&!upd.contains("AUTO_INTERVAL_MS"),"dead updater gone");
    check(ui.contains("fadeVisibility"),"soft fade helper");
    check(ui.contains("fadeVisibility(controlBar, true"),"player controls soft show");
    check(ui.contains("fadeVisibility(controlBar, false"),"player controls soft hide");
    check(fm.contains("Ui.fadeVisibility(clearSearchBtn"),"clear search soft");
    check(read("app/build.gradle").contains("versionCode 155"),"gradle vc85");
    check(read("app/build.gradle").contains("1.14.75"),"gradle 1.14.8");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(mf.contains("versionCode=\"155\"")&&mf.contains("1.14.75"),"manifest version");
    check(Logic.CHANGELOG_LINES[71].startsWith("v1.14.4"),"changelog second");
    check(Logic.CHANGELOG_LINES[72].startsWith("v1.14.3"),"changelog third kept");
    check(fm.contains("name.setSingleLine(true)")&&fm.contains("cellName"),"manager name one clean line");
    check(!fm.contains("item.name, 11,"),"manager name not bold overlay");
    check(screens.contains("nm.setSingleLine(true)")&&screens.contains("cellName"),"output name one clean line");
    check(screens.contains("thumb.setBackground(null)"),"output thumb clean square fill");
    check(fm.contains("0x99000000")&&screens.contains("0x99000000"),"name gradient scrim both grids");
    check(fm.contains("item.audio ? 26 : 5"),"duration badge clear of name");
    check(screens.contains("Ui.dp(a, 26));"),"size badge clear of name");
    System.out.println("Ui1144Test: "+n+" passed");
  }
}
