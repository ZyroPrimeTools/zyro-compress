package com.zyro.compress;
public final class Ui183Test {
 static int passed=0;
 static void check(boolean c,String n){if(!c)throw new AssertionError("FAIL: "+n);passed++;}
 static String read(String p)throws Exception{return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(p)),java.nio.charset.StandardCharsets.UTF_8);}
 public static void main(String[] a)throws Exception{
  String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
  String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
  String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
  String store=read("app/src/main/java/com/zyro/compress/Store.java");
  String logic=read("app/src/main/java/com/zyro/compress/Logic.java");
  String gradle=read("app/build.gradle");
  String manifest=read("app/src/main/AndroidManifest.xml");
  check(java.util.Arrays.equals(Logic.HISTORY_TYPES,new String[]{"Video","Audio","Image","GIF"}),"exact media tabs");
  check(Logic.FILES_FILTER_COUNT==4&&Logic.FILES_FILTER_COLUMNS==4&&Logic.filesFilterRows()==1,"four tabs one row");
  check(Logic.filesChipLabelFits(320)&&Logic.filesChipLabelFits(360)&&Logic.filesChipLabelFits(412),"tab labels fit");
  check("Video".equals(Logic.historyType("a.mp4")),"video type");
  check("Audio".equals(Logic.historyType("a.m4a")),"audio type");
  check("Image".equals(Logic.historyType("a.jpg")),"image type");
  check("GIF".equals(Logic.historyType("a.gif")),"gif type");
  check(Logic.filesMediaMatches("a.mp4","Quick","Video")&&!Logic.filesMediaMatches("a.mp4","Quick","Audio"),"video filter actual");
  check(Logic.filesMediaMatches("a.m4a","Extract Audio","Audio")&&!Logic.filesMediaMatches("a.m4a","Extract Audio","Video"),"audio filter actual");
  check(Logic.filesMediaMatches("a.jpg","Compress Image","Image")&&!Logic.filesMediaMatches("a.jpg","Compress Image","GIF"),"image filter actual");
  check(Logic.filesMediaMatches("a.gif","To GIF","GIF")&&!Logic.filesMediaMatches("a.gif","To GIF","Image"),"gif filter actual");
  check(Logic.filesMediaMatches("old","Extract Audio","Audio"),"old audio rescued");
  check(!logic.contains("No videos yet.")&&!logic.contains("No audio yet.")&&!logic.contains("No images yet.")&&!logic.contains("No GIFs yet."),"all empty lines removed");
  check(!sc.contains("filesEmptyLine"),"no empty headline rendered");
  check("Compress video".equals(Logic.filesCompressLabel("Video")),"video button label");
  check("Compress audio".equals(Logic.filesCompressLabel("Audio")),"audio button label");
  check("Compress image".equals(Logic.filesCompressLabel("Image")),"image button label");
  check("Compress GIF".equals(Logic.filesCompressLabel("GIF")),"gif button label");
  check(sc.contains("historyFiltered(a)"),"files opens output folder");
  check(sc.contains("outputLabelMatches"),"output uses tool labels");
  check(!sc.contains("\"All\", \"Today\", \"This Week\""),"old date tabs gone");
  check(!sc.contains("Nothing here yet"),"old empty line gone");
  check(sc.contains("Ui.FilesEmptyArtView"),"centre empty art");
  check(sc.contains("No finished task.")&&sc.contains("empty.setGravity(Gravity.CENTER)"),"clean finished empty centred");
  check(sc.contains("tool(a, info, \"Extract Audio\")"),"audio action real");
  check(sc.contains("KIND_IMAGE,true")&&sc.contains("ImageScreen.show"),"image picker action");
  check(sc.contains("tool(a, info, \"To GIF\", positionMs)"),"gif action real");
  check(sc.contains("quickPick(a)"),"video action real");
  check(ui.contains("premiumCompressButton"),"premium button component");
  check(ui.contains("new int[]{0xFF2F7CF6, ACCENT_DEEP, 0xFF1557B8}"),"blue gradient step28");
  check(!ui.contains("top gloss"),"button gloss");
  check(!ui.contains("white squeeze"),"button logo removed v1.11.3");
  check(ui.contains("ink\n     * arrow circle")||ui.contains("arrow circle"),"button arrow");
  check(ui.contains("FilesEmptyArtView"),"empty art component");
  check(ui.contains("palette.dark")&&ui.contains("FilesEmptyArtView"),"dark empty card");
  check(ui.contains("0xFFFFC53D"),"white empty card");
  check(main.contains("void pickImage"),"image picker");
  check(main.contains("void compressImage"),"image compressor");
  check(main.contains("imageCompressAcceptable")||read("app/src/main/java/com/zyro/compress/ImageEngine.java").contains("imageCompressAcceptable"),"image never bigger save");
  check(main.contains("entry.tool = q.toolLabel")&&read("app/src/main/java/com/zyro/compress/Logic.java").contains("\"Compress Image\""),"image history");
  check(store.contains("saveImageToGallery"),"image gallery save");
  check(gradle.contains("versionCode 156")&&gradle.contains("1.14.76"),"gradle version");
  check(manifest.contains("versionCode=\"156\"")&&manifest.contains("1.14.76"),"manifest version");
  check(Logic.CHANGELOG_LINES[73].startsWith("v1.14.3"),"changelog first");
  System.out.println("Ui183Test: "+passed+" passed");
 }
}
