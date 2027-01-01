package com.zyro.compress;
import java.nio.file.*;
import java.util.*;
public class Ui11436Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  static int count(String s,String sub){int c=0,i=0;while((i=s.indexOf(sub,i))>=0){c++;i+=sub.length();}return c;}
  public static void main(String[]a)throws Exception{
    String ap=read("app/src/main/java/com/zyro/compress/AudioPlayer.java");
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    String upd=read("update.json");
    check(gradle.contains("versionCode 157")&&gradle.contains("1.14.77"),"gradle version");
    check(mf.contains("versionCode=\"157\"")&&mf.contains("1.14.77"),"manifest version");
    check(Logic.CHANGELOG_LINES[41].startsWith("v1.14.36"),"changelog first");
    check(Logic.CHANGELOG_LINES[42].startsWith("v1.14.35"),"duplicate fix kept");
    check(Logic.CHANGELOG_LINES[41].contains("Zayed Ali"),"credit");
    check(upd.contains("\"versionName\": \"1.14.77\""),"feed untouched held");
    // blurred cover backdrop, readable both themes
    check(ap.contains("backdropView"),"backdrop view");
    check(ap.contains("Logic.audioBackdropAlpha(p.dark)"),"backdrop alpha by theme");
    check(ap.contains("Logic.audioScrimAlpha(p.dark)"),"scrim alpha by theme");
    check(ap.contains("Logic.blurSampleSize"),"blur downscale");
    check(Logic.audioBackdropAlpha(true)>Logic.audioBackdropAlpha(false),"dark backdrop stronger");
    check(Logic.audioScrimAlpha(false)>=Logic.audioScrimAlpha(true),"light scrim readable");
    check(Logic.blurSampleSize(1200,900)==32,"blur sample cap");
    check(Logic.blurSampleSize(20,10)==20,"blur small kept");
    check(Logic.blurSampleSize(0,0)==1,"blur empty safe");
    // queue peek + pull-up full list
    check(ap.contains("buildQueuePeek()"),"queue peek");
    check(ap.contains("buildQueuePanel()"),"queue panel");
    check(ap.contains("setQueueOpen(true)"),"queue opens");
    check(ap.contains("setQueueOpen(false)"),"queue closes");
    check(ap.contains("paintQueueRows()"),"queue rows");
    check(ap.contains("Up next: "),"up next label");
    check(ap.contains("KEYCODE_BACK"),"back closes queue first");
    check(ap.contains("loadTrack(at, true)"),"queue tap plays");
    check(ap.contains("if (current)")&&ap.contains("qPlay"),"playing row marked");
    check(ap.contains("Ui.tintSurface(a, p,"),"playing row highlight");
    // shuffle / repeat / favourite
    check(ap.contains("toggleBtn(\"shuffle\""),"shuffle button");
    check(ap.contains("toggleBtn(\"repeat\""),"repeat button");
    check(ap.contains("toggleBtn(\"heart\""),"favourite button");
    check(ap.contains("engine.setShuffle(shuffle)"),"shuffle advance");
    check(ap.contains("engine.hasPrevious()"),"shuffle previous history");
    check(ap.contains("a.prefs.favouriteKeys(keys)"),"favourite real save");
    check(ap.contains("a.prefs.isFavourite("),"favourite real read");
    check(ap.contains("Added to Favourites"),"favourite toast");
    for(int seed=-50;seed<50;seed++){
      int pick=Logic.shuffleNextIndex(2,5,seed);
      check(pick>=0&&pick<5&&pick!=2,"shuffle different "+seed);
    }
    check(Logic.shuffleNextIndex(0,1,7)==0,"shuffle single");
    check(Logic.shuffleNextIndex(0,0,7)==-1,"shuffle empty");
    check(Logic.nextQueueIndex(0,3,2,true,5,1)==0,"repeat one beats shuffle");
    check(Logic.nextQueueIndex(2,3,0,false,5,3)==-1,"sequential end stops");
    check(Logic.nextQueueIndex(2,3,1,false,5,3)==0,"repeat all wraps");
    check(Logic.nextQueueIndex(1,3,0,true,5,3)==-1,"shuffle played all stops");
    check(Logic.nextQueueIndex(1,3,0,true,5,2)!=1,"shuffle continues");
    List<String> keys=Logic.toggleFavouriteKey(Arrays.asList("a"),"b");
    check(keys.equals(Arrays.asList("a","b")),"favourite add");
    check(Logic.toggleFavouriteKey(keys,"a").equals(Arrays.asList("b")),"favourite remove");
    check(Logic.toggleFavouriteKey(null,"x").equals(Arrays.asList("x")),"favourite null safe");
    // real title/artist, honest fallback
    check(ap.contains("METADATA_KEY_TITLE"),"embedded title read");
    check(ap.contains("METADATA_KEY_ARTIST"),"embedded artist read");
    check(Logic.trackDisplayTitle("Song","file.mp3").equals("Song"),"real title");
    check(Logic.trackDisplayTitle(null,"file.mp3").equals("file.mp3"),"file name fallback");
    check(Logic.trackDisplayTitle("<unknown>","file.mp3").equals("file.mp3"),"unknown title fallback");
    check(Logic.trackDisplayMeta("Artist","3 MB").startsWith("Artist"),"artist meta");
    check(Logic.trackDisplayMeta(null,"3 MB").equals("3 MB"),"meta fallback");
    check(Logic.trackDisplayMeta("<unknown>","3 MB").equals("3 MB"),"unknown artist dropped");
    // icons exist
    check(ui.contains("case \"shuffle\""),"shuffle icon");
    check(ui.contains("case \"repeat\""),"repeat icon");
    check(ui.contains("case \"heart\""),"heart icon");
    check(ui.contains("\"heartFill\""),"heart filled icon");
    check(ui.contains("case \"queue\""),"queue icon");
    // kept exactly as approved
    check(ap.contains("buildActionBar"),"share open bar kept");
    check(ap.contains("rootCol.addView(buildActionBar())"),"bar in layout kept");
    check(count(ap,"menuRow(\"share\", \"Share\"")==1,"menu share once");
    check(ap.contains("host.tools(track)"),"audio tools menu kept");
    check(ap.contains("PlaybackGuard.register"),"guard register kept");
    check(ap.contains("pauseForBackground"),"background pause kept");
    check(ap.contains("nextPlayerSpeed"),"speed kept");
    check(ap.contains("setVolume"),"volume kept");
    check(!ap.contains("E84FA3"),"no pink");
    System.out.println("Ui11436Test OK "+n+" checks");
  }
}
