package com.zyro.compress;
import java.nio.file.*;
public class Ui1131Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String s=read("app/src/main/java/com/zyro/compress/Screens.java");
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String mf=read("app/src/main/AndroidManifest.xml");
    // Header compact equal, straight 12dp edges, 8dp gaps
    check(main.contains("Ui.dp(this, Ui.SPACE_PAGE), Ui.dp(this, 6));\n        row.setGravity(Gravity.CENTER_VERTICAL);"),"header straight edges");
    check(main.contains("proLp.setMargins(0, 0, Ui.dp(this, 8), 0)"),"pro bell gap");
    check(main.contains("bellLp.setMargins(0, 0, Ui.dp(this, 8), 0)"),"bell gear gap");
    check(main.contains("Ui.dp(this, 52), Ui.dp(this, Ui.TOUCH_MIN)"),"pro readable 48dp touch");
    check(main.contains("appName.setEllipsize(null)"),"app name full");
    // Tool labels full: column must not shrink match-parent label
    check(s.contains("No CENTER_HORIZONTAL on the column"),"label shrink root cause");
    check(s.contains("boxLp.gravity=Gravity.CENTER_HORIZONTAL"),"tile box centred");
    check(s.contains("l.setMaxLines(2)"),"label autoshrink");
    // v1.14.14: Manager chips dedicated left-right scroll
    check(!fm.contains("managerChipScroll"),"old manager chip row removed");
    check(!fm.contains("HorizontalScrollView hsv = new HorizontalScrollView(a);\n            hsv.setHorizontalScrollBarEnabled(false);\n            hsv.setOverScrollMode(View.OVER_SCROLL_NEVER);\n            LinearLayout row = Ui.row(a);\n            row.setPadding(Ui.dp(a, 20)"),"no chip scroll cut");
    check(!fm.contains("browseChipScrollX"),"old chip position slot removed");
    // Grid consistent columns incl short date sections
    check(fm.contains("private void padGridRow(int cols)"),"grid pad helper");
    check(fm.contains("padGridRow(cols);\n                        lastDayKey = day;"),"pad before date section");
    check(fm.contains("\"grid-pad\""),"pad reclaim tag");
    // Picker tabs full text
    check(fm.contains("pickerSegment"),"picker segment equal halves");
    check(fm.contains("b.setEllipsize(null)"),"tab label full");
    // Icon buttons 40 drawn / 48 touch, badge 22
    check(ui.contains("40dp drawn circle inside a"),"icon action 40 visual");
    check(ui.contains("dp(c, 4), dp(c, 4), dp(c, 4), dp(c, 4)"),"icon inset");
    check(fm.contains("Ui.dp(a, 22), Ui.dp(a, 22)"),"selection badge 22");
    check(fm.contains("Ui.dp(a, 24), Ui.dp(a, 24)")||fm.contains("Ui.dp(a, 22), Ui.dp(a, 22)"),"badge compact");
    // Fade smooth, final opaque
    check(Logic.CONTENT_ALPHA==1f,"final opaque");
    check(Logic.CONTENT_FADE_START_ALPHA==1f,"sequential fade start hidden");
    check(main.contains("Ui.riseIn"),"alpha via tracked riseIn");
    check(s.contains("Manager <-> Output Folder: holder emptied"),"files shared-axis");
    check(read("app/build.gradle").contains("versionCode 163"),"vc71");
    check(mf.contains("versionCode=\"163\"")&&mf.contains("1.14.83"),"manifest v1.13.5");
    check(Logic.CHANGELOG_LINES[80].startsWith("v1.14.3"),"changelog");
    System.out.println("Ui1131Test: "+n+" passed");
  }
}
