package com.zyro.compress;
import java.nio.file.*;
public class Step07Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    // Canvas choice
    int[][] mixed={{1920,1080},{1080,1920},{1280,720}};
    int[] auto=Logic.mergeCanvasSize(mixed,Logic.MERGE_CANVAS_AUTO);
    check(auto[0]==1920&&auto[1]==1080,"auto largest area first wins tie");
    int[] first=Logic.mergeCanvasSize(
      new int[][]{{1080,1920},{1920,1080}},Logic.MERGE_CANVAS_FIRST);
    check(first[0]==1080&&first[1]==1920,"first clip canvas portrait");
    check(Logic.mergeCanvasSize(mixed,Logic.MERGE_CANVAS_WIDE)[0]==1920,"wide");
    check(Logic.mergeCanvasSize(mixed,Logic.MERGE_CANVAS_TALL)[1]==1920,"tall");
    check(Logic.mergeCanvasSize(mixed,Logic.MERGE_CANVAS_SQUARE)[0]==1080,"square");
    check(Logic.mergeCanvasSize(mixed,Logic.MERGE_CANVAS_HD)[1]==720,"hd");
    int[] capped=Logic.mergeCanvasSize(
      new int[][]{{7680,4320}},Logic.MERGE_CANVAS_AUTO);
    check(capped[0]==3840&&capped[1]==2160,"cap 3840");
    int[] odd=Logic.mergeCanvasSize(
      new int[][]{{1919,1079}},Logic.MERGE_CANVAS_AUTO);
    check(odd[0]%2==0&&odd[1]%2==0,"even dims");
    check(Logic.mergeCanvasSize(null,0)[0]==1920,"null canvas fallback");
    // Fit whole, never crop
    int[] fitP=Logic.mergeFitSize(1080,1920,1920,1080);
    check(fitP[1]==1080&&fitP[0]==608,"portrait in landscape fit height");
    int[] fitL=Logic.mergeFitSize(1920,1080,1080,1920);
    check(fitL[0]==1080&&fitL[1]==608,"landscape in portrait fit width");
    int[] fitSame=Logic.mergeFitSize(1920,1080,1920,1080);
    check(fitSame[0]==1920&&fitSame[1]==1080,"exact fit");
    float[] blur=Logic.mergeBlurScale(1080,1920,1920,1080);
    check(blur[1]==1f&&blur[0]>0.31f&&blur[0]<0.32f,"blur scale portrait");
    float[] blurSame=Logic.mergeBlurScale(1920,1080,1920,1080);
    check(blurSame[0]==1f&&blurSame[1]==1f,"blur same no fill");
    // fps / sample rate / silence
    check(Logic.mergeTargetFps(new int[]{24,30,60})==60,"fps max");
    check(Logic.mergeTargetFps(new int[]{120,30})==60,"fps cap 60");
    check(Logic.mergeTargetFps(new int[]{0,0})==30,"fps unknown 30");
    check(Logic.mergeTargetFps(null)==30,"fps null");
    check(Logic.mergeTargetSampleRate(new boolean[]{false,true})==48000,"rate 48k");
    check(Logic.mergeTargetSampleRate(new boolean[]{false,false})==0,"rate none");
    check(Logic.mergeSilenceNeeded(new boolean[]{true,false,true}),"silence mixed");
    check(!Logic.mergeSilenceNeeded(new boolean[]{true,true}),"silence none needed");
    check(!Logic.mergeSilenceNeeded(new boolean[]{false,false}),"silence all mute");
    // Totals, joins, estimate
    long[] durs={10_000,20_000,30_000};
    check(Logic.mergeTotalMs(durs)==60_000,"total");
    long[] joins=Logic.mergeJoinPointsMs(durs);
    check(joins.length==2&&joins[0]==10_000&&joins[1]==30_000,"join points");
    check(Logic.mergeJoinPointsMs(new long[]{5000}).length==0,"one clip no join");
    int br=Logic.mergeVideoBitrate(60_000_000,60_000,1920,1080,30);
    check(br==8_000_000,"bitrate keeps clip average");
    check(Logic.mergeVideoBitrate(0,0,1920,1080,30)>0,"bitrate fallback");
    check(Logic.mergeEstimateBytes(8_000_000,160_000,60_000)==61_200_000,"estimate");
    check(Logic.mergeEstimateBytes(0,0,60_000)==-1,"estimate unknown honest");
    // Fast join gate: identical only
    String[] vm={"video/avc","video/avc","video/avc"};
    int[][] dims={{1920,1080},{1920,1080},{1920,1080}};
    int[] fps={30,30,30}; int[] rot={0,0,0};
    boolean[] hdr={false,false,false};
    boolean[] aud={true,true,true};
    String[] am={"audio/mp4a-latm","audio/mp4a-latm","audio/mp4a-latm"};
    int[] rate={48000,48000,48000}; int[] chan={2,2,2};
    check(Logic.mergeFastJoinBlocker(vm,dims,fps,rot,hdr,aud,am,rate,chan,true)==null,
      "identical fast join");
    check(Logic.mergeFastJoinBlocker(vm,dims,fps,rot,hdr,aud,am,rate,chan,false)
      .contains("codec settings"),"csd differs blocks");
    String[] vm2={"video/avc","video/hevc","video/avc"};
    check(Logic.mergeFastJoinBlocker(vm2,dims,fps,rot,hdr,aud,am,rate,chan,true)
      .contains("codecs"),"codec mismatch named");
    int[][] dims2={{1920,1080},{1080,1920},{1920,1080}};
    check(Logic.mergeFastJoinBlocker(vm,dims2,fps,rot,hdr,aud,am,rate,chan,true)
      .contains("sizes"),"size mismatch named");
    check(Logic.mergeFastJoinBlocker(vm,dims,new int[]{30,24,30},rot,hdr,aud,am,rate,chan,true)
      .contains("frame rates"),"fps mismatch named");
    check(Logic.mergeFastJoinBlocker(vm,dims,new int[]{30,0,30},rot,hdr,aud,am,rate,chan,true)
      .contains("frame rates"),"unknown fps blocks fast");
    check(Logic.mergeFastJoinBlocker(vm,dims,fps,new int[]{0,90,0},hdr,aud,am,rate,chan,true)
      .contains("rotation"),"rotation mismatch");
    check(Logic.mergeFastJoinBlocker(vm,dims,fps,rot,
      new boolean[]{true,false,false},aud,am,rate,chan,true)
      .contains("HDR"),"hdr mix blocks");
    check(Logic.mergeFastJoinBlocker(vm,dims,fps,rot,hdr,
      new boolean[]{true,false,true},am,rate,chan,true)
      .contains("no audio"),"missing audio blocks");
    check(Logic.mergeFastJoinBlocker(vm,dims,fps,rot,hdr,aud,am,
      new int[]{48000,44100,48000},chan,true)
      .contains("audio formats"),"rate mismatch");
    check(Logic.mergeFastJoinBlocker(vm,dims,fps,rot,hdr,
      new boolean[]{false,false,false},am,rate,chan,true)==null,
      "all silent identical fast");
    // Clip validation named
    check(Logic.mergeClipError(2,false,false,0).startsWith("Clip 3"),"unreadable named");
    check(Logic.mergeClipError(0,true,false,5000).contains("no video"),"no video named");
    check(Logic.mergeClipError(1,true,true,0).contains("no length"),"zero named");
    check(Logic.mergeClipError(0,true,true,5000)==null,"good clip");
    // Order move logic used by drag/arrows
    check(Logic.reorderedIndex(0,0,2)==2,"reorder first to last");
    check(Logic.reorderedIndex(2,2,0)==0,"reorder last to first");
    // Wiring
    String engine=read("app/src/main/java/com/zyro/compress/VideoMergeEngine.java");
    String screen=read("app/src/main/java/com/zyro/compress/VideoMergeScreen.java");
    String screens=read("app/src/main/java/com/zyro/compress/Screens.java");
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String spec=read("app/src/main/java/com/zyro/compress/Engine.java");
    check(engine.contains("implements ToolEngine"),"own engine contract");
    check(engine.contains("return \"videoMerger\""),"tool id");
    check(engine.contains("probeAll"),"probe all");
    check(engine.contains("setTransmuxVideo(true)"),"fast transmux");
    check(engine.contains("CONVERSION_PROCESS_TRANSMUXED"),"fast proved from result");
    check(engine.contains("writeSilentWav"),"real silence");
    check(engine.contains("GaussianBlurWithFrameOverlaid"),"blurred fill");
    check(engine.contains("LAYOUT_SCALE_TO_FIT)"),"bars fit");
    check(!engine.contains("LAYOUT_SCALE_TO_FIT_WITH_CROP\")\n                        .build()"),
      "no silent crop default");
    check(engine.contains("FrameDropEffect"),"fps normalize");
    check(engine.contains("HDR_MODE_KEEP_HDR"),"hdr keep all-hdr");
    check(engine.contains("HDR_MODE_TONE_MAP_HDR_TO_SDR"),"hdr tone map mix");
    check(screen.contains("Drag clip"),"drag handle");
    check(screen.contains("Move clip"),"arrows kept");
    check(screen.contains("Preview join"),"join preview");
    check(screen.contains("Output size"),"output choice");
    check(screen.contains("Blurred fill")&&screen.contains("\"Bars\""),"fit choice");
    check(screen.contains("estimate)"),"estimate labelled");
    check(screen.contains("Add videos"),"add clips");
    check(screen.contains("Remove clip"),"remove clip");
    check(screen.contains("retained"),"retained state");
    check(screen.contains("executeJob"),"job queue");
    check(screen.contains("Screens.result"),"result screen");
    check(screen.contains("Not enough free space"),"free space check");
    check(screens.contains("VideoMergeScreen.show"),"video route split");
    check(screens.contains("Audio Merger"),"audio merger untouched");
    check(main.contains("spec.mergeInputs"),"queue merge branch");
    check(spec.contains("mergeInputs"),"jobspec merge fields");
    check(!screen.contains("Use the arrows to change the order"),"old guide gone");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(gradle.contains("versionCode 159")&&gradle.contains("1.14.79"),"held version");
    check(mf.contains("versionCode=\"159\"")&&mf.contains("1.14.79"),"manifest held");
    check(Logic.CHANGELOG_LINES[25].startsWith("v1.14.54:"),"changelog head");
    check(Logic.CHANGELOG_LINES[25].contains("Developer Zayed Ali"),"credit");
    check(read("update.json").contains("1.14.78"),"feed untouched");
    System.out.println("Step07Test PASS "+n+" checks");
  }
}
