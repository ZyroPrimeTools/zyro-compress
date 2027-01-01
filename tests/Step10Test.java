package com.zyro.compress;
import java.nio.file.*;
public class Step10Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static void size(int[] s,int w,int h,String m){
    check(s[0]==w&&s[1]==h,m+" got "+s[0]+"x"+s[1]);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    // Preset matrix, exact stated aligned pixels
    size(Logic.resizePresetSize(3840,2160,1440),2560,1440,"4k1440");
    size(Logic.resizePresetSize(3840,2160,1080),1920,1080,"4k1080");
    size(Logic.resizePresetSize(3840,2160,720),1280,720,"4k720");
    size(Logic.resizePresetSize(3840,2160,480),852,480,"4k480 aligned");
    size(Logic.resizePresetSize(3840,2160,360),640,360,"4k360");
    size(Logic.resizePresetSize(3840,2160,2160),0,0,"4k2160 not smaller");
    size(Logic.resizePresetSize(1920,1080,720),1280,720,"1080to720");
    size(Logic.resizePresetSize(1920,1080,480),852,480,"1080to480");
    size(Logic.resizePresetSize(1920,1080,1080),0,0,"same preset hidden");
    size(Logic.resizePresetSize(1080,2400,720),720,1600,"portrait720");
    size(Logic.resizePresetSize(1080,2400,480),480,1066,"portrait480");
    size(Logic.resizePresetSize(1080,2400,360),360,800,"portrait360");
    // Odd source
    size(Logic.resizePresetSize(1919,1079,1080),0,0,"odd1080 hidden");
    size(Logic.resizePresetSize(1919,1079,720),1280,720,"odd720");
    size(Logic.resizePresetSize(720,480,360),540,360,"small360");
    size(Logic.resizePresetSize(854,480,480),0,0,"equal short hidden");
    // Rotated display truth: coded 1920x1080 rot90 = 1080x1920
    size(Logic.resizePresetSize(1080,1920,720),720,1280,"rotated720");
    // Percent matrix
    size(Logic.resizePercentPlanSize(1920,1080,75),1440,810,"pct75");
    size(Logic.resizePercentPlanSize(1920,1080,50),960,540,"pct50");
    size(Logic.resizePercentPlanSize(1920,1080,25),480,270,"pct25");
    size(Logic.resizePercentPlanSize(1919,1079,75),1438,808,"odd75");
    size(Logic.resizePercentPlanSize(1919,1079,50),958,538,"odd50");
    size(Logic.resizePercentPlanSize(1080,2400,25),270,600,"portrait25");
    check(Logic.resizePercentPlanSize(0,0,50)[0]==0,"unknown percent");
    // Every preset/percent output even + aligned + smaller
    int[][] srcs={{3840,2160},{1920,1080},{1080,2400},{1919,1079},{720,480}};
    for(int[] src:srcs){
      for(int h:Logic.resizePresetHeights()){
        int[] s=Logic.resizePresetSize(src[0],src[1],h);
        if(s[0]>0)check(s[0]%2==0&&s[1]%2==0
          &&s[0]<=src[0]&&s[1]<=src[1],"even preset "+src[0]);
      }
      for(int pct:new int[]{75,50,25}){
        int[] s=Logic.resizePercentPlanSize(src[0],src[1],pct);
        check(s[0]%2==0&&s[1]%2==0&&s[0]<src[0]&&s[1]<src[1],
          "even percent "+src[0]+" "+pct);
      }
    }
    // Custom fit/crop/pad
    size(Logic.resizeCustomPlanSize(1920,1080,1000,1000,
      Logic.RESIZE_CROP),1000,1000,"custom crop exact");
    size(Logic.resizeCustomPlanSize(1920,1080,1000,1000,
      Logic.RESIZE_PAD),1000,1000,"custom pad exact");
    size(Logic.resizeCustomPlanSize(1920,1080,1000,1000,
      Logic.RESIZE_FIT),1000,562,"custom fit shrinks canvas");
    size(Logic.resizeCustomPlanSize(1920,1080,4000,2000,
      Logic.RESIZE_CROP),1920,1080,"custom no upscale clamp");
    check(Logic.resizeCustomNote(1920,1080,4000,2000,1920,1080)
      .contains("No upscale"),"no upscale note");
    check(Logic.resizePlanError(1920,1080,1920,1080,60000)!=null,
      "near original blocked");
    check(Logic.resizePlanError(720,480,1280,720,60000)!=null,
      "larger custom error");
    check(Logic.resizePlanError(1920,1080,1280,720,60000)==null,
      "normal plan ok");
    check(Logic.resizePlanError(0,0,640,360,60000)!=null,
      "unknown dims error");
    check(Logic.resizePlanError(1920,1080,16,16,60000)!=null,
      "too small error");
    // Aspect lock maths
    check(Logic.resizeLockedSide(1920,1080,960,true)==540,"lock w->h");
    check(Logic.resizeLockedSide(1920,1080,540,false)==960,"lock h->w");
    check(Logic.resizeLockedSide(1080,1920,540,true)==960,"lock portrait");
    check(!Logic.resizeAspectChanged(1920,1080,1280,720),"same aspect");
    check(Logic.resizeAspectChanged(1920,1080,992,992),"changed aspect");
    check(Logic.resizeModeLine(Logic.RESIZE_CROP,1920,1080,1000,1000)
      .contains("edges are cut"),"crop line");
    check(Logic.resizeModeLine(Logic.RESIZE_PAD,1920,1080,1000,1000)
      .contains("bars"),"pad line");
    // Preview geometry
    float[] pad=Logic.resizePreviewRect(1920,1080,1000,1000,
      Logic.RESIZE_PAD);
    check(Math.abs(pad[3]-0.5625f)<0.01&&pad[1]>0.2f,"pad rect");
    float[] crop=Logic.resizePreviewRect(1920,1080,1000,1000,
      Logic.RESIZE_CROP);
    check(crop[2]>1.7f&&crop[0]<-0.3f,"crop rect covers");
    float[] fit=Logic.resizePreviewRect(1920,1080,1000,562,
      Logic.RESIZE_FIT);
    check(fit[2]>0.98f&&fit[3]>0.98f,"fit rect full");
    // Bitrate scaled by pixel count
    int full=Logic.resizeScaledBitrate(1920,1080,1920,1080,
      8128000,128000,30,false);
    int half=Logic.resizeScaledBitrate(1920,1080,1280,720,
      8128000,128000,30,false);
    check(half<full&&half>3000000&&half<4000000,"scaled bitrate "+half);
    int quarter=Logic.resizeScaledBitrate(1920,1080,640,360,
      8128000,128000,30,false);
    check(quarter<half,"bitrate monotonic");
    check(Logic.resizeScaledBitrate(1920,1080,1280,720,0,0,30,false)>0,
      "unknown source bitrate fallback");
    long est=Logic.resizeEstimateBytes(half,128000,60000,true);
    check(est>25000000&&est<32000000,"estimate "+est);
    check(Logic.resizeEstimateBytes(0,0,60000,true)==-1,"estimate unknown");
    // Measured exact verify
    check(Logic.resizeMeasuredExact(1280,720,1280,720),"measured exact");
    check(!Logic.resizeMeasuredExact(1280,720,1278,720),"measured mismatch");
    check(Logic.resizeVerifyError(1280,720,1280,720)==null,"verify ok");
    check(Logic.resizeVerifyError(1280,720,1278,720)
      .contains("not saved"),"verify mismatch honest");
    check(Logic.resizeVerifyError(1280,720,0,0)
      .contains("could not be measured"),"verify unmeasured");
    check(Logic.resizeResultNote(1080,1920,720,1280,
      Logic.RESIZE_FIT,90).contains("display size"),"rotated note");
    // Wiring guards
    String engine=read("app/src/main/java/com/zyro/compress/VideoResizeEngine.java");
    check(engine.contains("implements ToolEngine"),"engine ToolEngine");
    check(engine.contains("\"resize\""),"engine id");
    check(engine.contains("exactDimensions = true"),"exact spec");
    check(engine.contains("resizeScaledBitrate"),"pixel bitrate");
    check(engine.contains("expectedOutputBytes"),"free space estimate");
    String eng=read("app/src/main/java/com/zyro/compress/Engine.java");
    check(eng.contains("LAYOUT_SCALE_TO_FIT_WITH_CROP"),"presentation crop");
    check(eng.contains("RESIZE_CROP"),"presentation mode");
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    check(main.contains("resizeVerifyError"),"measured verify gate");
    check(main.contains("s_exactDims"),"queue persists exact");
    check(main.contains("spec.exactDimensions\n                                ? new int[]")
      ||main.contains("spec.exactDimensions"),"fallback exact");
    String screens=read("app/src/main/java/com/zyro/compress/Screens.java");
    check(screens.contains("resizeSizeCard"),"visual cards");
    check(screens.contains("Frame preview, output"),"live preview");
    check(screens.contains("Aspect locked, tap to unlock"),"lock default");
    check(screens.contains("When shape changes"),"fit crop pad row");
    check(screens.contains("retainedResizeScrollY"),"retained scroll");
    check(screens.contains("IMAGE_RESIZE")&&read("app/src/main/java/com/zyro/compress/ImageScreen.java").contains("resizeCard"),"image resize preserved");
    check(screens.contains("Resize to \""),"exact button label");
    // Held version, feed untouched
    String gradle=read("app/build.gradle");
    check(gradle.contains("versionCode 165")&&gradle.contains("1.14.85"),"held version");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(mf.contains("versionCode=\"165\"")&&mf.contains("1.14.85"),"manifest held");
    check(read("update.json").contains("\"versionName\": \"1.14.85\""),"feed v1.14.85");
    check(Logic.CHANGELOG_LINES[28].startsWith("v1.14.57:"),"changelog top");
    System.out.println("Step10Test: "+n+" passed");
  }
}
