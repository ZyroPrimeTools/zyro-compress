package com.zyro.compress;
import java.nio.file.*;
public class Ui11440Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String ap=read("app/src/main/java/com/zyro/compress/AudioPlayer.java");
    String art=read("app/src/main/java/com/zyro/compress/Artwork.java");
    String gv=read("app/src/main/java/com/zyro/compress/GalleryViewer.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String ma=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    String upd=read("update.json");
    check(gradle.contains("versionCode 156")&&gradle.contains("1.14.76"),"gradle version");
    check(mf.contains("versionCode=\"156\"")&&mf.contains("1.14.76"),"manifest version");
    check(Logic.CHANGELOG_LINES[36].startsWith("v1.14.40"),"changelog first");
    check(Logic.CHANGELOG_LINES[37].startsWith("v1.14.39"),"previous kept");
    check(Logic.CHANGELOG_LINES[33].contains("Zayed Ali"),"credit");
    check(upd.contains("\"versionName\": \"1.14.75\""),"feed untouched held");
    // bottom black strip root fix
    check(ui.contains("FLAG_LAYOUT_NO_LIMITS"),"dialog no limits");
    check(ui.contains("window.setNavigationBarColor(bgColor)"),"dialog nav bg colour");
    check(ui.contains("getDecorView().setBackgroundColor(bgColor)"),"decor bg");
    check(ma.contains("setNavigationBarColor(palette.bgBottom)"),"main nav palette");
    check(!ma.contains("setNavigationBarColor(Color.TRANSPARENT)"),"main nav never transparent-black");
    check(!ma.contains("? Color.TRANSPARENT : palette.bgBottom"),"theme nav palette");
    // sliders Samsung blue thick everywhere
    check(ui.contains("trackFill.setColor(SELECTION_BLUE)"),"track blue fill");
    check(ui.contains("thumb.setColor(SELECTION_BLUE)"),"thumb blue");
    check(ui.contains("int trackH = dp(c, 6)"),"track thick 6dp");
    check(ui.contains("thumb.setSize(dp(c, 20), dp(c, 20))"),"thumb 20dp");
    check(!ui.contains("bar.setProgressTintList(ColorStateList.valueOf(ACCENT))"),"no coral slider");
    check(gv.contains("Ui.styleSeekBar(seekBar, Ui.DARK)"),"viewer seek styled");
    String fade=read("app/src/main/java/com/zyro/compress/FadeScreen.java");
    check(fade.contains("Screens.sliderRange(a, 0f,"),"fade sliders styled step18");
    check(!sc.contains("getProgressDrawable().setColorFilter"),"no coral colour filter");
    check(!ap.contains("seekBar.setThumbTintList"),"player seek shared style only");
    // speaker icon clean blue
    check(ui.contains("fpoly(canvas,0xFF2F7CF6,3.5f,9.8f"),"speaker blue body");
    check(!ui.contains("arcPath(11.5f,5.8f,23f,18.2f,-55,110),0xFFEC4899"),"no pink arc");
    // light circles bordered, alignment
    check(ap.contains("btn.setBackground(Ui.cardSurface(a, p, 999))"),"circle bordered");
    check(ap.contains("pill.setBackground(Ui.cardSurface(a, p, 999))"),"menu pill bordered");
    check(ap.contains("pill.setPadding(0, 0, 0, 0)"),"menu same size as back");
    check(ap.contains("bar.setBackground(Ui.cardSurface(a, p, 999))"),"queue bar bordered");
    check(ap.contains("Ui.dp(a, 48)));"),"second row equal height");
    check(!ap.contains("Ui.solid(a, p.chip, 999)"),"no washed chip circles left");
    // artwork calmer
    check(art.contains("lp.setColor(0x14FFFFFF)"),"letter faint");
    check(art.contains("p.setColor(0x08FFFFFF)"),"diagonals faint");
    check(art.contains("lp.setTextSize(s * 0.62f)"),"letter smaller");
    check(art.contains("\"v2|\""),"artwork cache bumped");
    // clean name/meta logic
    check("AADAT Addiction official".equals(
      Logic.cleanDisplayText("  AADAT  Addiction   official ")),"double space cleaned");
    check("".equals(Logic.cleanDisplayText(null)),"null safe");
    check("Audio \u00B7 3:32 \u00B7 3.4 MB \u00B7 30 Nov 2026".equals(
      Logic.cleanTrackMeta("Audio \u00B7 3:32 \u00B7 3.4 MB \u00B7 Audio \u00B7 30 Nov 2026")),"meta dedupe");
    check("Song Name".equals(Logic.trackDisplayTitle(" Song  Name ","file.mp3")),"title cleaned");
    check("file name.mp3".equals(Logic.trackDisplayTitle("<unknown>","file  name.mp3")),"filename cleaned");
    check("Artist \u00B7 Audio \u00B7 3:32".equals(
      Logic.trackDisplayMeta(" Artist ","Audio \u00B7 3:32 \u00B7 Artist")),"artist dedupe");
    check(ap.contains("Logic.cleanTrackMeta(track.meta)"),"player meta cleaned");
    check(ap.contains("Logic.cleanDisplayText("),"player name cleaned");
    System.out.println("Ui11440Test: "+n+" checks passed");
  }
}
