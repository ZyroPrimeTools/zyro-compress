package com.zyro.compress;
import java.nio.file.*;
public class Step22Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  static BatchAudioEngine.Item item(String uri,String name,long size,long dur,int tracks,String mime){
    BatchAudioEngine.Item it=new BatchAudioEngine.Item();
    it.uri=uri;it.name=name;it.sizeBytes=size;it.durationMs=dur;
    it.trackCount=tracks;it.trackMime=mime;it.trackSampleRate=48000;
    it.trackChannels=2;it.trackKbps=128;return it;}
  public static void main(String[]a)throws Exception{
    // State machine + no-audio skip alone
    BatchAudioEngine e=new BatchAudioEngine();
    check(e.add(item("content://v/1","clip.mp4",1000000,60000,1,"audio/mp4a-latm")),"add 1");
    check(e.add(item("content://v/2","silent.mp4",2000000,30000,0,"")),"add silent");
    check(e.add(item("content://v/3","clip.mp4",3000000,90000,2,"audio/mpeg")),"add same name");
    check(!e.add(item("content://v/1","dup.mp4",1,1000,1,"audio/mp4a-latm")),"duplicate uri refused");
    int[] added=e.addAll(java.util.Arrays.asList(
      item("content://v/1","dup.mp4",1,1000,1,"audio/mp4a-latm"),
      item("content://v/4","four.mp4",4000000,10000,1,"audio/opus")));
    check(added[0]==1&&added[1]==1,"addAll dedupe counts");
    check(e.eligibleCount()==3,"silent not eligible");
    BatchAudioEngine.Item silent=e.items().get(1);
    check(e.markSkipped(silent,Logic.extractNoAudioMessage()),"skip no audio");
    check(silent.state==BatchAudioEngine.State.SKIPPED,"skipped state");
    check(!e.setState(silent,BatchAudioEngine.State.WAITING),"skipped terminal");
    check(e.retryFailed()==0,"retry never retries skipped");
    // Done terminal, measured only
    BatchAudioEngine.Item first=e.items().get(0);
    check(!e.markDone(first,0,"content://o/1"),"done needs measured bytes");
    check(e.markRunning(first),"running");
    check(e.markDone(first,960000,"content://o/1"),"done measured");
    check(!e.setState(first,BatchAudioEngine.State.WAITING),"done never redone");
    check(e.totalOutputBytesMeasured()==960000,"output measured total");
    check(e.savedBytesMeasured()==40000,"saved measured");
    // Negative saved honest (WAV bigger than video)
    BatchAudioEngine wav=new BatchAudioEngine();
    wav.format=Logic.EXTRACT_WAV;
    BatchAudioEngine.Item w=item("content://v/w","small.mp4",100000,60000,1,"audio/mp4a-latm");
    wav.add(w);wav.markRunning(w);wav.markDone(w,11520000,"content://o/w");
    check(wav.savedBytesMeasured()<0,"negative saved not clamped");
    // Fail alone + retry failed/cancelled only
    BatchAudioEngine.Item third=e.items().get(2);
    e.markRunning(third);e.markFailed(third,"Could not read");
    BatchAudioEngine.Item fourth=e.items().get(3);
    e.markCancelled(fourth);
    check(e.hasFailed(),"has failed");
    check(e.retryFailed()==2,"retry failed+cancelled");
    check(first.state==BatchAudioEngine.State.DONE,"retry keeps done");
    check(silent.state==BatchAudioEngine.State.SKIPPED,"retry keeps skipped");
    // Cancel all scoped to unsettled
    check(e.cancelAll()==2,"cancel waiting only");
    check(first.state==BatchAudioEngine.State.DONE,"cancel keeps done");
    // Resume after restart: running requeues, done kept
    BatchAudioEngine r=new BatchAudioEngine();
    r.add(item("content://v/a","a.mp4",10,1000,1,"audio/mp4a-latm"));
    r.add(item("content://v/b","b.mp4",10,1000,1,"audio/mp4a-latm"));
    r.markRunning(r.items().get(0));
    r.markRunning(r.items().get(1));
    r.markDone(r.items().get(1),5,"content://o/b");
    check(r.resumeAfterRestart()==1,"running requeued once");
    check(r.items().get(0).state==BatchAudioEngine.State.WAITING,"requeued waiting");
    check(r.items().get(1).state==BatchAudioEngine.State.DONE,"done kept on resume");
    // Unique output names, duplicate names + format ext
    BatchAudioEngine names=new BatchAudioEngine();
    names.add(item("content://v/1","clip.mp4",1,1000,1,"audio/mp4a-latm"));
    names.add(item("content://v/2","clip.mp4",1,1000,1,"audio/mp4a-latm"));
    names.add(item("content://v/3","clip.mkv",1,1000,1,"audio/mpeg"));
    names.assignOutputNames();
    check(names.items().get(0).outputName.equals("clip.m4a"),"name 1 "+names.items().get(0).outputName);
    check(names.items().get(1).outputName.equals("clip (2).m4a"),"name unique "+names.items().get(1).outputName);
    check(names.items().get(2).outputName.equals("clip (3).m4a"),"name unique 3");
    names.format=Logic.EXTRACT_MP3;names.assignOutputNames();
    check(names.items().get(0).outputName.endsWith(".mp3"),"mp3 ext follows format");
    check(!names.items().get(0).copies(Logic.EXTRACT_MP3,true),"AAC never copies to mp3");
    check(names.items().get(0).copies(Logic.EXTRACT_M4A,true),"AAC copies to m4a");
    check(!names.items().get(2).copies(Logic.EXTRACT_M4A,true),"mp3 track re-encodes");
    // Estimate: eligible only, unknown copy stays unknown
    BatchAudioEngine est=new BatchAudioEngine();
    est.add(item("content://v/1","a.mp4",1,60000,1,"audio/mpeg"));
    est.add(item("content://v/2","b.mp4",1,60000,0,""));
    check(est.totalEstimateBytes()>0,"estimate eligible only");
    BatchAudioEngine.Item unknown=item("content://v/3","c.mp4",1,60000,1,"audio/mp4a-latm");
    unknown.trackKbps=0;est.add(unknown);
    check(est.totalEstimateBytes()==0,"unknown copy estimate stays unknown");
    // Progress + ETA
    BatchAudioEngine prog=new BatchAudioEngine();
    prog.add(item("content://v/1","a.mp4",1,60000,1,"audio/mpeg"));
    prog.add(item("content://v/2","b.mp4",1,60000,1,"audio/mpeg"));
    prog.markRunning(prog.items().get(0));
    prog.markDone(prog.items().get(0),10,"content://o/1");
    check(prog.totalProgress()==50,"progress half");
    prog.startedAtMs=1000;
    check(prog.etaMs(61000)==60000,"eta estimate");
    check(prog.etaMs(500)==-1,"eta unknown early");
    // Persistence round trip + corrupt + fake done
    BatchAudioEngine p=new BatchAudioEngine();
    p.format=Logic.EXTRACT_MP3;p.kbps=256;p.copy=false;
    p.pauseOnLowBattery=false;p.startedAtMs=1234;
    BatchAudioEngine.Item pi=item("content://v/1","my clip.mp4",5000,45000,2,"audio/mp4a-latm");
    pi.trackOrdinal=1;pi.trackLabel="Track 2 · AAC";pi.outputName="my clip.mp3";
    p.add(pi);
    BatchAudioEngine.Item pd=item("content://v/2","done.mp4",9000,10000,1,"audio/mpeg");
    p.add(pd);p.markRunning(pd);p.markDone(pd,800,"content://o/d");
    BatchAudioEngine.Item pf=item("content://v/3","fake.mp4",9000,10000,1,"audio/mpeg");
    pf.state=BatchAudioEngine.State.DONE;pf.outputBytes=0;p.add(pf);
    String text=p.serialize();
    BatchAudioEngine back=BatchAudioEngine.deserialize(text+"\ngarbage-row");
    check(back.size()==3,"restore size corrupt skipped");
    check(back.format==Logic.EXTRACT_MP3&&back.kbps==256&&!back.copy,"restore setting");
    check(!back.pauseOnLowBattery&&back.startedAtMs==1234,"restore options");
    check(back.items().get(0).trackOrdinal==1,"restore track choice");
    check(back.items().get(0).outputName.equals("my clip.mp3"),"restore output name");
    check(back.items().get(1).state==BatchAudioEngine.State.DONE
      &&back.items().get(1).outputBytes==800,"restore done measured");
    check(back.items().get(2).state==BatchAudioEngine.State.WAITING,"fake done requeued");
    check(BatchAudioEngine.deserialize(null).isEmpty(),"null restore empty");
    check(BatchAudioEngine.deserialize("").isEmpty(),"empty restore empty");
    // Cap 100
    BatchAudioEngine cap=new BatchAudioEngine();
    for(int i=0;i<105;i++)cap.add(item("content://v/"+i,"v"+i+".mp4",1,1000,1,"audio/mpeg"));
    check(cap.size()==Logic.CONVERT_MAX_FILES,"cap 100");
    // Runner: no-audio skips, bad file fails alone
    BatchAudioEngine run=new BatchAudioEngine();
    run.add(item("content://v/1","silent.mp4",1,1000,0,""));
    run.add(item("content://v/2","bad.mp4",1,1000,1,"audio/mpeg"));
    run.setRunner((it,pr)->{throw new Exception("decode failed");});
    try{run.run(run.items().get(0),null);}catch(Exception ex){check(false,"skip must not throw");}
    check(run.items().get(0).state==BatchAudioEngine.State.SKIPPED,"runner skips no audio");
    boolean threw=false;
    try{run.run(run.items().get(1),null);}catch(Exception ex){threw=true;}
    check(threw&&run.items().get(1).state==BatchAudioEngine.State.FAILED,"runner fail alone");
    check(run.verify(run.items().get(1),run.items().get(1)).ok==false,"verify failed not ok");
    check("batchAudio".equals(run.toolId()),"tool id");
    check(ToolRegistry.byId("batchAudio").step==22,"registry step 22");
    // Wiring
    String eng=read("app/src/main/java/com/zyro/compress/BatchAudioEngine.java");
    check(eng.contains("class BatchAudioEngine"),"own engine");
    check(eng.contains("implements ToolEngine"),"toolengine contract");
    check(eng.contains("AudioExtractEngine"),"reuses extract engine");
    check(eng.contains("extractNoAudioMessage"),"no audio explained");
    String scr=read("app/src/main/java/com/zyro/compress/BatchAudioScreen.java");
    check(scr.contains("backHeader(\"Batch Audio\""),"one name header");
    check(scr.contains("zyro_batch_audio"),"persisted state");
    check(scr.contains("Pause after this video"),"pause honest label");
    check(scr.contains("Retry failed and cancelled"),"retry honest label");
    check(scr.contains("cancelBatchJobs(\"Batch Audio\")"),"cancel scoped");
    check(scr.contains("Music/ZyroCompress"),"save folder stated");
    check(scr.contains("thumbView"),"thumbnails");
    check(scr.contains("trackCount > 1"),"track choice multi only");
    check(scr.contains("Use in another tool"),"result use in tool");
    check(scr.contains("ACCENT_DEEP"),"deep blue primary");
    check(scr.contains("enqueued"),"no duplicate enqueue");
    check(scr.contains("jobItem"),"callback item ref not index");
    check(scr.contains("Files added while paused"),"resume joins added");
    check(scr.contains("no duplicate sticky"),"finished no duplicate bar");
    check(!scr.contains("Batch convert"),"no second name screen");
    String screens=read("app/src/main/java/com/zyro/compress/Screens.java");
    check(screens.contains("BatchAudioScreen.showSeeded(a,"),"seeded entries screen");
    check(screens.contains("BatchAudioScreen.show(a)"),"home premium screen");
    check(!screens.contains("runBatchConvert"),"blind run retired");
    check(!screens.contains("\"Batch convert\""),"no second name screens");
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    check(main.contains("cancelBatchJobs(String label)"),"scoped cancel label");
    check(main.contains("\"Batch Audio\".equals(q.toolLabel)"),"gates batch audio");
    check(main.contains("zyro_batch_audio"),"gate prefs batch audio");
    check(main.contains("other.callback = incoming"),"duplicate callback chained");
    String nt=read("app/src/main/java/com/zyro/compress/NewTools.java");
    check(!nt.contains("batchConvert"),"dead batch convert removed");
    check(Logic.jobStatusFor("Batch Audio").equals("Extracting audio"),"job status");
    // Held version + feed untouched
    String gradle=read("app/build.gradle");
    check(gradle.contains("versionCode 166")&&gradle.contains("1.14.86"),"held version");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(mf.contains("versionCode=\"166\"")&&mf.contains("1.14.86"),"manifest held");
    check(Logic.CHANGELOG_LINES[15].startsWith("v1.14.71:"),"changelog top");
    check(Logic.CHANGELOG_LINES[15].endsWith("Developer Zayed Ali."),"changelog credit");
    check(Logic.CHANGELOG_LINES[18].startsWith("v1.14.68:"),"changelog previous kept");
    String feed=read("update.json");
    check(feed.contains("\"versionCode\": 166"),"feed v1.14.86 published");
    check(feed.contains("1.14.86"),"feed v1.14.86 v1.14.86");
    System.out.println("Step22Test PASS "+n+" checks");
  }
}
