package com.zyro.compress;
import java.nio.file.*;
public class Step13Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  static boolean near(double a,double b,double e){return Math.abs(a-b)<=e;}
  public static void main(String[]a)throws Exception{
    long[] d={60000,30000,45000};
    // Total length maths: clean / gap / crossfade
    check(Logic.audioMergeTotalMs(d,Logic.AUDIO_JOIN_GAP,0)==135000,"clean total");
    check(Logic.audioMergeTotalMs(d,Logic.AUDIO_JOIN_GAP,2000)==139000,"gap total +2 joins");
    check(Logic.audioMergeTotalMs(d,Logic.AUDIO_JOIN_CROSSFADE,2000)==131000,"fade total -2 joins");
    check(Logic.audioMergeTotalMs(new long[]{60000,0},0,0)==-1,"unknown duration unknown total");
    check(Logic.audioMergeTotalMs(null,0,0)==-1,"null total");
    check(Logic.audioMergeTotalMs(new long[0],0,0)==-1,"empty total");
    // Crossfade clamp: half of each side
    check(Logic.audioCrossfadeMs(10000,60000,30000)==10000,"fade fits");
    check(Logic.audioCrossfadeMs(10000,8000,60000)==4000,"fade capped half short prev");
    check(Logic.audioCrossfadeMs(10000,60000,3000)==1500,"fade capped half short next");
    check(Logic.audioCrossfadeMs(0,60000,60000)==0,"fade none");
    check(Logic.audioCrossfadeMs(2000,0,60000)==0,"fade unknown side");
    // Middle track fade-in + fade-out never overlap itself
    long[] shortMid={60000,4000,60000};
    check(Logic.audioMergeTotalMs(shortMid,Logic.AUDIO_JOIN_CROSSFADE,10000)
      ==124000-2000-2000,"short middle total");
    // Join points
    long[] jp=Logic.audioMergeJoinPointsMs(d,Logic.AUDIO_JOIN_GAP,1000);
    check(jp.length==2&&jp[0]==60000&&jp[1]==91000,"gap join points");
    long[] jf=Logic.audioMergeJoinPointsMs(d,Logic.AUDIO_JOIN_CROSSFADE,2000);
    check(jf[0]==58000&&jf[1]==86000,"fade join points");
    check(Logic.audioMergeJoinPointsMs(new long[]{60000},0,0).length==0,"one track no joins");
    check(Logic.audioMergeJoinPointsMs(new long[]{60000,0},0,0).length==0,"unknown no joins");
    // Join choices clamp to the offered steps, 0..10s
    check(Logic.clampAudioJoinMs(0)==0,"join 0");
    check(Logic.clampAudioJoinMs(700)==500,"join snap down");
    check(Logic.clampAudioJoinMs(99999)==10000,"join cap 10s");
    check(Logic.clampAudioJoinMs(-5)==0,"join negative");
    check(Logic.audioJoinMsLabel(0).equals("None"),"label none");
    check(Logic.audioJoinMsLabel(500).equals("0.5s"),"label half");
    check(Logic.audioJoinMsLabel(2000).equals("2s"),"label 2s");
    // Equal-power gains: squared sum 1, midpoint 0.707
    float[] g0=Logic.crossfadeGains(0);
    check(near(g0[0],1,0.001)&&near(g0[1],0,0.001),"fade start gains");
    float[] gm=Logic.crossfadeGains(0.5);
    check(near(gm[0],0.7071,0.001)&&near(gm[1],0.7071,0.001),"fade mid 0.707");
    float[] g1=Logic.crossfadeGains(1);
    check(near(g1[0],0,0.001)&&near(g1[1],1,0.001),"fade end gains");
    for(double t=0;t<=1.001;t+=0.1){
      float[] g=Logic.crossfadeGains(t);
      check(near(g[0]*g[0]+g[1]*g[1],1,0.001),"equal power at "+t);
    }
    check(near(Logic.crossfadeGains(-1)[0],1,0.001),"fade clamp low");
    check(near(Logic.crossfadeGains(2)[1],1,0.001),"fade clamp high");
    // Loudness: median target, capped, peak-safe
    check(near(Logic.loudnessTargetRms(new double[]{0.1,0.2,0.4}),0.2,1e-9),"median rms");
    check(near(Logic.loudnessTargetRms(new double[]{0.1,0.3}),0.2,1e-9),"median even");
    check(Logic.loudnessTargetRms(new double[]{0,0})==0,"silent target 0");
    check(Logic.loudnessTargetRms(null)==0,"null target");
    check(near(Logic.loudnessGain(0.1,0.5,0.2),1.782,0.01),"peak ceiling caps gain");
    check(near(Logic.loudnessGain(0.05,0.2,0.1),2.0,0.01),"rms gain x2");
    check(Logic.loudnessGain(0.001,0.01,0.2)<=3.99f,"gain cap +12dB");
    check(Logic.loudnessGain(0.5,0.9,0.01)>=0.25f,"gain floor -12dB");
    check(Logic.loudnessGain(0,0,0.2)==1f,"silent track unity");
    check(Logic.loudnessGain(0.1,0.5,0)==1f,"no target unity");
    // Gain never clips: peak * gain <= 0.891
    check(0.99*Logic.loudnessGain(0.01,0.99,0.5)<=0.892,"no clipping");
    check(Logic.gainDbLabel(1f).equals("0 dB"),"db unity");
    check(Logic.gainDbLabel(2f).contains("+6.0"),"db +6");
    check(Logic.gainDbLabel(0.5f).contains("-6.0"),"db -6");
    // Common rate/channels: highest rate, stereo wins
    check(Logic.audioMergeRate(0,new int[]{44100,48000,22050})==48000,"rate highest");
    check(Logic.audioMergeRate(0,new int[]{96000,44100})==48000,"rate aac ceiling");
    check(Logic.audioMergeRate(44100,new int[]{48000})==44100,"rate chosen");
    check(Logic.audioMergeRate(0,new int[]{0,0})==44100,"rate fallback");
    check(Logic.audioMergeChannels(0,new int[]{1,2})==2,"mono+stereo stereo");
    check(Logic.audioMergeChannels(0,new int[]{1,1})==1,"all mono mono");
    check(Logic.audioMergeChannels(1,new int[]{2,2})==1,"chosen mono");
    check(Logic.audioMergeChannels(2,new int[]{1,1})==2,"chosen stereo");
    check(Logic.audioMergeChannels(0,new int[]{6,1})==2,"surround to stereo");
    // Track count edges: 30+ fine, broken handled by probe
    check(Logic.audioMergeError(1)!=null,"one track rejected");
    check(Logic.audioMergeError(2)==null,"two ok");
    check(Logic.audioMergeError(35)==null,"35 tracks ok");
    check(Logic.audioMergeError(101)!=null,"101 rejected named");
    // Estimate from total length
    check(Logic.audioEstimateBytes(192,135000,1f)>0,"estimate positive");
    // Wiring: own engine, screen, queue routing, persistence
    String engine=read("app/src/main/java/com/zyro/compress/AudioMergeEngine.java");
    check(engine.contains("class AudioMergeEngine"),"engine class");
    check(engine.contains("implements ToolEngine"),"toolengine contract");
    check(engine.contains("crossfadeGains"),"equal power mixer");
    check(engine.contains("measureLoudness"),"loudness measure pass");
    check(engine.contains("renderJoinPreview"),"join preview render");
    check(engine.contains("could not be read"),"broken track named");
    check(engine.contains("produced no sound"),"zero-frame track named fail");
    check(engine.contains("anySurround"),"surround stated");
    check(engine.contains("ring"),"streaming holdback");
    String screen=read("app/src/main/java/com/zyro/compress/AudioMergeScreen.java");
    check(screen.contains("Audio Merger"),"screen title");
    check(screen.contains("Match loudness"),"loudness toggle");
    check(screen.contains("Preview join"),"join preview ui");
    check(screen.contains("MiniWaveView"),"mini waveform");
    check(screen.contains("Merge audio"),"merge cta");
    check(screen.contains("Music/ZyroCompress"),"save folder named");
    String screens=read("app/src/main/java/com/zyro/compress/Screens.java");
    check(screens.contains("AudioMergeScreen.show"),"routed to screen");
    check(!screens.contains("mergeAudioAsync"),"old queue bypass gone");
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    check(main.contains("spec.audioMerge"),"queue routing");
    check(main.contains("s_mergeInputs"),"merge inputs persist");
    check(main.contains("s_audioJoinMs"),"join persists");
    check(main.contains("s_audioLoudness"),"loudness persists");
    String nt=read("app/src/main/java/com/zyro/compress/NewTools.java");
    check(!nt.contains("mergeAudioAsync"),"dead merge removed");
    check(nt.contains("decodeAudioRangeToPcm"),"range decode for preview");
    check(screens.contains("First track"),"result AB first track label");
    check(nt.contains("ENCODING_PCM_24BIT_PACKED"),"24-bit pcm handled");
    // Held version + published feed untouched
    String manifest=read("app/src/main/AndroidManifest.xml");
    check(manifest.contains("android:versionName=\"1.14.83\""),"held version");
    check(manifest.contains("android:versionCode=\"163\""),"held code");
    check(read("update.json").contains("1.14.83"),"feed v1.14.83 published");
    check(Logic.CHANGELOG_LINES[12].startsWith("v1.14.71:"),"changelog top");
    check(Logic.CHANGELOG_LINES[12].endsWith("Developer Zayed Ali."),"changelog credit");
    System.out.println("Step13Test PASS ("+n+" checks)");
  }
}
