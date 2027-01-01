package com.zyro.compress;
import java.nio.file.*;
public class Ui1127Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String s=read("app/src/main/java/com/zyro/compress/Screens.java");
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    check(ui.contains("0xFFF6F7FB"),"light bg F6F7FB");
    check(!ui.contains("0xFFF8F2E9")&&!ui.contains("0xFFFFFCF7")&&!fm.contains("0xFFF8F2E9"),"no beige cards");
    check(ui.contains("iconTileSurface")&&s.contains("Ui.iconTileSurface(a,a.palette,20)"),"tinted tiles");
    check(main.contains("Ui.softShadow(bar, palette, 8, 999)"),"dock outline shadow no strip");
    check(!main.contains("0xFFF3E9DC")&&!main.contains("0xFFE7DED2"),"dock no beige");
    check(ui.contains("8 filled teeth"),"proper filled gear");
    check(ui.contains("clean film frame + music note"),"clean hero icon");
    check(ui.contains("paint.setStrokeWidth(2.3f)"),"bolder icons");
    check(s.contains("l.setMaxLines(2)"),"label two-line full");
    check(fm.contains("createVideoOnly")&&fm.contains("kind == KIND_VIDEO && (item.audio || item.image)"),"video only picker");
    check(s.contains("openPickerVideo(a, \"Video Converter\""),"converter video only");
    check(fm.contains("videoOnly = kind == KIND_VIDEO"),"video picker typed");
    check(fm.contains("audioOnly"),"audio picker typed");
    check(Logic.CHIP_VISUAL_HEIGHT_DP==40&&Logic.CHIP_HEIGHT_DP==48,"compact chip 36 visual 48 touch");
    check(Logic.toggleTrackColor(true,false)==0xFF6C5CE7,"toggle accent not red");
    check(s.contains("tintSurface(a, a.palette, 0xFF1B7FD4, 999)"),"notification icon circle blue step28");
    check(Logic.screenMotionMs(false,false)==0&&Logic.screenMotionMs(true,false)==0&&Logic.screenMotionMs(false,true)==0,"smooth transition policy");
    check(Logic.pressScaleFor(72,104)==0.97f&&Logic.pressScaleFor(360,180)==1f,"tile press scale");
    check(s.contains("Ui.pressable(t)"),"tile press feedback");
    check(read("app/build.gradle").contains("versionCode 159"),"vc67");
    check(Logic.CHANGELOG_LINES[76].startsWith("v1.14.3"),"changelog");
    System.out.println("Ui1127Test: "+n+" passed");
  }
}
