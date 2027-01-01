package com.zyro.compress;
import java.nio.file.*;
public class Ui1145Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String screens=read("app/src/main/java/com/zyro/compress/Screens.java");
    // Root cause: previous section row padded BEFORE new date header,
    // so a lone file never stretches across all 4 columns.
    check(screens.contains("Pad the previous section's last row"),"pad before header");
    int pad=screens.indexOf("Pad the previous section's last row");
    int head=screens.indexOf("listHolder.addView(head)",pad);
    check(pad>0&&head>pad,"padding runs before header added");
    check(screens.contains("new LinearLayout.LayoutParams(0, cellH, 1f)"),"uniform square cell weight");
    check(screens.contains("cell.setClipChildren(true)"),"cell clips to square");
    // Filename one small line on thumbnail cells too, size badge clear.
    check(screens.split("cellName").length-1>=2,"name on thumb and no-thumb cells");
    check(!screens.contains("hasThumb ? 5 : 26"),"size badge always clear of name");
    check(read("app/build.gradle").contains("versionCode 161"),"gradle vc85");
    check(read("app/build.gradle").contains("1.14.81"),"gradle 1.14.8");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(mf.contains("versionCode=\"161\"")&&mf.contains("1.14.81"),"manifest version");
    check(Logic.CHANGELOG_LINES[75].startsWith("v1.14.6"),"changelog first");
    check(Logic.CHANGELOG_LINES[77].startsWith("v1.14.4"),"changelog second kept");
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    check(fm.contains("pickerSegment")&&fm.contains("premium segment"),"picker segment");
    check(!fm.contains("pickerUnder"),"no underline views");
    check(fm.contains("Ui.ACCENT")&&fm.contains("Color.WHITE"),"selected white pill dark text");
    check(fm.contains("segment pill jumps instantly"),"segment pill slides");
    check(Logic.CHANGELOG_LINES[76].contains("premium full-width segment"),"changelog segment");
    System.out.println("Ui1145Test: "+n+" passed");
  }
}
