package com.zyro.compress;
import java.nio.file.*;
public class Step02Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    // Table completeness: 13 targets, every field present
    check(Logic.PLATFORMS.length==13,"13 targets");
    String[] names={"WhatsApp","WhatsApp Document","Discord",
      "Discord Nitro Basic","Discord Nitro","Email","TikTok",
      "YT Shorts","X","Instagram","Telegram",
      "Telegram Premium","LinkedIn"};
    for(int i=0;i<names.length;i++){
      Logic.Platform p=Logic.PLATFORMS[i];
      check(p.name.equals(names[i]),"order "+names[i]);
      check(p.limitBytes()>0,"limit "+p.name);
      check(!p.sourceUrl.isEmpty(),"source "+p.name);
      check(p.lastChecked.equals("2027-01-01"),"checked "+p.name);
    }
    // Verified vs unverified honest
    check(Logic.platformByName("WhatsApp").sizeVerified,"wa verified");
    check(Logic.platformByName("WhatsApp").limitBytes()==64_000_000L,"wa 64");
    check(Logic.platformByName("Discord").limitBytes()==20_000_000L,"discord 20");
    check(Logic.platformByName("Email").limitBytes()==25_000_000L,"gmail 25");
    check(!Logic.platformByName("TikTok").sizeVerified,"tiktok unverified");
    check(!Logic.platformByName("YT Shorts").sizeVerified,"shorts unverified");
    check(!Logic.platformByName("Instagram").sizeVerified,"ig unverified");
    check(!Logic.platformByName("X").sizeVerified,"x verify pending");
    check(Logic.platformByName("Telegram Premium").limitBytes()==4_000_000_000L,"tg premium 4gb");
    // Duration table
    check(Logic.platformByName("YT Shorts").maxDurationMs==180_000,"shorts 3min");
    check(Logic.platformByName("X").maxDurationMs==140_000,"x 140s");
    check(Logic.platformByName("LinkedIn").maxDurationMs==900_000,"linkedin 15min");
    check(Logic.platformByName("Instagram").maxDurationMs==1_200_000,"ig 20min");
    check(Logic.platformByName("WhatsApp").maxDurationMs==0,"wa no dur stated");
    // Aim below limit
    for(Logic.Platform p:Logic.PLATFORMS)
      check(Logic.platformAimBytes(p)<p.limitBytes(),"aim below "+p.name);
    // Assess gates: duration wins, already fits, encode, impossible
    Logic.Platform shorts=Logic.platformByName("YT Shorts");
    check(Logic.platformAssess(10_000_000L,240_000,shorts,true)
      ==Logic.PLATFORM_TOO_LONG,"too long wins over size");
    check(Logic.platformAssess(10_000_000L,120_000,shorts,true)
      ==Logic.PLATFORM_FITS_ALREADY,"already fits");
    check(Logic.platformAssess(900_000_000L,120_000,shorts,true)
      ==Logic.PLATFORM_FIT_ENCODE,"fit encode");
    check(Logic.platformAssess(900_000_000L,120_000,shorts,false)
      ==Logic.PLATFORM_IMPOSSIBLE,"impossible honest");
    check(Logic.platformAssessLine(Logic.PLATFORM_TOO_LONG,shorts,
      1,240_000).contains("Trim it or split"),"too long line");
    // Split ranges cover whole, no gap, each within max
    long[][] r=Logic.platformSplitRanges(600_000,180_000);
    check(r.length==4,"split 4 parts");
    check(r[0][0]==0&&r[3][1]==600_000,"split covers");
    for(int i=0;i<r.length;i++){
      check(r[i][1]-r[i][0]<=180_000,"part within max");
      if(i>0)check(r[i][0]==r[i-1][1],"no gap");
    }
    check(Logic.platformSplitRanges(0,180_000).length==0,"split empty");
    check(Logic.platformSplitRanges(100_000,0).length==0,"split no max");
    // Planner per target: feasible estimate at aim <= limit
    for(Logic.Platform p:Logic.PLATFORMS){
      Logic.TargetPlan plan=Logic.planEncode(
        Logic.platformAimBytes(p),60_000,128_000,false,
        1920,1080,0,30,true);
      if(plan.feasible)check(plan.estimateBytes<=p.limitBytes(),
        "plan fits "+p.name);
      check(plan.outWidth>0&&plan.outHeight>0,"plan dims "+p.name);
    }
    // Measured PASS/OVER size + duration
    check(Logic.platformPass(200_000_000L,120_000,shorts),"pass ok");
    check(!Logic.platformPass(300_000_000L,120_000,shorts),"over size");
    check(!Logic.platformPass(200_000_000L,240_000,shorts),"over duration");
    check(!Logic.platformPass(0,120_000,shorts),"empty no pass");
    // Wiring: engine, screen gate, fit label, result share
    String engine=read("app/src/main/java/com/zyro/compress/PlatformFitEngine.java");
    check(engine.contains("implements ToolEngine"),"engine contract");
    check(engine.contains("CompressVideoEngine"),"uses compress planner");
    check(engine.contains("platformPass"),"measured verify");
    String screens=read("app/src/main/java/com/zyro/compress/Screens.java");
    check(screens.contains("PlatformFitEngine"),"screen wired");
    check(screens.contains("Split into"),"split offer");
    check(screens.contains("Trim to"),"trim offer");
    check(screens.contains("Share unchanged"),"share unchanged");
    check(screens.contains("\"Fit for \""),"fit button");
    check(screens.contains("\"Share to \""),"result share");
    check(screens.contains("toolRange"),"trim range seed");
    // Held version + changelog + feed untouched
    check(Logic.CHANGELOG_LINES[37].startsWith("v1.14.49"),"changelog");
    check(Logic.CHANGELOG_LINES[37].contains("Zayed Ali"),"credit");
    check(read("app/build.gradle").contains("versionCode 166"),"vc129");
    check(read("update.json").contains("\"versionName\": \"1.14.86\""),"feed v1.14.86");
    System.out.println("Step02Test PASS "+n+" checks");
  }
}
