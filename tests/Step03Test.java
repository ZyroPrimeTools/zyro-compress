package com.zyro.compress;
import java.nio.file.*;
import java.util.*;
public class Step03Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    // Decimal SI conversion, never MiB/GiB
    long[] targets={1,8,25,100,500};
    for(long mb:targets){
      check(Logic.exactSizeToBytes(""+mb,false)==mb*1_000_000L,
        "decimal "+mb+"MB");
      check(Logic.exactMbToBytes(""+mb)==mb*1_000_000L,
        "legacy decimal "+mb);
    }
    check(Logic.exactSizeToBytes("2.5",false)==2_500_000L,"2.5MB");
    check(Logic.exactSizeToBytes("0.5",true)==500_000_000L,"0.5GB");
    check(Logic.exactSizeToBytes("1",true)==1_000_000_000L,"1GB not GiB");
    check(Logic.exactSizeToBytes("1.5",true)==1_500_000_000L,"1.5GB");
    check(Logic.exactSizeToBytes("500",false)
      ==Logic.exactSizeToBytes("0.5",true),"unit toggle same bytes");
    check(Logic.exactInputText(500_000_000L,true).equals("0.5"),"gb text");
    check(Logic.exactInputText(25_000_000L,false).equals("25"),"mb text");
    check(Logic.exactTargetLabel(25_000_000L)
      .contains("25,000,000 bytes"),"byte label honest");
    for(String bad:new String[]{"","abc","NaN","Infinity","-5","0","1,5"})
      check(Logic.exactSizeToBytes(bad,false)==-1,"reject "+bad);
    check(Logic.exactSizeToBytes("100001",false)==-1,"over cap");
    // Planner matrix: feasible estimate never above target
    int[][] dims={{1920,1080},{3840,2160},{1080,2400}};
    long[] durs={60_000,600_000,3_600_000};
    for(long mb:targets)for(int[] d:dims)for(long dur:durs)
      for(boolean h265:new boolean[]{false,true}){
        long target=mb*1_000_000L;
        Logic.TargetPlan plan=Logic.planEncode(target,dur,
          128_000,false,d[0],d[1],0,30,h265);
        check(plan.outWidth>0&&plan.outHeight>0,"plan dims");
        check(plan.outWidth%2==0&&plan.outHeight%2==0,"even dims");
        if(plan.feasible)
          check(plan.estimateBytes<=target,
            "feasible under "+mb+"MB "+d[0]+"x"+d[1]+" "+dur);
        else
          check(Logic.smallestSensibleMb(plan.minEstimateBytes)
            *1_000_000L>=plan.minEstimateBytes,"sensible ceil");
      }
    // Tiny target, very long: honest infeasible or extreme
    Logic.TargetPlan tiny=Logic.planEncode(1_000_000L,3_600_000,
      128_000,false,1920,1080,0,30,false);
    check(!tiny.feasible||tiny.extreme,"tiny long honest");
    check(Logic.exactQualityLevel(tiny,false).equals("Poor"),
      "tiny quality poor");
    // Quality bands monotonic, codec aware
    Logic.TargetPlan good=Logic.planEncode(100_000_000L,60_000,
      128_000,false,1280,720,0,30,false);
    check(Logic.exactQualityLevel(good,false).equals("Good"),"good band");
    Logic.TargetPlan ok=Logic.planEncode(8_000_000L,60_000,
      128_000,false,1920,1080,0,30,false);
    check(!Logic.exactQualityLevel(ok,false).equals("Good")
      ||ok.bitsPerPixel>=Logic.minBitsPerPixel(false)*2.2,"ok band sane");
    // Assess states incl target bigger than source
    check(Logic.customAssess(10_000_000,25_000_000,true)
      ==Logic.CUSTOM_ALREADY_SMALLER,"already smaller");
    check(Logic.customAssess(25_000_000,25_000_000,true)
      ==Logic.CUSTOM_ALREADY_SMALLER,"equal already");
    check(Logic.customAssess(100_000_000,25_000_000,true)
      ==Logic.CUSTOM_CAN_FIT,"can fit");
    check(Logic.customAssess(100_000_000,1_000_000,false)
      ==Logic.CUSTOM_TOO_SMALL,"too small");
    check(Logic.customAssess(100_000_000,0,true)
      ==Logic.CUSTOM_INVALID,"invalid");
    // Never above + bounded best-under correction, never pad
    check(Logic.exactLimitKept(25_000_000,25_000_000),"equal kept");
    check(!Logic.exactLimitKept(25_000_001,25_000_000),"plus one fails");
    check(!Logic.exactLimitKept(0,25_000_000),"empty fails");
    check(Logic.exactCorrectionDirection(30_000_000,25_000_000,0,0)==-1,
      "over down");
    check(Logic.exactCorrectionDirection(10_000_000,25_000_000,0,0)==1,
      "far under up quality");
    check(Logic.exactCorrectionDirection(24_000_000,25_000_000,0,0)==0,
      "close under stop no pad");
    check(Logic.exactCorrectionDirection(10_000_000,25_000_000,0,2)==0,
      "upward bounded");
    check(Logic.exactCorrectionDirection(30_000_000,25_000_000,5,0)==0,
      "total bounded");
    check(Logic.isBetterExactCandidate(24_000_000,10_000_000,25_000_000),
      "best under larger wins");
    check(!Logic.isBetterExactCandidate(26_000_000,24_000_000,25_000_000),
      "over never replaces under");
    check(Logic.isBetterExactCandidate(24_000_000,30_000_000,25_000_000),
      "under replaces over");
    check(!Logic.isBetterExactCandidate(20_000_000,24_000_000,25_000_000),
      "smaller under not better");
    // Recent sizes MRU dedupe cap corrupt tolerant
    List<Long> recent=new ArrayList<>();
    recent=Logic.addRecentCustomSize(recent,25_000_000L);
    recent=Logic.addRecentCustomSize(recent,500_000_000L);
    recent=Logic.addRecentCustomSize(recent,25_000_000L);
    check(recent.size()==2&&recent.get(0)==25_000_000L,"recent mru dedupe");
    for(long mb:new long[]{1,8,10,50,100,200})
      recent=Logic.addRecentCustomSize(recent,mb*1_000_000L);
    check(recent.size()==6,"recent cap 6");
    String encoded=Logic.encodeRecentCustomSizes(recent);
    check(Logic.decodeRecentCustomSizes(encoded).equals(recent),
      "recent round trip");
    check(Logic.decodeRecentCustomSizes("junk,25000000,-1,25000000")
      .equals(Arrays.asList(25_000_000L)),"recent corrupt tolerant");
    check(Logic.decodeRecentCustomSizes(null).isEmpty(),"recent null");
    // Saved presets store truth: decimal bytes, GB label
    Logic.TargetPreset preset=new Logic.TargetPreset("Mine",2.5);
    check(preset.bytes()==2_500_000L,"preset decimal");
    check(new Logic.TargetPreset("Big",2000).sizeLabel().equals("2 GB"),
      "preset gb label");
    check(Logic.TargetPreset.decode(preset.encode()).bytes()==2_500_000L,
      "preset round trip");
    // Wiring: own engine, Custom identity, exact promise
    String engine=read(
      "app/src/main/java/com/zyro/compress/ExactSizeEngine.java");
    check(engine.contains("implements ToolEngine"),"engine contract");
    check(engine.contains("return \"custom\""),"tool id custom");
    check(engine.contains("never padded"),"never pad engine");
    check(engine.contains("exactLimitKept"),"measured verify");
    check(engine.contains("forceEncode"),"insist path");
    String screens=read(
      "app/src/main/java/com/zyro/compress/Screens.java");
    check(screens.contains("customTargetBlock"),"custom block");
    check(screens.contains("Recent sizes"),"recent ui");
    check(screens.contains("Saved size presets"),"presets ui");
    check(screens.contains("1 MB = 1,000,000 bytes"),"decimal label ui");
    check(screens.contains("Quality \""),"live quality ui");
    check(screens.contains("Share unchanged"),"share unchanged");
    check(screens.contains("Encode anyway"),"encode anyway");
    check(screens.contains("already smaller"),"already smaller ui");
    check(screens.contains("\"Custom\".equals(mode)\n                                || (state.exactMode")
      ||screens.contains(": \"Custom\".equals(mode)"),"custom exact limit");
    check(screens.contains("addRecentCustomSize"),"recent recorded");
    String main=read(
      "app/src/main/java/com/zyro/compress/MainActivity.java");
    check(main.contains("exactCorrectionDirection"),"correction loop");
    check(main.contains("isBetterExactCandidate"),"best under kept");
    check(main.contains("Under target, retrying for better quality"),
      "upward quality retry");
    String store=read(
      "app/src/main/java/com/zyro/compress/Store.java");
    check(store.contains("recentCustomSizes"),"recent store");
    check(screens.contains("copyOriginalVerified"),
      "verified copy path");
    check(!screens.contains("copyOriginalToGallery"),
      "no unmeasured copy bypass");
    check(main.contains("PASS from saved measured"),
      "manual save measured pass");
    check(store.contains("deleting every preset stays deleted"),
      "preset delete-all fix");
    // Held version + changelog + feed untouched
    check(Logic.CHANGELOG_LINES[36].startsWith("v1.14.50"),"changelog");
    check(Logic.CHANGELOG_LINES[36].contains("Zayed Ali"),"credit");
    check(read("app/build.gradle").contains("versionCode 166"),"vc130");
    check(read("app/build.gradle").contains("1.14.86"),"version name");
    check(read("update.json").contains("\"versionName\": \"1.14.85\""),
      "feed held");
    System.out.println("Step03Test PASS "+n+" checks");
  }
}
