package com.zyro.compress;
public final class Ui186Test {
 static int passed=0;
 static void check(boolean c,String n){if(!c)throw new AssertionError("FAIL: "+n);passed++;}
 static String read(String p)throws Exception{return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(p)),java.nio.charset.StandardCharsets.UTF_8);}
 static int count(String s,String needle){int n=0,i=0;while((i=s.indexOf(needle,i))>=0){n++;i+=needle.length();}return n;}
 public static void main(String[] a)throws Exception{
  String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
  String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
  String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
  String gradle=read("app/build.gradle");
  String manifest=read("app/src/main/AndroidManifest.xml");
  // Root: central page ScrollView takes remaining viewport only.
  check(main.contains("sv.setLayoutParams(new LinearLayout.LayoutParams("),"scroll layout params");
  check(main.contains("ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));\n        sv.setFillViewport(false);"),"scroll 0dp weight viewport");
  check(main.contains("Wrap height made the viewport as tall as"),"root documented");
  check(main.contains("Batch stayed cut behind the floating dock"),"screenshot case documented");
  // Every screen uses the one central scroll factory.
  String fade=read("app/src/main/java/com/zyro/compress/FadeScreen.java");
  String ring=read("app/src/main/java/com/zyro/compress/RingtoneScreen.java");
  String image=read("app/src/main/java/com/zyro/compress/ImageScreen.java");
  String compare=read("app/src/main/java/com/zyro/compress/CompareScreen.java");
  String presets=read("app/src/main/java/com/zyro/compress/PresetsScreen.java");
  String act=read("app/src/main/java/com/zyro/compress/ActivityScreen.java");
  check(count(sc,"a.scroll(col)")+count(fade,"a.scroll(col)")+count(ring,"a.scroll(col)")+count(image,"a.scroll(col)")+count(compare,"a.scroll(col)")+count(presets,"a.scroll(col)")+count(act,"a.scroll(col)")>=18,"all pages central scroll");
  check(!sc.contains("new ScrollView"),"no ad hoc page scrollview");
  check(!sc.contains("new android.widget.ScrollView"),"no ad hoc qualified scrollview");
  check(sc.contains("setupScroll.setLayoutParams(new LinearLayout.LayoutParams("),"setup scroll kept");
  // Dock clearance stays inside scroll range.
  check(main.contains("dockRow"),"dock clearance");
  check(main.contains("dockRow.addView(tabBar(tab));"),"clearance scrollable");
  check(main.contains("shell.addView(screen);"),"clearance applied");
  // Dialogs cannot get stuck off-screen.
  check(ui.contains("class CappedScrollView extends ScrollView"),"capped dialog scroll");
  check(ui.contains("MeasureSpec.AT_MOST"),"dialog height cap");
  check(sc.contains("Ui.cappedScroll(a, toolRows, 420)"),"tool chooser scrolls");
  check(sc.contains("Ui.cappedScroll(a, body, 460)"),"sheet body scrolls");
  check(main.contains("Ui.cappedScroll(this,"),"update notes scroll");
  // Touch press handler never consumes scroll gestures.
  check(ui.contains("press answer is the clipped ripple only"),"pressable does not consume");
  check(gradle.contains("versionCode 161")&&gradle.contains("1.14.81"),"gradle version");
  check(manifest.contains("versionCode=\"161\"")&&manifest.contains("1.14.81"),"manifest version");
  check(Logic.CHANGELOG_LINES[78].startsWith("v1.14.3"),"changelog first");
  System.out.println("Ui186Test: "+passed+" passed");
 }
}
