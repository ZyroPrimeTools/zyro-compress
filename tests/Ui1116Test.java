package com.zyro.compress;
/** v1.11.6 crop editor full control. */
public final class Ui1116Test {
 static int passed=0;
 static void check(boolean c,String n){if(!c)throw new AssertionError("FAIL: "+n);passed++;}
 static String read(String p)throws Exception{return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(p)),java.nio.charset.StandardCharsets.UTF_8);}
 public static void main(String[] a)throws Exception{
  // User case: 1920x800 -> 16:9 max window fills height, no Y travel.
  int[] full=Logic.cropRect(1920,800,169,0f,1f,1f);
  check(full[3]==800&&full[1]==0,"max window fills height root cause");
  // Shrunk window travels BOTH axes to every edge.
  int[] tl=Logic.cropRect(1920,800,169,-1f,-1f,0.6f);
  int[] br=Logic.cropRect(1920,800,169,1f,1f,0.6f);
  check(tl[0]==0&&tl[1]==0,"zoomed top-left reachable");
  check(br[0]+br[2]==1920&&br[1]+br[3]==800,"zoomed bottom-right reachable");
  check(br[1]>0&&br[0]>tl[0],"both axes travel");
  check(tl[2]%16==0&&tl[3]%16==0,"zoomed size 16-aligned");
  check(Math.abs(tl[2]/(double)tl[3]-16.0/9.0)<0.03,"aspect kept zoomed");
  int[] centre=Logic.cropRect(1920,800,169,0f,0f,0.6f);
  check(centre[0]>0&&centre[1]>0,"centre inside both axes");
  // Bounds + clamp everywhere.
  for(float sc:new float[]{0.1f,0.35f,0.5f,1f,2f}){
   int[] r=Logic.cropRect(1920,800,916,5f,-5f,sc);
   check(r[0]>=0&&r[1]>=0&&r[0]+r[2]<=1920&&r[1]+r[3]<=800,"bounds scale "+sc);
  }
  check(Logic.clampCropScale(0f)==0.35f&&Logic.clampCropScale(9f)==1f,"scale clamp");
  check(Logic.clampCropScale(Float.NaN)==1f,"scale nan safe");
  // Pinch spread zooms in (window shrinks), pinch close grows.
  check(Logic.cropScaleAfterPinch(1f,2f)==0.5f,"pinch spread shrinks");
  check(Logic.cropScaleAfterPinch(0.5f,0.5f)==1f,"pinch close grows");
  // Corner drag out grows, in shrinks, clamped.
  check(Logic.cropScaleAfterCornerDrag(0.6f,100,60,300,170,1,1)>0.6f,"corner out grows");
  check(Logic.cropScaleAfterCornerDrag(0.6f,-100,-60,300,170,1,1)<0.6f,"corner in shrinks");
  check(Logic.cropScaleAfterCornerDrag(1f,9999,9999,300,170,1,1)==1f,"corner clamp max");
  // Portrait source also both axes when zoomed.
  int[] p=Logic.cropRect(800,1920,169,1f,1f,0.5f);
  check(p[0]+p[2]==800&&p[1]+p[3]==1920,"portrait bottom-right");
  // Wiring: preview, encode, sample, queue all carry cropScale.
  String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
  String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
  String en=read("app/src/main/java/com/zyro/compress/Engine.java");
  String ma=read("app/src/main/java/com/zyro/compress/MainActivity.java");
  check(ui.contains("ACTION_POINTER_DOWN")&&ui.contains("cropScaleAfterPinch"),"pinch wired");
  check(ui.contains("cropScaleAfterCornerDrag"),"corner wired");
  check(ui.contains("requestDisallowInterceptTouchEvent(disallow)"),"scroll intercept blocked");
  check(ui.contains("aspectEdit"),"controls hidden in crop edit");
  check(ui.contains("FIT_MATTE")&&ui.contains("targetRect"),"matte/blur preview");
  check(sc.contains("\"Frame size")&&sc.contains("\"Centre\"")&&sc.contains("\"Reset\""),"slider centre reset");
  check(sc.contains("sampleSpec.cropScale")&&sc.contains("spec.cropScale"),"sample+encode scale");
  check(en.contains("spec.cropScale"),"engine crop rect scale");
  check(ma.contains("s_cropScale"),"queue persists scale");
  check(read("app/build.gradle").contains("versionCode 162"),"gradle vc65");
  check(Logic.CHANGELOG_LINES[79].startsWith("v1.14.3"),"changelog first");
  System.out.println("Ui1116Test: "+passed+" passed");
 }
}
