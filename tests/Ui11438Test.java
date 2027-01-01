package com.zyro.compress;
import java.nio.file.*;
public class Ui11438Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  static int count(String s,String sub){int c=0,i=0;while((i=s.indexOf(sub,i))>=0){c++;i+=sub.length();}return c;}
  public static void main(String[]a)throws Exception{
    String ap=read("app/src/main/java/com/zyro/compress/AudioPlayer.java");
    String gv=read("app/src/main/java/com/zyro/compress/GalleryViewer.java");
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    String upd=read("update.json");
    check(gradle.contains("versionCode 157")&&gradle.contains("1.14.77"),"gradle version");
    check(mf.contains("versionCode=\"157\"")&&mf.contains("1.14.77"),"manifest version");
    check(Logic.CHANGELOG_LINES[39].startsWith("v1.14.38"),"changelog first");
    check(Logic.CHANGELOG_LINES[40].startsWith("v1.14.37"),"artwork kept");
    check(Logic.CHANGELOG_LINES[39].contains("Zayed Ali"),"credit");
    check(upd.contains("\"versionName\": \"1.14.77\""),"feed untouched held");
    // fit maths: owner S23 Plus ~411x891dp, cover + reserve fits
    int art=Logic.playerArtworkDp(411,891,1f);
    check(art<=320&&art>=260,"s23 art sane "+art);
    check(art+Logic.PLAYER_CHROME_RESERVE_DP<=891,"s23 whole player fits "+art);
    check(Logic.playerArtworkDp(411,891,1.3f)<art,"big font smaller art");
    check(Logic.playerArtworkDp(360,640,1f)>=150,"short screen floor");
    check(Logic.playerArtworkDp(800,1200,1f)==320,"tablet capped");
    check(Logic.playerArtworkDp(0,0,0f)>=150,"zero safe");
    check(Logic.playerArtworkDp(411,891,9f)>=150,"font clamp");
    // one full-screen window at a time
    check(ap.contains("GalleryViewer.closeAttached()"),"audio closes viewer");
    check(gv.contains("AudioPlayer.closeAttached()"),"viewer closes audio");
    check(ap.contains("static void closeAttached()"),"audio closeAttached");
    check(gv.contains("static void closeAttached()"),"viewer closeAttached");
    check(ap.contains("attached = this;"),"audio attached set");
    check(ap.contains("if (attached == this) attached = null;"),"audio attached cleared");
    // opaque alpha-free window everywhere fullscreen
    check(ui.contains("fullScreenDialogWindow"),"helper exists");
    check(ui.contains("PixelFormat.OPAQUE"),"opaque format");
    check(ui.contains("attrs.dimAmount = 0f"),"no dim");
    check(ui.contains("FLAG_DIM_BEHIND"),"dim flag cleared");
    check(ui.contains("attrs.windowAnimations = 0"),"no window animation");
    check(ap.contains("Ui.fullScreenDialogWindow(dialog.getWindow()"),"player opaque window");
    check(gv.contains("Ui.fullScreenDialogWindow(dialog.getWindow()"),"viewer opaque window");
    check(count(ui,"fullScreenDialogWindow(")>=2,"tool fullscreen opaque window");
    check(!ap.contains("getAttributes().windowAnimations"),"no unset attrs player");
    check(!gv.contains("getAttributes().windowAnimations"),"no unset attrs viewer");
    check(!ui.contains("getAttributes().windowAnimations"),"no unset attrs ui");
    // pinned bottom + scroll middle + two-line name
    check(ap.contains("middleScroll"),"middle scroll");
    check(ap.contains("setFillViewport(true)"),"fill viewport");
    check(ap.contains("rootCol.addView(buildQueuePeek())"),"queue pinned");
    check(ap.contains("rootCol.addView(buildActionBar())"),"share open pinned");
    check(ap.contains("nameText.setMinLines(2)"),"name two lines reserved");
    check(ap.contains("nameText.setMaxLines(2)"),"name max two lines");
    check(ap.contains("Logic.playerArtworkDp("),"art sized by budget");
    check(!ap.contains("- Ui.dp(a, 96)"),"no fixed cover size");
    // queue panel opaque + insets (no black strip / cut rows)
    check(ap.contains("0xFF1D2240")&&ap.contains("0xFFFFFFFF"),"queue opaque");
    check(!ap.contains("0xF21D2240"),"queue not translucent");
    check(ap.contains("queuePanel.setPadding("),"queue insets padding");
    // artwork kept everywhere (held v1.14.37)
    check(count(ap,"Artwork.forFile(")>=4,"player artwork kept");
    System.out.println("Ui11438Test: "+n+" checks passed");
  }
}
