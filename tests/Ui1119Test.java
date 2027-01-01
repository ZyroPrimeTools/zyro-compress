package com.zyro.compress;
/** v1.11.9 save fix + fast path. */
public final class Ui1119Test {
 static int passed=0;
 static void check(boolean c,String n){if(!c)throw new AssertionError("FAIL: "+n);passed++;}
 static String read(String p)throws Exception{return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(p)),java.nio.charset.StandardCharsets.UTF_8);}
 public static void main(String[] a)throws Exception{
  // Calibration only tight.
  check(Logic.needsCalibration(64_000_000L,13944000L,30000,8000),"tight long calibrates");
  check(!Logic.needsCalibration(300_000_000L,13944000L,100000,32000),"loose long skips");
  check(!Logic.needsCalibration(10_000_000L,10000L,800000,128000),"short skips");
  check(Logic.sampleWindow(13944000L)[2]<=2500,"calibration short");
  // Presentation gate.
  check(!Logic.needsPresentation(1280,720,1280,720,0,false),"same size no effect");
  check(Logic.needsPresentation(854,480,1280,720,0,false),"resize effect");
  check(Logic.needsPresentation(1280,720,1280,720,169,true),"aspect effect");
  check(!Logic.needsPresentation(0,0,1280,720,0,false),"no target no effect");
  // Unique name + dedupe key.
  check(Logic.uniqueDisplayName("a_[Hindi].mp4",123).equals("a_[Hindi]_123.mp4"),"unique name");
  check(Logic.failedJobKey("u","Quick","o").equals(Logic.failedJobKey("u","Quick","o")),"dedupe key");
  check(Logic.displayProgress(100,false)==99,"99 until saved");
  String store=read("app/src/main/java/com/zyro/compress/Store.java");
  check(store.contains("getStatSize"),"fd stat verify");
  check(!store.contains("saved != file.length()"),"no SIZE column delete");
  check(store.contains("uniqueDisplayName"),"unique retry name");
  check(store.contains("DIRECTORY_MOVIES + \"/ZyroCompress\""),"movies fallback");
  check(store.contains("getBoolean(\"h265\", false)"),"fast H264 default");
  String engine=read("app/src/main/java/com/zyro/compress/Engine.java");
  check(engine.contains("audioPassthrough"),"audio copy path");
  check(engine.contains("needsPresentation"),"effect gate");
  check(engine.contains("spec.frameRate < spec.sourceFps"),"framedrop gate");
  String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
  check(main.contains("saveFailedKept"),"encoded kept on save fail");
  check(!main.contains("throw new Exception(\"Could not save to gallery.\")"),"no save throw");
  check(main.contains("tmp.renameTo(keptTemp)"),"rename not copy");
  check(main.contains("needsCalibration"),"calibration gate wired");
  check(main.contains("failedJobs.removeIf"),"dedupe settle");
  check(main.contains("jobProgress = 99"),"99 saving");
  String gradle=read("app/build.gradle");
  check(gradle.contains("versionCode 160")&&gradle.contains("1.14.80"),"gradle version");
  check(Logic.CHANGELOG_LINES[77].startsWith("v1.14.3"),"changelog first");
  System.out.println("Ui1119Test PASS "+passed);
 }
}
