package com.zyro.compress;
import java.nio.file.*;
public class Step15Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    // Presets: audiobook sweet spots, extremes on slider
    float[] presets=Logic.audioSpeedPresets();
    check(presets.length==6,"preset count");
    check(presets[0]==0.5f&&presets[5]==2f,"preset range");
    check(Logic.SPEED_MIN==0.1f&&Logic.SPEED_MAX==4f,"speed range 0.1-4");
    check(Logic.clampSpeed(0.01f)==0.1f,"clamp low");
    check(Logic.clampSpeed(99f)==4f,"clamp high");
    check(Logic.clampSpeed(Float.NaN)==1f,"clamp nan neutral");
    // Duration maths matches speed, pitch never changes it
    check(Logic.audioSpeedDurationMs(60000,1.5f)==40000,"1.5x duration");
    check(Logic.audioSpeedDurationMs(60000,0.5f)==120000,"0.5x duration");
    check(Logic.audioSpeedDurationMs(60000,0.1f)==600000,"0.1x ten times");
    check(Logic.audioSpeedDurationMs(60000,4f)==15000,"4x duration");
    check(Logic.audioSpeedDurationMs(0,2f)==0,"zero duration");
    // Pitch: clamp, factor 2^(n/12), plain labels
    check(Logic.clampPitchSemitones(99)==12,"pitch clamp high");
    check(Logic.clampPitchSemitones(-99)==-12,"pitch clamp low");
    check(Logic.pitchFactor(0)==1f,"pitch 0 natural");
    check(Math.abs(Logic.pitchFactor(12)-2f)<0.001f,"pitch +12 octave");
    check(Math.abs(Logic.pitchFactor(-12)-0.5f)<0.001f,"pitch -12 octave");
    check(Math.abs(Logic.pitchFactor(1)-1.059463f)<0.001f,"pitch +1 semitone");
    check(Logic.pitchFactor(5)>Logic.pitchFactor(4),"pitch monotonic");
    check(Logic.pitchLabel(0).contains("Original"),"pitch label 0");
    check(Logic.pitchLabel(3).startsWith("+3"),"pitch label +3");
    check(Logic.pitchLabel(-3).contains("Lower"),"pitch label -3");
    check(Logic.pitchLabel(12).contains("octave"),"pitch label octave");
    check(Logic.pitchHelperLine().contains("does not change speed"),"pitch helper honesty");
    // Plan errors: no-op blocked, too short blocked
    check(Logic.audioSpeedPlanError(60000,1f,0)!=null,"no-op blocked");
    check(Logic.audioSpeedPlanError(60000,1f,2)==null,"pitch-only allowed");
    check(Logic.audioSpeedPlanError(60000,1.5f,0)==null,"speed allowed");
    check(Logic.audioSpeedPlanError(299,2f,0)!=null,"too short blocked");
    check(Logic.audioSpeedPlanError(300,2f,0)==null,"300ms allowed");
    // Quality / long honesty
    check(Logic.audioSpeedQualityNote(1.5f,0).isEmpty(),"1.5x no warning");
    check(Logic.audioSpeedQualityNote(0.1f,0).contains("10 times"),"0.1x warning");
    check(Logic.audioSpeedQualityNote(4f,0).contains("blur"),"4x warning");
    check(Logic.audioSpeedQualityNote(1f,12).contains("unnatural"),"pitch extreme warning");
    check(Logic.audioSpeedQualityNote(1f,3).isEmpty(),"pitch +3 no warning");
    check(Logic.audioSpeedLongNote(3600000,2f).contains("stream"),"audiobook stream note");
    check(Logic.audioSpeedLongNote(60000,2f).isEmpty(),"short no long note");
    // Estimate scales with new length (0.1x gate truth)
    long est1=Logic.audioEstimateBytes(128,60000,1f);
    long estSlow=Logic.audioEstimateBytes(128,60000,0.1f);
    check(estSlow>est1*9,"0.1x estimate about 10x");
    check(Logic.hasFreeSpace(estSlow*3,estSlow),"free space exact 3x");
    check(!Logic.hasFreeSpace(estSlow*2,estSlow),"free space blocked");
    // Output names carry speed+pitch, distinct jobs
    check(Logic.audioSpeedOutputName("book.mp3",1.5f,0)
        .equals("book_speed_1.5x.m4a"),"name speed");
    check(Logic.audioSpeedOutputName("book.mp3",1f,3)
        .equals("book_speed_1x_pitch_plus3.m4a"),"name pitch");
    check(Logic.audioSpeedOutputName("book.flac",0.5f,-2)
        .equals("book_speed_0.5x_pitch_minus2.m4a"),"name both");
    check(!Logic.audioSpeedOutputName("book.mp3",1.5f,0)
        .equals(Logic.audioSpeedOutputName("book.mp3",2f,0)),
        "different speeds different names");
    // Measured duration verify tolerance
    check(Logic.audioSpeedDurationOk(40000,40000),"duration exact");
    check(Logic.audioSpeedDurationOk(40000,41500),"duration tail ok");
    check(!Logic.audioSpeedDurationOk(40000,60000),"duration wrong rejected");
    check(!Logic.audioSpeedDurationOk(40000,0),"duration zero rejected");
    check(Logic.audioSpeedDurationOk(75,900),"short floor tolerance");
    // Registry: single audio tool
    ToolRegistry.ToolDef def=ToolRegistry.byId("audioSpeed");
    check(def!=null&&!def.multi,"registry single");
    check(def.name.equals("Audio Speed"),"tile name");
    check(def.accepts(ToolRegistry.AUDIO),"accepts audio");
    check(!def.accepts(ToolRegistry.VIDEO),"not video");
    // Wiring: own engine/screen, queue route, persistence
    String engine=read("app/src/main/java/com/zyro/compress/AudioSpeedEngine.java");
    check(engine.contains("implements ToolEngine"),"engine contract");
    check(engine.contains("writeM4aTags"),"tags carried");
    check(engine.contains("audioSpeedDurationOk"),"measured verify");
    check(engine.contains("sharedEngine"),"cancel reaches transformer");
    String eng=read("app/src/main/java/com/zyro/compress/Engine.java");
    check(eng.contains("sonic.setPitch(Logic.pitchFactor"),"sonic pitch streaming");
    check(eng.contains("spec.pitchSemitones"),"spec pitch");
    String screen=read("app/src/main/java/com/zyro/compress/AudioSpeedScreen.java");
    check(screen.contains("WaveformExtractor"),"real waveform");
    check(screen.contains("setPreviewSpeedPitch"),"preview speed+pitch");
    check(screen.contains("float speed = 1f"),"neutral fresh speed");
    check(screen.contains("int pitch = 0"),"neutral fresh pitch");
    check(screen.contains("hasFreeSpace"),"free-space gate");
    check(screen.contains("audioSpeedOutputName"),"output name");
    String screens=read("app/src/main/java/com/zyro/compress/Screens.java");
    check(screens.contains("AudioSpeedScreen.show(a, info, seedStartMs)"),"dispatch own screen");
    check(!screens.contains("case \"Audio Speed\": {\n                if (a.cachedPlayer"),
        "generic speed case retired");
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    check(main.contains("spec.audioSpeed && !encoded"),"queue route");
    check(main.contains("s_audioSpeed"),"persistence speed route");
    check(main.contains("s_pitchSemitones"),"persistence pitch");
    check(main.contains("new AudioSpeedEngine(this, engine)"),"shared engine cancel");
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    check(ui.contains("setPreviewSpeedPitch"),"ui preview pitch");
    check(ui.contains(".setPitch(pitch)"),"ui pitch explicit");
    // Held version + feed untouched
    String gradle=read("app/build.gradle");
    check(gradle.contains("versionCode 164")&&gradle.contains("1.14.84"),"held version");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(mf.contains("versionCode=\"164\"")&&mf.contains("1.14.84"),"manifest held");
    check(Logic.CHANGELOG_LINES[13].startsWith("v1.14.71:"),"changelog top");
    check(Logic.CHANGELOG_LINES[13].endsWith("Developer Zayed Ali."),"changelog credit");
    String feed=read("update.json");
    check(feed.contains("\"versionCode\": 164"),"feed v1.14.84 published");
    check(feed.contains("1.14.84"),"feed v1.14.84 v1.14.84");
    System.out.println("Step15Test PASS "+n+" checks");
  }
}
