package com.zyro.compress;
import java.nio.file.*;
import java.util.*;
public class Step28Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  static boolean has(List<ToolRegistry.ToolDef> l,String id){
    for(ToolRegistry.ToolDef d:l)if(d.id.equals(id))return true;return false;}
  static boolean hasRow(String[][] rows,String id){
    for(String[] r:rows)if(r[0].equals(id))return true;return false;}
  public static void main(String[]a)throws Exception{
    // Registry completeness: 27 tools, steps 01-27, unique ids
    check(ToolRegistry.TOOLS.size()==27,"27 tools");
    Set<String> ids=new HashSet<>();
    for(int i=0;i<27;i++){
      ToolRegistry.ToolDef d=ToolRegistry.TOOLS.get(i);
      check(d.step==i+1,"step order "+(i+1));
      check(ids.add(d.id),"unique id "+d.id);
      check(d.name!=null&&!d.name.isEmpty(),"name "+d.id);
      check(d.icon!=null&&!d.icon.isEmpty(),"icon "+d.id);
    }
    check(ToolRegistry.byId("custom").pro,"custom pro");
    check(ToolRegistry.byId("batchAudio").accepts(ToolRegistry.VIDEO)
      &&!ToolRegistry.byId("batchAudio").accepts(ToolRegistry.AUDIO),
      "batch audio input is video");
    check(ToolRegistry.byId("resize").accepts(ToolRegistry.IMAGE)
      &&ToolRegistry.byId("resize").accepts(ToolRegistry.VIDEO),
      "resize video+image");
    check(ToolRegistry.byId("resetTone").kinds==ToolRegistry.NONE
      &&!ToolRegistry.byId("resetTone").fileTool,"reset tone file-less");
    // Player menus from registry: nothing missed
    List<ToolRegistry.ToolDef> video=ToolRegistry.fileTools(ToolRegistry.VIDEO);
    for(String id:new String[]{"compressVideo","platform","custom","batch",
        "videoCutter","videoMerger","videoSpeed","codec","resize",
        "videoConverter","batchAudio","gif","compare"})
      check(has(video,id),"video menu "+id);
    check(!has(video,"scan"),"scan is library tool not file menu");
    List<ToolRegistry.ToolDef> audio=ToolRegistry.fileTools(ToolRegistry.AUDIO);
    for(String id:new String[]{"audioCutter","audioMerger","toM4a",
        "audioSpeed","audioCompress","volume","fade","cover","ringtone"})
      check(has(audio,id),"audio menu "+id);
    check(!has(audio,"batchAudio"),"no batch audio in audio menu");
    List<ToolRegistry.ToolDef> image=ToolRegistry.fileTools(ToolRegistry.IMAGE);
    check(has(image,"image")&&has(image,"resize"),"image menu");
    check(hasRow(Logic.playerTools("video"),"custom")
      &&hasRow(Logic.playerTools("video"),"compare"),"logic video rows");
    check(hasRow(Logic.playerTools("audio"),"audioMerger")
      &&hasRow(Logic.playerTools("audio"),"toM4a"),"logic audio rows");
    check(hasRow(Logic.playerTools("image"),"convert")
      &&hasRow(Logic.playerTools("image"),"imageCompare"),"logic image rows");
    check(Logic.playerTools("other").length==0,"unknown kind empty");
    // Share tools: single = file tools, many = multi only
    check(has(ToolRegistry.shareTools(ToolRegistry.AUDIO,3),"audioMerger"),
      "share many audio merger");
    check(ToolRegistry.shareTools(ToolRegistry.AUDIO,3).size()==3
      &&has(ToolRegistry.shareTools(ToolRegistry.AUDIO,3),"toM4a")
      &&has(ToolRegistry.shareTools(ToolRegistry.AUDIO,3),"audioCompress"),
      "share many audio merger + toM4a + compress step16");
    check(has(ToolRegistry.shareTools(ToolRegistry.VIDEO,2),"compare"),
      "share pair compare");
    check(!has(ToolRegistry.shareTools(ToolRegistry.VIDEO,5),"compare"),
      "compare pair only");
    check(has(ToolRegistry.shareTools(ToolRegistry.IMAGE,5),"image"),
      "many images batch step24");
    check(has(ToolRegistry.shareTools(ToolRegistry.IMAGE,1),"image"),
      "share one image");
    // Share gate: video/audio/image in, others out
    check(Logic.shareActionAccepted("android.intent.action.SEND","audio/mpeg",true),"share audio");
    check(Logic.shareActionAccepted("android.intent.action.SEND","image/jpeg",true),"share image");
    check(Logic.shareActionAccepted("android.intent.action.VIEW","video/mp4",true),"view video");
    check(Logic.shareActionAccepted("android.intent.action.SEND_MULTIPLE","image/png",true),"share many image");
    check(!Logic.shareActionAccepted("android.intent.action.SEND","text/plain",true),"reject text");
    check(!Logic.shareActionAccepted("android.intent.action.SEND","audio/mpeg",false),"reject empty");
    check(ToolRegistry.kindFromMime("audio/*")==ToolRegistry.AUDIO,"kind audio");
    check(ToolRegistry.kindFromMime(null)==ToolRegistry.NONE,"kind null");
    // JobQueue FIFO + cap
    JobQueue<String> q=new JobQueue<>(2);
    check(q.offer("a")&&q.offer("b"),"queue offer");
    check(!q.offer("c")&&q.isFull(),"queue cap honest");
    check("a".equals(q.poll())&&"b".equals(q.peek()),"queue fifo");
    check(q.snapshot().size()==1,"queue snapshot");
    q.clear();check(q.isEmpty()&&q.poll()==null,"queue empty");
    // ToolError one style
    check(ToolError.userMessage("GIF",new Exception("No space left"))
      .contains("free space"),"error space");
    check(ToolError.userMessage("GIF",new Exception("x"))
      .endsWith("Your original file is safe."),"error safe line");
    check(!ToolError.reason(new RuntimeException(
      "com.zyro.compress.Engine failed Exception"))
      .contains("com.zyro"),"error no code leak");
    // Engine contract usable end to end
    ToolEngine<String,Long> e=new ToolEngine<String,Long>(){
      boolean cancelled=false;
      public String toolId(){return "gif";}
      public Probe probe(String in){return new Probe(ToolRegistry.VIDEO,100,1000,640,360);}
      public Estimate estimate(String in,Probe p){return Estimate.unknown("");}
      public Long run(String in,Progress pr){pr.onProgress(100,"Done");return 50L;}
      public void cancel(){cancelled=true;}
      public Verification verify(String in,Long out){
        return new Verification(out>0,out,Boolean.TRUE,"measured");}
    };
    check(e.probe("x").sizeBytes==100,"engine probe");
    check(e.estimate("x",e.probe("x")).outputBytes==-1,"engine estimate unknown honest");
    check(e.run("x",new ToolEngine.Progress(){
      public void onProgress(int p,String s){}
      public boolean isCancelled(){return false;}})==50L,"engine run");
    check(e.verify("x",50L).ok&&e.verify("x",50L).pass,"engine verify");
    // Source evidence
    String mf=read("app/src/main/AndroidManifest.xml");
    check(mf.contains("android:mimeType=\"audio/*\"")
      &&mf.contains("android:mimeType=\"image/*\"")
      &&mf.contains("android:mimeType=\"video/*\""),"manifest mime trio");
    check(mf.contains("versionCode=\"162\"")&&mf.contains("1.14.82"),"held version");
    String upd=read("update.json");
    check(upd.contains("\"versionName\": \"1.14.81\""),"feed stays published");
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    check(ui.contains("ACCENT = SELECTION_BLUE"),"accent blue");
    check(ui.contains("ACCENT_DEEP = 0xFF1A63D9"),"deep blue small text");
    check(!ui.contains("0xFFC93318")&&!ui.contains("0xFFE84FA3"),"ui no coral pink");
    check(ui.contains("ACTION_AUDIO_BECOMING_NOISY"),"noisy receiver");
    check(ui.contains("requestAudioFocus"),"audio focus request");
    check(ui.contains("AUDIOFOCUS_LOSS_TRANSIENT"),"focus loss pause");
    check(ui.contains("setWillPauseWhenDucked(true)"),"duck pause");
    String sc=read("app/src/main/java/com/zyro/compress/Screens.java");
    check(!sc.contains("Remove ads"),"premium no remove ads");
    check(sc.contains("No ads, ever"),"premium honest");
    check(sc.contains("internet is used only for updates and"),
      "update text crash consistent");
    check(!sc.contains("0xFFE84FA3")&&!sc.contains("0xFFFF8A00"),
      "screens no pink orange tiles");
    check(sc.contains("\"Pro\",9,"),"pro badge readable");
    String ma=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    check(ma.contains("bell.setLayoutParams(Ui.lp(Ui.dp(this, Ui.TOUCH_MIN)"),
      "bell 48dp");
    check(ma.contains("gear.setLayoutParams(Ui.lp(Ui.dp(this, Ui.TOUCH_MIN)"),
      "gear 48dp");
    check(ma.contains("PlaybackGuard.init(this)"),"focus init");
    check(ma.contains("JobQueue<QueuedJob>"),"one job queue");
    check(ma.contains("HistoryStore.add(this"),"one history store");
    check(ma.contains("SaveVerify.saveImage"),"save verify image");
    check(Logic.CHANGELOG_LINES[38].startsWith("v1.14.44"),"changelog held");
    check(Logic.CHANGELOG_LINES[38].contains("Zayed Ali"),"credit");
    System.out.println("Step28Test: "+n+" checks passed");
  }
}
