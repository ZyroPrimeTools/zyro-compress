package com.zyro.compress;
public final class Ui175Test {
 static int passed=0;
 static void check(boolean c,String n){if(!c)throw new AssertionError("FAIL: "+n);passed++;}
 static String read(String p)throws Exception{return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(p)),java.nio.charset.StandardCharsets.UTF_8);}
 public static void main(String[] a)throws Exception{
  String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
  String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
  check(sc.contains("outputChipScroll"),"output tool chips");
  check(!sc.contains("\"Compressed\", \"Tools\""),"compressed tools chips gone");
  check(!sc.contains("Nothing selected yet"),"scan nothing card gone");
  check(!sc.contains("Select shown"),"select shown gone");
  check(!sc.contains("sectionLabel(a, a.palette, \"Size\")"),"scan size section gone");
  check(Logic.FILES_FILTER_COUNT==4 && Logic.filesFilterRows()==1,"files one row");
  check(Logic.PAGE_BOTTOM_PAD_DP>=28,"bottom clearance");
  check(Logic.shouldRetrySmaller(10_000_000,10_000_000),"equal retries");
  check(Logic.shouldRetrySmaller(12_000_000,10_000_000),"bigger retries");
  check(!Logic.shouldRetrySmaller(8_000_000,10_000_000),"smaller keeps");
  check(Logic.smallerRetryVideoBitrate(2_000_000,128_000,12_000_000,10_000_000)<2_000_000,"video retry lower");
  check(Logic.smallerRetryAudioBitrate(320_000,12_000_000,10_000_000)<320_000,"audio retry lower");
  check(main.contains("smallerTries < 2"),"two smaller retries");
  check(main.contains("compressMode"),"all compress modes guarded");
  check(sc.contains("spec.neverBigger = true"),"setup never bigger");
  System.out.println("Ui175Test: "+passed+" passed");
 }
}
