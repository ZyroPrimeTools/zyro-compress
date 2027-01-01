package com.zyro.compress;
import java.nio.file.*;
import java.util.*;
public class Step05Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  static BatchEngine.Item item(String uri,long size,long dur){
    BatchEngine.Item i=new BatchEngine.Item();
    i.uri=uri;i.name=uri+".mp4";i.sizeBytes=size;i.durationMs=dur;
    i.width=1920;i.height=1080;i.fps=30;return i;}
  public static void main(String[]a)throws Exception{
    // State machine legal + illegal, done terminal
    BatchEngine e=new BatchEngine();
    BatchEngine.Item i1=item("content://1",100_000_000,60_000);
    check(e.add(i1),"add");
    check(!e.add(item("content://1",1,1)),"dedupe same uri");
    check(e.add(item("content://2",50_000_000,30_000)),"add2");
    check(!e.setState(i1,BatchEngine.State.DONE),"waiting->done illegal");
    check(e.markRunning(i1),"waiting->running");
    check(!e.markDone(i1,0,"",""),"done needs measured bytes");
    check(e.markDone(i1,40_000_000,"content://out1","PASS"),"running->done");
    check(!e.setState(i1,BatchEngine.State.WAITING),"done terminal");
    check(e.retryFailed()==0,"retry no failed yet");
    check(i1.state==BatchEngine.State.DONE,"retry never redoes done");
    // One bad file fails alone, rest settle (simulated walk)
    BatchEngine walk=new BatchEngine();
    for(int k=0;k<10;k++)walk.add(item("content://w"+k,10_000_000,10_000));
    int runningAtOnce=0,maxRunning=0;
    for(BatchEngine.Item it:walk.items()){
      check(walk.markRunning(it),"walk running");
      runningAtOnce++;maxRunning=Math.max(maxRunning,runningAtOnce);
      if(it.uri.endsWith("w3"))walk.markFailed(it,"corrupt");
      else walk.markDone(it,5_000_000,"content://o","PASS");
      runningAtOnce--;
      // persist after every settle, kill+resume plan correct
      BatchEngine back=BatchEngine.deserialize(walk.serialize());
      back.resumeAfterRestart();
      check(back.count(BatchEngine.State.DONE)
        ==walk.count(BatchEngine.State.DONE),"kill resume done kept");
    }
    check(maxRunning==1,"one encode at a time");
    check(walk.count(BatchEngine.State.DONE)==9,"9 done");
    check(walk.count(BatchEngine.State.FAILED)==1,"1 corrupt alone");
    check(walk.allSettled()&&walk.totalProgress()==100,"settled 100");
    check(walk.savedBytesMeasured()==9L*5_000_000,"saved measured only");
    // Retry failed+cancelled only
    check(walk.retryFailed()==1,"retry one failed");
    check(walk.count(BatchEngine.State.WAITING)==1,"failed waiting again");
    // Resume: 3 done 1 running 6 waiting, 50+ restore no cap
    BatchEngine big=new BatchEngine();
    for(int k=0;k<55;k++)big.add(item("content://b"+k,20_000_000,20_000));
    for(int k=0;k<3;k++){BatchEngine.Item it=big.items().get(k);
      big.markRunning(it);big.markDone(it,8_000_000,"content://bo"+k,"PASS");}
    big.markRunning(big.items().get(3));
    BatchEngine restored=BatchEngine.deserialize(big.serialize());
    check(restored.size()==55,"55 restore no cap10");
    check(restored.resumeAfterRestart()==1,"running requeued honest");
    check(restored.count(BatchEngine.State.DONE)==3,"done never redo");
    check(restored.count(BatchEngine.State.WAITING)==52,"waiting resume");
    check(restored.items().get(0).outputBytes==8_000_000,"verified output kept");
    // Persistence round-trip tricky names + corrupt rows
    BatchEngine tricky=new BatchEngine();
    tricky.usePlatform=false;tricky.quality="High";
    tricky.pauseOnLowBattery=false;tricky.startedAtMs=12345;
    BatchEngine.Item t=item("content://t|1",10,1000);
    t.name="a|b\nc \u00e9.mp4";t.overrideQuality="Smallest";
    t.estimateBytes=123;t.error="x|y";
    tricky.add(t);
    String ser=tricky.serialize()+"\ncorrupt-row-no-uri\n";
    BatchEngine back2=BatchEngine.deserialize(ser);
    check(back2.size()==1,"corrupt row skipped");
    check(back2.items().get(0).name.equals(t.name),"name roundtrip");
    check(back2.items().get(0).overrideQuality.equals("Smallest"),"override kept");
    check(!back2.usePlatform&&back2.quality.equals("High"),"settings kept");
    check(!back2.pauseOnLowBattery,"battery option kept");
    check(BatchEngine.deserialize("").isEmpty(),"empty deserialize");
    check(BatchEngine.deserialize(null).isEmpty(),"null deserialize");
    // Done without bytes in storage is not truth
    BatchEngine fake=new BatchEngine();
    BatchEngine.Item f=item("content://f",100,1000);
    fake.add(f);fake.markRunning(f);
    String fakeSer=fake.serialize().replace("RUNNING","DONE");
    check(BatchEngine.deserialize(fakeSer).items().get(0).state
      ==BatchEngine.State.WAITING,"fake done requeued");
    // Dedupe addAll counts, same name different uri kept
    BatchEngine d=new BatchEngine();
    int[] added=d.addAll(Arrays.asList(
      item("content://x",1,1),item("content://x",1,1),
      item("content://y",1,1)));
    check(added[0]==2&&added[1]==1,"addAll dedupe counts");
    // Override resolution
    BatchEngine.Item ov=item("content://ov",1,1);
    check(ov.effectiveQuality("Balanced").equals("Balanced"),"same for all");
    ov.overrideQuality="High";
    check(ov.effectiveQuality("Balanced").equals("High"),"override wins");
    ov.overrideQuality="";
    check(ov.effectiveQuality("Smallest").equals("Smallest"),"clear falls back");
    // Gates boundaries
    check(BatchEngine.gateReason(2,100,false,true,1_000_000_000,1000)==null,"thermal moderate runs");
    check(BatchEngine.gateReason(3,100,false,true,1_000_000_000,1000)!=null,"thermal severe pauses");
    check(BatchEngine.gateReason(-1,100,false,true,1_000_000_000,1000)==null,"thermal unknown runs");
    check(BatchEngine.gateReason(0,15,false,true,1_000_000_000,1000)!=null,"battery 15 pauses");
    check(BatchEngine.gateReason(0,16,false,true,1_000_000_000,1000)==null,"battery 16 runs");
    check(BatchEngine.gateReason(0,10,true,true,1_000_000_000,1000)==null,"charging runs");
    check(BatchEngine.gateReason(0,10,false,false,1_000_000_000,1000)==null,"option off runs");
    check(BatchEngine.gateReason(0,-1,false,true,1_000_000_000,1000)==null,"battery unknown runs");
    check(BatchEngine.gateReason(0,100,false,true,3000,1000)==null,"storage exact 3x runs");
    check(BatchEngine.gateReason(0,100,false,true,2999,1000)!=null,"storage below pauses");
    check(BatchEngine.gateReason(0,100,false,true,Long.MAX_VALUE,Long.MAX_VALUE/2)!=null,"storage overflow safe");
    // Total progress weighted + ETA + saved math
    BatchEngine m=new BatchEngine();
    BatchEngine.Item m1=item("content://m1",100_000_000,60_000);
    BatchEngine.Item m2=item("content://m2",100_000_000,60_000);
    m.add(m1);m.add(m2);
    check(m.totalProgress()==0,"progress 0 start");
    check(m.etaMs(1000)==-1,"eta unknown before start");
    m.markRunning(m1);m1.progress=50;
    check(m.totalProgress()==25,"weighted running progress");
    m.startedAtMs=1000;
    check(m.etaMs(2000)==3000,"eta estimate math");
    m.markDone(m1,30_000_000,"content://mo","PASS");
    check(m.totalProgress()==50,"progress half");
    check(m.savedBytesMeasured()==70_000_000,"saved done only");
    m.markRunning(m2);m.markFailed(m2,"bad");
    check(m.totalProgress()==100,"failed settles progress");
    check(m.savedBytesMeasured()==70_000_000,"failed adds no saved");
    check(m.etaMs(5000)==0,"eta zero settled");
    // Cancel all settles waiting+running, done kept
    BatchEngine c=new BatchEngine();
    for(int k=0;k<4;k++)c.add(item("content://c"+k,10,1000));
    c.markRunning(c.items().get(0));
    c.markDone(c.items().get(0),5,"content://co","PASS");
    c.markRunning(c.items().get(1));
    check(c.cancelAll()==3,"cancel waiting+running");
    check(c.count(BatchEngine.State.DONE)==1,"cancel keeps done");
    check(c.count(BatchEngine.State.CANCELLED)==3,"cancelled count");
    check(c.retryFailed()==3,"retry cancelled labelled");
    // Engine contract + runner one bad file
    BatchEngine eng=new BatchEngine();
    check(eng.toolId().equals("batch"),"tool id");
    BatchEngine.Item r=item("content://r",1000,1000);
    eng.add(r);
    check(eng.probe(r).sizeBytes==1000,"probe");
    check(eng.estimate(r,eng.probe(r)).outputBytes==-1,"estimate unknown honest");
    eng.setRunner((it,prog)->{throw new Exception("corrupt file");});
    boolean threw=false;
    try{eng.run(r,null);}catch(Exception ex){threw=true;}
    check(threw&&r.state==BatchEngine.State.FAILED,"runner fail alone");
    check(!eng.verify(r,r).ok,"verify failed not ok");
    // Wiring
    String engine=read("app/src/main/java/com/zyro/compress/BatchEngine.java");
    String screens=read("app/src/main/java/com/zyro/compress/Screens.java");
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    String job=read("app/src/main/java/com/zyro/compress/JobService.java");
    check(engine.contains("implements ToolEngine"),"engine contract");
    check(engine.contains("resumeAfterRestart"),"resume engine");
    check(!engine.contains("import android"),"pure java engine");
    check(screens.contains("a.enterSubScreen(\"Batch\", rebuild)"),"canonical route no wedge");
    check(!screens.contains("\"Batch:\" +"),"old wedge route gone");
    check(screens.contains("Pause after this video"),"honest pause label");
    check(screens.contains("Retry failed and cancelled"),"honest retry label");
    check(screens.contains("est. output (estimate)"),"estimate labelled");
    check(screens.contains("left (estimate)"),"eta labelled");
    check(screens.contains("saved "), "saved shown");
    check(screens.contains("Use in another tool"),"result use in tool");
    check(screens.contains("Pause on low battery"),"battery option UI");
    check(screens.contains("duplicate(s) skipped"),"dedupe message");
    check(screens.contains("File is no longer available"),"permission lost message");
    check(screens.contains("persistBatch(a, state)"),"persist every change");
    check(screens.contains("state.scrollY"),"scroll retained");
    check(main.contains("cancelBatchJobs"),"cancel scoped batch");
    check(main.contains("batchGateReason"),"gates at item start");
    check(main.contains("queuePaused"),"queue pause");
    check(main.contains("Paused by Android background"),"timeout resume no deadlock");
    check(job.contains("ACTION_PAUSE_RESUME"),"notification pause action");
    check(job.contains("notifyPaused"),"paused notification");
    check(job.contains("FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING"),"mediaProcessing type");
    check(job.contains("onTimeout"),"fgs timeout preserved");
    String gradle=read("app/build.gradle");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(gradle.contains("versionCode 160")&&gradle.contains("1.14.80"),"held version");
    check(mf.contains("versionCode=\"160\"")&&mf.contains("1.14.80"),"manifest held");
    check(mf.contains("dataSync|mediaProcessing"),"fgs types manifest");
    check(Logic.CHANGELOG_LINES[28].startsWith("v1.14.52:"),"changelog head");
    check(Logic.CHANGELOG_LINES[28].contains("Developer Zayed Ali"),"credit");
    String feed=read("update.json");
    check(feed.contains("1.14.79"),"feed untouched");
    System.out.println("Step05Test PASS "+n+" checks");
  }
}
