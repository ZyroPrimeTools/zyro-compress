package com.zyro.compress;
import java.nio.file.*;
import java.util.Arrays;
public class Step20Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    // Type values match RingtoneManager official 1/2/4
    check(Logic.TONE_RINGTONE==1,"type ringtone 1");
    check(Logic.TONE_NOTIFICATION==2,"type notification 2");
    check(Logic.TONE_ALARM==4,"type alarm 4");
    check(Logic.TONE_SAVE_ONLY==0,"save only 0");
    check(Logic.clampToneType(1)==1&&Logic.clampToneType(2)==2
      &&Logic.clampToneType(4)==4,"clamp keeps types");
    check(Logic.clampToneType(3)==0&&Logic.clampToneType(-1)==0
      &&Logic.clampToneType(99)==0,"clamp unknown save-only");
    check(Logic.toneTypeLabel(1).equals("Ringtone"),"label ringtone");
    check(Logic.toneTypeLabel(2).equals("Notification"),"label notif");
    check(Logic.toneTypeLabel(4).equals("Alarm"),"label alarm");
    check(Logic.toneTypeLabel(0).equals("Save only"),"label save");
    // Folders + flags: exactly one flag per type
    check(Logic.toneFolderName(1).equals("Ringtones"),"folder ring");
    check(Logic.toneFolderName(2).equals("Notifications"),"folder notif");
    check(Logic.toneFolderName(4).equals("Alarms"),"folder alarm");
    check(Arrays.equals(Logic.toneFlags(1),new int[]{1,0,0}),"flags ring");
    check(Arrays.equals(Logic.toneFlags(2),new int[]{0,1,0}),"flags notif");
    check(Arrays.equals(Logic.toneFlags(4),new int[]{0,0,1}),"flags alarm");
    check(Arrays.equals(Logic.toneFlags(0),new int[]{0,0,0}),"flags save");
    // Suggested range: short whole, long 30s, seed, near end
    long[] r=Logic.suggestedToneRange(20000,0);
    check(r[0]==0&&r[1]==20000,"short whole file");
    r=Logic.suggestedToneRange(30000,5000);
    check(r[0]==0&&r[1]==30000,"exact 30 whole");
    r=Logic.suggestedToneRange(180000,0);
    check(r[0]==0&&r[1]==30000,"long 30s suggestion");
    r=Logic.suggestedToneRange(180000,60000);
    check(r[0]==60000&&r[1]==90000,"seed window");
    r=Logic.suggestedToneRange(180000,170000);
    check(r[0]==170000&&r[1]==180000,"seed near end kept");
    r=Logic.suggestedToneRange(180000,999999);
    check(r[0]==150000&&r[1]==180000,"seed past end last 30");
    r=Logic.suggestedToneRange(7200000,3600000);
    check(r[1]-r[0]==30000,"very long still 30s");
    r=Logic.suggestedToneRange(0,0);
    check(r[0]==0&&r[1]==0,"unknown duration safe");
    // Range errors
    check(Logic.toneRangeError(60000,0,30000)==null,"range ok");
    check(Logic.toneRangeError(0,0,1)!=null,"range unreadable");
    check(Logic.toneRangeError(60000,30000,30000)!=null,"range empty");
    check(Logic.toneRangeError(60000,50000,70000)!=null,"range past end");
    check(Logic.toneRangeError(60000,-1,30000)!=null,"range negative");
    check(Logic.toneRangeError(60000,0,500)!=null,"range under 1s");
    check(Logic.toneRangeError(60000,0,1000)==null,"range exactly 1s");
    // Fade switch maths
    long[] f=Logic.toneFadeMs(false,30000);
    check(f[0]==0&&f[1]==0,"fade off zero");
    f=Logic.toneFadeMs(true,30000);
    check(f[0]==500&&f[1]==1000,"fade 0.5 in 1 out");
    f=Logic.toneFadeMs(true,2000);
    check(f[0]==200&&f[1]==400,"fade short shrinks");
    check(f[0]+f[1]<2000,"fade keeps middle");
    f=Logic.toneFadeMs(true,0);
    check(f[0]==0&&f[1]==0,"fade unknown safe");
    // Name clean
    check(Logic.toneNameClean("My Tone","x.mp3").equals("My Tone"),"name kept");
    check(Logic.toneNameClean("  ","Song Name.mp3").equals("Song Name"),"name fallback");
    check(Logic.toneNameClean(null,null).equals("Zyro Ringtone"),"name default");
    check(Logic.toneNameClean("a/b:c","x").equals("a_b_c"),"name sanitized");
    check(Logic.toneNameClean("Tone.m4a","x").equals("Tone"),"name ext stripped");
    String longName=Logic.toneNameClean(
      "12345678901234567890123456789012345678901234567890123456789012345","x");
    check(longName.length()<=60,"name capped 60");
    // Output names distinct per plan
    String o1=Logic.toneOutputName("My Tone",1,0,30000,true);
    check(o1.equals("My_Tone_ringtone_from0s_len30s_fade.m4a"),"out name "+o1);
    check(!o1.equals(Logic.toneOutputName("My Tone",2,0,30000,true)),"out type distinct");
    check(!o1.equals(Logic.toneOutputName("My Tone",1,5000,35000,true)),"out start distinct");
    check(!o1.equals(Logic.toneOutputName("My Tone",1,0,30000,false)),"out fade distinct");
    check(Logic.toneOutputName("My Tone",0,0,30000,false)
      .contains("save_only"),"out save only");
    // Previous-tone preservation decision
    check("old".equals(Logic.tonePreviousToKeep("cur","ours","old"))==false,
      "current not ours becomes previous");
    check("cur".equals(Logic.tonePreviousToKeep("cur","ours","old")),
      "current becomes previous");
    check("old".equals(Logic.tonePreviousToKeep("ours","ours","old")),
      "ours keeps older previous");
    check(Logic.tonePreviousToKeep("ours","ours",null)==null,
      "silent previous stays silent");
    check(Logic.tonePreviousToKeep(null,"ours","old")==null,
      "silent current becomes previous");
    // Read-back verification honesty
    check(Logic.jobStatusFor("Ringtone").equals("Making ringtone"),"job status");
    check(Logic.toneSetVerified("content://x/1","content://x/1"),"verified match");
    check(!Logic.toneSetVerified("content://x/2","content://x/1"),"verified mismatch");
    check(!Logic.toneSetVerified(null,"content://x/1"),"verified null actual");
    check(!Logic.toneSetVerified("content://x/1",null),"verified null copied");
    // Wiring: engine + screen + queue + entries
    String eng=read("app/src/main/java/com/zyro/compress/RingtoneEngine.java");
    check(eng.contains("class RingtoneEngine"),"own engine");
    check(eng.contains("implements ToolEngine"),"toolengine contract");
    check(eng.contains("return \"ringtone\""),"tool id");
    check(eng.contains("decodeAudioRangeToPcm"),"streaming trim");
    check(eng.contains("FadeStream"),"fade reuse");
    check(eng.contains("toneFadeMs"),"fade maths shared");
    check(eng.contains("spec.audioRingtone = true"),"spec route");
    check(eng.contains("applyTone"),"apply tone");
    check(eng.contains("restoreTone"),"restore tone");
    check(eng.contains("currentToneName"),"current name");
    String scr=read("app/src/main/java/com/zyro/compress/RingtoneScreen.java");
    check(scr.contains("Use 30 seconds"),"suggestion button");
    check(scr.contains("suggestedToneRange"),"suggestion maths");
    check(scr.contains("WaveformExtractor"),"real waveform");
    check(scr.contains("Play selection"),"preview loop");
    check(scr.contains("setLooping(true)"),"preview loops");
    check(scr.contains("Fade in and out"),"fade switch");
    check(scr.contains("ToggleView"),"fade toggle");
    check(scr.contains("TONE_NOTIFICATION"),"notif target");
    check(scr.contains("TONE_ALARM"),"alarm target");
    check(scr.contains("Save only"),"save only path");
    check(scr.contains("ResetToneScreen.show(a, type)"),"per-type reset entry");
    check(scr.contains("Current tones"),"current tones card");
    check(scr.contains("One permission needed"),"explanation first");
    check(scr.contains("Modify system settings"),"permission named");
    check(scr.contains("showPermissionDialog"),"dialog before settings");
    check(scr.contains("retained"),"retained state");
    check(scr.contains("scrollY"),"scroll retained");
    check(scr.contains("ACCENT_DEEP"),"blue accent deep");
    check(!scr.contains("0xFF1B7FD4"),"no off-token blue");
    String screens=read("app/src/main/java/com/zyro/compress/Screens.java");
    check(screens.contains("RingtoneScreen.show"),"screen entry");
    check(!screens.contains("setRingtoneUri"),"blind set retired");
    check(screens.contains("Set as ringtone from here"),"player label kept");
    String nt=read("app/src/main/java/com/zyro/compress/NewTools.java");
    check(nt.contains("toneSetVerified"),"readback in newtools");
    check(nt.contains("success only on read-back")
      ||nt.contains("Step 20 honesty"),"honesty comment");
    check(nt.contains("hasPreviousRingtone"),"previous query");
    check(nt.contains("toneFlags(type)"),"flags shared");
    check(!nt.contains("Ringtone set (system reports"),
      "unverified never called set");
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    check(main.contains("s_audioRingtone"),"persistence route");
    check(main.contains("s_ringtoneType"),"persistence type");
    check(main.contains("s_ringtoneName"),"persistence name");
    check(main.contains("s_ringtoneFade"),"persistence fade");
    check(main.contains("!spec.audioRingtone"),"generic loops guarded");
    check(main.contains("RingtoneEngine.applyTone"),"apply after save");
    check(main.contains("Saved only:"),"permission save-only note");
    String engSpec=read("app/src/main/java/com/zyro/compress/Engine.java");
    check(engSpec.contains("audioRingtone"),"spec field");
    check(engSpec.contains("s.audioRingtone = audioRingtone"),"spec copy");
    // Held version + feed untouched
    String gradle=read("app/build.gradle");
    check(gradle.contains("versionCode 165")
      &&gradle.contains("1.14.85"),"held version");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(mf.contains("versionCode=\"165\"")
      &&mf.contains("1.14.85"),"manifest held");
    check(mf.contains("WRITE_SETTINGS"),"write settings declared");
    check(Logic.CHANGELOG_LINES[14].startsWith("v1.14.71:"),
      "changelog top");
    check(Logic.CHANGELOG_LINES[14]
      .endsWith("Developer Zayed Ali."),"changelog credit");
    String feed=read("update.json");
    check(feed.contains("\"versionCode\": 165"),
      "feed still published");
    check(feed.contains("1.14.85"),"feed v1.14.85 v1.14.85");
    System.out.println("Step20Test PASS "+n+" checks");
  }
}
