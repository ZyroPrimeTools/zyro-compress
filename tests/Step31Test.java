package com.zyro.compress;
import java.nio.file.*;
import java.util.*;
public class Step31Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  static boolean hasRow(String[][] rows,String id){
    for(String[] r:rows)if(r[0].equals(id))return true;return false;}
  public static void main(String[]a)throws Exception{
    // Paging logic: no cap, 10,000 files page fully
    check(Logic.MEDIA_PAGE_SIZE==500,"page size");
    check(Logic.mediaPageOffset(0)==0,"offset 0");
    check(Logic.mediaPageOffset(1)==500,"offset 1");
    check(Logic.mediaPageOffset(19)==9500,"offset last");
    check(Logic.mediaHasMore(500),"full page more");
    check(!Logic.mediaHasMore(499),"short page end");
    check(!Logic.mediaHasMore(0),"empty end");
    check(Logic.mediaPageCount(10000)==20,"10k pages");
    check(Logic.mediaPageCount(10001)==21,"10k+1 pages");
    check(Logic.mediaPageCount(0)==0,"0 pages");
    int seen=0;Set<Integer> ids=new HashSet<>();
    for(int page=0;;page++){
      int rows=Math.min(Logic.MEDIA_PAGE_SIZE,
        10000-Logic.mediaPageOffset(page));
      if(rows<=0)break;
      for(int i=0;i<rows;i++){
        int id=Logic.mediaPageOffset(page)+i;
        check(ids.add(id),"no dup page row");seen++;}
      if(!Logic.mediaHasMore(rows))break;}
    check(seen==10000,"10k all seen no skip");
    // Picker truth per tool from registry
    check(ToolRegistry.TOOLS.size()==27,"27 tools");
    for(ToolRegistry.ToolDef d:ToolRegistry.TOOLS){
      if(d.fileTool){
        check(Logic.pickerTool(d.id)==d,"picker tool "+d.id);
        check(d.kinds!=ToolRegistry.NONE,"picker kind "+d.id);
      }else{
        check(Logic.pickerTool(d.id)==null,
          "file-less no picker "+d.id);
      }}
    check(Logic.pickerTool("batchAudio").kinds
      ==ToolRegistry.VIDEO,"batch audio video input");
    check(Logic.pickerTool("batchAudio").multi,"batch audio multi");
    check(Logic.pickerTool("audioMerger").multi,"audio merger multi");
    check(Logic.pickerTool("videoMerger").multi,"video merger multi");
    check(Logic.pickerTool("compare").multi,"compare multi");
    check(Logic.pickerTool("resize").kinds
      ==(ToolRegistry.VIDEO|ToolRegistry.IMAGE),"resize both");
    check(Logic.pickerTool("ringtone").kinds
      ==ToolRegistry.AUDIO,"ringtone audio");
    check(Logic.pickerTool("nope")==null,"unknown picker null");
    // Selection tools: one file full menu, many multi only
    String[][] v1=Logic.selectionTools("video",1);
    check(v1.length==13,"video one 13 tools");
    check(hasRow(v1,"videoMerger")&&hasRow(v1,"batch")
      &&hasRow(v1,"batchAudio")&&hasRow(v1,"compare"),
      "video one merger batch compare");
    String[][] v3=Logic.selectionTools("video",3);
    check(hasRow(v3,"batch")&&hasRow(v3,"videoMerger")
      &&hasRow(v3,"batchAudio"),"video many multi tools");
    check(!hasRow(v3,"compare"),"compare not for 3");
    check(!hasRow(v3,"compressVideo"),"single tool not many");
    String[][] v2=Logic.selectionTools("video",2);
    check(hasRow(v2,"compare"),"compare exact pair");
    String[][] a1=Logic.selectionTools("audio",1);
    check(a1.length==9&&hasRow(a1,"audioMerger")
      &&hasRow(a1,"toM4a"),"audio one 9 tools");
    String[][] a3=Logic.selectionTools("audio",3);
    check(a3.length==3&&hasRow(a3,"audioMerger")
      &&hasRow(a3,"toM4a")&&hasRow(a3,"audioCompress"),
      "audio many merger + toM4a + compress step16");
    String[][] i1=Logic.selectionTools("image",1);
    check(i1.length==4,"image menu 4");
    check(i1[0][1].equals("Compress")
      &&i1[1][1].equals("Resize")
      &&i1[2][1].equals("Convert")
      &&i1[3][1].equals("Compare"),"image menu order");
    check(Logic.selectionTools("image",3).length==1
      &&Logic.selectionTools("image",3)[0][0].equals("image"),
      "many images batch step24");
    check(Logic.selectionTools("nope",1).length==0,
      "unknown kind empty");
    // Output filters completeness
    List<String> filters=Arrays.asList(
      Logic.OUTPUT_TOOL_FILTERS);
    for(String need:new String[]{"All","Compress Video",
        "Platform","Custom","Quick Compress","Batch",
        "Video Cutter","Video Merger","Video Speed",
        "Video Codec","Resize","Video to Audio",
        "Batch Audio","GIF","Audio Cutter",
        "Audio Merger","To M4A","Audio Speed",
        "Compress Audio","Volume","Fade","Cover",
        "Ringtone","Compress Image","Resize Image",
        "Convert Image"}){
      check(filters.contains(need),"output filter "+need);}
    check(Logic.outputLabelMatches("Batch Audio",
      "Batch convert"),"batch audio alias");
    check(Logic.outputLabelMatches("Fade","Fade in/out"),
      "fade alias");
    check(Logic.outputLabelMatches("Cover","Cover change"),
      "cover alias");
    check(Logic.outputLabelMatches("Resize Image",
      "Resize Image"),"resize image chip");
    check(Logic.outputLabelMatches("Convert Image",
      "Convert Image"),"convert image chip");
    check(Logic.outputLabelMatches("Batch","Batch"),
      "batch chip");
    check(!Logic.outputLabelMatches("Resize",
      "Resize Image"),"video resize not image resize");
    check("42% saved".equals(
      Logic.outputSavedLabel(100,58)),"saved label");
    check("20% bigger".equals(
      Logic.outputSavedLabel(100,120)),"bigger label");
    check("Same size".equals(
      Logic.outputSavedLabel(100,100)),"same label");
    check("".equals(Logic.outputSavedLabel(0,10)),
      "unknown saved empty");
    // Permission / consent logic
    check(!Logic.needsMediaConsentFlow(29),"no consent 29");
    check(Logic.needsMediaConsentFlow(30),"consent 30");
    check(Logic.needsMediaConsentFlow(36),"consent 36");
    check("full".equals(Logic.mediaAccessState(
      34,true,true,false)),"access full");
    check("limited".equals(Logic.mediaAccessState(
      34,false,false,true)),"access limited");
    check("none".equals(Logic.mediaAccessState(
      34,false,false,false)),"access none");
    check("none".equals(Logic.mediaAccessState(
      33,false,false,true)),"no limited pre34");
    // Picker facts + fast scroller
    String facts=Logic.pickerFactLine(10485760,60000,
      1920,1080);
    check(facts.contains("1920")&&facts.contains("1080"),
      "facts dimensions");
    check(facts.contains("kbps"),"facts bitrate");
    check(facts.contains("1:00"),"facts duration");
    check(Logic.pickerFactLine(0,0,0,0).isEmpty(),
      "facts unknown empty");
    check(Logic.fastScrollFraction(0,10000,1000)==0f,
      "fast top");
    check(Logic.fastScrollFraction(9000,10000,1000)==1f,
      "fast bottom");
    check(Logic.fastScrollY(0.5f,10000,1000)==4500,
      "fast mid");
    check(Logic.fastScrollY(2f,10000,1000)==9000,
      "fast clamp");
    // Engine wiring
    String repo=read("app/src/main/java/com/zyro/compress/"
      +"MediaRepository.java");
    check(repo.contains("QUERY_ARG_LIMIT"),"paged query limit");
    check(repo.contains("QUERY_ARG_OFFSET"),"paged query offset");
    check(repo.contains("mediaHasMore"),"page until short");
    check(repo.contains("ContentObserver"),"live observer");
    check(repo.contains("registerContentObserver"),
      "observer registered");
    check(repo.contains("thumbFromDisk")
      &&repo.contains("thumbToDisk"),"disk thumb cache");
    check(repo.contains("createDeleteRequest"),
      "delete consent");
    check(repo.contains("createWriteRequest"),
      "write consent");
    check(!repo.contains("4000"),"no cap in repo");
    String fm=read("app/src/main/java/com/zyro/compress/"
      +"FileManager.java");
    check(!fm.contains("MAX_PER_TYPE"),"4000 cap gone");
    check(fm.contains("MediaRepository.loadKind"),
      "manager repository load");
    check(fm.contains(".observe(a, ()"),
      "manager live refresh");
    check(fm.contains("unobserve"),"observer unregistered");
    check(fm.contains("withConsent"),"consent helper");
    check(fm.contains("showSelectionTools"),
      "selection tool menu");
    check(fm.contains("Use in tool"),"use in tool row");
    check(fm.contains("buildFastScroller"),"fast scroller");
    check(fm.contains("pickerFactLine"),"picker facts wired");
    check(fm.contains("restoreBrowseSelection"),
      "selection restore");
    check(fm.contains("mediaAsked"),"asked persisted");
    check(fm.contains("limited"),"limited state");
    String sc=read("app/src/main/java/com/zyro/compress/"
      +"Screens.java");
    check(sc.contains("OUTPUT_TOOL_FILTERS"),
      "output canonical chips");
    check(sc.contains("Use in another tool"),
      "output use in tool");
    check(sc.contains("showOutputUseInTool"),
      "output tool menu");
    check(sc.contains("outputSavedLabel"),
      "output saved label");
    check(sc.contains("deleteOutputEntry"),
      "output consent delete");
    check(sc.contains("openSelectionTool"),
      "selection dispatch");
    check(sc.contains("mergeList(a, false"),
      "selection merger seeded");
    check(sc.contains("BatchAudioScreen.showSeeded(a,"),
      "selection batch audio seeded");
    String ma=read("app/src/main/java/com/zyro/compress/"
      +"MainActivity.java");
    check(ma.contains("REQ_MEDIA_CONSENT"),
      "consent request code");
    check(ma.contains("startIntentSenderForResult"),
      "consent launch");
    check(ma.contains("mediaConsentQueue"),
      "consent callback");
    // Held version + feed untouched
    String gradle=read("app/build.gradle");
    check(gradle.contains("versionCode 155")
      &&gradle.contains("1.14.75"),"held version");
    check(!gradle.contains("1.12"),"no media3 rc");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(mf.contains("versionCode=\"155\"")
      &&mf.contains("1.14.75"),"manifest held");
    check(mf.contains("READ_MEDIA_VISUAL_USER_SELECTED"),
      "partial access declared");
    String feed=read("update.json");
    check(feed.contains("\"versionName\": \"1.14.43\""),
      "feed still published");
    check(Logic.CHANGELOG_LINES[28].startsWith("v1.14.47"),
      "changelog");
    check(Logic.CHANGELOG_LINES[28].contains("Zayed Ali"),
      "credit");
    // Critic P0: recorded internal labels match chips
    check(Logic.outputLabelMatches("Video Speed","Speed"),
      "recorded Speed");
    check(Logic.outputLabelMatches("Video Codec","Convert"),
      "recorded Convert");
    check(Logic.outputLabelMatches("Audio Cutter",
      "Trim Audio"),"recorded Trim Audio");
    check(Logic.outputLabelMatches("To M4A",
      "Convert Audio"),"recorded Convert Audio");
    check(Logic.outputLabelMatches("Compress Audio",
      "Compress","song.m4a"),"compress audio by ext");
    check(!Logic.outputLabelMatches("Compress Video",
      "Compress","song.m4a"),"audio not under video");
    check(Logic.outputLabelMatches("Compress Video",
      "Compress","clip.mp4"),"compress video by ext");
    check("Video Speed".equals(
      Logic.canonicalOutputChip("Speed",null)),
      "canonical speed");
    check(Logic.consentChunkCount(10000)==7,
      "consent chunks 10k");
    check(Logic.consentChunkCount(1500)==1,"chunk exact");
    check(Logic.consentChunkCount(1501)==2,"chunk over");
    check(fm.contains("withConsentChunk"),"chunked consent");
    check(fm.contains("grantedCount"),"delete grant count");
    check(fm.contains("pruneSelectionToLibrary"),
      "selection prune");
    check(fm.contains("loadQueued"),"load coalesce");
    check(fm.contains("fastVirtualHeight"),
      "fast virtual range");
    check(fm.contains("fastGrabOffset"),"fast grab offset");
    check(repo.contains("queryPageStrict"),
      "paging fallback");
    check(repo.contains("SHA-256"),"thumb sha key");
    check(sc.contains("canonicalOutputChip"),
      "output canonical chips");
    System.out.println("Step31Test: "+n+" checks passed");
  }
}
