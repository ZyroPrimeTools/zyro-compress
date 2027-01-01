package com.zyro.compress;
import java.nio.file.*;
public class Ui11420Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    String upd=read("update.json");
    check(gradle.contains("versionCode 159")&&gradle.contains("1.14.79"),"gradle version");
    check(mf.contains("versionCode=\"159\"")&&mf.contains("1.14.79"),"manifest version");
    check(Logic.CHANGELOG_LINES[59].startsWith("v1.14.20"),"changelog first");
    check(Logic.CHANGELOG_LINES[59].contains("only left and right"),"changelog chip strip");
    check(Logic.CHANGELOG_LINES[60].startsWith("v1.14.19"),"clean files kept");
    // Axis lock maths: undecided under slop, sideways wins, vertical wins
    check(Logic.chipDragAxis(3,2,10)==0,"axis undecided");
    check(Logic.chipDragAxis(40,5,10)==1,"axis horizontal");
    check(Logic.chipDragAxis(-40,5,10)==1,"axis horizontal left");
    check(Logic.chipDragAxis(5,40,10)==-1,"axis vertical");
    check(Logic.chipDragAxis(5,-40,10)==-1,"axis vertical up");
    check(Logic.chipDragAxis(20,20,10)==1,"axis tie horizontal");
    // Reveal maths: viewport 300, inset 4, maxScroll 700
    check(Logic.chipRevealTarget(0,300,10,110,4,700)==0,"visible chip no move");
    check(Logic.chipRevealTarget(100,300,150,250,4,700)==100,"visible chip mid no move");
    check(Logic.chipRevealTarget(0,300,280,420,4,700)==124,"right clipped reveals right edge");
    check(Logic.chipRevealTarget(300,300,180,300,4,700)==176,"left clipped aligns inset");
    check(Logic.chipRevealTarget(0,300,900,1100,4,700)==700,"reveal clamps max");
    check(Logic.chipRevealTarget(50,300,0,80,4,700)==0,"reveal clamps zero");
    check(Logic.chipRevealTarget(0,0,10,110,4,700)==0,"no viewport no scroll");
    check(Logic.chipRevealTarget(0,300,10,110,4,0)==0,"no overflow no scroll");
    // Strip wiring: dispatch axis lock, no nested hand-off, live save
    check(sc.contains("dispatchTouchEvent"),"strip dispatch sees chip drags");
    check(sc.contains("Logic.chipDragAxis("),"axis lock wired");
    check(sc.contains("requestDisallowInterceptTouchEvent(\n                                        axis > 0)"),"sideways blocks list intercept");
    check(sc.contains("hsv.setNestedScrollingEnabled(false)"),"no nested hand-off");
    check(sc.contains("outputChipScrollX = scrollX;"),"position saved live");
    check(sc.contains("outputChipScrollX = getScrollX();"),"position saved on finger up");
    check(sc.contains("Logic.chipRevealTarget("),"reveal maths wired");
    check(sc.contains("if (target == hsv.getScrollX()) return;"),"visible chip row does not jump");
    check(sc.contains("chipProgrammatic[0] || chipFingerDown[0]"),"snap never fights finger");
    check(sc.contains("hsv.setTag(\"outputChipScroll\")"),"dedicated strip tag");
    check(sc.contains("outputListScrollY"),"output list own position");
    // Manager old chip patti stays removed
    check(!fm.contains("managerChipScroll"),"no manager chip strip back");
    check(!fm.contains("browseChipScrollX"),"no manager chip slot back");
    check(fm.contains("breadcrumbScroll"),"manager scroll view is breadcrumb only");
    // Held: published feed untouched (released v1.14.20)
    check(upd.contains("\"versionName\": \"1.14.78\""),"update.json released v1.14.78, held untouched");
    System.out.println("Ui11420Test: "+n+" checks passed");
  }
}
