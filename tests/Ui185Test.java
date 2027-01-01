package com.zyro.compress;
public final class Ui185Test {
 static int passed=0;
 static void check(boolean c,String n){if(!c)throw new AssertionError("FAIL: "+n);passed++;}
 static String read(String p)throws Exception{return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(p)),java.nio.charset.StandardCharsets.UTF_8);}
 public static void main(String[] a)throws Exception{
  String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
  String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
  String logic=read("app/src/main/java/com/zyro/compress/Logic.java");
  String gradle=read("app/build.gradle");
  String manifest=read("app/src/main/AndroidManifest.xml");
  check(!logic.contains("No videos yet."),"video line removed");
  check(!logic.contains("No audio yet."),"audio line removed");
  check(!logic.contains("No images yet."),"image line removed");
  check(!logic.contains("No GIFs yet."),"gif line removed");
  check(!logic.contains("filesEmptyLine"),"empty line logic removed");
  check(!sc.contains("filesEmptyLine"),"empty headline not rendered");
  check(sc.contains("No finished task."),"finished empty line");
  check(sc.contains("empty.addView(art);"),"illustration kept");
  check(sc.contains("Ui.iconAction"),"icon action kept");
  check("Compress video".equals(Logic.filesCompressLabel("Video")),"video label");
  check("Compress audio".equals(Logic.filesCompressLabel("Audio")),"audio label");
  check("Compress image".equals(Logic.filesCompressLabel("Image")),"image label");
  check("Compress GIF".equals(Logic.filesCompressLabel("GIF")),"gif label");
  check(ui.contains("exact no-line preview shape"),"exact preview button");
  check(ui.contains("blue gradient pill"),"hairline highlight");
  check(ui.contains("GradientDrawable surface = new GradientDrawable("),"button hairline stroke");
  check(!ui.contains("0x52FFFFFF"),"stronger top gloss");
  check(ui.contains("button.setElevation(dp(c, 3))"),"premium soft shadow");
  check(ui.contains("0x732F7CF6"),"blue shadow tint step28");
  check(!ui.contains("markSurface"),"button logo circle removed v1.11.3");
  check(ui.contains("Balanced empty slot"),"balanced slot v1.11.3");
  check(ui.contains("arrowSurface"),"polished arrow circle");
  check(ui.contains("new int[]{0xFF272C37, INK}"),"ink arrow gradient");
  check(ui.contains("text.setLetterSpacing(0.01f)"),"label polish");
  check(ui.contains("Same in both themes"),"both themes");
  check(ui.contains("palette.dark")&&ui.contains("FilesEmptyArtView"),"dark empty card kept");
  check(ui.contains("0xFFFFC53D"),"white empty card kept");
  check(gradle.contains("versionCode 156")&&gradle.contains("1.14.76"),"gradle version");
  check(manifest.contains("versionCode=\"156\"")&&manifest.contains("1.14.76"),"manifest version");
  check(Logic.CHANGELOG_LINES[73].startsWith("v1.14.3"),"changelog first");
  System.out.println("Ui185Test: "+passed+" passed");
 }
}
