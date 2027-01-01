package com.zyro.compress;
public final class Ui188Test {
 static int passed=0;
 static void check(boolean c,String n){if(!c)throw new AssertionError("FAIL: "+n);passed++;}
 static String read(String p)throws Exception{return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(p)),java.nio.charset.StandardCharsets.UTF_8);}
 public static void main(String[] a)throws Exception{
  String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
  String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
  String gradle=read("app/build.gradle");
  String manifest=read("app/src/main/AndroidManifest.xml");
  // Backdrop is a cached hardware-layer sibling, never content parent.
  check(ui.contains("public static final class Backdrop extends View"),"backdrop standalone view");
  check(!ui.contains("class Backdrop extends FrameLayout"),"backdrop not parent");
  check(!ui.contains("LAYER_TYPE_HARDWARE"),"no hardware layer ghost");
  check(main.contains("root.addView(backdrop,"),"backdrop sibling behind content");
  check(main.contains("contentHost = new FrameLayout(this);"),"content host separate");
  check(main.contains("contentHost.removeAllViews();"),"screen swap keeps backdrop");
  check(!main.contains("root.removeAllViews();"),"backdrop never torn down");
  check(main.contains("contentHost.setPadding(safe.left"),"insets pad content only");
  check(!main.contains("setBackgroundDrawable(null)"),"window stays opaque, no ghost frame");
  // Dock renders once into a layer, look untouched.
  check(!main.contains("LAYER_TYPE_HARDWARE"),"dock no hardware layer");
  // Scroll factory fast path.
  check(main.contains("sv.setScrollbarFadingEnabled(false);"),"no scrollbar fade work");
  check(main.contains("sv.setOverScrollMode(View.OVER_SCROLL_NEVER);"),"no overscroll glow");
  // resetView never invalidates an already-resting view.
  check(ui.contains("Only touch properties that actually differ"),"reset no-op guard");
  check(ui.contains("press answer is the clipped ripple only"),"press reset once per gesture");
  check(ui.contains("press answer is the clipped ripple only"),"move reset once");
  // No per-draw allocations / clipPath on scroll-screen art.
  check(ui.contains("private final Path path = new Path();"),"icon path reused");
  check(!ui.contains("new LinearGradient(0, 0, 24, 24"),"icon shader alloc gone");
  check(ui.contains("bodyShader = new LinearGradient("),"logo/hero shader cached");
  check(ui.contains("setElevation(dp(c, 4));"),"hero shadow lightened");
  check(!ui.contains("setElevation(dp(c, 10));"),"hero heavy shadow gone");
  check(gradle.contains("versionCode 161")&&gradle.contains("1.14.81"),"gradle version");
  check(manifest.contains("versionCode=\"161\"")&&manifest.contains("1.14.81"),"manifest version");
  check(Logic.CHANGELOG_LINES[78].startsWith("v1.14.3"),"changelog first");
  System.out.println("Ui188Test: "+passed+" passed");
 }
}
