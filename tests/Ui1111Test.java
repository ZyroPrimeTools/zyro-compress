package com.zyro.compress;
/** v1.11.2 Quick Compress clean premium declutter. */
public final class Ui1111Test {
 static int passed=0;
 static void check(boolean c,String n){if(!c)throw new AssertionError("FAIL: "+n);passed++;}
 static String read(String p)throws Exception{return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(p)),java.nio.charset.StandardCharsets.UTF_8);}
 public static void main(String[] a)throws Exception{
  String s=read("app/src/main/java/com/zyro/compress/Screens.java");
  String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
  // Removed clutter strings (setup scope).
  check(!s.contains("suggestionRow"),"smart suggestion row gone");
  check(!s.contains("Strong target: resolution"),"strong guide gone");
  check(!s.contains("Metadata stripped"),"metadata card gone");
  check(!s.contains("1080p cap, best balance"),"quality guide gone");
  check(!s.contains("Queue this job"),"queue button gone in setup");
  check(!s.contains("effectiveBitrateLine(effectiveKbps"),"effective line gone");
  check(s.contains("\"Apply Smart Best\""),"smart best remains");
  check(s.contains("\"Trim first\""),"trim first remains");
  // One-tap perfect frame.
  check(s.contains("static View oneTapQuickCard"),"one-tap frame exists");
  check(s.contains("iconTile2(a, a.palette, \"spark\", 44)"),"one-tap icon");
  check(s.contains("Compress as soon as a video is picked."),"one-tap short line");
  check(s.contains("card.setOnClickListener(v -> toggleView.performClick())"),"whole card toggles");
  check(!s.contains("Quick never returns a bigger file"),"one-tap long guide gone");
  // Target-mode audio truth + advanced hidden.
  check(s.contains("\"Auto by target\""),"audio auto by target");
  check(s.contains("\"No audio\""),"plan no-audio state");
  check(s.contains("if (!targetMode) {\n            col.addView(Ui.spacer(a, 10));\n            col.addView(Ui.sectionLabel(a, a.palette,\n                \"Advanced bitrate\"));"),"advanced hidden in target");
  // Progress clean only.
  check(s.contains("Clean progress only: no Queue button, no footer"),"progress clean");
  check(s.contains("actionArea.addView(jobStrip(a, rebuild));\n                return;"),"progress returns early");
  // Guard false warning fixed: 720 src, 144 out, 1080 cap chosen.
  Logic.Guard stepped=Logic.qualityGuard(210_000_000,2_000_000,
      720,144,6_000,256,144,8,true,1080);
  check(!stepped.upscale,"stepped-down plan not upscale");
  check(stepped.warning==null||!stepped.warning.contains("larger"),
      "no false larger warning");
  Logic.Guard realUp=Logic.qualityGuard(100_000_000,10_000_000,
      720,720,2_000_000,1280,720,30,true,1080);
  check(realUp.upscale,"real chosen upscale still warns");
  check("EXTREME".equals(Logic.preEncodeBadgeLabel(false,false)),
      "badge EXTREME not TOO LONG");
  check(s.contains("Extreme target - quality will drop a lot."),
      "one clean extreme line");
  check(s.contains("!(plan != null && plan.extreme)"),
      "guard suppressed in extreme, one warning");
  // Sample projection consistency: user absurd case hidden.
  long dur=(45*60+4)*1000L;
  check(!Logic.sampleProjectionConsistent(755_000,4000,dur,2_000_000),
      "511MB projection inconsistent hidden");
  check(Logic.sampleProjectionConsistent(3_000,4000,dur,2_000_000),
      "consistent sample projection shown");
  check(s.contains("sampleProjectionConsistent"),"sample guard wired");
  check(s.contains("\"Sample ready.\""),"clean sample note");
  check(main.contains("Math.min(sample.frameRate, step.frameRate)"),
      "sample fallback keeps plan fps");
  check(main.contains("attempt.audioBitrate = Math.min("),
      "fallback never raises audio");
  check(Logic.CHANGELOG_LINES[74].startsWith("v1.14.3"),"changelog first");
  System.out.println("Ui1111Test: "+passed+" passed");
 }
}
