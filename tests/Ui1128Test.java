package com.zyro.compress;
import java.nio.file.*;
public class Ui1128Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String s=read("app/src/main/java/com/zyro/compress/Screens.java");
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String logic=read("app/src/main/java/com/zyro/compress/Logic.java");
    check(Logic.dockScrollDecision(10,100,false)==1,"dock top always show");
    check(Logic.dockScrollDecision(300,40,false)==-1,"dock hide scroll down");
    check(Logic.dockScrollDecision(300,-20,true)==1,"dock show scroll up");
    check(Logic.dockScrollDecision(300,5,false)==0,"dock keep small move");
    check(Logic.dockScrollDecision(300,-5,true)==0,"dock keep hidden small up");
    long day=86400000L;
    check(Logic.galleryDayKey(day*10+1000,0)==10,"day key");
    check(Logic.galleryDateLabel(10,10,"x").equals("Today"),"today");
    check(Logic.galleryDateLabel(9,10,"x").equals("Yesterday"),"yesterday");
    check(Logic.galleryDateLabel(5,10,"6 Dec").equals("6 Dec"),"date label");
    check(main.contains("Samsung Gallery style")&&main.contains("attachDockScroll")&&main.contains("setFloatingHidden"),"dock hide show wired");
    check(main.contains("Gravity.BOTTOM")&&main.contains("Ui.dp(this, 104)"),"dock overlay clearance");
    check(main.contains("Ui.softShadow(bar, palette, 8, 999)"),"dock outline shadow no strip");
    check(s.contains("a.attachDockScroll(content, a.dockView)"),"files dynamic dock scroll");
    check(fm.contains("gridCount >= cols")&&fm.contains("browse ? 4 : 3")&&fm.contains("galleryDateLabel"),"4 col date grid");
    check(fm.contains("itemCell")&&fm.contains("\\u25B6"),"duration play badge");
    check(fm.contains("browse && !hasSelection()")&&fm.contains("showPreview(item)"),"tap preview browse");
    check(fm.contains("Long-press to select more"),"long press multi");
    check(fm.contains("24 * 1024")&&fm.contains("168), Ui.dp(a, 168)"),"thumb cache fast");
    check(fm.contains("int baseBottom = browse ? 10 : 12;"),"selection bar replaces dock");
    check(s.contains("Gallery grid (v1.12.8)")&&s.contains("outputListScroll"),"finished grid");
    check(!logic.contains("Z.A.K.")&&!s.contains("Z.A.K.")&&logic.contains("Zayed Ali")&&s.contains("Zayed Ali"),"developer Zayed Ali app");
    check(!read("README.md").contains("Z.A.K.")&&read("README.md").contains("Zayed Ali"),"developer README");
    check(!read("ZYRO_COMPRESS_COMPLETE_LIST.txt").contains("Z.A.K."),"developer TXT");
    check(read("app/build.gradle").contains("versionCode 160"),"vc69");
    check(Logic.CHANGELOG_LINES[77].startsWith("v1.14.3"),"changelog");
    System.out.println("Ui1128Test: "+n+" passed");
  }
}
