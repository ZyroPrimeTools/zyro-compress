package com.zyro.compress;
import java.nio.file.*;
public class Ui11427Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String ma=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String gv=read("app/src/main/java/com/zyro/compress/GalleryViewer.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    String upd=read("update.json");
    check(gradle.contains("versionCode 159")&&gradle.contains("1.14.79"),"gradle version");
    check(mf.contains("versionCode=\"159\"")&&mf.contains("1.14.79"),"manifest version");
    check(Logic.CHANGELOG_LINES[52].startsWith("v1.14.27"),"changelog first");
    check(Logic.CHANGELOG_LINES[52].contains("Music never starts by itself"),"changelog music");
    check(Logic.CHANGELOG_LINES[53].startsWith("v1.14.26"),"reopen kept");
    check(upd.contains("\"versionName\": \"1.14.78\""),"feed untouched held");
    // One registry for every sound source.
    check(ui.contains("public static final class PlaybackGuard"),"guard exists");
    check(ui.contains("public static void pauseAll()"),"pause all");
    check(ui.contains("public static void claim(Object owner)"),"one sound claim");
    check(ui.contains("PlaybackGuard.register(this, this::pauseForBackground)"),"tool player registered");
    check(ui.contains("public void pauseForBackground()"),"player background pause");
    check(ui.contains("public void releasePlayer()"),"player release");
    check(ui.contains("PlaybackGuard.unregister(this)"),"player unregister");
    // Fullscreen never resumes music the user paused.
    check(ui.contains("boolean resume = big.isPlaying()"),"fullscreen resume rule");
    check(!ui.contains("big.isPlaying() || wasPlaying"),"old auto resume gone");
    check(ui.contains("fullscreenUserPaused"),"fullscreen pause remembered");
    // Background and navigation silence everything.
    check(ma.contains("Ui.PlaybackGuard.pauseAll();"),"onPause pauses all");
    check(ma.contains("leaving a screen silences its sound"),"navigation pauses");
    check(ma.contains("player.releasePlayer();"),"cached player explicit release");
    // Gallery viewer: registered, prepared stays paused after background.
    check(gv.contains("Ui.PlaybackGuard.register(this,"),"viewer registered");
    check(gv.contains("backgroundPaused"),"viewer background flag");
    check(gv.contains("boolean playIntent = !backgroundPaused"),"viewer no autoplay after background");
    check(gv.contains("Ui.PlaybackGuard.unregister(this);"),"viewer unregister on close");
    check(gv.contains("void pauseForBackground()"),"viewer pause");
    // Compare pair registered, playing flag cleared on pause.
    String cmp=read("app/src/main/java/com/zyro/compress/CompareScreen.java");
    check(cmp.contains("Ui.PlaybackGuard.register(this,"),"compare registered");
    check(cmp.contains("Ui.PlaybackGuard.claim(this);"),"compare claim");
    // Audio sheet registered and released on dismiss.
    check(fm.contains("Ui.PlaybackGuard.register(player,"),"audio sheet registered");
    check(fm.contains("Ui.PlaybackGuard.claim(player);"),"audio sheet claim");
    check(fm.contains("Ui.PlaybackGuard.unregister(player);"),"audio sheet unregister");
    // Crash repo #7/#8: hasSelection must not call itself.
    check(!fm.contains("return hasSelection()"),"hasSelection recursion gone");
    check(fm.contains("return !selected.isEmpty()"),"hasSelection counts entries");
    System.out.println("Ui11427Test: "+n+" checks passed");
  }
}
