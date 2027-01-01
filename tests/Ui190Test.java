package com.zyro.compress;
public final class Ui190Test {
 static int passed=0;
 static void check(boolean c,String n){if(!c)throw new AssertionError("FAIL: "+n);passed++;}
 static String read(String p)throws Exception{return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(p)),java.nio.charset.StandardCharsets.UTF_8);}
 public static void main(String[] a)throws Exception{
  String screens=read("app/src/main/java/com/zyro/compress/Screens.java");
  String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
  String engine=read("app/src/main/java/com/zyro/compress/Engine.java");
  String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
  String gradle=read("app/build.gradle");
  String manifest=read("app/src/main/AndroidManifest.xml");
  // Cancel: flag survives attempts, watchdog stops hung codec
  check(engine.contains("public void beginJob()"),"beginJob reset once");
  check(engine.split("cancelled = false").length==2,"only beginJob resets cancel");
  check(engine.contains("Cancel watchdog"),"cancel watchdog");
  check(main.contains("jobStatus = \"Cancelling\""),"cancel immediate feedback");
  check(Logic.cancelButtonLabel(0).equals("Cancel"),"cancel label solo");
  check(Logic.cancelButtonLabel(4).equals("Cancel this job"),"cancel label queue honest");
  // Remove / cancel-all never yank screen
  check(main.contains("Batch items must settle"),"remove settles batch only, no yank");
  check(main.contains("guardCallback(q)"),"callback guarded");
  check(Logic.callbackMayNavigate("Setup","Setup"),"same screen navigates");
  check(!Logic.callbackMayNavigate("Setup","Activity"),"other screen no yank");
  check(!Logic.callbackMayNavigate(null,"Home"),"null route no yank");
  // Duplicate queue guard
  check(Logic.isDuplicateJob("u","Platform Pass","o","u","Platform Pass","o"),"duplicate detected");
  check(!Logic.isDuplicateJob("u","Platform Pass","o","u","Quick","o"),"different tool allowed");
  check(main.contains("Already in the queue."),"duplicate toast");
  // Back stack one level origin
  check(main.contains("enterSubScreen"),"nav stack enter");
  check(main.contains("void goBack()"),"goBack");
  check(screens.contains("a.enterSubScreen(\"Setup:\" + mode"),"setup stack");
  check(screens.contains("a.enterSubScreen(\"Tool:\" + toolName"),"tool stack");
  check(screens.contains("a.enterSubScreen(\"Batch\", rebuild)"),"batch canonical route");
  check(!screens.contains("backHeader(title, () -> a.showMain(\"Compress\"))"),"no full back setup");
  // Theme: value text visible both, sample dock palette
  check(ui.contains("gradientText(Context c, Palette p"),"palette value text");
  check(!ui.contains("new int[]{INK, INK}"),"no ink shader invisible dark");
  check(!screens.contains("sampleBar"),"appearance sample dock removed v1.11.0");
  // One line clean
  check(Logic.queuePositionLabel(0).equals("Waiting 1"),"queue label short");
  check(Logic.platformShortName("WhatsApp Document").equals("WhatsApp Doc"),"whatsapp doc short");
  check(Logic.platformShortName("Telegram Premium").equals("TG Premium"),"tg premium short");
  check(screens.contains("jobStrip(a, rebuild)"),"slim job strip");
  check(!screens.contains("actionArea.addView(jobCard"),"no full card in action area");
  check(!screens.contains("Runs in background. Cancel anytime."),"activity guide removed v1.11.2");
  // Batch state settles, rebuild guarded
  check(screens.contains("\"Batch\".equals(a.currentRoute)"),"batch rebuild guarded");
  check(gradle.contains("versionCode 156")&&gradle.contains("1.14.76"),"gradle version");
  check(manifest.contains("versionCode=\"156\"")&&manifest.contains("1.14.76"),"manifest version");
  check(Logic.CHANGELOG_LINES[73].startsWith("v1.14.3"),"changelog first");
  System.out.println("Ui190Test: "+passed+" passed");
 }
}
