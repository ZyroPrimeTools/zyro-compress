package com.zyro.compress;
import java.nio.file.*;
public class Ui1120Test {
  static int n=0;
  static void check(boolean c,String m){ n++; if(!c) throw new AssertionError("FAIL: "+m); }
  static String read(String p) throws Exception { return new String(Files.readAllBytes(Paths.get(p)),"UTF-8"); }
  public static void main(String[] args) throws Exception {
    String screens=read("app/src/main/java/com/zyro/compress/Screens.java");
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String nt=read("app/src/main/java/com/zyro/compress/NewTools.java");
    String gradle=read("app/build.gradle");
    String manifest=read("app/src/main/AndroidManifest.xml");
    check(gradle.contains("versionCode 162")&&gradle.contains("1.14.82"),"gradle version");
    check(manifest.contains("versionCode=\"162\"")&&manifest.contains("1.14.82"),"manifest version");
    check(Logic.CHANGELOG_LINES[79].startsWith("v1.14.3"),"changelog first");
    check(main.contains("String[] tabs = {\"Home\", \"Compress\", \"Files\"}"),"bottom nav 3 tabs");
    check(!main.contains("{\"Home\", \"Compress\", \"Files\", \"Settings\"}"),"no bottom settings");
    check(main.contains("showMain(\"Activity\")"),"bell activity");
    check(main.contains("Screens.openPremium(this)"),"pro pill");
    check(ui.contains("0xFF090C1A"),"navy dark");
    check(screens.contains("Compress Video")&&screens.contains("Smart Scan")&&screens.contains("Video Merger"),"home v5");
    check(screens.contains("Testing open"),"premium testing open");
    check(screens.contains("openMerge")&&screens.contains("openFade")&&screens.contains("openRingtone")&&screens.contains("openCover")&&screens.contains("openBatchConvert"),"new tool screens");
    check(fm.contains("Recent")&&fm.contains("Folders")&&fm.contains("Biggest"),"file manager tabs sort");
    check(read("app/src/main/java/com/zyro/compress/AudioMergeEngine.java").contains("class AudioMergeEngine")&&nt.contains("fadeAudioAsync")&&nt.contains("setRingtoneAsync")&&nt.contains("resetRingtone")&&read("app/src/main/java/com/zyro/compress/CoverTagEngine.java").contains("class CoverTagEngine")&&read("app/src/main/java/com/zyro/compress/BatchAudioEngine.java").contains("class BatchAudioEngine"),"new tools engine");
    check(manifest.contains("READ_MEDIA_AUDIO"),"audio permission");
    System.out.println("Ui1120Test: "+n+" passed");
  }
}
