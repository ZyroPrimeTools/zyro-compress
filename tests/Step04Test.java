package com.zyro.compress;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
public class Step04Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    long now=1_800_000_000_000L;
    // Filters: boundaries honest
    check(Logic.SCAN_FILTERS.length==6,"6 filters");
    check(Logic.scanFilterMatches("All",1,1,0,now,0,0,false),"all");
    check(Logic.scanFilterMatches("Biggest",100_000_000,60_000,now,now,1920,1080,false),"biggest at");
    check(!Logic.scanFilterMatches("Biggest",99_999_999,60_000,now,now,1920,1080,false),"biggest below");
    check(Logic.scanFilterMatches("Old",50_000_000,60_000,now-Logic.SCAN_OLD_MS,now,1280,720,false),"old at");
    check(!Logic.scanFilterMatches("Old",50_000_000,60_000,now-Logic.SCAN_OLD_MS+1,now,1280,720,false),"old below");
    check(!Logic.scanFilterMatches("Old",50_000_000,60_000,0,now,1280,720,false),"old unknown date excluded");
    check(Logic.scanFilterMatches("Long",50_000_000,600_000,now,now,1280,720,false),"long at");
    check(!Logic.scanFilterMatches("Long",50_000_000,599_999,now,now,1280,720,false),"long below");
    // High bitrate: wasteful 1080p vs efficient
    long wasteful=200_000_000L; // 60s -> 26.6 Mbps
    check(Logic.scanHighBitrate(wasteful,60_000,1920,1080),"wasteful high");
    check(Logic.scanFilterMatches("High bitrate",wasteful,60_000,now,now,1920,1080,false),"filter high");
    long efficient=40_000_000L; // 60s -> 5.3 Mbps
    check(!Logic.scanHighBitrate(efficient,60_000,1920,1080),"efficient not high");
    check(!Logic.scanHighBitrate(wasteful,0,1920,1080),"unknown duration excluded");
    check(!Logic.scanHighBitrate(wasteful,60_000,0,0),"unknown res excluded");
    // tiny saving never high even if bps ratio high
    check(!Logic.scanHighBitrate(6_000_000,2_000,640,360)
      || Logic.scanSavingBytes(6_000_000,2_000,640,360,false)>=5_000_000,"saving floor");
    check(!Logic.scanFilterMatches("Duplicates",wasteful,60_000,now,now,1920,1080,false),"dup needs hash match");
    check(Logic.scanFilterMatches("Duplicates",wasteful,60_000,now,now,1920,1080,true),"dup hash match");
    // Preserved sorts
    check(Logic.SCAN_SORTS.length==4,"sorts preserved");
    check(Logic.scanSortCompare("Biggest",10,0,"a",20,0,"b")>0,"sort biggest");
    check(Logic.scanSortCompare("Smallest",10,0,"a",20,0,"b")<0,"sort smallest");
    check(Logic.scanSortCompare("Longest",0,10,"a",0,20,"b")>0,"sort longest");
    check(Logic.scanSortCompare("Name",0,0,"apple",0,0,"Banana")<0,"sort name");
    // Estimate: labelled, never above, never negative, matrix
    int[][] dims={{3840,2160},{1920,1080},{1280,720},{1080,2400},{640,360}};
    for(int[] d:dims)for(boolean h265:new boolean[]{false,true}){
      long size=300_000_000L,dur=300_000L;
      long est=Logic.scanEstimateBytes(size,dur,d[0],d[1],h265);
      check(est>0&&est<=size,"estimate bounded "+d[0]+"x"+d[1]);
      long saving=Logic.scanSavingBytes(size,dur,d[0],d[1],h265);
      check(saving==Math.max(0,size-est),"saving math");
      check(saving<size,"saving never whole file");
    }
    check(Logic.scanEstimateBytes(100_000_000,0,1920,1080,false)==-1,"unknown duration estimate -1");
    check(Logic.scanEstimateBytes(100_000_000,60_000,0,0,false)==-1,"unknown res estimate -1");
    check(Logic.scanSavingBytes(10_000_000,600_000,1280,720,false)==0,"already efficient zero saving");
    check(Logic.scanBitrateBps(60_000_000,60_000)==8_000_000,"bitrate real");
    check(Logic.scanBitrateBps(60_000_000,0)==0,"bitrate unknown");
    // Duplicate candidate key + partial hash plan
    check(Logic.scanDuplicateKey(1000,2000).equals("1000|2000"),"dup key");
    check(Logic.scanDuplicateKey(1000,0)==null,"dup key needs duration");
    check(Logic.scanDuplicateKey(0,2000)==null,"dup key needs size");
    long[][] small=Logic.scanHashPlan(100_000);
    check(small.length==1&&small[0][0]==0&&small[0][1]==100_000,"small whole once");
    long[][] big=Logic.scanHashPlan(10_000_000);
    check(big.length==3,"big three samples");
    check(big[0][0]==0&&big[2][0]+big[2][1]==10_000_000,"head tail");
    check(big[1][0]>big[0][0]+big[0][1],"middle after head");
    for(long[] part:big)check(part[1]==Logic.SCAN_HASH_CHUNK,"chunk size");
    check(Logic.scanHashPlan(0).length==0,"empty plan");
    // Partial hash logic simulation: same content matches,
    // different middle excluded, same size+duration alone no
    byte[] content=new byte[500_000];new Random(7).nextBytes(content);
    byte[] same=content.clone();
    byte[] diff=content.clone();diff[250_000]^=1;
    check(partial(content,60_000).equals(partial(same,60_000)),"hash same content");
    check(!partial(content,60_000).equals(partial(diff,60_000)),"hash diff middle excluded");
    check(!partial(content,60_000).equals(partial(content,61_000)),"hash duration bound");
    // Paging 1000+: offsets, counts, no dup/missing walk
    check(Logic.scanPageCount(0)==0,"pages 0");
    check(Logic.scanPageCount(1000)==2,"pages 1000");
    check(Logic.scanPageCount(1001)==3,"pages 1001");
    check(Logic.scanPageCount(2500)==5,"pages 2500");
    for(int total:new int[]{1000,1001,2500,10000}){
      Set<Integer> seen=new HashSet<>();
      for(int page=0;page<Logic.scanPageCount(total);page++){
        int offset=Logic.mediaPageOffset(page);
        int rows=Math.min(Logic.MEDIA_PAGE_SIZE,total-offset);
        check(rows>0,"page rows");
        for(int i=offset;i<offset+rows;i++)
          check(seen.add(i),"no dup row "+i);
        check(Logic.mediaHasMore(rows)==(offset+rows<total)
          || rows==Logic.MEDIA_PAGE_SIZE,"hasMore sane");
      }
      check(seen.size()==total,"walk complete "+total);
    }
    // Wiring
    String engine=read("app/src/main/java/com/zyro/compress/LibraryScanEngine.java");
    String screens=read("app/src/main/java/com/zyro/compress/Screens.java");
    String repo=read("app/src/main/java/com/zyro/compress/MediaRepository.java");
    String store=read("app/src/main/java/com/zyro/compress/Store.java");
    check(engine.contains("class LibraryScanEngine"),"engine exists");
    check(engine.contains("implements ToolEngine"),"tool engine");
    check(engine.contains("loadKindEx"),"paged repository reuse");
    check(engine.contains("partialHash")&&engine.contains("SHA-256"),"partial hash real");
    check(engine.contains("probeCodec"),"lazy codec");
    check(!engine.contains("delete("),"engine never deletes");
    check(repo.contains("QUERY_ARG_LIMIT"),"official paging");
    check(!store.contains("scanAllVideos"),"dead unpaged scan removed");
    check(screens.contains("Total video space"),"summary total");
    check(screens.contains("Possible saving"),"summary saving");
    check(screens.contains("(estimate)"),"estimate labelled");
    check(screens.contains("Compress selected ("),"sticky label N");
    check(screens.contains("Ui.ACCENT_DEEP"),"deep blue white text");
    check(screens.contains("playScanItem"),"tap plays");
    check(screens.contains("Limited access: only selected videos"),"partial banner");
    check(screens.contains("No possible duplicates found."),"dup empty");
    check(screens.contains("Scan cancelled. Showing videos"),"cancel partial");
    check(screens.contains("retainedScan"),"state retained");
    check(screens.contains("batch(a, picked)"),"selection to Batch");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(gradle.contains("versionCode 155")&&gradle.contains("1.14.75"),"held version");
    check(mf.contains("versionCode=\"155\"")&&mf.contains("1.14.75"),"manifest held");
    check(Logic.CHANGELOG_LINES[24].startsWith("v1.14.51:"),"changelog head");
    check(Logic.CHANGELOG_LINES[24].contains("Developer Zayed Ali"),"credit");
    String feed=read("update.json");
    check(feed.contains("1.14.43"),"feed untouched");
    System.out.println("Step04Test PASS "+n+" checks");
  }
  static String partial(byte[] data,long durationMs)throws Exception{
    MessageDigest d=MessageDigest.getInstance("SHA-256");
    d.update((data.length+"|"+durationMs).getBytes("UTF-8"));
    for(long[] part:Logic.scanHashPlan(data.length)){
      d.update((" @"+part[0]).replace(" ","").getBytes("UTF-8"));
      d.update(data,(int)part[0],(int)part[1]);
    }
    StringBuilder hex=new StringBuilder();
    for(byte b:d.digest())hex.append(String.format("%02x",b));
    return hex.toString();
  }
}
