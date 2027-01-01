package com.zyro.compress;
import java.nio.file.*;
public class Ui1140Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String store=read("app/src/main/java/com/zyro/compress/Store.java");
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    check(read("app/build.gradle").contains("versionCode 157"),"vc81");
    check(read("app/src/main/AndroidManifest.xml").contains("1.14.77"),"manifest");
    check(Logic.CHANGELOG_LINES[77].startsWith("v1.14.0"),"changelog");
    check(sc.contains("plainBackHeader(a, \"Settings\""),"plain back");
    check(sc.contains("Get Premium")&&sc.contains("No ads, ever")&&sc.contains("Unlock all Pro tools"),"premium card step28");
    for(String h:new String[]{"General","Video & Audio","Display","More"})
      check(sc.contains("settingsHeading(a, \""+h+"\")"),"heading "+h);
    for(String r:new String[]{"Auto-save","Save location","Presets","Default codec","Default resolution","Default framerate","Default audio bitrate","Theme","Haptic feedback","Reduce motion","Updates","Share app","Privacy Policy","Open source licenses","Reset settings"})
      check(sc.contains("\""+r+"\""),"row "+r);
    for(String gone:new String[]{"Space saved on Home","Show bitrate","Size units","Filename builder","Preset tabs in setup","Default target size ratio","Default audio volume","Mute by default","How updates work","Reset General","Reset Video defaults","Reset Audio defaults","Reset quality presets","Reset target presets","settingsAbout","settingsGeneral","settingsAppearance"})
      check(!sc.contains(gone),"gone "+gone);
    for(String pref:new String[]{"showSavedHome","showBitrate","showPresetTabs","nameTokens","namePrefix","targetRatio","volumePercent","boolean mute"})
      check(!store.contains(pref),"pref gone "+pref);
    check(main.contains("new String[]{\"name\", \"compressed\"}"),"fixed filename");
    check(sc.contains("settingsVideoAudio(a)"),"merged video audio");
    check(sc.contains("Version \" + Updater.currentVersionName(a)\n                + \" \\u00b7 Developer Zayed Ali\""),"version developer once bottom");
    check(ui.contains("0xFF252B4A : 0xFFFFFFFF"),"slate icon tile both themes");
    check(sc.contains("Ui.iconTileSurface(a,a.palette,20)"),"grid slate box");
    for(String k:new String[]{"compressVideo","audioCompress","platform","videoCutter","audioCutter","videoMerger","audioMerger","codec","videoSpeed","audioSpeed","toM4a","volume","fade","cover","ringtone","resetTone","batchAudio","presets","activity"})
      check(ui.contains("case \""+k+"\""),"two-tone icon "+k);
    for(String k:new String[]{"scan","batch","custom","resize","gif","image","compare"})
      check(ui.contains("case \""+k+"\":"),"upgraded icon "+k);
    check(!sc.contains("{\"trim\",\"Video Cutter\"")&&!sc.contains("{\"batch\",\"Video Merger\"")&&!sc.contains("{\"spark\",\"Image\""),"no generic duplicate tool icons");
    check(main.contains("{\"home\", \"compress\", \"files\"}"),"dock icons untouched");
    System.out.println("Ui1140Test: "+n+" passed");
  }
}
