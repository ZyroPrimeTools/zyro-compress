package com.zyro.compress;
import java.io.*;
import java.nio.file.*;
import java.util.*;
public class Step19Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  static byte[] jpeg(int size){
    byte[] b=new byte[size];
    b[0]=(byte)0xFF;b[1]=(byte)0xD8;
    b[2]=(byte)0xFF;b[3]=(byte)0xC0;
    b[4]=0;b[5]=17;b[6]=8;
    b[7]=4;b[8]=0;b[9]=4;b[10]=0; // 1024x1024
    for(int i=11;i<size-2;i++)b[i]=(byte)(i%251);
    b[size-2]=(byte)0xFF;b[size-1]=(byte)0xD9;
    return b;
  }
  static byte[] box(String type,byte[] payload){
    return CoverTagFormat.buildBox(type,payload);
  }
  static byte[] concat(byte[]... parts)throws Exception{
    ByteArrayOutputStream out=new ByteArrayOutputStream();
    for(byte[] p:parts)out.write(p);
    return out.toByteArray();
  }
  static void u32(ByteArrayOutputStream out,long v){
    out.write((int)(v>>>24)&255);out.write((int)(v>>>16)&255);
    out.write((int)(v>>>8)&255);out.write((int)v&255);
  }
  static byte[] ilstText(String type,String value)throws Exception{
    byte[] text=value.getBytes("UTF-8");
    ByteArrayOutputStream payload=new ByteArrayOutputStream();
    u32(payload,1);u32(payload,0);payload.write(text);
    return box(type,box("data",payload.toByteArray()));
  }
  public static void main(String[]a)throws Exception{
    // Format magic truth
    check(Logic.coverFormatFromMagic(
      new byte[]{0,0,0,24,'f','t','y','p','M','4','A',' '},
      "x.bin")==Logic.COVER_FMT_M4A,"magic m4a");
    check(Logic.coverFormatFromMagic(
      "ID3....".getBytes("US-ASCII"),"x.bin")
      ==Logic.COVER_FMT_MP3,"magic id3");
    check(Logic.coverFormatFromMagic(
      new byte[]{(byte)0xFF,(byte)0xFB,0,0},"x.bin")
      ==Logic.COVER_FMT_MP3,"magic mp3 sync");
    byte[] oggHead=new byte[64];
    System.arraycopy("OggS".getBytes("US-ASCII"),0,oggHead,0,4);
    System.arraycopy("OpusHead".getBytes("US-ASCII"),0,oggHead,28,8);
    check(Logic.coverFormatFromMagic(oggHead,"x.bin")
      ==Logic.COVER_FMT_OPUS,"magic opus");
    check(Logic.coverNeedsConversion(Logic.COVER_FMT_OTHER)
      &&!Logic.coverNeedsConversion(Logic.COVER_FMT_MP3)
      &&!Logic.coverNeedsConversion(Logic.COVER_FMT_OPUS),
      "conversion gate");
    check(Logic.coverExtension(Logic.COVER_FMT_VORBIS,-1)
      .equals("ogg"),"vorbis ext");
    check(Logic.coverExtension(Logic.COVER_FMT_OTHER,
      Logic.EXTRACT_MP3).equals("mp3"),"convert ext");
    // Crop maths: largest square, zoom, pan limits
    int[] r=Logic.coverCropRect(4000,3000,1000,0,0);
    check(r[0]==500&&r[1]==0&&r[2]==3000,"crop center "+Arrays.toString(r));
    r=Logic.coverCropRect(4000,3000,2000,-1000,1000);
    check(r[2]==1500&&r[0]==0&&r[1]==1500,"crop zoom pan "+Arrays.toString(r));
    r=Logic.coverCropRect(1000,1000,1000,1000,1000);
    check(r[0]==0&&r[1]==0&&r[2]==1000,"square no slack");
    check(Logic.clampCoverZoom(10)==1000
      &&Logic.clampCoverZoom(99999)==4000,"zoom clamp");
    check(Logic.coverOutputSide(4000)==1024
      &&Logic.coverOutputSide(200)==200,"output side no upscale");
    check(Logic.coverEstimateBytes(1000000,100000,50000,
      false,192,60000)==954096,"estimate direct");
    check(Logic.coverOutputName("My Song.flac",
      Logic.COVER_FMT_OTHER,Logic.EXTRACT_M4A)
      .equals("My_Song_cover.m4a"),"output name");
    check(!Logic.coverOutputName("My Song.flac",
        Logic.COVER_FMT_OTHER,Logic.EXTRACT_M4A,"edit-a")
      .equals(Logic.coverOutputName("My Song.flac",
        Logic.COVER_FMT_OTHER,Logic.EXTRACT_M4A,"edit-b")),
      "distinct edits distinct names");
    check(Logic.coverOutputName("My Song.flac",
        Logic.COVER_FMT_OTHER,Logic.EXTRACT_M4A,"edit-a")
      .equals(Logic.coverOutputName("My Song.flac",
        Logic.COVER_FMT_OTHER,Logic.EXTRACT_M4A,"edit-a")),
      "same edit same name");
    check(Logic.coverYearError("")==null
      &&Logic.coverYearError("2024")==null
      &&Logic.coverYearError("24")!=null
      &&Logic.coverYearError("abcd")!=null,"year errors");
    check(Logic.coverTrackError("3")==null
      &&Logic.coverTrackError("3/12")==null
      &&Logic.coverTrackError("0")!=null
      &&Logic.coverTrackError("a/b")!=null,"track errors");
    // Ogg CRC known vector (CRC-32/XFER parameters)
    check(Logic.oggCrc32("123456789".getBytes("US-ASCII"),0,9)
      ==0x89A1897F,"ogg crc vector");
    check(Logic.oggCrc32(new byte[0],0,0)==0,"ogg crc empty");
    // ID3 synchsafe roundtrip
    ByteArrayOutputStream ss=new ByteArrayOutputStream();
    Logic.writeId3Synchsafe(ss,123456);
    check(Logic.id3Synchsafe(ss.toByteArray(),0)==123456,
      "synchsafe roundtrip");
    check(Logic.id3Synchsafe(new byte[]{(byte)0x80,0,0,0},0)==-1,
      "synchsafe invalid");
    // FLAC picture block + base64 roundtrip
    byte[] img=jpeg(5000);
    byte[] block=Logic.flacPictureBlock("image/jpeg",img);
    check(Arrays.equals(Logic.flacPictureImage(block),img),
      "flac block image roundtrip");
    check(Arrays.equals(CoverTagFormat.base64Decode(
      CoverTagFormat.base64Encode(block)),block),
      "base64 roundtrip");
    int[] dims=CoverTagFormat.imageDims(img);
    check(dims[0]==1024&&dims[1]==1024,"jpeg dims");

    File dir=Files.createTempDirectory("step19").toFile();
    CoverTagFormat.Tags want=new CoverTagFormat.Tags();
    want.title="New Title";want.artist="Zayed Ali";
    want.album="Album";want.year="2027";
    want.genre="Pop";want.track="3/12";

    // ---- M4A synthetic: ftyp + moov(faststart) + mdat
    byte[] mdatPayload=new byte[100000];
    for(int i=0;i<mdatPayload.length;i++)mdatPayload[i]=(byte)(i%253);
    byte[] ftyp=box("ftyp",concat("M4A ".getBytes("US-ASCII"),
      new byte[4],"M4A mp42".getBytes("US-ASCII")));
    byte[] desc=ilstText("desc","keep me");
    byte[] oldNam=ilstText("\u00A9nam","Old Title");
    byte[] hdlrPayload=new byte[25];
    System.arraycopy("mdir".getBytes("US-ASCII"),0,hdlrPayload,8,4);
    System.arraycopy("appl".getBytes("US-ASCII"),0,hdlrPayload,12,4);
    byte[] meta=box("meta",concat(new byte[4],
      box("hdlr",hdlrPayload),box("ilst",concat(desc,oldNam))));
    byte[] udta=box("udta",meta);
    // stco placeholder; fix after moov size known (two-pass)
    java.util.function.IntFunction<byte[]> makeMoov=offset->{
      try{
        ByteArrayOutputStream stcoPayload=new ByteArrayOutputStream();
        u32(stcoPayload,0);u32(stcoPayload,1);u32(stcoPayload,offset);
        byte[] stbl=box("stbl",box("stco",stcoPayload.toByteArray()));
        byte[] trak=box("trak",box("mdia",box("minf",stbl)));
        return box("moov",concat(trak,udta));
      }catch(Exception e){throw new RuntimeException(e);}
    };
    byte[] moov0=makeMoov.apply(0);
    int mdatPayloadAt=ftyp.length+moov0.length+8;
    byte[] moov=makeMoov.apply(mdatPayloadAt);
    File m4a=new File(dir,"song.m4a");
    Files.write(m4a.toPath(),concat(ftyp,moov,
      box("mdat",mdatPayload)));
    CoverTagFormat.Tags before=CoverTagFormat.read(m4a,
      Logic.COVER_FMT_M4A);
    check(before.title.equals("Old Title")&&before.cover==null,
      "m4a read old");
    String hashBefore=CoverTagFormat.audioHash(m4a,
      Logic.COVER_FMT_M4A);
    File m4aOut=new File(dir,"song_cover.m4a");
    CoverTagFormat.Result res=CoverTagFormat.edit(m4a,m4aOut,
      Logic.COVER_FMT_M4A,want,img,false,null);
    CoverTagFormat.Tags after=CoverTagFormat.read(m4aOut,
      Logic.COVER_FMT_M4A);
    check(after.title.equals("New Title")
      &&after.artist.equals("Zayed Ali")
      &&after.album.equals("Album")
      &&after.year.equals("2027")
      &&after.genre.equals("Pop")
      &&after.track.equals("3/12"),"m4a tags roundtrip");
    check(Arrays.equals(after.cover,img),"m4a covr roundtrip");
    check(hashBefore.equals(res.audioHash)
      &&hashBefore.equals(CoverTagFormat.audioHash(m4aOut,
        Logic.COVER_FMT_M4A)),"m4a audio unchanged hash");
    check(res.preserved>=1,"m4a unknown ilst preserved");
    // stco must point at the new mdat payload
    byte[] outBytes=Files.readAllBytes(m4aOut.toPath());
    int mdatAt=indexOf(outBytes,"mdat".getBytes("US-ASCII"))-4;
    int stcoAt=indexOf(outBytes,"stco".getBytes("US-ASCII"));
    long stcoValue=CoverTagFormat.readU32(outBytes,stcoAt+12);
    check(stcoValue==mdatAt+8,"m4a stco shifted "+stcoValue+" vs "+(mdatAt+8));
    // Remove cover + clear title
    CoverTagFormat.Tags cleared=new CoverTagFormat.Tags();
    File m4aOut2=new File(dir,"song_nocover.m4a");
    CoverTagFormat.edit(m4aOut,m4aOut2,Logic.COVER_FMT_M4A,
      cleared,null,true,null);
    CoverTagFormat.Tags after2=CoverTagFormat.read(m4aOut2,
      Logic.COVER_FMT_M4A);
    check(after2.cover==null&&after2.title.isEmpty(),
      "m4a remove cover + clear");
    check(hashBefore.equals(CoverTagFormat.audioHash(m4aOut2,
      Logic.COVER_FMT_M4A)),"m4a hash after remove");
    // No metadata box at all: moov without udta
    byte[] bareMoov=box("moov",box("mvhd",new byte[32]));
    File bare=new File(dir,"bare.m4a");
    Files.write(bare.toPath(),concat(ftyp,bareMoov,
      box("mdat",mdatPayload)));
    File bareOut=new File(dir,"bare_cover.m4a");
    CoverTagFormat.edit(bare,bareOut,Logic.COVER_FMT_M4A,
      want,img,false,null);
    check(CoverTagFormat.read(bareOut,Logic.COVER_FMT_M4A)
      .title.equals("New Title"),"m4a creates metadata box");
    // Damaged MP4 throws plain
    File damaged=new File(dir,"bad.m4a");
    Files.write(damaged.toPath(),concat(ftyp,
      new byte[]{0,0,0,100,'m','o','o','v',1,2,3}));
    boolean threw=false;
    try{CoverTagFormat.read(damaged,Logic.COVER_FMT_M4A);}
    catch(Exception e){threw=e.getMessage().contains("damaged");}
    check(threw,"damaged m4a plain error");

    // ---- MP3 synthetic with old ID3 + unknown COMM
    byte[] audio=new byte[50000];
    for(int i=0;i<audio.length;i++)audio[i]=(byte)(i%241);
    audio[0]=(byte)0xFF;audio[1]=(byte)0xFB;
    ByteArrayOutputStream frames=new ByteArrayOutputStream();
    writeTextFrame(frames,"TIT2","Old");
    // COMM unknown-ish structured frame, Latin-1
    byte[] comm=concat(new byte[]{0},"eng".getBytes("US-ASCII"),
      new byte[]{0},"hello".getBytes("US-ASCII"));
    writeRawFrame(frames,"COMM",comm);
    byte[] body=frames.toByteArray();
    ByteArrayOutputStream id3=new ByteArrayOutputStream();
    id3.write("ID3".getBytes("US-ASCII"));id3.write(3);
    id3.write(0);id3.write(0);
    Logic.writeId3Synchsafe(id3,body.length);
    id3.write(body);
    File mp3=new File(dir,"song.mp3");
    Files.write(mp3.toPath(),concat(id3.toByteArray(),audio));
    String mp3Hash=CoverTagFormat.audioHash(mp3,
      Logic.COVER_FMT_MP3);
    File mp3Out=new File(dir,"song_cover.mp3");
    CoverTagFormat.Result mp3Res=CoverTagFormat.edit(mp3,mp3Out,
      Logic.COVER_FMT_MP3,want,img,false,null);
    CoverTagFormat.Tags mp3After=CoverTagFormat.read(mp3Out,
      Logic.COVER_FMT_MP3);
    check(mp3After.title.equals("New Title")
      &&mp3After.artist.equals("Zayed Ali")
      &&mp3After.year.equals("2027")
      &&mp3After.track.equals("3/12"),"mp3 tags roundtrip");
    check(Arrays.equals(mp3After.cover,img),"mp3 APIC roundtrip");
    check(mp3Hash.equals(mp3Res.audioHash),"mp3 audio unchanged");
    check(mp3Res.preserved>=1,"mp3 unknown frame preserved");
    // No ID3 at all
    File rawMp3=new File(dir,"raw.mp3");
    Files.write(rawMp3.toPath(),audio);
    File rawOut=new File(dir,"raw_cover.mp3");
    CoverTagFormat.edit(rawMp3,rawOut,Logic.COVER_FMT_MP3,
      want,img,false,null);
    check(CoverTagFormat.read(rawOut,Logic.COVER_FMT_MP3)
      .title.equals("New Title"),"mp3 prepends ID3");
    check(CoverTagFormat.audioHash(rawMp3,Logic.COVER_FMT_MP3)
      .equals(CoverTagFormat.audioHash(rawOut,
        Logic.COVER_FMT_MP3)),"raw mp3 audio unchanged");

    // ---- Ogg Opus synthetic
    File opus=new File(dir,"song.opus");
    Files.write(opus.toPath(),makeOgg(true));
    String oggHash=CoverTagFormat.audioHash(opus,
      Logic.COVER_FMT_OPUS);
    File opusOut=new File(dir,"song_cover.opus");
    CoverTagFormat.Result oggRes=CoverTagFormat.edit(opus,opusOut,
      Logic.COVER_FMT_OPUS,want,img,false,null);
    CoverTagFormat.Tags oggAfter=CoverTagFormat.read(opusOut,
      Logic.COVER_FMT_OPUS);
    check(oggAfter.title.equals("New Title")
      &&oggAfter.artist.equals("Zayed Ali")
      &&oggAfter.year.equals("2027")
      &&oggAfter.track.equals("3/12"),"opus tags roundtrip");
    check(Arrays.equals(oggAfter.cover,img),
      "opus picture roundtrip");
    check(oggHash.equals(oggRes.audioHash),"opus audio unchanged");
    check(oggRes.preserved>=1,"opus unknown comment preserved");
    // Edit again (validates CRC/sequence of our output)
    File opusOut2=new File(dir,"song_cover2.opus");
    CoverTagFormat.edit(opusOut,opusOut2,Logic.COVER_FMT_OPUS,
      cleared,null,true,null);
    check(CoverTagFormat.read(opusOut2,Logic.COVER_FMT_OPUS)
      .cover==null,"opus remove cover");
    // Vorbis
    File vorbis=new File(dir,"song.ogg");
    Files.write(vorbis.toPath(),makeOgg(false));
    File vorbisOut=new File(dir,"song_cover.ogg");
    CoverTagFormat.edit(vorbis,vorbisOut,
      Logic.COVER_FMT_VORBIS,want,img,false,null);
    check(CoverTagFormat.read(vorbisOut,
      Logic.COVER_FMT_VORBIS).title.equals("New Title"),
      "vorbis tags roundtrip");
    check(CoverTagFormat.audioHash(vorbis,
        Logic.COVER_FMT_VORBIS)
      .equals(CoverTagFormat.audioHash(vorbisOut,
        Logic.COVER_FMT_VORBIS)),"vorbis audio unchanged");

    // Registry + wiring
    ToolRegistry.ToolDef def=ToolRegistry.byId("cover");
    check(def!=null&&def.name.equals("Cover"),"registry cover");
    check(def.accepts(ToolRegistry.AUDIO)
      &&!def.accepts(ToolRegistry.VIDEO),"registry audio only");
    String engine=read("app/src/main/java/com/zyro/compress/CoverTagEngine.java");
    check(engine.contains("implements ToolEngine"),"engine contract");
    check(engine.contains("CoverTagFormat.edit"),"format editor used");
    check(engine.contains("audioHash"),"audio unchanged proof");
    check(engine.contains("AudioConvertEngine"),"conversion first");
    check(engine.contains("Music/ZyroCompress"),"save path stated");
    String screen=read("app/src/main/java/com/zyro/compress/CoverScreen.java");
    check(screen.contains("Current")&&screen.contains("New"),
      "side by side");
    check(screen.contains("coverCropRect"),"crop same maths");
    check(screen.contains("Remove cover"),"remove cover");
    check(screen.contains("Convert to M4A")
      &&screen.contains("Convert to MP3"),"conversion choice");
    check(screen.contains("hasFreeSpace"),"free-space gate");
    check(screen.contains("floatingBarSurface"),"sticky bar");
    check(screen.contains("ACCENT_DEEP"),"white text deep accent");
    check(screen.contains("retained"),"retained state");
    check(screen.contains("ExifInterface"),"exif rotation");
    String screens=read("app/src/main/java/com/zyro/compress/Screens.java");
    check(screens.contains("CoverScreen.show(a, info)"),
      "seeded own screen");
    check(!screens.contains("Now pick a picture"),
      "blind flow retired");
    check(!screens.contains("\"Cover change\""),
      "one name Cover");
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    check(main.contains("spec.coverTag && !encoded"),"queue route");
    check(main.contains("s_coverTag"),"persistence route");
    check(main.contains("s_coverImagePath"),"persistence cover path");
    check(main.contains("!spec.coverTag"),"generic loops guarded");
    check(main.contains("thumbCache.evictAll()"),
      "stale thumb evicted on save");
    check(read("app/src/main/java/com/zyro/compress/Store.java")
      .contains("inSampleSize = sample"),
      "embedded art thumb sampled");
    String eng=read("app/src/main/java/com/zyro/compress/Engine.java");
    check(eng.contains("coverTag"),"spec field");
    // Held version + feed untouched
    String gradle=read("app/build.gradle");
    check(gradle.contains("versionCode 166")
      &&gradle.contains("1.14.86"),"held version");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(mf.contains("versionCode=\"166\"")
      &&mf.contains("1.14.86"),"manifest held");
    check(Logic.CHANGELOG_LINES[20].startsWith("v1.14.66:"),
      "changelog top");
    check(Logic.CHANGELOG_LINES[20]
      .endsWith("Developer Zayed Ali."),"changelog credit");
    String feed=read("update.json");
    check(feed.contains("\"versionCode\": 166"),
      "feed still published");
    check(feed.contains("1.14.86"),"feed v1.14.86 v1.14.86");
    System.out.println("Step19Test PASS "+n+" checks");
  }
  static int indexOf(byte[] hay,byte[] needle){
    outer:
    for(int i=0;i+needle.length<=hay.length;i++){
      for(int j=0;j<needle.length;j++){
        if(hay[i+j]!=needle[j])continue outer;
      }
      return i;
    }
    return -1;
  }
  static void writeRawFrame(ByteArrayOutputStream out,
      String id,byte[] payload)throws Exception{
    out.write(id.getBytes("US-ASCII"));
    u32(out,payload.length);out.write(0);out.write(0);
    out.write(payload);
  }
  static void writeTextFrame(ByteArrayOutputStream out,
      String id,String value)throws Exception{
    byte[] text=value.getBytes("UTF-16");
    ByteArrayOutputStream payload=new ByteArrayOutputStream();
    payload.write(1);payload.write(text);
    writeRawFrame(out,id,payload.toByteArray());
  }
  static byte[] oggPage(int flags,long granule,int serial,
      int seq,byte[]... packets)throws Exception{
    List<Integer> segs=new ArrayList<>();
    int payloadLen=0;
    for(byte[] packet:packets){
      int left=packet.length;
      while(left>=255){segs.add(255);left-=255;}
      segs.add(left);payloadLen+=packet.length;
    }
    byte[] page=new byte[27+segs.size()+payloadLen];
    page[0]='O';page[1]='g';page[2]='g';page[3]='S';
    page[5]=(byte)flags;
    writeLe64(page,6,granule);
    writeLe32(page,14,serial);
    writeLe32(page,18,seq);
    page[26]=(byte)segs.size();
    for(int i=0;i<segs.size();i++)page[27+i]=(byte)(int)segs.get(i);
    int off=27+segs.size();
    for(byte[] packet:packets){
      System.arraycopy(packet,0,page,off,packet.length);
      off+=packet.length;
    }
    writeLe32(page,22,Logic.oggCrc32(page,0,page.length));
    return page;
  }
  static void writeLe32(byte[] b,int off,long v){
    b[off]=(byte)v;b[off+1]=(byte)(v>>>8);
    b[off+2]=(byte)(v>>>16);b[off+3]=(byte)(v>>>24);
  }
  static void writeLe64(byte[] b,int off,long v){
    writeLe32(b,off,v);writeLe32(b,off+4,v>>>32);
  }
  static void le32(ByteArrayOutputStream out,long v){
    out.write((int)v&255);out.write((int)(v>>>8)&255);
    out.write((int)(v>>>16)&255);out.write((int)(v>>>24)&255);
  }
  static byte[] makeOgg(boolean opus)throws Exception{
    byte[] id;
    ByteArrayOutputStream comment=new ByteArrayOutputStream();
    if(opus){
      id=concat("OpusHead".getBytes("US-ASCII"),new byte[11]);
      comment.write("OpusTags".getBytes("US-ASCII"));
    }else{
      id=concat(new byte[]{1},"vorbis".getBytes("US-ASCII"),
        new byte[23]);
      comment.write(3);
      comment.write("vorbis".getBytes("US-ASCII"));
    }
    byte[] vendor="test".getBytes("UTF-8");
    le32(comment,vendor.length);comment.write(vendor);
    String[] comments={"TITLE=Old","CUSTOM=keep"};
    le32(comment,comments.length);
    for(String c:comments){
      byte[] b=c.getBytes("UTF-8");
      le32(comment,b.length);comment.write(b);
    }
    if(!opus)comment.write(1);
    byte[] audio1=new byte[1000];
    byte[] audio2=new byte[700];
    for(int i=0;i<audio1.length;i++)audio1[i]=(byte)(i%239);
    for(int i=0;i<audio2.length;i++)audio2[i]=(byte)(i%233);
    int serial=12345;
    return concat(
      oggPage(0x02,0,serial,0,id),
      oggPage(0,0,serial,1,comment.toByteArray()),
      oggPage(0,48000,serial,2,audio1),
      oggPage(0x04,96000,serial,3,audio2));
  }
}
