package com.zyro.compress;
import java.nio.file.*;
public class Step18Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  static boolean close(double a,double b){return Math.abs(a-b)<1e-9;}
  public static void main(String[]a)throws Exception{
    int[] curves={Logic.FADE_CURVE_LINEAR,
      Logic.FADE_CURVE_EXPONENTIAL,Logic.FADE_CURVE_SMOOTH};
    // Curve endpoints + clamp + monotonic + range
    for(int curve:curves){
      check(close(Logic.fadeCurveGain(curve,0),0),"curve 0 "+curve);
      check(close(Logic.fadeCurveGain(curve,1),1),"curve 1 "+curve);
      check(close(Logic.fadeCurveGain(curve,-1),0),"curve clamp low");
      check(close(Logic.fadeCurveGain(curve,2),1),"curve clamp high");
      double prev=-1;
      for(int i=0;i<=20;i++){
        double g=Logic.fadeCurveGain(curve,i/20.0);
        check(g>=prev&&g>=0&&g<=1,"monotonic "+curve+" "+i);
        prev=g;
      }
    }
    // Midpoints: linear .5, exponential .25, smooth .5
    check(close(Logic.fadeCurveGain(Logic.FADE_CURVE_LINEAR,.5),.5),"linear mid");
    check(close(Logic.fadeCurveGain(Logic.FADE_CURVE_EXPONENTIAL,.5),.25),"exp mid");
    check(close(Logic.fadeCurveGain(Logic.FADE_CURVE_SMOOTH,.5),.5),"smooth mid");
    // Smooth zero slope ends: quarter below linear, three-quarter above
    check(Logic.fadeCurveGain(Logic.FADE_CURVE_SMOOTH,.25)<.25,"smooth gentle start");
    check(Logic.fadeCurveGain(Logic.FADE_CURVE_SMOOTH,.75)>.75,"smooth gentle end");
    check(Logic.clampFadeCurve(99)==Logic.FADE_CURVE_SMOOTH,"curve clamp default smooth");
    check(Logic.fadeCurveLabel(Logic.FADE_CURVE_LINEAR).equals("Linear"),"linear label");
    check(Logic.fadeCurveLabel(Logic.FADE_CURVE_EXPONENTIAL).equals("Exponential"),"exp label");
    check(Logic.fadeCurveLabel(Logic.FADE_CURVE_SMOOTH).equals("Smooth"),"smooth label");
    check(Logic.clampFadeMs(-5)==0&&Logic.clampFadeMs(99999)==15000,"ms clamp 0-15s");
    check(Logic.FADE_DEFAULT_MS==3000,"default 3s preserved");
    // Effective: normal file unchanged
    long[] eff=Logic.effectiveFadeMs(3000,3000,60000);
    check(eff[0]==3000&&eff[1]==3000,"normal effective");
    check(!Logic.fadeWasClamped(3000,3000,60000),"normal not clamped");
    // Short file: 3+3 on 4s shrinks proportionally to 2+2, shown
    eff=Logic.effectiveFadeMs(3000,3000,4000);
    check(eff[0]==2000&&eff[1]==2000,"short proportional "+eff[0]+"/"+eff[1]);
    check(Logic.fadeWasClamped(3000,3000,4000),"short clamped flag");
    // Asymmetric: 6+2 on 4s -> 3+1
    eff=Logic.effectiveFadeMs(6000,2000,4000);
    check(eff[0]==3000&&eff[1]==1000,"asymmetric proportional");
    // Exact fit unchanged, one side zero, unknown duration safe
    eff=Logic.effectiveFadeMs(2000,2000,4000);
    check(eff[0]==2000&&eff[1]==2000,"exact fit");
    eff=Logic.effectiveFadeMs(15000,0,4000);
    check(eff[0]==4000&&eff[1]==0,"one side capped at file");
    eff=Logic.effectiveFadeMs(3000,3000,0);
    check(eff[0]==3000&&eff[1]==3000,"unknown duration safe");
    // Gain at frames: first near 0, middle 1, last near 0
    for(int curve:curves){
      double first=Logic.fadeGainAt(0,48000,4800,4800,curve);
      double mid=Logic.fadeGainAt(24000,48000,4800,4800,curve);
      double last=Logic.fadeGainAt(47999,48000,4800,4800,curve);
      check(first>0&&first<0.01,"first frame near silence "+curve+" "+first);
      check(close(mid,1),"middle full "+curve);
      check(last>0&&last<0.01,"last frame near silence "+curve+" "+last);
      // Fade-in last frame exactly full (no fade-out overlap)
      check(close(Logic.fadeGainAt(4799,48000,4800,0,curve),1),"fade-in completes");
      // No fades = unity everywhere
      check(close(Logic.fadeGainAt(0,48000,0,0,curve),1),"no fade unity");
    }
    // Meeting fades multiply, never above 1
    double meet=Logic.fadeGainAt(2000,4000,2000,2000,Logic.FADE_CURVE_SMOOTH);
    check(meet<=1&&meet>0.4,"meeting product "+meet);
    // Drawn (ms) matches heard shape at key points
    check(close(Logic.fadeGainAtMs(1500,60000,3000,3000,Logic.FADE_CURVE_LINEAR),.5),"drawn linear mid in");
    check(close(Logic.fadeGainAtMs(58500,60000,3000,3000,Logic.FADE_CURVE_LINEAR),.5),"drawn linear mid out");
    check(close(Logic.fadeGainAtMs(30000,60000,3000,3000,Logic.FADE_CURVE_SMOOTH),1),"drawn middle");
    // Plan errors
    check(Logic.fadePlanError(60000,3000,3000)==null,"valid plan");
    check(Logic.fadePlanError(60000,0,0)!=null,"both off blocked");
    check(Logic.fadePlanError(0,3000,3000)!=null,"unreadable blocked");
    check(Logic.fadePlanError(100,3000,3000)!=null,"too short blocked");
    check(Logic.fadePlanError(4000,3000,3000)==null,"short file allowed clamped");
    check(Logic.fadeSecondsLabel(0).equals("Off"),"off label");
    check(Logic.fadeSecondsLabel(3000).equals("3.0 seconds"),"seconds label");
    // Output names distinct per setting + seed
    String n1=Logic.fadeOutputName("song.mp3",3000,3000,Logic.FADE_CURVE_SMOOTH,0);
    String n2=Logic.fadeOutputName("song.mp3",5000,3000,Logic.FADE_CURVE_SMOOTH,0);
    String n3=Logic.fadeOutputName("song.mp3",3000,3000,Logic.FADE_CURVE_LINEAR,0);
    String n4=Logic.fadeOutputName("song.mp3",3000,3000,Logic.FADE_CURVE_SMOOTH,65000);
    check(!n1.equals(n2)&&!n1.equals(n3)&&!n1.equals(n4),"names distinct");
    check(n1.endsWith(".m4a")&&n4.contains("from65s"),"name shape "+n1+" "+n4);
    // FadeStream exactness vs fadeGainAt, chunked feeding
    for(int curve:curves){
      int total=10000,in=2000,out=3000,ch=2;
      float[] input=new float[total*ch];
      java.util.Arrays.fill(input,1f);
      Logic.FadeStream stream=new Logic.FadeStream(ch,in,out,curve);
      java.util.ArrayList<Float> got=new java.util.ArrayList<>();
      for(int off=0;off<total;off+=777){
        int cnt=Math.min(777,total-off);
        float[] part=new float[cnt*ch];
        System.arraycopy(input,off*ch,part,0,cnt*ch);
        float[] o=stream.accept(part,cnt);
        for(float v:o)got.add(v);
      }
      float[] tail=stream.flush();
      for(float v:tail)got.add(v);
      check(got.size()==total*ch,"stream length preserved "+curve+" "+got.size());
      check(stream.framesIn()==total&&stream.framesOut()==total,"stream frames counted");
      for(int i=0;i<total;i+=499){
        double expected=Logic.fadeGainAt(i,total,in,out,curve);
        check(Math.abs(got.get(i*ch)-expected)<1e-6,
          "stream gain exact "+curve+" frame "+i+" "+got.get(i*ch)+" vs "+expected);
        check(Math.abs(got.get(i*ch+1)-expected)<1e-6,"stream stereo same gain");
      }
    }
    // Stream with no fade-out passes through with fade-in only
    Logic.FadeStream inOnly=new Logic.FadeStream(1,100,0,Logic.FADE_CURVE_LINEAR);
    float[] ones=new float[200]; java.util.Arrays.fill(ones,1f);
    float[] o=inOnly.accept(ones,200);
    check(o.length==200&&Math.abs(o[199]-1)<1e-6,"in-only stream");
    check(inOnly.flush().length==0,"in-only flush empty");
    // Registry
    ToolRegistry.ToolDef def=ToolRegistry.byId("fade");
    check(def!=null&&def.name.equals("Fade"),"registry fade");
    check(def.accepts(ToolRegistry.AUDIO)&&!def.accepts(ToolRegistry.VIDEO),"registry audio only");
    // Wiring
    String engine=read("app/src/main/java/com/zyro/compress/FadeEngine.java");
    check(engine.contains("implements ToolEngine"),"engine contract");
    check(engine.contains("FadeStream"),"streaming holdback");
    check(engine.contains("makeSample"),"preview sample real");
    check(engine.contains("writeM4aTags"),"tags carried");
    check(engine.contains("effectiveFadeMs"),"clamp honest");
    check(engine.contains("Music")||engine.contains("M4A"),"m4a save");
    String screen=read("app/src/main/java/com/zyro/compress/FadeScreen.java");
    check(screen.contains("Play start")&&screen.contains("Play end"),"preview start end only");
    check(screen.contains("dragHandle"),"draggable handles");
    check(screen.contains("fadeGainAtMs"),"drawn curve same maths");
    check(screen.contains("PlaybackGuard"),"preview focus guard");
    check(screen.contains("hasFreeSpace"),"free-space gate");
    check(screen.contains("floatingBarSurface"),"sticky bar");
    check(screen.contains("ACCENT_DEEP"),"white text deep accent");
    check(screen.contains("Music/ZyroCompress"),"save path stated");
    check(screen.contains("retained"),"retained state");
    String screens=read("app/src/main/java/com/zyro/compress/Screens.java");
    check(screens.contains("FadeScreen.show(a, info, seedStartMs)"),"seeded own screen");
    check(screens.contains("FadeScreen.show(a, info, startMs)"),"player/result route");
    check(screens.contains("Fade this cut"),"cutter result offers fade");
    check(screens.contains("Fade this part"),"player seed label");
    check(!screens.contains("runToolJob(a, \"Fade in/out\""),"legacy fade job retired");
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    check(main.contains("spec.audioFade && !encoded"),"queue route");
    check(main.contains("s_audioFade"),"persistence route");
    check(main.contains("s_fadeInMs")&&main.contains("s_fadeOutMs"),"persistence lengths");
    check(main.contains("s_fadeCurve"),"persistence curve");
    check(main.contains("!spec.audioFade"),"generic loops guarded");
    String eng=read("app/src/main/java/com/zyro/compress/Engine.java");
    check(eng.contains("audioFade"),"spec field");
    // Held version + feed untouched
    String gradle=read("app/build.gradle");
    check(gradle.contains("versionCode 164")&&gradle.contains("1.14.84"),"held version");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(mf.contains("versionCode=\"164\"")&&mf.contains("1.14.84"),"manifest held");
    check(Logic.CHANGELOG_LINES[13].startsWith("v1.14.71:"),"changelog top");
    check(Logic.CHANGELOG_LINES[13].endsWith("Developer Zayed Ali."),"changelog credit");
    String feed=read("update.json");
    check(feed.contains("\"versionCode\": 163"),"feed v1.14.83 published");
    check(feed.contains("1.14.83"),"feed v1.14.83 v1.14.83");
    System.out.println("Step18Test PASS "+n+" checks");
  }
}
