package com.zyro.compress;
import java.nio.file.*;
public class Step30Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    // Audio error text plain, no codes
    check(Logic.audioPlayerErrorText(2005).contains("moved or deleted"),"err missing");
    check(Logic.audioPlayerErrorText(3003).contains("not supported"),"err format");
    check(Logic.audioPlayerErrorText(4004).contains("cannot decode"),"err decode");
    check(Logic.audioPlayerErrorText(4004).contains("To M4A"),"err decode hint");
    check(Logic.audioPlayerErrorText(6000).contains("protected"),"err drm");
    check(Logic.audioPlayerErrorText(9999).equals("Could not play that audio file."),"err generic");
    // Sleep timer
    check(Logic.SLEEP_MINUTES.length==7,"sleep choices");
    check(Logic.SLEEP_MINUTES[0]==0&&Logic.SLEEP_MINUTES[6]==-1,"sleep order");
    check("Off".equals(Logic.sleepLabel(0)),"sleep off");
    check("15 min".equals(Logic.sleepLabel(15)),"sleep 15");
    check("End of track".equals(Logic.sleepLabel(-1)),"sleep end");
    check("Sleep".equals(Logic.sleepChipLabel(0,false)),"chip off");
    check("Sleep 15m".equals(Logic.sleepChipLabel(15*60000,false)),"chip 15");
    check("Sleep 1m".equals(Logic.sleepChipLabel(1000,false)),"chip ceil");
    check("Sleep · end".equals(Logic.sleepChipLabel(0,true)),"chip end");
    // Waveform buckets + peaks
    check(Logic.waveformBucketIndex(0,100000,96)==0,"bucket start");
    check(Logic.waveformBucketIndex(50000,100000,96)==48,"bucket mid");
    check(Logic.waveformBucketIndex(100000,100000,96)==95,"bucket end clamp");
    check(Logic.waveformBucketIndex(5000,0,96)==0,"bucket unknown dur");
    float[] peaks=Logic.normalizePeaks(new float[]{0.25f,0.5f,0f});
    check(peaks[0]==0.5f&&peaks[1]==1f&&peaks[2]==0f,"peaks normalised");
    float[] silence=Logic.normalizePeaks(new float[]{0f,0f});
    check(silence[0]==0f&&silence[1]==0f,"silence stays silence");
    check(Logic.normalizePeaks(null).length==0,"peaks null");
    // Queue reorder index
    check(Logic.reorderedIndex(2,2,5)==5,"reorder current moves");
    check(Logic.reorderedIndex(3,1,4)==2,"reorder shift down");
    check(Logic.reorderedIndex(3,5,2)==4,"reorder shift up");
    check(Logic.reorderedIndex(0,3,5)==0,"reorder untouched");
    check(Logic.reorderedIndex(4,4,4)==4,"reorder same");
    // Info labels honest
    check("Mono".equals(Logic.channelsLabel(1)),"mono");
    check("Stereo".equals(Logic.channelsLabel(2)),"stereo");
    check("6 channels".equals(Logic.channelsLabel(6)),"6ch");
    check("".equals(Logic.channelsLabel(0)),"ch unknown");
    check("44.1 kHz".equals(Logic.sampleRateLabel(44100)),"44.1");
    check("48 kHz".equals(Logic.sampleRateLabel(48000)),"48");
    check("".equals(Logic.sampleRateLabel(0)),"rate unknown");
    check("320 kbps".equals(Logic.bitrateLabel(320000)),"320k");
    check("".equals(Logic.bitrateLabel(0)),"bitrate unknown");
    check("MP3".equals(Logic.codecLabel("audio/mpeg")),"codec mp3");
    check("WAV".equals(Logic.codecLabel("audio/x-wav")),"codec wav");
    check("FLAC".equals(Logic.codecLabel("audio/flac")),"codec flac");
    check("Vorbis".equals(Logic.codecLabel("audio/vorbis")),"codec ogg");
    check("B · Result".equals(Logic.abLabel(true)),"ab result");
    check("A · Original".equals(Logic.abLabel(false)),"ab original");
    check(Logic.abClampPositionMs(60000,30000)==29750,"ab clamp short result");
    check(Logic.abClampPositionMs(10000,30000)==10000,"ab clamp inside");
    check(Logic.abClampPositionMs(60000,0)==60000,"ab clamp unknown");
    // Registry audio menu complete incl Merger + To M4A
    String[][] audio=Logic.playerTools("audio");
    StringBuilder labels=new StringBuilder();
    for(String[] row:audio)labels.append(row[1]).append('|');
    check(labels.toString().contains("Audio Merger"),"menu merger");
    check(labels.toString().contains("To M4A"),"menu m4a");
    check(audio.length==9,"menu 9 audio tools");
    // Engine wiring
    String eng=read("app/src/main/java/com/zyro/compress/AudioPlayerEngine.java");
    check(eng.contains("setMediaItems"),"gapless playlist");
    check(eng.contains("setShuffleModeEnabled"),"real shuffle");
    check(eng.contains("REPEAT_MODE_ALL")&&eng.contains("REPEAT_MODE_ONE"),"repeat modes");
    check(eng.contains("moveMediaItem"),"drag reorder engine");
    check(eng.contains("setHandleAudioBecomingNoisy(false)"),"guard noisy authority");
    check(eng.contains("setAudioAttributes(attrs, false)"),"guard focus authority");
    check(eng.contains("audioPlayerErrorText"),"plain error");
    check(eng.contains("probeInfo"),"info probe");
    check(!eng.contains("media3-exoplayer:1.12"),"no media3 rc engine");
    String wave=read("app/src/main/java/com/zyro/compress/WaveformExtractor.java");
    check(wave.contains("MediaCodec.createDecoderByType"),"real decode");
    check(wave.contains("audio/raw"),"wav raw pcm");
    check(wave.contains("normalizePeaks"),"peaks normalised");
    check(wave.contains("CACHE"),"waveform cached");
    String ap=read("app/src/main/java/com/zyro/compress/AudioPlayer.java");
    check(ap.contains("AudioPlayerEngine"),"player engine");
    check(!ap.contains("MediaPlayer"),"no mediaplayer left");
    check(ap.contains("WaveformExtractor.extract"),"waveform loaded");
    check(ap.contains("WaveformView"),"waveform seek");
    check(ap.contains("showAB"),"ab mode");
    check(ap.contains("toggleAB"),"ab switch");
    check(ap.contains("showSleepMenu"),"sleep menu");
    check(ap.contains("sleepEndOfTrack"),"sleep end track");
    check(ap.contains("ListView"),"queue recycling");
    check(ap.contains("dragQueueRow"),"queue drag");
    check(ap.contains("Audio info"),"info panel");
    check(ap.contains("positionTools(track"),"position tools menu");
    check(ap.contains("host.tools(track)"),"registry tools menu");
    check(ap.contains("PlaybackGuard.claim"),"guard claim");
    check(ap.contains("engine.release()"),"engine released cleanup");
    check(ap.contains("Ui.dp(a, 48)"),"48dp touch");
    check(!ap.contains("E84FA3")&&!ap.contains("C93318"),"no pink coral");
    // Screens wiring: position seed + result AB
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    check(sc.contains("Cut from here"),"cut from here");
    check(sc.contains("Fade this part"),"fade this part");
    check(sc.contains("Set as ringtone"),"ringtone from player");
    check(sc.contains("audioPositionTools"),"audio position tools");
    check(sc.contains("AudioPlayer.showAB"),"result ab player");
    check(sc.contains("seedStartMs"),"cutter seed");
    check(sc.contains("Set as ringtone from here"),"ringtone from here");
    check(sc.contains("setRingtoneFrom"),"ringtone seed path");
    String nt=read("app/src/main/java/com/zyro/compress/NewTools.java");
    check(nt.contains("Fade this part"),"fade start engine");
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    check(fm.contains("audioPositionTools"),"manager position tools");
    check(fm.contains("AudioPlayerEngine"),"mini preview engine");
    check(!fm.contains("MediaPlayer"),"mini no mediaplayer");
    // Held version + feed untouched
    String gradle=read("app/build.gradle");
    check(gradle.contains("versionCode 162")
      &&gradle.contains("1.14.82"),"held version");
    check(gradle.contains("media3-exoplayer:1.11.2"),"exoplayer dep stable");
    check(!gradle.contains("1.12"),"no media3 rc");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(mf.contains("versionCode=\"162\"")
      &&mf.contains("1.14.82"),"manifest held");
    String feed=read("update.json");
    check(feed.contains("\"versionName\": \"1.14.82\""),"feed v1.14.82 published");
    check(Logic.CHANGELOG_LINES[36].startsWith("v1.14.46"),"changelog");
    check(Logic.CHANGELOG_LINES[36].contains("Zayed Ali"),"credit");
    System.out.println("Step30Test: "+n+" checks passed");
  }
}
