package com.zyro.compress;
import java.nio.file.*;
public class Step06Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    // Range edge messages clear, never silent clamp for typed
    check(Logic.cutRangeError(0,60_000,60_000)==null,"whole ok");
    check(Logic.cutRangeError(10_000,20_000,60_000)==null,"normal ok");
    check(Logic.cutRangeError(20_000,10_000,60_000).contains("End must be after Start"),"end before start");
    check(Logic.cutRangeError(10_000,10_500,60_000).contains("shorter than 1 second"),"<1s");
    check(Logic.cutRangeError(0,500,500)==null,"short video whole ok");
    check(Logic.cutRangeError(-1,5000,60_000)!=null,"negative start");
    check(Logic.cutRangeError(59_000,61_000,60_000).contains("after the end"),"end past duration");
    check(Logic.cutRangeError(60_000,61_000,60_000)!=null,"start at end");
    check(Logic.cutRangeError(0,1000,0)!=null,"no duration");
    // Multi ranges: order kept, overlaps kept, cap, errors named
    long[][] multi={{30_000,40_000},{0,10_000},{5_000,15_000}};
    check(Logic.cutRangesError(multi,60_000)==null,"multi overlap ok order kept");
    check(Logic.cutRangesTotalMs(multi)==30_000,"multi total");
    check(Logic.cutRangesError(new long[0][],60_000)!=null,"empty ranges");
    check(Logic.cutRangesError(null,60_000)!=null,"null ranges");
    long[][] many=new long[21][];
    for(int i=0;i<21;i++)many[i]=new long[]{0,2000};
    check(Logic.cutRangesError(many,60_000).contains("at most 20"),"range cap");
    check(Logic.cutRangesError(new long[][]{{0,5000},{9000,8000}},60_000)
      .startsWith("Range 2:"),"range error named");
    // Split in two
    long[][] parts=Logic.splitCutRange(10_000,30_000,20_000,60_000);
    check(parts!=null&&parts[0][0]==10_000&&parts[0][1]==20_000
      &&parts[1][0]==20_000&&parts[1][1]==30_000,"split selection");
    check(Logic.splitCutRange(10_000,30_000,10_500,60_000)==null,"split too near start");
    check(Logic.splitCutRange(10_000,30_000,29_500,60_000)==null,"split too near end");
    long[][] whole=Logic.splitWholeVideo(30_000,60_000);
    check(whole!=null&&whole[0][1]==30_000&&whole[1][1]==60_000,"split whole");
    check(Logic.splitWholeVideo(0,60_000)==null,"split at 0 no");
    check(Logic.splitWholeVideo(60_000,60_000)==null,"split at end no");
    // Keyframe real start honesty
    long[] keys={0,10_000,20_000,45_000,60_000};
    check(Logic.realFastStartMs(0,keys)==0,"keyframe exact 0");
    check(Logic.realFastStartMs(10_000,keys)==10_000,"keyframe exact");
    check(Logic.realFastStartMs(12_500,keys)==10_000,"real start snaps back");
    check(Logic.realFastStartMs(44_999,keys)==20_000,"sparse real start");
    check(Logic.realFastStartMs(5000,new long[0])==-1,"unknown keyframes -1");
    check(Logic.realFastStartMs(5000,null)==-1,"null keyframes -1");
    check(Logic.nextKeyframeMs(12_500,keys)==20_000,"next keyframe");
    check(Logic.nextKeyframeMs(60_000,keys)==-1,"no next keyframe");
    check(Logic.sparseKeyframes(20_000,45_000),"sparse gap called");
    check(!Logic.sparseKeyframes(10_000,20_000),"10s gap not sparse");
    check(!Logic.sparseKeyframes(-1,45_000),"unknown not sparse claim");
    // Frame/second step
    check(Logic.frameStepMs(30)==33,"30fps frame");
    check(Logic.frameStepMs(60)==17,"60fps frame");
    check(Logic.frameStepMs(24)==42,"24fps frame");
    check(Logic.frameStepMs(0)==33,"unknown fps fallback");
    check(Logic.frameStepMs(1000)==33,"bad fps fallback");
    check(Logic.stepCutTimeMs(5000,1000,60_000)==6000,"step +1s");
    check(Logic.stepCutTimeMs(500,-1000,60_000)==0,"step clamp start");
    check(Logic.stepCutTimeMs(59_500,1000,60_000)==60_000,"step clamp end");
    check(Logic.cutEndFromLength(10_000,15_000,60_000)==25_000,"length to end");
    check(Logic.cutEndFromLength(50_000,15_000,60_000)==60_000,"length clamp duration");
    // Zoom window long video
    long[] fit=Logic.cutZoomWindow(7_200_000,3_600_000,0);
    check(fit[0]==0&&fit[1]==7_200_000,"zoom fit whole 2h");
    long[] z=Logic.cutZoomWindow(7_200_000,3_600_000,6);
    check(z[1]-z[0]==10_000&&z[0]<=3_600_000&&z[1]>=3_600_000,"zoom 10s window centre");
    long[] zEdge=Logic.cutZoomWindow(7_200_000,0,6);
    check(zEdge[0]==0&&zEdge[1]==10_000,"zoom clamp start edge");
    long[] zEnd=Logic.cutZoomWindow(7_200_000,7_200_000,6);
    check(zEnd[1]==7_200_000&&zEnd[0]==7_190_000,"zoom clamp end edge");
    check(Logic.maxCutZoomLevel(7_200_000)==6,"2h max zoom");
    check(Logic.maxCutZoomLevel(45_000)==6,"45s max zoom 10s window");
    check(Logic.maxCutZoomLevel(5_000)==0,"short no zoom");
    long[] frames=Logic.filmstripFrameTimes(z[0],z[1],8);
    check(frames.length==8&&frames[0]>z[0]&&frames[7]<z[1],"strip frames in window");
    check(Logic.filmstripFrameTimes(0,0,8).length==0,"strip empty window");
    // Estimate proportional, unknown honest
    check(Logic.cutEstimateBytes(100_000_000,100_000,25_000)==25_000_000,"estimate quarter");
    check(Logic.cutEstimateBytes(0,100_000,25_000)==-1,"estimate unknown size");
    check(Logic.cutEstimateBytes(1000,0,25_000)==-1,"estimate unknown duration");
    // Wiring
    String engine=read("app/src/main/java/com/zyro/compress/VideoCutEngine.java");
    String eng=read("app/src/main/java/com/zyro/compress/Engine.java");
    String screens=read("app/src/main/java/com/zyro/compress/Screens.java");
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    check(engine.contains("implements ToolEngine"),"own engine contract");
    check(engine.contains("\"videoCutter\""),"tool id");
    check(engine.contains("SEEK_TO_PREVIOUS_SYNC"),"keyframe probe real seek");
    check(engine.contains("probeKeyframes"),"keyframe probe");
    check(engine.contains("trimOptimization = true"),"exact trim optimization try");
    check(engine.contains("hdrKeep = info.hdr"),"hdr keep");
    check(engine.contains("optimizationNote"),"optimization honesty");
    check(eng.contains("experimentalSetTrimOptimizationEnabled"),"official Media3 API");
    check(eng.contains("lastOptimizationResult"),"optimization result captured");
    check(eng.contains("lastStreamCopyRealStartMs"),"real start measured");
    check(eng.contains("videoPastEnd")&&eng.contains("audioPastEnd"),"copy end both tracks");
    check(screens.contains("\"Fast copy\""),"fast mode label");
    check(screens.contains("\"Exact cut\""),"exact mode label");
    check(screens.contains("Checking the real keyframe start"),"real start UI");
    check(screens.contains("\"Split in two\""),"split UI");
    check(screens.contains("\"Add range\""),"multi range UI");
    check(screens.contains("cutZoomWindow"),"zoom strip wired");
    check(screens.contains("\"-1 frame\"")&&screens.contains("\"+1 frame\""),"frame step UI");
    check(screens.contains("timeField(a, \"Length\""),"length box");
    check(screens.contains("VideoCutEngine cutEngine"),"action uses own engine");
    check(screens.contains("specFor(info"),"spec from engine");
    check(screens.contains("clips saved"),"multi result note");
    check(screens.contains("_cut_part"),"part names unique honest");
    check(main.contains("Real start"),"result real start note");
    check(main.contains("optimizationNote"),"result optimization note");
    check(main.contains("attempt.trimOptimization = false"),"retry drops optimization");
    check(!screens.contains("\"Lossless copy (fast)\""),"old mode label gone");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(gradle.contains("versionCode 159")&&gradle.contains("1.14.79"),"held version");
    check(mf.contains("versionCode=\"159\"")&&mf.contains("1.14.79"),"manifest held");
    check(Logic.CHANGELOG_LINES[26].startsWith("v1.14.53:"),"changelog head");
    check(Logic.CHANGELOG_LINES[25].contains("Developer Zayed Ali"),"credit");
    check(read("update.json").contains("1.14.78"),"feed untouched");
    System.out.println("Step06Test PASS "+n+" checks");
  }
}
