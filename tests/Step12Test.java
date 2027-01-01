package com.zyro.compress;
import java.nio.file.*;
public class Step12Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    // Cut validation: clear messages, never silent clamp
    check(Logic.audioCutError(0,60000,60000)==null,"whole ok");
    check(Logic.audioCutError(5000,5000,60000)!=null,"end=start rejected");
    check(Logic.audioCutError(5000,4000,60000).contains("after Start"),"inverted msg");
    check(Logic.audioCutError(-1,5000,60000)!=null,"negative start");
    check(Logic.audioCutError(60000,61000,60000)!=null,"start at end");
    check(Logic.audioCutError(0,61000,60000).contains("1:00"),"end beyond named");
    check(Logic.audioCutError(0,100,60000).contains("too short"),"tiny 100ms rejected");
    check(Logic.audioCutError(0,200,60000)==null,"200ms accepted");
    check(Logic.audioCutError(0,150,150)==null,"sub-second file whole");
    check(Logic.audioCutError(0,1000,0)!=null,"no duration");
    // Multi cuts
    check(Logic.audioCutsError(new long[][]{{0,1000},{2000,3000}},60000)==null,"two cuts ok");
    check(Logic.audioCutsError(new long[0][],60000)!=null,"empty cuts");
    long[][] many=new long[21][2];
    for(int i=0;i<21;i++){many[i][0]=i*1000L;many[i][1]=i*1000L+500;}
    check(Logic.audioCutsError(many,60000).contains("20"),"21 cuts rejected");
    check(Logic.audioCutsError(new long[][]{{0,1000},{5000,5100}},60000)
      .contains("Cut 2"),"bad cut named");
    check(Logic.audioCutsTotalMs(new long[][]{{0,1000},{2000,4500}})==3500,"total ms");
    check(Logic.audioCutsTotalMs(null)==0,"total null");
    // Drag clamp keeps minimum
    long[] c1=Logic.audioCutClamp(59000,59500,60000);
    check(c1[1]-c1[0]>=200&&c1[1]<=60000,"clamp end min");
    long[] c2=Logic.audioCutClamp(-500,999999,60000);
    check(c2[0]==0&&c2[1]==60000,"clamp whole");
    // Copy gate: AAC only, fade forces exact (engine wiring below)
    check(Logic.audioCutCopyPossible("audio/mp4a-latm"),"copy aac");
    check(!Logic.audioCutCopyPossible("audio/mpeg"),"no copy mp3 vbr");
    check(!Logic.audioCutCopyPossible("audio/flac"),"no copy flac");
    check(!Logic.audioCutCopyPossible("audio/opus"),"no copy opus");
    check(!Logic.audioCutCopyPossible("audio/raw"),"no copy wav");
    check(!Logic.audioCutCopyPossible(null),"no copy null");
    // Frame maths
    check(Logic.audioFrameSamples("audio/mp4a-latm")==1024,"aac frame samples");
    check(Logic.audioFrameSamples("audio/mpeg")==1152,"mp3 frame samples");
    check(Logic.audioFrameSamples("audio/flac")==0,"flac frame unknown");
    check(Logic.audioFrameMs("audio/mp4a-latm",44100)==23,"aac frame 23ms");
    check(Logic.audioFrameMs("audio/mpeg",44100)==26,"mp3 frame 26ms");
    check(Logic.audioFrameMs("audio/mp4a-latm",0)==-1,"frame rate unknown");
    // Honesty notes
    check(Logic.audioCutCopyNote(10000,9977).contains("0:09"),"real start shown");
    check(Logic.audioCutCopyNote(10000,-1).contains("fraction earlier"),"unknown real start honest");
    check(Logic.audioCutExactNote("audio/mpeg",25).contains("variable"),"vbr note");
    check(Logic.audioCutExactNote("audio/mpeg",25).contains("25 ms fade"),"fade note");
    check(!Logic.audioCutLongNote(3L*3600000).isEmpty(),"long note");
    check(Logic.audioCutLongNote(60000).isEmpty(),"short no long note");
    // Waveform buckets scale, bounded
    check(Logic.audioCutBuckets(60000)==360,"buckets floor");
    check(Logic.audioCutBuckets(3600000)==7200,"buckets cap 1h");
    check(Logic.audioCutBuckets(600000)==1200,"buckets 2 per sec");
    check(Logic.audioCutBuckets(0)==360,"buckets unknown");
    // Edge fade gain curve
    check(Logic.edgeFadeGain(0,48000,1200)<0.01f,"fade first near 0");
    float mid=Logic.edgeFadeGain(600,48000,1200);
    check(mid>0.4f&&mid<0.6f,"fade mid about half "+mid);
    check(Logic.edgeFadeGain(5000,48000,1200)==1f,"fade middle full");
    check(Logic.edgeFadeGain(47999,48000,1200)<0.01f,"fade last near 0");
    check(Logic.edgeFadeGain(100,48000,0)==1f,"fade off identity");
    check(Logic.edgeFadeGain(0,100,1000)<0.05f,"fade longer than clip clamped");
    check(Logic.edgeFadeFrames(25,48000)==1200,"fade frames 25ms");
    check(Logic.edgeFadeFrames(0,48000)==0,"fade frames off");
    check(Logic.clampEdgeFadeMs(20)==10,"fade snap down");
    check(Logic.clampEdgeFadeMs(999)==50,"fade cap 50");
    check(Logic.clampEdgeFadeMs(-5)==0,"fade negative off");
    // applyEdgeFade in place, stereo
    short[] pcm=new short[4800*2];
    java.util.Arrays.fill(pcm,(short)10000);
    Logic.applyEdgeFade(pcm,2,0,4800,1200);
    check(pcm[0]<100,"pcm first faded "+pcm[0]);
    check(pcm[2400*2]==10000,"pcm middle untouched");
    check(pcm[pcm.length-1]<100,"pcm last faded");
    short[] pcm2=new short[200];
    java.util.Arrays.fill(pcm2,(short)8000);
    Logic.applyEdgeFade(pcm2,1,0,200,0);
    check(pcm2[0]==8000&&pcm2[199]==8000,"pcm fade off untouched");
    // Length box maths + typed decimals
    check(Logic.cutEndFromLength(10000,5000,60000)==15000,"length end");
    check(Logic.cutEndFromLength(58000,5000,60000)==60000,"length clamped");
    check(Logic.parseTimeInput("1:02.5")==62500,"typed decimal");
    check(Logic.parseTimeInput("abc")==-1,"typed invalid");
    // Zoom window reuse bounds
    long[] win=Logic.cutZoomWindow(7200000,3600000,6);
    check(win[1]-win[0]==10000&&win[0]>=0&&win[1]<=7200000,"zoom 10s window");
    check(Logic.maxCutZoomLevel(7200000)==6,"zoom levels long");
    // Wiring guards
    String engine=read("app/src/main/java/com/zyro/compress/AudioCutEngine.java");
    check(engine.contains("implements ToolEngine"),"engine contract");
    check(engine.contains("probeRealStartMs"),"real start probe");
    check(engine.contains("SEEK_TO_PREVIOUS_SYNC"),"previous sync seek");
    check(engine.contains("copyFellBack"),"copy fallback honest");
    String extract=read("app/src/main/java/com/zyro/compress/AudioExtractEngine.java");
    check(extract.contains("EdgeFadeWriter"),"fade writer");
    check(extract.contains("edgeFadeMs <= 0"),"fade forces encode");
    check(extract.contains("realStartUs"),"copy real start recorded");
    String screens=read("app/src/main/java/com/zyro/compress/Screens.java");
    check(screens.contains("openAudioCutter"),"cutter screen");
    check(screens.contains("AudioWaveView"),"waveform view");
    check(screens.contains("retainedAudioCut"),"retained state");
    check(screens.contains("Set as ringtone"),"result ringtone");
    check(screens.contains("Fade this cut"),"result fade");
    check(screens.contains("Save \"+state.cuts.size()+\" cuts")
      ||screens.contains("\"Save \" + state.cuts.size() + \" cuts\""),"multi save label");
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    check(main.contains("s_cutMode")&&main.contains("s_edgeFade"),"queue persistence");
    check(main.contains("new AudioCutEngine(this)"),"queue routing");
    String spec=read("app/src/main/java/com/zyro/compress/Engine.java");
    check(spec.contains("cutMode")&&spec.contains("edgeFadeMs"),"jobspec fields");
    // Held version + published feed untouched
    String manifest=read("app/src/main/AndroidManifest.xml");
    check(manifest.contains("android:versionName=\"1.14.85\""),"held version");
    check(manifest.contains("android:versionCode=\"165\""),"held code");
    String feed=read("update.json");
    check(feed.contains("1.14.84"),"feed v1.14.84 published");
    check(Logic.CHANGELOG_LINES[26].startsWith("v1.14.59:"),"changelog top");
    check(Logic.CHANGELOG_LINES[26].endsWith("Developer Zayed Ali."),"changelog credit");
    System.out.println("Step12Test PASS ("+n+" checks)");
  }
}
