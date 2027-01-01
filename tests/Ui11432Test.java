package com.zyro.compress;
import java.nio.file.*;
import java.util.*;
public class Ui11432Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  static String labels(String kind){
    StringBuilder sb=new StringBuilder();
    for(String[] t:Logic.playerTools(kind))sb.append(t[1]).append("|");
    return sb.toString();
  }
  public static void main(String[]a)throws Exception{
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String ma=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String gv=read("app/src/main/java/com/zyro/compress/GalleryViewer.java");
    String ap=read("app/src/main/java/com/zyro/compress/AudioPlayer.java");
    String st=read("app/src/main/java/com/zyro/compress/Store.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    String upd=read("update.json");
    check(gradle.contains("versionCode 157")&&gradle.contains("1.14.77"),"gradle version");
    check(mf.contains("versionCode=\"157\"")&&mf.contains("1.14.77"),"manifest version");
    check(Logic.CHANGELOG_LINES[45].startsWith("v1.14.32"),"changelog first");
    check(Logic.CHANGELOG_LINES[46].startsWith("v1.14.31"),"audit kept");
    check(Logic.CHANGELOG_LINES[45].contains("Zayed Ali"),"credit");
    check(upd.contains("\"versionName\": \"1.14.76\""),"feed untouched held");
    // tool sets per type, no wrong tools
    String v=labels("video"), au=labels("audio"), im=labels("image");
    check(v.equals("Compress Video|Platform|Custom|Batch|Video Cutter|Video Merger|Video Speed|Video Codec|Resize|Video Converter|Batch Audio|GIF|Compare|"),"video tools step28 "+v);
    check(au.equals("Audio Cutter|Audio Merger|To M4A|Audio Speed|Compress Audio|Volume|Fade|Cover|Ringtone|"),"audio tools step28 "+au);
    check(im.equals("Compress|Resize|Convert|Compare|"),"image tools step28 "+im);
    check(!v.contains("Ringtone")&&!v.contains("Fade"),"no audio tools on video");
    check(!au.contains("GIF")&&!au.contains("Platform"),"no video tools on audio");
    check(!im.contains("GIF")&&!im.contains("Ringtone"),"no wrong tools on image");
    check(Logic.playerTools("other").length==0,"unknown kind empty");
    check(Logic.playerTools(null).length==0,"null kind empty");
    // speed cycle + labels
    check(Logic.nextPlayerSpeed(1f)==1.25f,"speed up");
    check(Logic.nextPlayerSpeed(2f)==0.5f,"speed wraps");
    check(Logic.nextPlayerSpeed(0.5f)==0.75f,"speed step");
    check(Logic.playerSpeedLabel(1f).equals("1x"),"speed label 1");
    check(Logic.playerSpeedLabel(1.25f).equals("1.25x"),"speed label 1.25");
    check(Logic.playerSpeedLabel(0.5f).equals("0.5x"),"speed label 0.5");
    // repeat + queue
    check(Logic.nextRepeatMode(0)==1&&Logic.nextRepeatMode(1)==2&&Logic.nextRepeatMode(2)==0,"repeat cycle");
    check(Logic.repeatLabel(0).equals("Repeat off"),"repeat off label");
    check(Logic.nextQueueIndex(0,3,0)==1,"queue next");
    check(Logic.nextQueueIndex(2,3,0)==-1,"queue stop at end");
    check(Logic.nextQueueIndex(2,3,1)==0,"queue repeat all");
    check(Logic.nextQueueIndex(1,3,2)==1,"queue repeat one");
    check(Logic.nextQueueIndex(0,1,1)==0,"single repeat all");
    check(Logic.restartOnPrevious(5000)&&!Logic.restartOnPrevious(1000),"previous restart rule");
    // audio player pro
    check(ap.contains("getEmbeddedPicture"),"cover art");
    check(ap.contains("PlaybackGuard.register"),"audio guard register");
    check(ap.contains("PlaybackGuard.claim"),"audio guard claim");
    check(ap.contains("pauseForBackground"),"audio background pause");
    check(ap.contains("engine.next()"),"audio queue advance");
    check(ap.contains("restartOnPrevious"),"audio previous rule");
    check(ap.contains("nextPlayerSpeed"),"audio speed");
    check(ap.contains("nextRepeatMode"),"audio repeat");
    check(ap.contains("setVolume"),"audio volume");
    check(ap.contains("host.tools(track)"),"audio tools in top menu");
    check(ap.contains("Ui.SELECTION_BLUE"),"audio samsung blue");
    check(!ap.contains("E84FA3"),"audio no pink");
    check(fm.contains("showProAudio(item)"),"manager audio pro player");
    check(fm.contains("item.audio && browse"),"browse audio routing");
    check(fm.contains("showAudioPreview(item)"),"picker mini kept");
    check(sc.contains("AudioPlayer.show"),"output audio pro player");
    // video/image viewer pro
    check(gv.contains("buildCentreOverlay"),"centre overlay");
    check(gv.contains("scrubPill"),"scrub time pill");
    check(gv.contains("+10s")&&gv.contains("-10s"),"double tap skip labels");
    check(gv.contains("nextPlayerSpeed"),"video speed");
    check(gv.contains("hideChromeLater"),"controls auto hide");
    check(gv.contains("host.tools(e, posMs)"),"viewer tools in top menu");
    check(gv.contains("this.kind = video"),"kind from entry");
    check(!gv.contains("\"Use in tool\""),"use in tool button gone");
    check(gv.contains("zoomAnim.setDuration(240)"),"smooth image zoom");
    check(fm.contains("dateSuffix(it)"),"manager date in meta");
    check(sc.contains("playerTools(a, entry.kind"),"output tools by kind");
    check(fm.contains("playerTools(a, e.kind"),"manager tools by kind");
    // tool dispatch real
    check(sc.contains("static List<GalleryViewer.ToolItem> playerTools"),"playerTools builder");
    check(sc.contains("IMAGE_RESIZE")&&!sc.contains("imageResizeSheet"),"image resize tab");
    check(sc.contains("IMAGE_CONVERT")&&!sc.contains("imageConvertSheet"),"image convert tab");
    check(sc.contains("imageCompare"),"image compare");
    check(ma.contains("imageVariant"),"image variant engine");
    check(st.contains("saveImageVariant"),"image variant save");
    check(sc.contains("fadeScreen(a, uri, positionMs)"),"fade direct");
    check(sc.contains("coverWithAudio(a, uri)"),"cover direct");
    check(sc.contains("ringtoneScreen(a, uri"),"ringtone screen direct step20");
    // viewer scope: exactly two full viewer call sites
    int calls=0; for(String s:new String[]{fm,sc,ma,ap}){
      int i=0; while((i=s.indexOf("GalleryViewer.show",i))>=0){calls++;i++;}
    }
    check(calls==4,"full viewer only manager+output: "+calls);
    System.out.println("Ui11432Test PASS "+n+" checks");
  }
}
