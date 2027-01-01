package com.zyro.compress;
import java.nio.file.*;
public class Step17Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  static float[] sine(int rate,int ch,double freq,double amp,double sec){
    int frames=(int)(rate*sec); float[] out=new float[frames*ch];
    for(int i=0;i<frames;i++){double v=amp*Math.sin(2*Math.PI*freq*i/rate);
      for(int c=0;c<ch;c++)out[i*ch+c]=(float)v;}
    return out;}
  public static void main(String[]a)throws Exception{
    // Gain maths: percent <-> dB
    check(Math.abs(Logic.percentToDb(100))<0.001,"100% 0dB");
    check(Math.abs(Logic.percentToDb(200)-6.0206)<0.01,"200% +6dB");
    check(Math.abs(Logic.percentToDb(50)+6.0206)<0.01,"50% -6dB");
    check(Math.abs(Logic.percentToDb(10)+20)<0.01,"10% -20dB");
    check(Math.abs(Logic.dbToLinear(6.0206)-2)<0.01,"dB to linear");
    check(Logic.clampVolumePercent(5)==10&&Logic.clampVolumePercent(500)==200,"manual clamp");
    check(Logic.dbLabel(3.52).equals("+3.5 dB"),"db label");
    check(Logic.lufsLabel(-14.04).equals("-14.0 LUFS"),"lufs label");
    check(Logic.lufsLabel(Double.NEGATIVE_INFINITY).equals("silent"),"silent label");
    // Normalize targets plain
    check(Logic.normalizeTargetsLufs().length==3,"three targets");
    check(Logic.normalizeTargetLabel(-14).contains("Streaming"),"streaming label");
    check(Logic.normalizeTargetLabel(-23).contains("Broadcast"),"broadcast label");
    // K-weighting coefficients at 48k match published table
    double[][] c=Logic.kWeightingCoeffs(48000);
    check(Math.abs(c[0][0]-1.53512485958697)<1e-4,"shelf b0 "+c[0][0]);
    check(Math.abs(c[0][1]+2.69169618940638)<1e-4,"shelf b1 "+c[0][1]);
    check(Math.abs(c[0][2]-1.19839281085285)<1e-4,"shelf b2 "+c[0][2]);
    check(Math.abs(c[0][3]+1.69065929318241)<1e-4,"shelf a1 "+c[0][3]);
    check(Math.abs(c[0][4]-0.73248077421585)<1e-4,"shelf a2 "+c[0][4]);
    check(Math.abs(c[1][3]+1.99004745483398)<1e-4,"rlb a1 "+c[1][3]);
    check(Math.abs(c[1][4]-0.99007225036621)<1e-4,"rlb a2 "+c[1][4]);
    check(Logic.loudnessChannelWeight(0)==1.0&&Logic.loudnessChannelWeight(2)==1.0,"front weights");
    check(Logic.loudnessChannelWeight(3)==1.41,"surround weight");
    check(Logic.loudnessChannelWeight(5)==0,"lfe excluded");
    // BS.1770 sanity vectors
    Logic.LoudnessMeter mono=new Logic.LoudnessMeter(48000,1);
    float[] s=sine(48000,1,997,1.0,2); mono.accept(s,s.length);
    check(Math.abs(mono.integratedLufs()+3.01)<0.15,"mono 0dBFS sine -3.01 LUFS got "+mono.integratedLufs());
    check(Math.abs(mono.peakDb())<0.05,"peak 0dB");
    Logic.LoudnessMeter stereo=new Logic.LoudnessMeter(48000,2);
    float[] s2=sine(48000,2,997,Math.pow(10,-23.0/20),2);
    stereo.accept(s2,s2.length/2);
    check(Math.abs(stereo.integratedLufs()+23)<0.15,"stereo -23dBFS -23 LUFS got "+stereo.integratedLufs());
    // 44.1k coefficients derived, same reading
    Logic.LoudnessMeter m44=new Logic.LoudnessMeter(44100,2);
    float[] s44=sine(44100,2,997,Math.pow(10,-23.0/20),2);
    m44.accept(s44,s44.length/2);
    check(Math.abs(m44.integratedLufs()+23)<0.2,"44.1k -23 LUFS got "+m44.integratedLufs());
    // Chunked feeding equals whole
    Logic.LoudnessMeter chunked=new Logic.LoudnessMeter(48000,2);
    for(int off=0;off<s2.length/2;off+=1000){
      int cnt=Math.min(1000,s2.length/2-off);
      float[] part=new float[cnt*2];
      System.arraycopy(s2,off*2,part,0,cnt*2);
      chunked.accept(part,cnt);}
    check(Math.abs(chunked.integratedLufs()-stereo.integratedLufs())<0.01,"chunked equals whole");
    // Silence: -inf, silent, no fake number
    Logic.LoudnessMeter sil=new Logic.LoudnessMeter(48000,2);
    sil.accept(new float[48000*2],48000);
    check(Double.isInfinite(sil.integratedLufs()),"silence -inf");
    check(sil.silent(),"silent flag");
    check(Logic.gatedLufs(new double[0])==Double.NEGATIVE_INFINITY,"empty gated -inf");
    // Gating: loud half + silent half stays near loud level
    Logic.LoudnessMeter gated=new Logic.LoudnessMeter(48000,2);
    float[] loud=sine(48000,2,997,Math.pow(10,-14.0/20),2);
    gated.accept(loud,loud.length/2);
    gated.accept(new float[48000*2*2],48000*2);
    check(Math.abs(gated.integratedLufs()+14)<0.6,"gating ignores silence got "+gated.integratedLufs());
    // Relative gate drops quiet passage 30 LU under
    double[] blocks=new double[20];
    for(int i=0;i<10;i++)blocks[i]=Math.pow(10,(-14+0.691)/10);
    for(int i=10;i<20;i++)blocks[i]=Math.pow(10,(-44+0.691)/10);
    check(Math.abs(Logic.gatedLufs(blocks)+14)<0.3,"relative gate got "+Logic.gatedLufs(blocks));
    // Already clipped detection
    Logic.LoudnessMeter clip=new Logic.LoudnessMeter(48000,1);
    float[] sq=new float[48000];
    for(int i=0;i<sq.length;i++)sq[i]=(i/100)%2==0?1f:-1f;
    clip.accept(sq,sq.length);
    check(clip.alreadyClipped(),"clipped detected");
    check(!mono.alreadyClipped()||mono.clippedSamples()<480,"sine not flagged clipped share");
    // Normalize gain: limiter full, no-limiter ceiling cap
    check(Math.abs(Logic.normalizeGainDb(-21.4,-3.2,-14,true)-7.4)<0.01,"normalize limiter gain");
    check(Math.abs(Logic.normalizeGainDb(-21.4,-3.2,-14,false)-2.2)<0.01,"normalize ceiling cap");
    check(Logic.normalizePeakLimited(-21.4,-3.2,-14),"peak limited true");
    check(!Logic.normalizePeakLimited(-21.4,-12,-14),"peak limited false");
    check(Logic.normalizeGainDb(-60,-50,-14,true)==Logic.VOLUME_MAX_BOOST_DB,"boost cap 24");
    check(Logic.normalizeGainDb(Double.NEGATIVE_INFINITY,-90,-14,true)==0,"silent gain zero");
    check(Math.abs(Logic.predictedPeakDb(-3.2,7.4,true)+1)<0.001,"predicted limited -1");
    check(Math.abs(Logic.predictedPeakDb(-3.2,7.4,false)-4.2)<0.01,"predicted clipping");
    // Plan errors
    check(Logic.volumePlanError(60000,Logic.VOLUME_MODE_GAIN,100,-14,Double.NaN)!=null,"100% no-op blocked");
    check(Logic.volumePlanError(60000,Logic.VOLUME_MODE_GAIN,150,-14,-20)==null,"150% ok");
    check(Logic.volumePlanError(60000,Logic.VOLUME_MODE_NORMALIZE,100,-14,Double.NEGATIVE_INFINITY)!=null,"silent normalize blocked");
    check(Logic.volumePlanError(60000,Logic.VOLUME_MODE_GAIN,150,-14,Double.NEGATIVE_INFINITY)!=null,"silent gain blocked");
    check(Logic.volumePlanError(0,Logic.VOLUME_MODE_GAIN,150,-14,-20)!=null,"unreadable blocked");
    // Output names distinct
    check(Logic.volumeOutputName("song.mp3",Logic.VOLUME_MODE_GAIN,150,-14).equals("song_volume_150pct.m4a"),"name gain");
    check(Logic.volumeOutputName("my song.flac",Logic.VOLUME_MODE_NORMALIZE,100,-14).equals("my_song_normalized_14lufs.m4a"),"name normalize");
    // Limiter: 200% full-scale sine stays under ceiling, length exact
    Logic.Limiter lim=new Logic.Limiter(48000,2,Logic.VOLUME_CEILING_DB);
    float[] in=sine(48000,2,997,1.0,1);
    float[] out=lim.process(in,in.length/2,2.0);
    float[] tail=lim.flush();
    check(out.length/2+tail.length/2==48000,"limiter length preserved");
    double peak=0; for(float v:out)peak=Math.max(peak,Math.abs(v));
    for(float v:tail)peak=Math.max(peak,Math.abs(v));
    double ceil=Logic.dbToLinear(Logic.VOLUME_CEILING_DB);
    check(peak<=ceil+0.001,"limiter ceiling held peak="+peak);
    check(peak>ceil*0.9,"limiter still loud peak="+peak);
    // Quiet signal under knee passes unchanged (after delay)
    Logic.Limiter lim2=new Logic.Limiter(48000,1,Logic.VOLUME_CEILING_DB);
    float[] quiet=sine(48000,1,997,0.1,0.5);
    float[] qout=lim2.process(quiet,quiet.length,1.0);
    float[] qtail=lim2.flush();
    check(qout.length+qtail.length==quiet.length,"quiet length");
    double maxDiff=0;
    for(int i=0;i<qout.length;i++)maxDiff=Math.max(maxDiff,Math.abs(qout[i]-quiet[i]));
    for(int i=0;i<qtail.length;i++)maxDiff=Math.max(maxDiff,Math.abs(qtail[i]-quiet[qout.length+i]));
    check(maxDiff<0.001,"quiet unchanged diff="+maxDiff);
    // Soft knee never reaches full scale
    check(lim.softClip(10)<=ceil&&lim.softClip(-10)>=-ceil,"soft clip bounded");
    check(Math.abs(lim.softClip(0.5)-0.5)<1e-9,"below knee identity");
    // Registry
    ToolRegistry.ToolDef def=ToolRegistry.byId("volume");
    check(def!=null&&def.name.equals("Volume"),"registry volume");
    check(def.accepts(ToolRegistry.AUDIO)&&!def.accepts(ToolRegistry.VIDEO),"registry audio only");
    // Wiring
    String engine=read("app/src/main/java/com/zyro/compress/LoudnessEngine.java");
    check(engine.contains("implements ToolEngine"),"engine contract");
    check(engine.contains("LoudnessMeter"),"bs1770 meter used");
    check(engine.contains("Logic.Limiter"),"limiter used");
    check(engine.contains("makeSample"),"ab sample real");
    check(engine.contains("writeM4aTags"),"tags carried");
    check(engine.contains("already clipped"),"clipped named");
    String screen=read("app/src/main/java/com/zyro/compress/VolumeScreen.java");
    check(screen.contains("Normalize to"),"normalize button");
    check(screen.contains("Limiter"),"limiter row");
    check(screen.contains("Listen check"),"ab card");
    check(screen.contains("PlaybackGuard"),"ab focus guard");
    check(screen.contains("hasFreeSpace"),"free-space gate");
    check(screen.contains("floatingBarSurface"),"sticky bar");
    check(!screen.contains("0xFFFF")||screen.contains("Color.WHITE"),"no pink/orange literal");
    String screens=read("app/src/main/java/com/zyro/compress/Screens.java");
    check(screens.contains("VolumeScreen.show(a, info, seedStartMs)"),"seeded own screen");
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    check(main.contains("spec.audioVolume && !encoded"),"queue route");
    check(main.contains("s_audioVolume"),"persistence route");
    check(main.contains("s_volumeLimiter"),"persistence limiter");
    check(main.contains("s_volumeTargetLufs"),"persistence target");
    String eng=read("app/src/main/java/com/zyro/compress/Engine.java");
    check(eng.contains("audioVolume"),"spec field");
    // Held version + feed untouched
    String gradle=read("app/build.gradle");
    check(gradle.contains("versionCode 166")&&gradle.contains("1.14.86"),"held version");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(mf.contains("versionCode=\"166\"")&&mf.contains("1.14.86"),"manifest held");
    check(Logic.CHANGELOG_LINES[15].startsWith("v1.14.71:"),"changelog top");
    check(Logic.CHANGELOG_LINES[15].endsWith("Developer Zayed Ali."),"changelog credit");
    String feed=read("update.json");
    check(feed.contains("\"versionCode\": 165"),"feed v1.14.85 published");
    check(feed.contains("1.14.85"),"feed v1.14.85 v1.14.85");
    System.out.println("Step17Test PASS "+n+" checks");
  }
}
