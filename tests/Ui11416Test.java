package com.zyro.compress;
import java.nio.file.*;
public class Ui11416Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String cr=read("app/src/main/java/com/zyro/compress/CrashReporter.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    String upd=read("update.json");
    check(gradle.contains("versionCode 158")&&gradle.contains("1.14.78"),"gradle version");
    check(mf.contains("versionCode=\"158\"")&&mf.contains("1.14.78"),"manifest version");
    check(Logic.CHANGELOG_LINES[62].startsWith("v1.14.16"),"changelog first");
    check(Logic.CHANGELOG_LINES[62].contains("fully connected"),"changelog relay live");
    check(Logic.CHANGELOG_LINES[63].startsWith("v1.14.15"),"crash reporter kept");
    check(Logic.CHANGELOG_LINES[64].startsWith("v1.14.14"),"dedicated scroll kept");
    // Live relay endpoint, exactly one place, no placeholder left
    check(cr.contains("https://zyro-crash-relay.zyroprimetools.workers.dev/report"),"live relay endpoint");
    check(cr.indexOf("zyro-crash-relay")==cr.lastIndexOf("zyro-crash-relay"),"endpoint one place only");
    check(!cr.contains("REPLACE-WITH-RELAY"),"placeholder gone");
    check(!cr.contains("replace this placeholder"),"placeholder comment gone");
    check(cr.contains("new URL(RELAY_ENDPOINT).openConnection()"),"upload posts to endpoint");
    check(!cr.contains("api.github.com"),"no direct github from app");
    check(!cr.toLowerCase().contains("ghp_"),"no github token in app");
    // Queue behaviour unchanged: old pending + new all upload
    check(cr.contains("crash_queue"),"offline queue kept");
    check(cr.contains("uploadPending"),"upload pending kept");
    check(cr.contains("registerNetworkCallback"),"internet return retry kept");
    check(cr.contains("f.delete()"),"delete only on success kept");
    // Held: published feed untouched
    check(upd.contains("\"versionName\": \"1.14.77\""),"update.json released v1.14.77, held untouched");
    System.out.println("Ui11416Test: "+n+" checks passed");
  }
}
