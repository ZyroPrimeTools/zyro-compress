package com.zyro.compress;
import java.nio.file.*;
public class Step29Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    // Frame step logic
    check(Logic.frameStepMs(30)==33,"frame 30fps");
    check(Logic.frameStepMs(60)==17,"frame 60fps");
    check(Logic.frameStepMs(24)==42,"frame 24fps");
    check(Logic.frameStepMs(0)==33,"frame unknown 30");
    check(Logic.frameStepMs(999)==33,"frame absurd 30");
    check(Logic.frameStepTarget(1000,30,1,10000)==1033,"step fwd");
    check(Logic.frameStepTarget(1000,30,-1,10000)==967,"step back");
    check(Logic.frameStepTarget(10,30,-1,10000)==0,"step clamp start");
    check(Logic.frameStepTarget(9990,30,1,10000)==10000,"step clamp end");
    // Resume logic
    check(Logic.resumePositionMs(30000,120000)==30000,"resume mid");
    check(Logic.resumePositionMs(3000,120000)==0,"no resume start");
    check(Logic.resumePositionMs(118000,120000)==0,"no resume end");
    check(Logic.resumePositionMs(115000,120000)==0,"no resume 95pct");
    check(Logic.resumePositionMs(30000,0)==0,"no resume unknown dur");
    check(Logic.resumePositionMs(-5,120000)==0,"no resume negative");
    // Fit modes
    check(Logic.nextFitMode(0)==1&&Logic.nextFitMode(1)==2
      &&Logic.nextFitMode(2)==0&&Logic.nextFitMode(9)==0,"fit cycle");
    check("Fit".equals(Logic.fitModeLabel(0))
      &&"Fill".equals(Logic.fitModeLabel(1))
      &&"Zoom".equals(Logic.fitModeLabel(2)),"fit labels");
    int[] fit=Logic.playerSurfaceSize(1080,1920,1920,1080,0);
    check(fit[0]==1080&&fit[1]==608,"fit landscape in portrait");
    int[] fill=Logic.playerSurfaceSize(1080,1920,1920,1080,1);
    check(fill[1]==1920&&fill[0]>1080,"fill covers");
    int[] zoom=Logic.playerSurfaceSize(1080,1920,1920,1080,2);
    check(zoom[0]>fill[0]&&zoom[1]>fill[1],"zoom bigger");
    int[] port=Logic.playerSurfaceSize(1080,1920,1080,1920,0);
    check(port[0]==1080&&port[1]==1920,"fit portrait exact");
    int[] unk=Logic.playerSurfaceSize(1080,1920,0,0,0);
    check(unk[0]==1080&&unk[1]==1920,"unknown size stage");
    // Gesture level
    check(Logic.gestureLevel(0.5f,0.25f)==0.75f,"gesture up");
    check(Logic.gestureLevel(0.5f,-0.75f)==0f,"gesture clamp low");
    check(Logic.gestureLevel(0.9f,0.5f)==1f,"gesture clamp high");
    // Error text plain, no codes
    check(Logic.playerErrorText(3003).contains("not supported"),"err format");
    check(Logic.playerErrorText(4004).contains("cannot decode"),"err decode");
    check(Logic.playerErrorText(2005).contains("moved or deleted"),"err missing");
    check(Logic.playerErrorText(6000).contains("protected"),"err drm");
    check(Logic.playerErrorText(9999).equals("Could not play that video."),"err generic");
    // Codec + HDR + track labels
    check("H.264".equals(Logic.codecLabel("video/avc")),"codec avc");
    check("H.265".equals(Logic.codecLabel("video/hevc")),"codec hevc");
    check("AV1".equals(Logic.codecLabel("video/av01")),"codec av1");
    check("AAC".equals(Logic.codecLabel("audio/mp4a-latm")),"codec aac");
    check("Unknown codec".equals(Logic.codecLabel(null)),"codec unknown");
    check("HDR10 (PQ)".equals(Logic.hdrLabel(6,6)),"hdr pq");
    check("HLG HDR".equals(Logic.hdrLabel(7,6)),"hdr hlg");
    check("BT.2020".equals(Logic.hdrLabel(0,6)),"hdr bt2020");
    check("".equals(Logic.hdrLabel(0,0)),"sdr no claim");
    check(Logic.trackLabel("en",null,0,true).contains("en"),"track lang");
    check(Logic.trackLabel(null,"English",0,false).equals("English"),"track name");
    check(Logic.trackLabel(null,null,1,true).equals("Audio 2"),"track fallback");
    // Registry video menu complete (Step 28 base reused)
    boolean[] seen=new boolean[13];
    String[] want={"compressVideo","platform","custom","batch",
      "videoCutter","videoMerger","videoSpeed","codec","resize",
      "videoConverter","batchAudio","gif","compare"};
    for(String[] row:Logic.playerTools("video"))
      for(int i=0;i<want.length;i++)
        if(want[i].equals(row[0]))seen[i]=true;
    for(int i=0;i<want.length;i++)check(seen[i],"menu "+want[i]);
    // Engine source: ExoPlayer stable, guard authority
    String eng=read("app/src/main/java/com/zyro/compress/VideoPlayerEngine.java");
    check(eng.contains("ExoPlayer.Builder"),"exoplayer builder");
    check(eng.contains("SeekParameters.EXACT"),"exact seek");
    check(eng.contains("setHandleAudioBecomingNoisy(false)"),"guard noisy authority");
    check(eng.contains("setAudioAttributes(attrs, false)"),"guard focus authority");
    check(eng.contains("TrackSelectionOverride"),"track override");
    check(eng.contains("onCues"),"subtitle cues");
    check(eng.contains("probeInfo"),"info probe");
    check(eng.contains("player.release()"),"release");
    // GalleryViewer: no VideoView left, all Step 29 UI wired
    String gv=read("app/src/main/java/com/zyro/compress/GalleryViewer.java");
    check(!gv.contains("VideoView"),"no videoview");
    check(!gv.contains("android.media.MediaPlayer"),"no mediaplayer");
    check(gv.contains("VideoPlayerEngine"),"engine used");
    check(gv.contains("Cut from here")||gv.contains("positionTools"),"position tools");
    check(gv.contains("Make smaller"),"make smaller");
    check(gv.contains("Video info"),"info panel");
    check(gv.contains("Audio track"),"audio track menu");
    check(gv.contains("Subtitles"),"subtitle menu");
    check(gv.contains("Lock rotation"),"rotation lock");
    check(gv.contains("Previous frame"),"frame step back");
    check(gv.contains("Next frame"),"frame step fwd");
    check(gv.contains("Brightness "), "brightness gesture");
    check(gv.contains("Volume "), "volume gesture");
    check(gv.contains("hold2x"),"hold 2x");
    check(gv.contains("showSeekPreview"),"seek thumbnail");
    check(gv.contains("resumePosition"),"resume wired");
    check(gv.contains("Try again"),"error retry");
    check(gv.contains("bufferingSpinner"),"loading spinner");
    check(gv.contains("PlaybackGuard.claim"),"guard claim");
    check(gv.contains("backgroundPaused"),"no autoplay background");
    check(gv.contains("engine.release()"),"engine released cleanup");
    check(gv.contains("Ui.dp(a, 48)"),"48dp touch");
    // Screens wiring
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    check(sc.contains("Cut from here"),"cut from here");
    check(sc.contains("Make GIF"),"gif from here");
    check(sc.contains("seedStartMs"),"seed start");
    check(sc.contains("Play result"),"result play");
    check(sc.contains("resultPlayerHost"),"result host");
    check(sc.contains("Store.videoInfo(a, uri)"),"probe zero duration");
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    check(fm.contains("positionTools"),"manager position tools");
    check(fm.contains("supportsMakeSmaller"),"manager make smaller");
    // Held version + feed untouched
    String gradle=read("app/build.gradle");
    check(gradle.contains("versionCode 165")
      &&gradle.contains("1.14.85"),"held version");
    check(gradle.contains("media3-exoplayer:1.11.2"),"exoplayer dep stable");
    check(!gradle.contains("1.12"),"no media3 rc");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(mf.contains("versionCode=\"165\"")
      &&mf.contains("1.14.85"),"manifest held");
    String feed=read("update.json");
    check(feed.contains("\"versionName\": \"1.14.84\""),"feed v1.14.84 published");
    check(Logic.CHANGELOG_LINES[40].startsWith("v1.14.45"),"changelog");
    check(Logic.CHANGELOG_LINES[40].contains("Zayed Ali"),"credit");
    System.out.println("Step29Test: "+n+" checks passed");
  }
}
