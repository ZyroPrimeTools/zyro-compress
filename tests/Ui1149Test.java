package com.zyro.compress;
import java.nio.file.*;
public class Ui1149Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String gv=read("app/src/main/java/com/zyro/compress/GalleryViewer.java");
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String st=read("app/src/main/java/com/zyro/compress/Store.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(gradle.contains("versionCode 155")&&gradle.contains("1.14.75"),"gradle version");
    check(mf.contains("versionCode=\"155\"")&&mf.contains("1.14.75"),"manifest version");
    check(Logic.CHANGELOG_LINES[66].startsWith("v1.14.9"),"changelog first");
    check(Logic.CHANGELOG_LINES[67].startsWith("v1.14.8"),"changelog second kept");
    check(Logic.CHANGELOG_LINES[66].contains("blank dark cells"),"changelog output thumbs");
    check(Logic.CHANGELOG_LINES[66].contains("black screen"),"changelog viewer video");
    // Output thumbs: one-chance 640x360 + video-only retriever
    // is gone; square loadThumbnail, direct sampled decode for
    // stills, retriever frame/art after that.
    check(!st.contains("new Size(640, 360)"),"old thumb size gone");
    check(st.contains("new Size(512, 512)"),"square loadThumbnail");
    check(st.contains("Bitmap still = decodeSampled(context, uri, 512);"),
        "direct sampled decode fallback");
    check(st.contains("public static Bitmap decodeSampled("),
        "decodeSampled helper");
    check(st.indexOf("loadThumbnail(uri, new Size(512, 512)")
        < st.indexOf("decodeSampled(context, uri, 512)"),
        "thumbnailer first, decode fallback second");
    check(st.contains("getFrameAtTime(0,"),"retriever frame at 0");
    check(st.contains("getEmbeddedPicture()"),"cover art fallback");
    // Manager thumbs fall back too, never blank on refusal.
    check(fm.contains("return Store.thumbnail(a, item.uri);"),
        "manager thumb fallback");
    check(!fm.contains("placeholder icon is the truth"),
        "old give-up comment gone");
    // Viewer video: no background on the SurfaceView, no touch
    // overlay sibling, poster until first real frame.
    check(!gv.contains("view.setBackgroundColor(Color.BLACK);\n            view.setContentDescription(e.name);\n            FrameLayout.LayoutParams lp"),
        "no background painted over video surface");
    check(gv.contains("NEVER set a background on"),"surface root cause documented");
    check(!gv.contains("View touch = new View(a);"),"touch overlay removed");
    check(gv.contains("holder.setOnTouchListener"),"gestures on video itself");
    check(gv.contains("onFirstFrame"),
        "poster hides on first frame");
    check(gv.contains("videoPoster.setVisibility(View.GONE)"),
        "poster leaves after rendering starts");
    // Viewer stage loads on its own thread, never queued
    // behind grid/filmstrip thumbnails.
    check(gv.contains("stageExecutor"),"dedicated stage executor");
    check(gv.contains("stageExecutor.execute(() -> {"),
        "stage load on dedicated thread");
    check(gv.contains("stageExecutor.shutdownNow();"),
        "stage executor shut down on close");
    // Original decode last chance is sampled direct decode.
    check(gv.contains("Store.decodeSampled(context, uri, 2048)"),
        "original decode sampled fallback");
    // Output cell fallback icon behind thumb, only visible on
    // real failure, never a blank dark cell.
    check(sc.contains("Fallback icon behind the thumbnail"),
        "output fallback icon");
    check(sc.contains("\"image\" : \"video\""),"fallback icon by type");
    // Scope kept: full viewer only Manager + Output.
    check(fm.contains("GalleryViewer.show"),"manager viewer kept");
    check(sc.contains("GalleryViewer.show"),"output viewer kept");
    System.out.println("Ui1149Test: "+n+" checks passed");
  }
}
