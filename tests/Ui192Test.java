package com.zyro.compress;
public final class Ui192Test {
 static int passed=0;
 static void check(boolean c,String n){if(!c)throw new AssertionError("FAIL: "+n);passed++;}
 static String read(String p)throws Exception{return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(p)),java.nio.charset.StandardCharsets.UTF_8);}
 public static void main(String[] a)throws Exception{
  String s=read("app/src/main/java/com/zyro/compress/Screens.java");
  String m=read("app/src/main/java/com/zyro/compress/MainActivity.java");
  String u=read("app/src/main/java/com/zyro/compress/Ui.java");
  check(Logic.screenMotionMs(false,false)==0,"soft screen settle");
  check(Logic.NAV_TRAVEL_DP==0&&Logic.BACK_TRAVEL_DP==0,"soft travel");
  check(Logic.PRESS_SCALE_SMALL==0.97f,"no press scale");
  check(!m.contains("LAYER_TYPE_HARDWARE")&&!u.contains("LAYER_TYPE_HARDWARE"),"no hardware layers");
  check(s.contains("Logic.neverBiggerPlan"),"estimate clamped plan");
  check(s.contains("if (alreadyUnder) estimate = info.sizeBytes;"),"already under estimate original");
  check(!s.contains("Device-aware encoder tuning"),"smart falto lines removed");
  Logic.SmartBest b=Logic.smartBest(240,240,25,2200000,128000,134000,"hevc",true);
  check(b.reason.length()<60,"smart reason short: "+b.reason);
  check(read("app/build.gradle").contains("versionCode 158"),"vc65");
  System.out.println("Ui192Test: "+passed+" passed");
 }
}
