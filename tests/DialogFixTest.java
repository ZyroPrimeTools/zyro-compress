package com.zyro.compress;
public final class DialogFixTest {
 static int passed=0;
 static void check(boolean c,String n){if(!c)throw new AssertionError("FAIL: "+n);passed++;}
 static String read(String p)throws Exception{return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(p)),java.nio.charset.StandardCharsets.UTF_8);}
 public static void main(String[] a)throws Exception{
  String s=read("app/src/main/java/com/zyro/compress/Screens.java");
  // Info sheets (Close, no action) must not get a duplicate Cancel.
  check(s.contains("if (onPositive != null) {"),"cancel only with real confirm action");
  check(!s.contains("\"Changelog\""),"changelog history removed");
  check(s.contains("\"Close\", null)"),"licenses info sheet");
  // Changelog current: newest version first.
  check(Logic.CHANGELOG_LINES[77].startsWith("v1.14.3"),"changelog current first");
  check(!s.contains("boolean latest = i == 0"),"changelog history gone");
  System.out.println("DialogFixTest: "+passed+" passed");
 }
}
