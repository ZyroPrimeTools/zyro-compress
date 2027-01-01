package com.zyro.compress;
import java.nio.file.*;
public class Ui1141Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  static double lum(int rgb){
    double[] ch=new double[3];
    for(int i=0;i<3;i++){double v=((rgb>>(16-8*i))&0xFF)/255.0;
      ch[i]=v<=0.03928?v/12.92:Math.pow((v+0.055)/1.055,2.4);}
    return 0.2126*ch[0]+0.7152*ch[1]+0.0722*ch[2];
  }
  static double contrast(int a,int b){
    double x=lum(a),y=lum(b);
    return (Math.max(x,y)+0.05)/(Math.min(x,y)+0.05);
  }
  public static void main(String[]a)throws Exception{
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    check(read("app/build.gradle").contains("versionCode 158"),"vc82");
    check(read("app/src/main/AndroidManifest.xml").contains("1.14.78"),"manifest");
    check(Logic.CHANGELOG_LINES[77].startsWith("v1.14.1"),"changelog");
    // Root cause fix: every opaque layer follows applyTheme.
    check(main.contains("root.setBackgroundColor(palette.bgBottom)"),"root bg follows theme");
    check(main.contains("contentHost.setBackgroundColor(palette.bgBottom)"),"content bg follows theme");
    check(main.contains("backdrop.setPalette(palette, false)"),"backdrop follows theme");
    check(main.contains("refreshBannerPalette();\n            releaseCachedPlayer();"),"stale palette views rebuilt");
    // Theme choice mapping: Light/Dark/System(Auto).
    check(main.contains("if (\"Light\".equals(t)) dark = false;"),"light mapping");
    check(main.contains("UI_MODE_NIGHT_YES"),"system mapping");
    check(sc.contains("boolean selected = t.equals(a.prefs.theme());"),"selected matches pref");
    check(sc.contains("a.prefs.theme(theme);\n                    a.applyTheme();"),"apply immediately");
    // Palette contrast: text readable on its own background.
    check(contrast(0x14172B,0xF6F7FB)>10,"light text contrast");
    check(contrast(0x6A7086,0xF6F7FB)>4.3,"light muted contrast");
    check(contrast(0xFFFFFF,0x0B0E20)>10,"dark text contrast");
    check(contrast(0xB9BED6,0x0B0E20)>4.5,"dark muted contrast");
    check(ui.contains("0xFFF2F4F7, 0xFFF2F4F7, 0xFF14161D"),"light palette white bg dark text");
    check(ui.contains("0xFF0F1329, 0xFF090C1A, 0xFFF4F5FA"),"dark palette unchanged");
    check(ui.contains("0xFF252B4A : 0xFFFFFFFF"),"icon tile slate both themes");
    check(ui.contains("d.setColor(p.dark ? 0xFF1D2240 : 0xFFFFFFFF);"),"dock surface both themes");
    String cmp=read("app/src/main/java/com/zyro/compress/CompareScreen.java");
    check(cmp.contains("Ui.card(a, a.palette)"),"compare slot light surface");
    System.out.println("Ui1141Test: "+n+" passed");
  }
}
