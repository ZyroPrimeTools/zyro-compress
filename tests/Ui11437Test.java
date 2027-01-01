package com.zyro.compress;
import java.nio.file.*;
import java.util.*;
public class Ui11437Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  static int count(String s,String sub){int c=0,i=0;while((i=s.indexOf(sub,i))>=0){c++;i+=sub.length();}return c;}
  public static void main(String[]a)throws Exception{
    String art=read("app/src/main/java/com/zyro/compress/Artwork.java");
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String ap=read("app/src/main/java/com/zyro/compress/AudioPlayer.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String ma=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    String upd=read("update.json");
    check(gradle.contains("versionCode 155")&&gradle.contains("1.14.75"),"gradle version");
    check(mf.contains("versionCode=\"155\"")&&mf.contains("1.14.75"),"manifest version");
    check(Logic.CHANGELOG_LINES[38].startsWith("v1.14.37"),"changelog first");
    check(Logic.CHANGELOG_LINES[39].startsWith("v1.14.36"),"player kept");
    check(Logic.CHANGELOG_LINES[38].contains("Zayed Ali"),"credit");
    check(upd.contains("\"versionName\": \"1.14.43\""),"feed untouched held");
    // palette: stable per name, spread across files, safe bounds
    check(Logic.artworkPaletteIndex("Hasrate_Bar_Bar.mp3",12)
        ==Logic.artworkPaletteIndex("Hasrate_Bar_Bar.mp3",12),"same file same colours");
    Set<Integer> seen=new HashSet<>();
    for(int i=0;i<200;i++)seen.add(Logic.artworkPaletteIndex("track_"+i+".m4a",12));
    check(seen.size()>=10,"files spread across palettes "+seen.size());
    check(Logic.artworkPaletteIndex(null,12)>=0,"null name safe");
    check(Logic.artworkPaletteIndex("x",0)==0,"zero palettes safe");
    check(Logic.artworkPaletteIndex("x",-3)==0,"negative palettes safe");
    // identity letter
    check(Logic.artworkLetter("Hasrate.mp3").equals("H"),"letter H");
    check(Logic.artworkLetter("20261125_210.jpg").equals("2"),"letter digit");
    check(Logic.artworkLetter("  _layla.mp4").equals("L"),"letter skips symbols");
    check(Logic.artworkLetter("").isEmpty(),"letter empty");
    check(Logic.artworkLetter(null).isEmpty(),"letter null");
    // wave: deterministic, bounded, per-file different
    int[] w1=Logic.artworkWaveHeights("song_a.m4a",17);
    int[] w2=Logic.artworkWaveHeights("song_a.m4a",17);
    int[] w3=Logic.artworkWaveHeights("song_b.m4a",17);
    check(w1.length==17&&Arrays.equals(w1,w2),"wave stable");
    check(!Arrays.equals(w1,w3),"wave per file");
    for(int h:w1)check(h>=18&&h<=100,"wave bounded "+h);
    check(Logic.artworkWaveHeights(null,0).length==0,"wave empty safe");
    // artwork drawing family
    check(art.contains("PALETTES"),"palettes");
    check(count(art,"0xFF")>=24,"rich gradient pairs");
    check(art.contains("LinearGradient"),"diagonal gradient");
    check(art.contains("RadialGradient"),"soft glow");
    check(art.contains("drawNote"),"music note");
    check(art.contains("artworkWaveHeights"),"wave bars");
    check(art.contains("artworkLetter"),"identity letter");
    check(art.contains("\"video\""),"video glyph");
    check(art.contains("\"image\""),"image glyph");
    check(art.contains("LruCache"),"artwork cached");
    check(!art.contains("0xFFE84FA3"),"no pink artwork");
    // Manager grid/list/recent/picker: artwork at once, real wins
    check(fm.contains("Artwork.forFile("),"manager artwork");
    check(count(fm,"Artwork.forFile(")>=3,"manager+filmstrip artwork");
    check(fm.contains("item.sizeBytes + \"|\""),"cache key invalidates on cover change");
    check(fm.contains("loadBitmap(item)"),"real cover still loaded");
    // player + queue
    check(count(ap,"Artwork.forFile(")>=4,"player+queue artwork");
    check(ap.contains("getEmbeddedPicture"),"real cover wins in player");
    check(ap.contains("Store.thumbnail(a, track.uri)"),"real cover wins in queue");
    // Output Folder: audio cells get thumbnails too now
    check(!sc.contains("isEmpty())\n                        && !\"Audio\""),"output audio thumb not excluded");
    check(sc.contains("\"Audio\".equals(entryType) ? \"audio\""),"output audio artwork kind");
    check(sc.contains("Artwork.forFile(entry.name"),"output filmstrip artwork");
    // shared thumbView artwork fallback
    check(ma.contains("Artwork.forFile(name, kind"),"thumbView artwork");
    System.out.println("Ui11437Test: "+n+" checks passed");
  }
}
