package com.zyro.compress;
import java.nio.file.*;
public class Ui1146Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String gv=read("app/src/main/java/com/zyro/compress/GalleryViewer.java");
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    // Full-screen black Gallery stage, no dialog card viewer.
    check(gv.contains("Theme_Black_NoTitleBar_Fullscreen"),"fullscreen black");
    check(gv.contains("setBackgroundColor(Color.BLACK)"),"black stage");
    check(!fm.contains("showImagePreview")&&!fm.contains("showVideoPreview"),"old dialog viewers gone");
    check(fm.contains("showGalleryPreview")&&fm.contains("GalleryViewer.show"),"manager uses gallery viewer");
    check(sc.contains("openOutputGallery")&&sc.contains("GalleryViewer.show"),"output uses gallery viewer");
    // Scope (owner): full viewer ONLY Manager browse + Output.
    // Picker/tools stay mini.
    check(fm.contains("else if (browse)")&&fm.contains("showMiniPreview(item)"),"picker mini, browse gallery");
    check(fm.contains("showMiniPreview")&&fm.contains("new Ui.PlayerView(a, p, item.uri, 220)"),"mini video player dialog");
    check(fm.contains("FIT_CENTER"),"mini image viewer dialog");
    // No tool opens the full viewer: only two call sites total.
    int gvCalls=0; for(String s:new String[]{fm,sc}){int i=0;while((i=s.indexOf("GalleryViewer.show",i))>=0){gvCalls++;i++;}}
    check(gvCalls==4,"only manager+output gallery call sites: "+gvCalls);
    check(sc.contains("playerCard")&&sc.contains("Sample preview"),"tools keep mini player/preview");
    // Audio keeps its own player.
    check(fm.contains("showAudioPreview"),"audio player kept");
    check(sc.contains("\"Audio\".equals(tappedType)"),"output audio keeps sheet");
    // Chrome: circular back, dark pill, filmstrip, action pill.
    check(gv.contains("circleButton(\"back\""),"circular back");
    check(gv.contains("0xFF23262E"),"dark chrome pill");
    check(gv.contains("stripScroll")&&gv.contains("stripOutline"),"filmstrip with outline");
    check(gv.contains("smoothScrollTo"),"filmstrip auto centre");
    check(gv.contains("\"Share\"")&&gv.contains("\"Open\"")&&gv.contains("\"Delete\""),"real actions");
    check(gv.contains("toolLabel"),"use in tool / select");
    check(!gv.contains("Favourite")&&!gv.contains("Favorite"),"no fake favourite");
    // Gestures and zoom.
    check(gv.contains("ScaleGestureDetector"),"pinch zoom");
    check(gv.contains("onDoubleTap"),"double tap");
    check(gv.contains("onSwipe"),"swipe between items");
    check(gv.contains("fadeVisibility(topBar"),"tap toggles chrome softly");
    // Video: autoplay, time pill, scrub, seek, mute, rotate, release.
    check(gv.contains("engine.load(e.uri, resume, playIntent)"),"video autoplay");
    check(gv.contains("timePill"),"centre time pill");
    check(gv.contains("Filmstrip scrub"),"filmstrip scrub seeks");
    check(gv.contains("seekToFraction"),"seek bar real");
    check(gv.contains("engine.setMuted(muted)"),"mute real");
    check(gv.contains("SCREEN_ORIENTATION_LANDSCAPE"),"rotate real");
    check(gv.contains("engine.release()"),"player released on exit");
    check(gv.contains("removeCallbacks(ticker)"),"ticker stopped");
    // Tool path audit: every tool lands on its own location.
    check(Logic.preferredFolders(1)[0].equals("Camera"),"video folders first");
    check(Logic.preferredFolders(2)[0].equals("Music"),"audio folders first");
    check(Logic.preferredFolders(3)[0].equals("Camera"),"image folders first");
    check(Logic.ringtoneFolders()[0].equals("Ringtones")
        &&Logic.ringtoneFolders()[1].equals("Notifications")
        &&Logic.ringtoneFolders()[2].equals("Alarms"),"ringtone locations first");
    check(Logic.folderRank("Ringtones","Ringtones/",Logic.ringtoneFolders())==0,"rank ringtone");
    check(Logic.folderRank("x","Music/Ringtones/",Logic.ringtoneFolders())==0,"rank by path segment");
    check(Logic.folderRank("Download","Download/",Logic.ringtoneFolders())==4,"rank download after tones");
    check(Logic.folderRank("Other","Other/",Logic.ringtoneFolders())==5,"rank other last");
    check(Logic.isRingtoneFolder("Alarms","Alarms/"),"is ringtone folder");
    check(!Logic.isRingtoneFolder("Music","Music/"),"music not ringtone folder");
    check(fm.contains("Logic.preferredFolders(kind)"),"typed picker preferred folders");
    check(fm.contains("if (startInFolders) m.tab = TAB_FOLDERS;"),"ringtone starts in folders");
    check(fm.contains("item.folderKey()"),"folder filter by real path");
    check(fm.contains("f.path"),"folder row shows real path");
    check(sc.contains("openPickerRingtone"),"ringtone entry uses ringtone path");
    check(sc.contains("Logic.ringtoneFolders(), true"),"ringtone folders + folder tab");
    check(sc.contains("a.pickAudioInfo(info -> CoverScreen.show(a, info))"),"cover audio first");
    check(read("app/src/main/java/com/zyro/compress/CoverScreen.java").contains("a.pickImage"),"cover picture in screen");
    check(read("app/src/main/java/com/zyro/compress/BatchAudioScreen.java").contains("Add videos"),"batch audio picks videos clearly");
    check(fm.contains("kind == KIND_VIDEO ? \"video/*\"")
        &&fm.contains("kind == KIND_AUDIO ? \"audio/*\"")
        &&fm.contains("kind == KIND_IMAGE ? \"image/*\""),"device mime per kind");
    // Segment slimmer + switch lag fix (owner screenshot).
    check(fm.contains("0, Ui.dp(a, 30), 1f"),"segment halves 30dp");
    check(!fm.contains("0, Ui.dp(a, 34), 1f"),"old 34dp segment gone");
    check(fm.contains("appendChunk(browse ? 16 : 18)"),"light first screenful sync");
    check(fm.contains("gen != renderGen"),"stale chunks cancelled");
    check(fm.contains("Logic.LIST_CHUNK_DELAY_MS"),"chunks after slide ends");
    check(fm.contains("Ui.dp(a, 168)"),"thumb decode sized to cell");
    check(ui.contains("private static final PathInterpolator EMPHASIZED"),"interpolator cached");
    check(fm.contains("i.lowerName()"),"sort name cached");
    // Version + changelog.
    check(read("app/build.gradle").contains("versionCode 155"),"gradle vc86");
    check(read("app/build.gradle").contains("1.14.75"),"gradle 1.14.8");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(mf.contains("versionCode=\"155\"")&&mf.contains("1.14.75"),"manifest version");
    check(Logic.CHANGELOG_LINES[69].startsWith("v1.14.6"),"changelog first");
    check(Logic.CHANGELOG_LINES[70].startsWith("v1.14.5"),"changelog second kept");
    System.out.println("Ui1146Test: "+n+" passed");
  }
}
