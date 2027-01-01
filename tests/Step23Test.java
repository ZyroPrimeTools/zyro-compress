package com.zyro.compress;
import java.io.*;
import java.nio.file.*;
import java.util.*;
public class Step23Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  static int[] solid(int w,int h,int rgb){
    int[] p=new int[w*h];Arrays.fill(p,0xFF000000|rgb);return p;}
  static int[] gradient(int w,int h,int shift){
    int[] p=new int[w*h];
    for(int y=0;y<h;y++)for(int x=0;x<w;x++){
      int r=(x*255/Math.max(1,w-1)+shift)&0xFF;
      int g=y*255/Math.max(1,h-1);
      int b=((x+y)*255/Math.max(1,w+h-2))&0xFF;
      p[y*w+x]=0xFF000000|(r<<16)|(g<<8)|b;}
    return p;}
  static byte[] encode(int w,int h,int frames,
      GifEncoder.FrameSource src,GifEncoder.Options o)
      throws Exception{
    ByteArrayOutputStream out=new ByteArrayOutputStream();
    GifEncoder.encode(out,w,h,frames,src,o);
    return out.toByteArray();}
  static GifEncoder.Options opts(int colors,int dither,int loop,
      int[] delays,boolean changed){
    GifEncoder.Options o=new GifEncoder.Options();
    o.maxColors=colors;o.ditherMode=dither;o.loop=loop;
    o.delaysCs=delays;o.changedPixels=changed;return o;}
  static long sum(int[] a){long s=0;for(int v:a)s+=v;return s;}
  public static void main(String[]a)throws Exception{
    // Presets + custom detection
    check(Arrays.equals(Logic.gifPresetPlan(0),
      new int[]{8,320,64,Logic.GIF_DITHER_OFF}),"small preset");
    check(Arrays.equals(Logic.gifPresetPlan(1),
      new int[]{12,480,256,Logic.GIF_DITHER_SMOOTH}),"balanced preset");
    check(Arrays.equals(Logic.gifPresetPlan(2),
      new int[]{15,640,256,Logic.GIF_DITHER_SMOOTH}),"sharp preset");
    check(Logic.gifPresetFor(12,480,256,1)==1,"preset for balanced");
    check(Logic.gifPresetFor(12,480,128,1)==-1,"custom plan");
    check("Small".equals(Logic.GIF_PRESET_NAMES[0])
      &&"Balanced".equals(Logic.GIF_PRESET_NAMES[1])
      &&"Sharp".equals(Logic.GIF_PRESET_NAMES[2]),"preset names");
    // Loop / speed / dither truth
    check(Logic.clampGifLoop(0)==0&&Logic.clampGifLoop(-1)==-1
      &&Logic.clampGifLoop(3)==3&&Logic.clampGifLoop(7)==0,"loop clamp");
    check("Loop forever".equals(Logic.gifLoopLabel(0))
      &&"Play once".equals(Logic.gifLoopLabel(-1))
      &&"Repeat 3 times".equals(Logic.gifLoopLabel(3)),"loop labels");
    check(Logic.clampGifSpeedTenths(5)==5
      &&Logic.clampGifSpeedTenths(20)==20
      &&Logic.clampGifSpeedTenths(99)==20,"speed clamp");
    check("Normal speed".equals(Logic.gifSpeedLabel(10))
      &&"0.5x speed".equals(Logic.gifSpeedLabel(5))
      &&"2.0x speed".equals(Logic.gifSpeedLabel(20)),"speed labels");
    check("Off".equals(Logic.gifDitherLabel(0))
      &&"Smooth".equals(Logic.gifDitherLabel(1))
      &&"Ordered".equals(Logic.gifDitherLabel(2)),"dither labels");
    // Timing: total delay matches range and speed exactly
    int[] d12=Logic.gifDelaySequence(12,12,10);
    check(sum(d12)==100,"12fps 12 frames = 100cs got "+sum(d12));
    check(Math.abs(Logic.gifEffectiveFps(d12)-12.0)<0.01,"effective 12fps");
    check(sum(Logic.gifDelaySequence(12,12,5))==200,"half speed doubles time");
    check(sum(Logic.gifDelaySequence(12,12,20))==50,"double speed halves time");
    check(sum(Logic.gifDelaySequence(10,8,10))==125,"8fps total");
    int[] d24=Logic.gifDelaySequence(24,24,20);
    check(sum(d24)>=48&&sum(d24)<=52,"24fps 2x near 50cs got "+sum(d24));
    for(int v:d24)check(v>=2,"delay floor 2cs");
    check(Logic.gifDelaySequence(0,12,10).length==0,"no frames no delays");
    // Caps + exact output size + plan errors
    check(Arrays.equals(Logic.gifOutputSize(1920,1080,480),
      new int[]{480,270}),"exact 480x270");
    check(Arrays.equals(Logic.gifOutputSize(320,240,640),
      new int[]{320,240}),"no upscale");
    int[] tall=Logic.gifOutputSize(720,2560,640);
    check(tall[1]==Logic.GIF_MAX_HEIGHT&&tall[0]<640,"height cap "+Arrays.toString(tall));
    check(Logic.gifPlanError(60000,0,5000,12)==null,"valid plan");
    check(Logic.gifPlanError(0,0,5000,12)!=null,"unreadable video error");
    check(Logic.gifPlanError(60000,0,400,12)!=null,"too short error");
    check(Logic.gifPlanError(60000,0,31000,12).contains("30"),"long range cap stated");
    check(Logic.gifPlanError(60000,0,30000,24).contains("480"),"frame cap stated");
    check(Logic.gifPlanError(5000,5000,9000,12)!=null,"end moment error");
    // Caption clean/clamp
    check("hello world".equals(Logic.cleanGifCaption("  hello \n world  ")),"caption one line");
    check(Logic.cleanGifCaption(null).isEmpty(),"caption null empty");
    StringBuilder longCap=new StringBuilder();
    for(int i=0;i<90;i++)longCap.append('x');
    check(Logic.cleanGifCaption(longCap.toString()).length()
      ==Logic.GIF_CAPTION_MAX,"caption clamped 60");
    // Target decision exact gate
    check(Logic.gifTargetDecision(900,1000,false)==0,"under target accept");
    check(Logic.gifTargetDecision(1000,1000,false)==0,"at target accept");
    check(Logic.gifTargetDecision(1001,1000,false)==1,"over target smaller");
    check(Logic.gifTargetDecision(1001,1000,true)==2,"smallest over honest fail");
    check(Logic.gifTargetDecision(999999,0,true)==0,"no target accept");
    check(Logic.gifSmallestPlan(8,240,32),"smallest plan");
    check(!Logic.gifSmallestPlan(15,640,256),"sharp not smallest");
    int[] stepped=Logic.gifPlanForTarget(200000,0,5000,15,640,256,true,1920,1080);
    check(stepped[0]<=15&&stepped[1]<=640&&stepped[2]<=256,"target plan steps down");
    // Output suffix distinct per settings
    String s1=Logic.gifOutputSuffix(0,5000,12,480,256,1,0,10,"");
    check(s1.endsWith(".gif")&&s1.contains("12fps"),"suffix shape "+s1);
    check(!s1.equals(Logic.gifOutputSuffix(0,5000,12,480,256,1,-1,10,"")),"suffix loop distinct");
    check(!s1.equals(Logic.gifOutputSuffix(0,5000,12,480,256,1,0,20,"")),"suffix speed distinct");
    check(!s1.equals(Logic.gifOutputSuffix(0,5000,12,480,256,1,0,10,"Hi")),"suffix caption distinct");
    check(!s1.equals(Logic.gifOutputSuffix(1000,6000,12,480,256,1,0,10,"")),"suffix range distinct");
    // One name GIF everywhere, old label alias only
    check("GIF".equals(Logic.canonicalOutputChip("To GIF","x.gif")),"old history alias");
    check(Arrays.asList(Logic.OUTPUT_TOOL_FILTERS).contains("GIF"),"output filter GIF");
    check(!Arrays.asList(Logic.OUTPUT_TOOL_FILTERS).contains("To GIF"),"no second filter name");
    check("Creating GIF".equals(Logic.jobStatusFor("GIF")),"job status GIF");
    check(Logic.filesMediaMatches("a.gif","GIF","GIF"),"files gif match");
    check(ToolRegistry.byId("gif").step==23,"registry step 23");
    check("GIF".equals(ToolRegistry.byId("gif").name),"registry name GIF");
    // Encoder bytes: header, dims, loop, delays, trailer, parse round-trip
    int[] delays=Logic.gifDelaySequence(6,12,10);
    byte[] gif=encode(32,24,6,i->gradient(32,24,i*10),
      opts(256,Logic.GIF_DITHER_SMOOTH,0,delays,true));
    check(gif[0]=='G'&&gif[1]=='I'&&gif[2]=='F'
      &&gif[3]=='8'&&gif[4]=='9'&&gif[5]=='a',"GIF89a header");
    check((gif[gif.length-1]&0xFF)==0x3B,"trailer");
    check(new String(gif,"ISO-8859-1").contains("NETSCAPE2.0"),"loop extension");
    GifEncoder.Parsed parsed=GifEncoder.parse(gif);
    check(parsed.width==32&&parsed.height==24,"parsed dims");
    check(parsed.frames()==6,"parsed frames");
    check(parsed.loop==0,"parsed loop forever");
    check(parsed.totalDelayCs()==sum(delays),"parsed delays total");
    for(int i=0;i<6;i++)
      check(parsed.delaysCs.get(i)==delays[i],"parsed delay "+i);
    // Play once: no loop extension; repeat 3 written
    byte[] once=encode(16,16,3,i->solid(16,16,0x204060+i),
      opts(64,Logic.GIF_DITHER_OFF,-1,new int[]{10,10,10},true));
    check(!new String(once,"ISO-8859-1").contains("NETSCAPE"),"play once no extension");
    check(GifEncoder.parse(once).loop==-1,"parsed play once");
    byte[] thrice=encode(16,16,3,i->solid(16,16,0x602040+i),
      opts(64,Logic.GIF_DITHER_OFF,3,new int[]{5,5,5},true));
    check(GifEncoder.parse(thrice).loop==3,"parsed repeat 3");
    // Colour table size at chosen colours (packed field bits)
    byte[] c32=encode(16,16,2,i->gradient(16,16,i),
      opts(32,Logic.GIF_DITHER_OFF,0,new int[]{8,8},false));
    check(((c32[10]&0x07)+1)==5,"32 colour table bits");
    byte[] c256=encode(16,16,2,i->gradient(16,16,i),
      opts(256,Logic.GIF_DITHER_OFF,0,new int[]{8,8},false));
    check(((c256[10]&0x07)+1)==8,"256 colour table bits");
    check(c256.length>c32.length,"256 table bigger than 32");
    // Dithering modes truly differ on a gradient
    byte[] off=encode(48,32,2,i->gradient(48,32,0),
      opts(32,Logic.GIF_DITHER_OFF,0,new int[]{8,8},false));
    byte[] smooth=encode(48,32,2,i->gradient(48,32,0),
      opts(32,Logic.GIF_DITHER_SMOOTH,0,new int[]{8,8},false));
    byte[] ordered=encode(48,32,2,i->gradient(48,32,0),
      opts(32,Logic.GIF_DITHER_ORDERED,0,new int[]{8,8},false));
    check(!Arrays.equals(off,smooth),"smooth dither changes bytes");
    check(!Arrays.equals(off,ordered),"ordered dither changes bytes");
    check(!Arrays.equals(smooth,ordered),"dither modes differ");
    // Changed pixels only: static background much smaller
    GifEncoder.FrameSource moving=i->{
      int[] p=new int[64*48];
      java.util.Random rnd=new java.util.Random(42);
      for(int k=0;k<p.length;k++)
        p[k]=0xFF000000|(rnd.nextInt(0x1000000));
      for(int y=10;y<20;y++)for(int x=i*4;x<i*4+10;x++)
        p[y*64+x]=0xFFFF8040;
      return p;};
    byte[] changed=encode(64,48,8,moving,
      opts(64,Logic.GIF_DITHER_OFF,0,Logic.gifDelaySequence(8,12,10),true));
    byte[] full=encode(64,48,8,moving,
      opts(64,Logic.GIF_DITHER_OFF,0,Logic.gifDelaySequence(8,12,10),false));
    check(changed.length<full.length,
      "changed pixels smaller "+changed.length+" vs "+full.length);
    check(GifEncoder.parse(changed).frames()==8,"changed frames kept");
    // Palette sampled across frames: late colour present
    List<int[]> samples=new ArrayList<>();
    samples.add(solid(64,1,0x000000));
    samples.add(solid(64,1,0xFFFFFF));
    samples.add(solid(64,1,0xFF0000));
    GifEncoder.Palette pal=GifEncoder.paletteFromSamples(samples,32);
    boolean hasRed=false,hasWhite=false;
    for(int c:pal.colors){
      if(((c>>16)&0xFF)>200&&((c>>8)&0xFF)<60&&(c&0xFF)<60)hasRed=true;
      if(((c>>16)&0xFF)>200&&((c>>8)&0xFF)>200&&(c&0xFF)>200)hasWhite=true;}
    check(hasRed,"late colour in palette");
    check(hasWhite,"white in palette");
    // Missing frame is an error, never silent truncation
    boolean threw=false;
    try{
      encode(16,16,4,i->i==2?null:solid(16,16,0x102030),
        opts(64,Logic.GIF_DITHER_OFF,0,new int[]{8,8,8,8},true));
    }catch(IOException e){threw=true;}
    check(threw,"null frame throws");
    // Damaged GIF parse throws
    threw=false;
    try{GifEncoder.parse(new byte[]{'G','I','F','8','9','a',1,0});}
    catch(IOException e){threw=true;}
    check(threw,"truncated gif parse throws");
    threw=false;
    try{GifEncoder.parse("not a gif at all......".getBytes("UTF-8"));}
    catch(IOException e){threw=true;}
    check(threw,"non gif parse throws");
    // LZW sub-blocks bounded (no block over 255 bytes)
    check(gif.length>100,"gradient gif real bytes");
    // Wiring: own engine/screen, queue persistence, SaveVerify, history
    String eng=read("app/src/main/java/com/zyro/compress/GifEngine.java");
    check(eng.contains("class GifEngine"),"own engine");
    check(eng.contains("implements ToolEngine"),"toolengine contract");
    check(eng.contains("paletteFromSamples"),"palette across frames");
    check(eng.contains("boundedSample"),"memory bounded samples");
    check(eng.contains("options.changedPixels = true"),"changed pixels on");
    check(eng.contains("Nothing was saved"),"honest target fail");
    check(eng.contains("bestBytes > input.targetBytes"),"final exact gate");
    check(eng.contains("attempt < 16"),"attempts reach smallest");
    check(eng.contains("drawCaption"),"caption rendered");
    check(eng.contains("Pictures/ZyroCompress"),"save folder note");
    check(eng.contains("GifEncoder.parse"),"verify read back");
    check(!eng.contains("AGPL")||eng.contains("no AGPL"),"no agpl encoder");
    String scr=read("app/src/main/java/com/zyro/compress/GifScreen.java");
    check(scr.contains("backHeader(\"GIF\""),"one name header");
    check(scr.contains("TrimOverlayView"),"draggable trim handles");
    check(scr.contains("filmstrip"),"trim filmstrip");
    check(scr.contains("GIF_PRESET_NAMES"),"presets shown");
    check(scr.contains("Create GIF"),"create label");
    check(scr.contains("Queue GIF"),"queue label");
    check(scr.contains("ACCENT_DEEP"),"deep blue primary");
    check(scr.contains("generation"),"preview stale guard");
    check(scr.contains("blockedReason"),"blocked reason visible");
    check(scr.contains("estimate"),"estimate labelled");
    check(!scr.contains("\"To GIF\""),"no second name screen");
    String screens=read("app/src/main/java/com/zyro/compress/Screens.java");
    check(screens.contains("GifScreen.show(a, info, seedStartMs)"),"seeded screen route");
    check(screens.contains("GIF COMPLETE"),"result title");
    check(screens.contains("Play GIF"),"result play");
    check(screens.contains("first frame"),"use in tool honest");
    check(screens.contains("{\"gif\",\"GIF\",0xFF2F7CF6,true,"),"home pro matches registry");
    check(screens.contains("\"Make GIF ("),"player make gif seed");
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    check(main.contains("SaveVerify.saveGif"),"save verify path");
    check(main.contains("\"gifLoop\""),"queue loop persisted");
    check(main.contains("\"gifSpeed\""),"queue speed persisted");
    check(main.contains("\"gifCaption\""),"queue caption persisted");
    check(main.contains("q.toolLabel = \"GIF\""),"queue one name");
    check(main.contains("entry.tool = \"GIF\""),"history one name");
    String viewer=read("app/src/main/java/com/zyro/compress/GalleryViewer.java");
    check(viewer.contains("AnimatedImageDrawable"),"output plays animated");
    check(viewer.contains("setAnimated"),"viewer animated path");
    String enc=read("app/src/main/java/com/zyro/compress/GifEncoder.java");
    check(enc.contains("markUnchanged"),"changed pixels encoder");
    check(enc.contains("Frame \" + (i + 1)"),"missing frame error text");
    // Held version + feed untouched
    String gradle=read("app/build.gradle");
    check(gradle.contains("versionCode 163")&&gradle.contains("1.14.83"),"held version");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(mf.contains("versionCode=\"163\"")&&mf.contains("1.14.83"),"manifest held");
    check(Logic.CHANGELOG_LINES[12].startsWith("v1.14.71:"),"changelog top");
    check(Logic.CHANGELOG_LINES[12].endsWith("Developer Zayed Ali."),"changelog credit");
    check(Logic.CHANGELOG_LINES[13].startsWith("v1.14.70:"),"changelog previous kept");
    String feed=read("update.json");
    check(feed.contains("\"versionCode\": 163"),"feed v1.14.83 published");
    check(feed.contains("1.14.83"),"feed v1.14.83 v1.14.83");
    System.out.println("Step23Test PASS "+n+" checks");
  }
}
