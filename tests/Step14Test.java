package com.zyro.compress;
import java.nio.file.*;
public class Step14Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    int M4A=Logic.EXTRACT_M4A, WAV=Logic.EXTRACT_WAV,
        OPUS=Logic.EXTRACT_OPUS, MP3=Logic.EXTRACT_MP3;
    // Format truth reused from Step 11, never AAC .mp3
    check(Logic.extractExtension(M4A).equals("m4a"),"m4a ext");
    check(Logic.extractExtension(MP3).equals("mp3"),"mp3 ext");
    check(Logic.extractExtension(WAV).equals("wav"),"wav ext");
    check(Logic.extractExtension(OPUS).equals("opus"),"opus ext");
    check(!Logic.extractCopyPossible(MP3,"audio/mp4a-latm"),"aac never mp3 copy");
    check(Logic.extractCopyPossible(M4A,"audio/mp4a-latm"),"aac copy m4a");
    check(!Logic.extractCopyPossible(M4A,"audio/mpeg"),"mp3 no copy");
    check(!Logic.extractCopyPossible(WAV,"audio/raw"),"wav no copy claim");
    // Chips: per format, low end for voice, WAV none
    check(Logic.convertChipsKbps(WAV,320).length==0,"wav no chips");
    int[] mp3=Logic.convertChipsKbps(MP3,320);
    check(mp3[0]==320&&mp3[mp3.length-1]==32,"mp3 chips 320..32");
    int[] opus=Logic.convertChipsKbps(OPUS,320);
    check(opus[0]==256&&opus[opus.length-1]==32,"opus chips 256..32");
    int[] m4a=Logic.convertChipsKbps(M4A,192);
    check(m4a[0]==192&&m4a[m4a.length-1]==32,"m4a chips capped by phone");
    check(Logic.convertSnapKbps(MP3,200,320)==192,"snap down");
    check(Logic.convertSnapKbps(MP3,999,320)==320,"snap cap");
    check(Logic.convertSnapKbps(WAV,192,320)==0,"wav snap 0");
    // Defaults matched to source, voice notes honest
    check(Logic.convertDefaultKbps(M4A,192,44100,320)==192,"default source matched");
    check(Logic.convertDefaultKbps(M4A,12,8000,320)==32,"amr-nb default 32k");
    check(Logic.convertDefaultKbps(MP3,24,16000,320)==32,"amr-wb default low");
    check(Logic.convertDefaultKbps(MP3,0,44100,320)==192,"unknown source 192");
    check(Logic.convertDefaultKbps(WAV,192,44100,320)==0,"wav default none");
    check(Logic.convertVoiceNote(8000),"voice 8k");
    check(Logic.convertVoiceNote(16000),"voice 16k");
    check(!Logic.convertVoiceNote(44100),"music not voice");
    check(!Logic.convertVoiceNote(0),"unknown rate not voice");
    check(Logic.convertVoiceNoteText(M4A,8000).contains("kept at 8 kHz"),"voice kept m4a");
    check(Logic.convertVoiceNoteText(OPUS,8000).contains("48 kHz"),"voice opus 48k honest");
    check(Logic.convertVoiceNoteText(M4A,44100).isEmpty(),"music no voice text");
    // Already-format + lossless truth
    check(Logic.convertAlreadyFormat(M4A,"audio/mp4a-latm"),"already m4a");
    check(Logic.convertAlreadyFormat(MP3,"audio/mpeg"),"already mp3");
    check(Logic.convertAlreadyFormat(WAV,"audio/raw"),"already wav");
    check(Logic.convertAlreadyFormat(OPUS,"audio/opus"),"already opus");
    check(!Logic.convertAlreadyFormat(MP3,"audio/flac"),"flac not mp3");
    check(Logic.convertLosslessSource("audio/flac"),"flac lossless");
    check(Logic.convertLosslessSource("audio/raw"),"wav lossless");
    check(!Logic.convertLosslessSource("audio/mpeg"),"mp3 lossy");
    check(!Logic.convertLosslessSource("audio/vorbis"),"vorbis lossy");
    // Tags/cover honesty per format
    check(Logic.convertCoverKept(M4A),"cover m4a");
    check(Logic.convertCoverKept(MP3),"cover mp3");
    check(Logic.convertCoverKept(OPUS),"cover opus");
    check(!Logic.convertCoverKept(WAV),"cover wav dropped");
    check(Logic.convertTagsCoverNote(WAV).contains("cannot be kept"),"wav cover note");
    check(Logic.convertTagsCoverNote(MP3).contains("ID3"),"mp3 tags note");
    check(!Logic.CONVERT_AUDIO_NOTE.contains("not shown"),"stale note gone");
    check(Logic.CONVERT_AUDIO_NOTE.contains("MP3"),"note names mp3");
    // Output names: real extension, same-format marked
    check(Logic.convertOutputName("song.flac",M4A).equals("song.m4a"),"flac to m4a name");
    check(Logic.convertOutputName("song.mp3",MP3).equals("song_converted.mp3"),"same format marked");
    check(Logic.convertOutputName("voice.amr",WAV).equals("voice.wav"),"amr to wav name");
    check(Logic.convertOutputName("a/b:c.ogg",OPUS).endsWith(".opus"),"name cleaned");
    String[] uniq=Logic.convertUniqueNames(new String[]{
        "song.m4a","song.m4a","Song.m4a","other.mp3"});
    check(uniq[0].equals("song.m4a"),"unique first");
    check(uniq[1].equals("song (2).m4a"),"unique second");
    check(uniq[2].equals("Song (3).m4a"),"unique case-insensitive");
    check(uniq[3].equals("other.mp3"),"unique other");
    check(Logic.convertUniqueNames(null).length==0,"unique null");
    // Measured codec gate
    check(Logic.convertResultCodecOk(M4A,"audio/mp4a-latm"),"verify m4a");
    check(Logic.convertResultCodecOk(MP3,"audio/mpeg"),"verify mp3");
    check(Logic.convertResultCodecOk(WAV,"audio/raw"),"verify wav");
    check(Logic.convertResultCodecOk(OPUS,"audio/opus"),"verify opus");
    check(!Logic.convertResultCodecOk(MP3,"audio/mp4a-latm"),"aac named mp3 rejected");
    check(!Logic.convertResultCodecOk(M4A,null),"verify null rejected");
    // Cover mime sniff + FLAC picture block (Opus cover)
    check("image/jpeg".equals(Logic.coverMime(
        new byte[]{(byte)0xFF,(byte)0xD8,0,0})),"cover jpeg");
    check("image/png".equals(Logic.coverMime(
        new byte[]{(byte)0x89,'P','N','G'})),"cover png");
    check(Logic.coverMime(new byte[]{1,2,3,4})==null,"cover unknown null");
    check(Logic.coverMime(null)==null,"cover null");
    byte[] img={(byte)0xFF,(byte)0xD8,1,2,3};
    byte[] block=Logic.flacPictureBlock("image/jpeg",img);
    check(block.length==4+4+10+4+16+4+img.length,"picture block size");
    check(block[3]==3,"picture type front cover");
    check(new String(block,8,10,"US-ASCII").equals("image/jpeg"),"picture mime");
    check(block[block.length-1]==3,"picture image bytes");
    check(Logic.flacPictureBlock(null,img).length==0,"picture null mime");
    check(Logic.flacPictureBlock("image/jpeg",null).length==0,"picture null image");
    check(Logic.convertOutputRate(OPUS,8000)==48000,"opus rate 48k");
    check(Logic.convertOutputRate(WAV,96000)==48000,"hires wav cap");
    check(Logic.convertOutputRate(WAV,192000)==48000,"192k wav cap");
    check(Logic.convertOutputRate(M4A,8000)==8000,"voice rate kept");
    check(Logic.convertOutputRate(MP3,12345)==44100,"odd rate 44.1");
    check(Logic.convertLowerKbps(MP3,320,320)==256,"retry lower");
    check(Logic.convertLowerKbps(M4A,32,320)==0,"retry floor");
    check(Logic.convertLowerKbps(WAV,0,320)==0,"wav no retry");
    check(Logic.CONVERT_MAX_FILES==100,"batch cap 100");
    // Estimate: same number card + gate, copy unknown honest
    check(Logic.extractEstimateBytes(MP3,false,128,60000,44100,2,0)
        ==128000/8*60+8192,"mp3 estimate");
    check(Logic.extractEstimateBytes(M4A,true,192,60000,44100,2,0)==0,
        "copy unknown estimate");
    check(Logic.extractEstimateBytes(WAV,false,0,60000,8000,1,0)
        ==8000*2*60+4096,"voice wav estimate");
    // Registry: To M4A is a multi audio tool now
    ToolRegistry.ToolDef def=ToolRegistry.byId("toM4a");
    check(def!=null&&def.multi,"registry multi");
    check(def.name.equals("To M4A"),"tile name kept");
    check(def.accepts(ToolRegistry.AUDIO),"accepts audio");
    check(!def.accepts(ToolRegistry.VIDEO),"not video");
    boolean share=false;
    for(ToolRegistry.ToolDef d:ToolRegistry.shareTools(
            ToolRegistry.AUDIO,3)){
      if(d.id.equals("toM4a"))share=true;
    }
    check(share,"share many audio offers To M4A");
    check(Logic.isAudioToolLabel("To M4A"),"audio label");
    check(Logic.jobStatusFor("To M4A").equals("Converting"),"status converting");
    check(Logic.outputLabelMatches("To M4A","To M4A"),"output chip new");
    check(Logic.outputLabelMatches("To M4A","Convert Audio"),"output chip legacy");
    // Wiring: own engine + screen, queue routing, persistence
    String engine=read("app/src/main/java/com/zyro/compress/AudioConvertEngine.java");
    check(engine.contains("implements ToolEngine"),"engine contract");
    check(engine.contains("\"toM4a\""),"engine tool id");
    check(engine.contains("new AudioExtractEngine"),"reuses step11 machinery");
    check(engine.contains("getEmbeddedPicture"),"reads cover");
    check(engine.contains("METADATA_KEY_ALBUM"),"reads album");
    check(engine.contains("convertResultCodecOk"),"verify codec gate");
    check(engine.contains("convertVoiceNote"),"voice note honesty");
    String screen=read("app/src/main/java/com/zyro/compress/AudioConvertScreen.java");
    check(screen.contains("backHeader(\"To M4A\""),"header To M4A");
    check(screen.contains("extractFormatSub"),"when-to-use line");
    check(screen.contains("convertTagsCoverNote"),"tags cover note");
    check(screen.contains("convertUniqueNames"),"batch unique names");
    check(screen.contains("hasFreeSpace"),"free space gate");
    check(screen.contains("files converted and verified"),"batch partial honest");
    check(screen.contains("Remove the unreadable file"),"broken blocks batch");
    check(!screen.contains("✓")&&!screen.contains("✔"),"no tick marks");
    String screens=read("app/src/main/java/com/zyro/compress/Screens.java");
    check(screens.contains("AudioConvertScreen.show"),"entry wired");
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    check(main.contains("spec.convertFormat >= 0"),"queue routing");
    check(main.contains("s_convertFormat"),"queue persistence");
    check(main.contains("new AudioConvertEngine(this)"),"engine in queue");
    String extract=read("app/src/main/java/com/zyro/compress/AudioExtractEngine.java");
    check(extract.contains("\"APIC\""),"mp3 cover frame");
    check(extract.contains("\"covr\""),"m4a cover atom");
    check(extract.contains("METADATA_BLOCK_PICTURE"),"opus cover comment");
    check(extract.contains("\"IPRD\""),"wav album info");
    // Held version + feed untouched
    String gradle=read("app/build.gradle");
    check(gradle.contains("versionCode 166")&&gradle.contains("1.14.86"),"held version");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(mf.contains("versionCode=\"166\"")&&mf.contains("1.14.86"),"manifest held");
    check(Logic.CHANGELOG_LINES[15].startsWith("v1.14.71:"),"changelog top");
    check(Logic.CHANGELOG_LINES[15].endsWith("Developer Zayed Ali."),"changelog credit");
    String feed=read("update.json");
    check(feed.contains("\"versionCode\": 165"),"feed v1.14.85 published");
    System.out.println("Step14Test PASS ("+n+" checks)");
  }
}
