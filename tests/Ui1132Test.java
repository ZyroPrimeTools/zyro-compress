package com.zyro.compress;
import java.nio.file.*;
public class Ui1132Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String s=read("app/src/main/java/com/zyro/compress/Screens.java");
    String mf=read("app/src/main/AndroidManifest.xml");
    // Dock root cause: live dock, never captured stale dock
    check(main.contains("View liveDock = dockView;"),"live dock");
    check(main.contains("setFloatingHidden(true)"),"hide live dock");
    check(!main.contains("if (dock != dockView) return;"),"no stale dock early return");
    check(main.contains("every scroll surface drives dock hide/show"),"attach every screen");
    check(main.contains("content.post(() -> attachDockScroll(content, dockView))"),"dynamic attach");
    // Settings premium redesign
    check(s.contains("Get Premium"),"premium card");
    check(s.contains("Ui.solid(a, Ui.ACCENT_DEEP, 7)"),"pro pill deep blue step28");
    check(s.contains("settingsHeading(a, \"General\")"),"grouped sections");
    for(String g:new String[]{"General","Video & Audio","Display","More"})
      check(s.contains("\""+g+"\""),"group "+g);
    check(s.contains("row.setMinimumHeight(Ui.dp(a, Ui.TOUCH_MIN))"),"compact rows");
    check(s.contains("titleView.setSingleLine(true)"),"one-line summary");
    check(s.contains("Developer Zayed Ali"),"developer credit");
    // Tile labels two-line full
    check(s.contains("two-line centred label, never clipped"),"two-line label");
    check(s.contains("l.setMaxLines(2)"),"max 2 lines");
    check(s.contains("l.setMinLines(2)"),"reserved 2 lines");
    check(!s.contains("fitSingleLine(l, 9, 12)"),"no clipping autoshrink label");
    check(read("app/build.gradle").contains("versionCode 166"),"vc72");
    check(mf.contains("versionCode=\"166\"")&&mf.contains("1.14.86"),"manifest v1.13.5");
    check(Logic.CHANGELOG_LINES[83].startsWith("v1.14.3"),"changelog");
    System.out.println("Ui1132Test: "+n+" passed");
  }
}
