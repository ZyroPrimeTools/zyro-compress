package com.zyro.compress;
import java.nio.file.*;
public class Step11Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    // Format gate: ext/mime/name truth per format
    check("m4a".equals(Logic.extractExtension(Logic.EXTRACT_M4A)),"m4a ext");
    check("wav".equals(Logic.extractExtension(Logic.EXTRACT_WAV)),"wav ext");
    check("opus".equals(Logic.extractExtension(Logic.EXTRACT_OPUS)),"opus ext");
    check("mp3".equals(Logic.extractExtension(Logic.EXTRACT_MP3)),"mp3 ext");
    check("audio/mp4".equals(Logic.extractMime(Logic.EXTRACT_M4A)),"m4a mime");
    check("audio/mpeg".equals(Logic.extractMime(Logic.EXTRACT_MP3)),"mp3 mime");
    check(Logic.extractFormatForName("song.MP3")==Logic.EXTRACT_MP3,"name mp3");
    check(Logic.extractFormatForName("song.wav")==Logic.EXTRACT_WAV,"name wav");
    check(Logic.extractFormatForName("song.opus")==Logic.EXTRACT_OPUS,"name opus");
    check(Logic.extractFormatForName("clip.mp4")==-1,"name video none");
    // Never AAC named .mp3: copy only AAC into M4A
    check(Logic.extractCopyPossible(Logic.EXTRACT_M4A,"audio/mp4a-latm"),"copy aac m4a");
    check(!Logic.extractCopyPossible(Logic.EXTRACT_MP3,"audio/mp4a-latm"),"no aac as mp3");
    check(!Logic.extractCopyPossible(Logic.EXTRACT_WAV,"audio/mp4a-latm"),"no copy wav");
    check(!Logic.extractCopyPossible(Logic.EXTRACT_OPUS,"audio/opus"),"no copy opus");
    check(!Logic.extractCopyPossible(Logic.EXTRACT_M4A,"audio/opus"),"no copy opus src");
    check(!Logic.extractCopyPossible(Logic.EXTRACT_M4A,null),"no copy no audio");
    // Chips: 96 restored, per-format caps, WAV none
    int[] m4a=Logic.extractChipsKbps(Logic.EXTRACT_M4A,320);
    check(m4a.length==5&&m4a[0]==320&&m4a[4]==96,"m4a chips 320-96");
    int[] capped=Logic.extractChipsKbps(Logic.EXTRACT_M4A,192);
    check(capped[0]==192&&capped[capped.length-1]==96,"aac cap chips");
    check(Logic.extractChipsKbps(Logic.EXTRACT_WAV,320).length==0,"wav no chips");
    check(Logic.extractChipsKbps(Logic.EXTRACT_OPUS,320)[0]==256,"opus cap 256");
    check(Logic.extractSnapKbps(Logic.EXTRACT_MP3,192,320)==192,"snap keep");
    check(Logic.extractSnapKbps(Logic.EXTRACT_OPUS,320,320)==256,"snap opus down");
    check(Logic.extractSnapKbps(Logic.EXTRACT_WAV,192,320)==0,"snap wav zero");
    // Estimate: per format, monotonic, copy unknown honest
    long e192=Logic.extractEstimateBytes(Logic.EXTRACT_M4A,false,192,60000,48000,2,0);
    long e96=Logic.extractEstimateBytes(Logic.EXTRACT_M4A,false,96,60000,48000,2,0);
    check(e192>e96&&e96>0,"estimate monotonic kbps");
    long wav=Logic.extractEstimateBytes(Logic.EXTRACT_WAV,false,0,60000,48000,2,0);
    check(wav==48000L*2*2*60+4096,"wav estimate exact pcm");
    check(Logic.extractEstimateBytes(Logic.EXTRACT_M4A,true,320,60000,48000,2,0)==0,
      "copy unknown not invented");
    check(Logic.extractEstimateBytes(Logic.EXTRACT_M4A,true,320,60000,48000,2,128)>0,
      "copy known source rate");
    check(Logic.extractEstimateBytes(Logic.EXTRACT_MP3,false,192,0,48000,2,0)==0,
      "zero duration zero estimate");
    // Metadata honesty notes per format
    check(Logic.extractTagsNote(Logic.EXTRACT_MP3).contains("ID3"),"mp3 id3 note");
    check(Logic.extractTagsNote(Logic.EXTRACT_OPUS).contains("Opus tags"),"opus tag note");
    check(Logic.extractTagsNote(Logic.EXTRACT_M4A).contains("M4A tags"),"m4a tag note");
    check(Logic.extractTagsNote(Logic.EXTRACT_WAV).contains("INFO"),"wav info note");
    check(Logic.EXTRACT_TAGS_NOTE.contains("real tags"),"tags note real");
    // Name cleaning: locked extension, sanitize, fallback
    check("My Song".equals(Logic.extractCleanName("My Song.mp3","x.mp4")),"strip typed ext");
    check("a_b".equals(Logic.extractCleanName("a/b","x.mp4")),"sanitize slash");
    check("clip".equals(Logic.extractCleanName("","clip.mp4")),"empty fallback base");
    check("audio".equals(Logic.extractCleanName("...","")),"empty fallback audio");
    check(Logic.extractCleanName("  spaced  ","x.mp4").equals("spaced"),"trim name");
    // Track choice
    check(Logic.extractDefaultTrack(0,0)==-1,"no tracks");
    check(Logic.extractDefaultTrack(1,5)==0,"invalid retained falls back");
    check(Logic.extractDefaultTrack(3,2)==2,"retained track kept");
    check(Logic.extractDefaultTrack(3,-1)==0,"default first track");
    // Trim clamp incl sub-second file
    long[] t1=Logic.extractClampTrim(0,60000,60000);
    check(t1[0]==0&&t1[1]==60000,"trim whole");
    long[] t2=Logic.extractClampTrim(50000,40000,60000);
    check(t2[1]>t2[0]&&t2[1]<=60000,"trim inverted fixed");
    long[] t3=Logic.extractClampTrim(0,900,900);
    check(t3[0]==0&&t3[1]==900,"sub-second trim");
    long[] t4=Logic.extractClampTrim(-5,999999,60000);
    check(t4[0]==0&&t4[1]==60000,"trim clamped duration");
    check(Logic.extractNoAudioMessage().contains("no audio"),"no audio msg");
    check(!Logic.extractLongNote(3L*3600000).isEmpty(),"long note");
    check(Logic.extractLongNote(60000).isEmpty(),"short no long note");
    // Output history/filter recognises every format
    for(String ext:new String[]{"m4a","wav","opus","mp3"}){
      check("Audio".equals(Logic.historyType("song."+ext)),"history "+ext);
    }
    // Wiring guards
    String engine=read("app/src/main/java/com/zyro/compress/AudioExtractEngine.java");
    check(engine.contains("class AudioExtractEngine"),"own engine");
    check(engine.contains("WavMuxer"),"wav muxer");
    check(engine.contains("OggMuxer"),"opus ogg muxer");
    check(engine.contains("LameMp3"),"mp3 lame");
    check(engine.contains("VorbisComment"),"opus tags");
    check(engine.contains("id3v2"),"mp3 id3 writer");
    check(engine.contains("writeM4aTags"),"m4a ilst writer");
    check(engine.contains("writeWavInfoTags"),"wav info writer");
    check(engine.contains("hasOpusEncoder"),"opus encoder gate");
    check(engine.contains("probeTracks"),"track probe");
    String lame=read("app/src/main/java/com/zyro/compress/LameMp3.java");
    check(lame.contains("loadLibrary(\"zyrolame\")"),"lame load");
    check(lame.contains("LGPL"),"lame lgpl note");
    String screens=read("app/src/main/java/com/zyro/compress/Screens.java");
    check(screens.contains("extractSection(a, info, state, col, rebuild)"),"ui section");
    check(screens.contains("\"Video Converter\""),"header name");
    check(screens.contains("ExtractWaveView"),"waveform trim view");
    check(screens.contains("retainedExtractScrollY"),"retained scroll");
    check(screens.contains("spec.extractFormat"),"spec format");
    check(screens.contains("spec.expectedOutputBytes"),"free space estimate");
    check(screens.contains("extractNoAudioMessage"),"no audio gate ui");
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    check(main.contains("new AudioExtractEngine(this)"),"queue routing");
    check(main.contains("s_extractFormat"),"durable queue format");
    check(main.contains("Logic.extractExtension(spec.extractFormat)"),"temp ext format");
    String store=read("app/src/main/java/com/zyro/compress/Store.java");
    check(store.contains("Logic.extractMime(audioFormat)"),"save mime format");
    String wave=read("app/src/main/java/com/zyro/compress/WaveformExtractor.java");
    check(wave.contains("trackOrdinal"),"waveform track aware");
    String build=read("build-apk.sh");
    check(build.contains("jniLibs"),"native packaging");
    check(build.contains("-P 16"),"16kb zipalign");
    check(Files.exists(Paths.get(
      "app/src/main/jniLibs/arm64-v8a/libzyrolame.so")),"arm64 lame so");
    check(Files.exists(Paths.get(
      "app/src/main/jniLibs/armeabi-v7a/libzyrolame.so")),"arm32 lame so");
    check(Files.exists(Paths.get("native/LAME_LICENSE.txt")),"lame license file");
    check(Files.exists(Paths.get("tools/build_lame.sh")),"lame build script");
    boolean lgpl=false;
    for(String line:Logic.LICENSE_LINES){
      if(line.contains("LAME")&&line.contains("LGPL"))lgpl=true;
    }
    check(lgpl,"license lines lame lgpl");
    // Held version + published feed untouched
    String manifest=read("app/src/main/AndroidManifest.xml");
    check(manifest.contains("android:versionName=\"1.14.82\""),"held version");
    check(manifest.contains("android:versionCode=\"162\""),"held code");
    String feed=read("update.json");
    check(feed.contains("1.14.81"),"feed v1.14.81 published");
    check(Logic.CHANGELOG_LINES[24].startsWith("v1.14.58:"),"changelog top");
    check(Logic.CHANGELOG_LINES[24].endsWith("Developer Zayed Ali."),"changelog credit");
    System.out.println("Step11Test PASS ("+n+" checks)");
  }
}
