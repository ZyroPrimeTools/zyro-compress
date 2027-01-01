package com.zyro.compress;
import java.nio.file.*;
public class Ui1130Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  static int count(String s,String n){int c=0,i=0;while((i=s.indexOf(n,i))>=0){c++;i+=n.length();}return c;}
  public static void main(String[]a)throws Exception{
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String s=read("app/src/main/java/com/zyro/compress/Screens.java");
    String fm=read("app/src/main/java/com/zyro/compress/FileManager.java");
    String mf=read("app/src/main/AndroidManifest.xml");
    // Typed manager every tool, no default system picker
    check(main.contains("openManagerPicker(\"Select video\", FileManager.KIND_VIDEO"),"video tools manager videos");
    check(main.contains("openManagerPicker(\"Select audio\", FileManager.KIND_AUDIO"),"audio tools manager audio");
    check(main.contains("openManagerPicker(\"Select image\", FileManager.KIND_IMAGE"),"image tool manager images");
    check(main.contains("openManagerPicker(\"Select videos\", FileManager.KIND_VIDEO,\n            true"),"batch multi videos");
    check(s.contains("openPicker(a, \"Audio Merger\", true, true"),"audio merge multi audio");
    check(s.contains("openPickerVideo(a, \"Video Merger\", true"),"video merge multi video");
    check(read("app/src/main/java/com/zyro/compress/BatchAudioScreen.java").contains("a.pickVideos("),"batch audio multi video input");
    check(s.contains("FileManager.createTyped"),"typed manager routes");
    // Step 26: media device fallback + preset import are the
    // only two system document pickers, both explicit.
    check(count(main,"new Intent(Intent.ACTION_OPEN_DOCUMENT)")==2
        &&main.contains("openPresetDocument")
        &&main.contains("ACTION_CREATE_DOCUMENT"),"explicit document pickers only");
    check(main.contains("void systemPick(")&&fm.contains("a.systemPick(mime, multi"),"device fallback explicit");
    // Image manager
    check(fm.contains("KIND_IMAGE")&&fm.contains("MediaStore.Images.Media"),"image query");
    check(fm.contains("\"Recent\", \"Videos\", \"Audio\", \"Images\", \"Folders\""),"browse images tab");
    check(mf.contains("READ_MEDIA_IMAGES"),"image permission");
    check(fm.contains("showGalleryPreview"),"image preview");
    // Device option top
    check(fm.contains("\"Device\"")&&fm.contains("Use device file manager"),"device pill labelled");
    check(fm.contains("kind == KIND_VIDEO ? \"video/*\""),"device mime by type");
    // Back step by step
    check(main.contains("consumeLocalBack()")&&main.contains("setLocalBackHandler"),"local back steps");
    check(main.contains("if (!navigatingBack) navStack.clear()"),"back rebuild keeps stack");
    check(main.contains("\"Home\".equals(currentRoute) && navStack.isEmpty()"),"only home exits");
    check(fm.contains("boolean handleBack()")&&fm.contains("bucketFilter = null")&&fm.contains("selected.clear()"),"manager folder selection back");
    check(s.contains("showDirection[0] = -1;"),"finished back to manager slides left");
    check(s.contains("openSettingsSub")&&s.contains("\"SettingsSub:\" + name"),"settings sub stack");
    check(s.contains("openSettingsSub(a, \"Privacy\"")&&s.contains("\"SettingsSub:Presets\""),"privacy presets stack");
    check(s.contains("enterSubScreen(\"Result:\" + data.outputUri"),"result stack");
    check(s.contains("\"Picker:\" + kind")&&s.contains("\"Setup:\" + mode")&&s.contains("\"Tool:\" + toolName"),"unique routes");
    check(!s.contains("setBackRoute(\"Result\"")&&!s.contains("setBackRoute(\"SettingsSub\""),"no generic back collapse");
    check(main.contains("dialog.setCancelable(true)")&&s.contains("dialog.setCancelable(true)")&&fm.contains("dialog.setCancelable(true)"),"dialogs back dismiss");
    check(read("app/build.gradle").contains("versionCode 158"),"vc70");
    check(mf.contains("versionCode=\"158\"")&&mf.contains("1.14.78"),"manifest v1.13.5");
    check(Logic.CHANGELOG_LINES[75].startsWith("v1.14.3"),"changelog");
    System.out.println("Ui1130Test: "+n+" passed");
  }
}
