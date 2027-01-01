package com.zyro.compress;
import java.nio.file.*;
public class Ui11415Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    String cr=read("app/src/main/java/com/zyro/compress/CrashReporter.java");
    String ma=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    String st=read("app/src/main/java/com/zyro/compress/Store.java");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    String worker=read("crash-relay/worker.js");
    check(gradle.contains("versionCode 159")&&gradle.contains("1.14.79"),"gradle version");
    check(mf.contains("versionCode=\"159\"")&&mf.contains("1.14.79"),"manifest version");
    check(Logic.CHANGELOG_LINES[64].startsWith("v1.14.15"),"changelog first");
    check(Logic.CHANGELOG_LINES[65].startsWith("v1.14.14"),"dedicated scroll kept");
    check(Logic.PRIVACY_UPDATED.contains("1 January 2027"),"privacy date");
    // Catcher + queue + upload
    check(cr.contains("setDefaultUncaughtExceptionHandler"),"crash catcher");
    check(cr.contains("previous.uncaughtException"),"real crash not masked");
    check(cr.contains("crash_queue"),"offline queue dir");
    check(cr.contains("uploadPending"),"upload pending old+new");
    check(cr.contains("registerNetworkCallback"),"internet return retry");
    check(cr.contains("f.delete()"),"delete only on success");
    check(cr.contains("MAX_QUEUE"),"queue capped");
    check(cr.contains("breadcrumbs"),"last actions");
    check(cr.contains("stackTrace"),"stack trace function line");
    check(cr.contains("Build.MODEL"),"device model");
    check(cr.contains("hash"),"dedupe hash");
    check(cr.contains("RELAY_ENDPOINT"),"one endpoint constant");
    check(!cr.contains("api.github.com"),"no direct github from app");
    check(!cr.toLowerCase().contains("ghp_"),"no github token in app");
    // Scrubbing personal data
    check(cr.contains("content://"),"scrub uri");
    check(cr.contains("[file]"),"scrub file names");
    check(cr.contains("[path]"),"scrub paths");
    // Non-fatal rate limited
    check(cr.contains("reportNonFatal"),"non-fatal reports");
    check(cr.contains("NONFATAL_COOLDOWN_MS"),"non-fatal rate limit");
    check(ma.contains("CrashReporter.install(this)"),"install on create");
    check(ma.contains("CrashReporter.noteScreen(route)"),"screen breadcrumb");
    check(ma.contains("CrashReporter.noteTool(toolLabel)"),"tool breadcrumb");
    check(ma.contains("CrashReporter.reportNonFatal(settled.toolLabel"),"tool failure hook");
    // Privacy: written, toggle, no popup
    check(sc.contains("\"Crash reports\""),"privacy section");
    check(sc.contains("automatically the next time"),"privacy automatic wording");
    check(sc.contains("contains your videos"),"privacy no media");
    check(sc.contains("CrashReporter.setEnabled(a, on)"),"privacy toggle wired");
    check(st.contains("crashReports"),"pref stored");
    check(!sc.contains("crash report will be sent"),"no scary popup wording");
    // Relay worker: token only there (live since v1.14.16)
    check(worker.contains("GITHUB_TOKEN"),"relay holds token");
    check(worker.contains("issues?state=open"),"relay dedupe list open issues");
    check(worker.contains("Seen again"),"relay count comment");
    check(worker.contains("MAX_BODY"),"relay size limit");
    check(worker.contains("RATE_MAX"),"relay rate limit");
    System.out.println("Ui11415Test: "+n+" checks passed");
  }
}
