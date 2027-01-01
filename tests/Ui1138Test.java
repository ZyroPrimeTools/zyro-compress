package com.zyro.compress;
import java.nio.file.*;
public class Ui1138Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    check(sc.contains("Fixed 52dp title row in BOTH states"),"fixed header");
    check(sc.contains("outputPro.setVisibility(View.VISIBLE)"),"pro both");
    check(sc.contains("outputGear.setVisibility(View.VISIBLE)"),"gear both");
    check(!sc.contains("outputPro.setVisibility(finished[0]"),"no collapse");
    check(sc.contains("menuCardDialog(a, \"Choose tool\""),"choose menu title");
    check(!sc.contains("\"Select Label\""),"old label gone");
    check(sc.contains("menuToolRow")&&!sc.contains("chooseToolRow"),"menu rows, dead grouped rows gone");
    check(sc.contains("Ui.iconTile2")&&sc.contains("\"check\""),"icon check");
    check(sc.contains("Logic.outputLabelMatches(chosen"),"real counts");
    check(sc.contains("\"outputSortRow\"")&&sc.contains("sortRow.setOnTouchListener"),"sort row separate finger swipe");
    check(sc.contains("a.palette.cardBorder")&&sc.contains("a.palette.chip"),"both themes palette");
    check(read("app/build.gradle").contains("versionCode 163"),"vc78");
    check(read("app/src/main/AndroidManifest.xml").contains("1.14.83"),"manifest");
    check(Logic.CHANGELOG_LINES[80].startsWith("v1.14.3"),"changelog");
    System.out.println("Ui1138Test: "+n+" passed");
  }
}
