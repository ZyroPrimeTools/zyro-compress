package com.zyro.compress;
import java.nio.file.*;
public class Step16Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    // Presets: Voice mono 64, Music stereo 128, Smallest mono 32
    check(Logic.audioPresetKbps(Logic.AUDIO_PRESET_VOICE)==64,"voice 64k");
    check(Logic.audioPresetKbps(Logic.AUDIO_PRESET_MUSIC)==128,"music 128k");
    check(Logic.audioPresetKbps(Logic.AUDIO_PRESET_SMALLEST)==32,"smallest 32k");
    check(Logic.audioPresetMono(Logic.AUDIO_PRESET_VOICE),"voice mono");
    check(!Logic.audioPresetMono(Logic.AUDIO_PRESET_MUSIC),"music keeps stereo");
    check(Logic.audioPresetMono(Logic.AUDIO_PRESET_SMALLEST),"smallest mono");
    check(Logic.audioPresetName(Logic.AUDIO_PRESET_VOICE).equals("Voice"),"name voice");
    check(Logic.audioPresetName(Logic.AUDIO_PRESET_TARGET).equals("Target size"),"name target");
    check(Logic.audioPresetSub(Logic.AUDIO_PRESET_VOICE).contains("speech"),"voice sub");
    // HE-AAC gate: only <=48k, only supported, never Music
    check(Logic.AAC_PROFILE_LC==2&&Logic.AAC_PROFILE_HE==5,"official profile values");
    check(Logic.audioCompressProfile(Logic.AUDIO_PRESET_SMALLEST,32,true)==Logic.AAC_PROFILE_HE,"he smallest supported");
    check(Logic.audioCompressProfile(Logic.AUDIO_PRESET_SMALLEST,32,false)==Logic.AAC_PROFILE_LC,"he unsupported falls to lc");
    check(Logic.audioCompressProfile(Logic.AUDIO_PRESET_MUSIC,32,true)==Logic.AAC_PROFILE_LC,"he never music");
    check(Logic.audioCompressProfile(Logic.AUDIO_PRESET_VOICE,64,true)==Logic.AAC_PROFILE_LC,"he never above 48k");
    check(Logic.audioCompressProfile(Logic.AUDIO_PRESET_CUSTOM,48,true)==Logic.AAC_PROFILE_HE,"he at 48k boundary");
    check(Logic.audioCompressProfile(Logic.AUDIO_PRESET_CUSTOM,49,true)==Logic.AAC_PROFILE_LC,"he refused 49k");
    check(Logic.audioProfileName(Logic.AAC_PROFILE_HE).equals("HE-AAC"),"profile name he");
    check(Logic.audioProfileName(Logic.AAC_PROFILE_LC).equals("AAC-LC"),"profile name lc");
    check(Logic.AUDIO_HE_COMPAT_NOTE.contains("some old players"),"he compat note");
    check(Logic.AUDIO_HE_UNSUPPORTED_NOTE.contains("AAC-LC"),"he unsupported honest");
    // Target maths: overhead + 3% margin out, decimal truth
    int need=Logic.audioTargetKbps(1000000,60000);
    check(need>120&&need<130,"1MB/60s about 128k got "+need);
    check(Logic.audioEstimateBytes(need,60000,1f)<=1000000,"target estimate inside");
    check(Logic.audioTargetKbps(0,60000)==0,"target zero unknown");
    check(Logic.audioTargetKbps(1000000,0)==0,"target no duration unknown");
    check(Logic.audioSmallestBytes(60000)==Logic.audioEstimateBytes(16,60000,1f),"smallest floor 16k");
    // Plan errors: already small, already under target, too small
    long big=Logic.audioEstimateBytes(320,60000,1f);
    check(Logic.audioCompressPlanError(big,60000,Logic.AUDIO_PRESET_MUSIC,128,0)==null,"320k music shrinks");
    long tiny=Logic.audioEstimateBytes(32,60000,1f);
    String err=Logic.audioCompressPlanError(tiny,60000,Logic.AUDIO_PRESET_MUSIC,128,0);
    check(err!=null&&err.contains("cannot honestly"),"already low refused plainly");
    check(Logic.audioCompressPlanError(tiny,60000,Logic.AUDIO_PRESET_TARGET,0,tiny+1000)!=null,"already under target");
    String tooSmall=Logic.audioCompressPlanError(big,60000,Logic.AUDIO_PRESET_TARGET,0,50000);
    check(tooSmall!=null&&tooSmall.contains("smallest honest"),"too small target refused");
    check(Logic.audioCompressPlanError(big,60000,Logic.AUDIO_PRESET_TARGET,0,0)!=null,"target not typed");
    check(Logic.audioCompressPlanError(big,0,Logic.AUDIO_PRESET_MUSIC,128,0)!=null,"unreadable refused");
    check(Logic.audioCompressPlanError(big,60000,Logic.AUDIO_PRESET_CUSTOM,0,0)!=null,"custom no kbps refused");
    // Default preset quality first
    check(Logic.audioCompressDefaultPreset(big,60000,2)==Logic.AUDIO_PRESET_MUSIC,"stereo default music");
    check(Logic.audioCompressDefaultPreset(big,60000,1)==Logic.AUDIO_PRESET_VOICE,"mono default voice");
    long mid=Logic.audioEstimateBytes(96,60000,1f);
    check(Logic.audioCompressDefaultPreset(mid,60000,2)==Logic.AUDIO_PRESET_VOICE,"96k stereo default voice not smallest");
    check(Logic.audioCompressDefaultPreset(tiny,60000,2)==Logic.AUDIO_PRESET_SMALLEST,"tiny falls to smallest");
    // Measured correction moves, floor holds
    check(Logic.audioCompressCorrectedKbps(128,1200000,1000000)<128,"correction down");
    check(Logic.audioCompressCorrectedKbps(128,500000,1000000)>128,"correction up");
    check(Logic.audioCompressCorrectedKbps(16,10000000,1000)>=8,"correction floor 8");
    check(Logic.audioCompressCorrectedKbps(128,0,1000)==128,"correction unknown keeps");
    // Never-bigger / never-above-target gate
    check(Logic.audioCompressResultOk(900,1000,0),"smaller ok");
    check(!Logic.audioCompressResultOk(1000,1000,0),"equal not smaller");
    check(!Logic.audioCompressResultOk(1100,1000,0),"bigger rejected");
    check(Logic.audioCompressResultOk(900,2000,1000),"inside target ok");
    check(!Logic.audioCompressResultOk(1001,2000,1000),"above target rejected");
    check(!Logic.audioCompressResultOk(0,1000,0),"zero rejected");
    // Saving text labelled, empty when no saving
    check(Logic.audioCompressSavingText(2000000,1000000).contains("Save about"),"saving text");
    check(Logic.audioCompressSavingText(1000000,1000000).isEmpty(),"no fake saving");
    // Output names carry preset+kbps, distinct
    check(Logic.audioCompressOutputName("song.mp3",Logic.AUDIO_PRESET_VOICE,64).equals("song_voice_64k.m4a"),"name voice");
    check(Logic.audioCompressOutputName("my song.flac",Logic.AUDIO_PRESET_TARGET,96).equals("my_song_target_96k.m4a"),"name target");
    check(!Logic.audioCompressOutputName("s.mp3",Logic.AUDIO_PRESET_MUSIC,128)
        .equals(Logic.audioCompressOutputName("s.mp3",Logic.AUDIO_PRESET_SMALLEST,32)),"names distinct");
    // A/B window: 10s, seed or quarter, clamped
    long[] w=Logic.audioCompressSampleWindow(60000,30000);
    check(w[0]==30000&&w[2]==10000,"window seed 10s");
    w=Logic.audioCompressSampleWindow(60000,0);
    check(w[0]==15000&&w[2]==10000,"window quarter point");
    w=Logic.audioCompressSampleWindow(60000,59000);
    check(w[1]==60000&&w[2]==10000,"window clamped end");
    w=Logic.audioCompressSampleWindow(4000,0);
    check(w[0]==0&&w[2]==4000,"window short file whole");
    // Manager route: many audio batch-compress
    check("batchAudioCompress".equals(Logic.filesCompressRoute(0,3,0)),"manager multi audio batch");
    check("audio".equals(Logic.filesCompressRoute(0,1,0)),"manager single audio");
    // Registry: multi audio tool
    ToolRegistry.ToolDef def=ToolRegistry.byId("audioCompress");
    check(def!=null&&def.multi,"registry multi batch");
    check(def.name.equals("Compress Audio"),"tile name");
    check(def.accepts(ToolRegistry.AUDIO),"accepts audio");
    check(!def.accepts(ToolRegistry.VIDEO),"not video");
    // Wiring: own engine/screen, queue route, persistence
    String engine=read("app/src/main/java/com/zyro/compress/AudioCompressEngine.java");
    check(engine.contains("implements ToolEngine"),"engine contract");
    check(engine.contains("hasHeAacEncoder"),"he gate in engine");
    check(engine.contains("KEY_AAC_PROFILE"),"profile read-back truth");
    check(engine.contains("writeM4aTags"),"tags carried");
    check(engine.contains("audioCompressResultOk"),"measured gate");
    check(engine.contains("exactFailMessage"),"target fail honesty");
    String eng=read("app/src/main/java/com/zyro/compress/Engine.java");
    check(eng.contains("hasHeAacEncoder"),"encoder profile scan");
    check(eng.contains("ChannelMixingAudioProcessor"),"mono downmix pipeline");
    check(eng.contains("monoDownmix"),"spec mono");
    String screen=read("app/src/main/java/com/zyro/compress/AudioCompressScreen.java");
    check(screen.contains("Share unchanged"),"already small share");
    check(screen.contains("Save copy"),"already small copy");
    check(screen.contains("More control"),"old chips kept");
    check(screen.contains("hasFreeSpace"),"free-space gate");
    check(screen.contains("convertUniqueNames"),"batch unique names");
    check(screen.contains("PlaybackGuard"),"ab focus guard");
    check(screen.contains("Skipped"),"batch skipped plain");
    String screens=read("app/src/main/java/com/zyro/compress/Screens.java");
    check(screens.contains("AudioCompressScreen.show(a, seeded"),"player seeded own screen");
    check(screens.contains("openPicker(a,\"Compress Audio\",true,true"),"home multi picker");
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    check(main.contains("spec.audioCompress && !encoded"),"queue route");
    check(main.contains("s_audioCompress"),"persistence route");
    check(main.contains("s_monoDownmix"),"persistence mono");
    check(main.contains("new AudioCompressEngine(this, engine)"),"shared engine cancel");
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
    System.out.println("Step16Test PASS "+n+" checks");
  }
}
