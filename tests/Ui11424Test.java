package com.zyro.compress;
import java.nio.file.*;
import java.util.Arrays;
public class Ui11424Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    String upd=read("update.json");
    check(gradle.contains("versionCode 159")&&gradle.contains("1.14.79"),"gradle version");
    check(mf.contains("versionCode=\"159\"")&&mf.contains("1.14.79"),"manifest version");
    check(Logic.CHANGELOG_LINES[55].startsWith("v1.14.24"),"changelog first");
    check(Logic.CHANGELOG_LINES[55].contains("Samsung-style cards"),"changelog cards");
    check(Logic.CHANGELOG_LINES[56].startsWith("v1.14.23"),"menu kept");
    check(upd.contains("\"versionName\": \"1.14.78\""),"feed untouched held");
    // Samsung soft cards, heading inside, all four sections.
    check(sc.contains("settingsChipCard(MainActivity a, String title"),"card helper");
    check(sc.contains("Ui.card(a, a.palette)"),"soft card surface");
    check(sc.contains("settingsChipCard(a, \"Default codec\""),"codec card");
    check(sc.contains("settingsChipCard(a, \"Default resolution\""),"resolution card");
    check(sc.contains("settingsChipCard(a, \"Default framerate\""),"framerate card");
    check(sc.contains("settingsChipCard(a, \"Default audio bitrate\""),"bitrate card");
    check(!sc.contains("settingsHeading(a, \"Default resolution\")"),"no bare heading");
    // Equal pill fill: no natural-width left-hugging chips.
    check(!ui.contains("naturalFit"),"natural fit gone");
    check(ui.contains("every row fills the full width"),"equal fill rule");
    check(ui.contains("child.layout(x, y, x + cellW"),"equal cell layout");
    check(Logic.CHIP_VISUAL_HEIGHT_DP==40,"pill visual 40");
    check(Logic.CHIP_RADIUS_DP==20,"pill radius");
    check(Logic.CHIP_FIT_GAP_DP==5&&Logic.CHIP_FIT_H_PADDING_DP==2,"slim fit spacing");
    // One equal line for 6 and 5, balanced wrap, no orphan.
    check(Arrays.equals(Logic.chipRowPlan(6,380,300,8),new int[]{6}),"6 one line");
    check(Arrays.equals(Logic.chipRowPlan(5,300,300,4),new int[]{5}),"5 one line");
    int[] p=Logic.chipRowPlan(9,900,300,19);
    check(p.length>=2&&p[p.length-1]>1,"balanced no orphan");
    // chipGrid last row stretches, no empty spacer cell.
    check(sc.contains("int inRow = Math.min(cols, kids.size() - i)"),"grid last row fills");
    check(!sc.contains("cell = new View(a);"),"no empty grid cell");
    System.out.println("Ui11424Test "+n+" checks passed");
  }
}
