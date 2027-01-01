package com.zyro.compress;
import java.nio.file.*;
import java.util.Arrays;
public class Ui11417Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    String upd=read("update.json");
    check(gradle.contains("versionCode 155")&&gradle.contains("1.14.75"),"gradle version");
    check(mf.contains("versionCode=\"155\"")&&mf.contains("1.14.75"),"manifest version");
    check(Logic.CHANGELOG_LINES[58].startsWith("v1.14.17"),"changelog first");
    check(Logic.CHANGELOG_LINES[58].contains("one equal line"),"changelog chip fit");
    check(Logic.CHANGELOG_LINES[59].startsWith("v1.14.16"),"crash relay kept");
    // Owner screenshot rows: 6 short chips overflow -> one line
    check(Arrays.equals(Logic.chipRowPlan(6,380,316,8),new int[]{6}),"resolution 6 one line");
    check(Arrays.equals(Logic.chipRowPlan(6,360,316,8),new int[]{6}),"framerate 6 one line");
    check(Arrays.equals(Logic.chipRowPlan(5,300,316,4),new int[]{5}),"natural fit one line");
    check(Arrays.equals(Logic.chipRowPlan(2,400,316,16),new int[]{1,1}),"long pair wraps balanced");
    // Longer rows: balanced, never orphan 1
    int[] p=Logic.chipRowPlan(9,900,316,19);
    check(p.length==3&&p[0]==3&&p[1]==3&&p[2]==3,"platform balanced 3+3+3");
    int[] q=Logic.chipRowPlan(7,700,316,12);
    check(q[q.length-1]>1,"no orphan last line");
    int[] r=Logic.chipRowPlan(10,1000,316,12);
    check(r[r.length-1]>1,"no orphan 10");
    check(Logic.chipRowPlan(0,0,316,0).length==0,"empty plan");
    // Grid orphan fix
    check(Logic.balancedGridCols(9,4)==3,"grid 9 -> 3 cols");
    check(Logic.balancedGridCols(5,4)==3,"grid 5 -> 3 cols");
    check(Logic.balancedGridCols(6,4)==3,"grid 6 -> 3 cols");
    check(Logic.balancedGridCols(8,4)==4,"grid 8 -> 4 cols");
    check(Logic.balancedGridCols(4,4)==4,"grid 4 -> 4 cols");
    check(Logic.balancedGridCols(7,4)==4,"grid 7 -> 4 cols");
    // FlowLayout uses the plan, equal cells, cached for layout
    check(ui.contains("Logic.chipRowPlan"),"flow uses chipRowPlan");
    check(ui.contains("lastPlan"),"flow caches plan");
    check(ui.contains("MeasureSpec.EXACTLY"),"flow equal cells");
    check(ui.contains("CHIP_FIT_GAP_DP"),"flow fit gap");
    // flowOf: slim padding + auto-fit text, label never cut
    check(sc.contains("CHIP_FIT_H_PADDING_DP"),"flow slim padding");
    check(sc.contains("CHIP_FIT_MIN_TEXT_SP"),"flow auto-fit floor");
    check(sc.contains("balancedGridCols"),"chipGrid balanced");
    // Settings rows still present with all six options
    check(sc.contains("{0, 2160, 1440, 1080, 720, 480}"),"resolution options kept");
    check(sc.contains("{0, 60, 30, 24, 15, 12}"),"framerate options kept");
    // Held: published feed untouched (released v1.14.18)
    check(upd.contains("\"versionName\": \"1.14.43\""),"update.json released v1.14.43, held untouched");
    System.out.println("Ui11417Test: "+n+" checks passed");
  }
}
