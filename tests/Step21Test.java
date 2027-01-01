package com.zyro.compress;
import java.nio.file.*;
import java.util.List;
public class Step21Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    // History encode/decode round trip, escaping
    String enc="";
    enc=Logic.toneHistoryAdd(enc,"content://media/1","Old Tone",1000,Logic.TONE_SRC_PREVIOUS);
    enc=Logic.toneHistoryAdd(enc,"content://media/2","My\tTone\n100%",2000,Logic.TONE_SRC_ZYRO);
    List<String[]> h=Logic.toneHistoryDecode(enc);
    check(h.size()==2,"history size");
    check(h.get(0)[0].equals("content://media/2"),"newest first");
    check(h.get(0)[1].equals("My\tTone\n100%"),"name escaped round trip");
    check(h.get(0)[2].equals("2000"),"time kept");
    check(h.get(1)[3].equals(Logic.TONE_SRC_PREVIOUS),"source kept");
    // Dedupe: same Uri moves to front, no duplicate
    enc=Logic.toneHistoryAdd(enc,"content://media/1","Old Tone Again",3000,Logic.TONE_SRC_BEFORE_RESTORE);
    h=Logic.toneHistoryDecode(enc);
    check(h.size()==2,"dedupe size");
    check(h.get(0)[0].equals("content://media/1"),"dedupe moves front");
    check(h.get(0)[1].equals("Old Tone Again"),"dedupe new name");
    // Silent entry
    enc=Logic.toneHistoryAdd(enc,"","None (silent)",4000,Logic.TONE_SRC_PREVIOUS);
    h=Logic.toneHistoryDecode(enc);
    check(h.get(0)[0].isEmpty(),"silent uri empty");
    // Cap
    String many="";
    for(int i=0;i<30;i++) many=Logic.toneHistoryAdd(many,"content://m/"+i,"T"+i,i,Logic.TONE_SRC_ZYRO);
    check(Logic.toneHistoryDecode(many).size()==Logic.TONE_HISTORY_MAX,"history capped");
    check(Logic.toneHistoryDecode(many).get(0)[0].equals("content://m/29"),"cap keeps newest");
    // Damaged lines skipped
    check(Logic.toneHistoryDecode("garbage\n\t\tbad\tx").isEmpty(),"damaged skipped");
    check(Logic.toneHistoryDecode(null).isEmpty(),"null safe");
    check(Logic.toneHistoryDecode("").isEmpty(),"empty safe");
    // Restore target: first not current
    List<String[]> list=Logic.toneHistoryDecode(enc);
    check(Logic.toneHistoryRestoreTarget(list,"content://media/1")[0].isEmpty(),"target skips current");
    check(Logic.toneHistoryRestoreTarget(list,"")[0].equals("content://media/1"),"silent current target");
    check(Logic.toneHistoryRestoreTarget(
      Logic.toneHistoryDecode(Logic.toneHistoryAdd("","content://x/1","A",1,Logic.TONE_SRC_ZYRO)),
      "content://x/1")==null,"only current no target");
    check(Logic.toneHistoryRestoreTarget(null,"x")==null,"null list safe");
    // Restore decision truth table
    check(Logic.toneRestoreDecision("a","b",true,true,true)==Logic.TONE_RESTORE_OK,"decision ok");
    check(Logic.toneRestoreDecision("a","a",true,true,true)==Logic.TONE_RESTORE_ALREADY,"decision already");
    check(Logic.toneRestoreDecision("a","b",false,true,true)==Logic.TONE_RESTORE_DELETED,"decision deleted");
    check(Logic.toneRestoreDecision("a","",false,true,true)==Logic.TONE_RESTORE_OK,"silent never deleted");
    check(Logic.toneRestoreDecision("a","b",true,false,true)==Logic.TONE_RESTORE_NO_PERMISSION,"decision permission");
    check(Logic.toneRestoreDecision("a","b",false,false,true)==Logic.TONE_RESTORE_DELETED,"deleted before permission");
    check(Logic.toneRestoreDecision("a","b",true,true,false)==Logic.TONE_RESTORE_NOTHING,"decision nothing");
    check(Logic.toneRestoreDecision(null,"",true,true,true)==Logic.TONE_RESTORE_ALREADY,"silent already");
    // System default verification
    check(Logic.toneSystemDefaultVerified("content://settings/system/ringtone","content://settings/system/ringtone","content://media/9"),"default settings uri");
    check(Logic.toneSystemDefaultVerified("content://media/9","content://settings/system/ringtone","content://media/9"),"default resolved uri");
    check(!Logic.toneSystemDefaultVerified("content://media/3","content://settings/system/ringtone","content://media/9"),"default mismatch");
    check(!Logic.toneSystemDefaultVerified("","content://settings/system/ringtone","content://media/9"),"default empty actual");
    check(!Logic.toneSystemDefaultVerified(null,null,null),"default nulls");
    // Source + time labels, no invented date
    check(Logic.toneSourceLabel(Logic.TONE_SRC_PREVIOUS).equals("Previous tone"),"src previous");
    check(Logic.toneSourceLabel(Logic.TONE_SRC_ZYRO).equals("Zyro tone"),"src zyro");
    check(Logic.toneSourceLabel(Logic.TONE_SRC_BEFORE_RESTORE).contains("before a restore"),"src before restore");
    check(Logic.toneSourceLabel(Logic.TONE_SRC_SYSTEM).equals("Phone default"),"src system");
    check(Logic.toneHistoryTimeLabel(0,999999).equals("Saved earlier"),"legacy no fake date");
    check(Logic.toneHistoryTimeLabel(100000,100000).equals("Just now"),"just now");
    check(Logic.toneHistoryTimeLabel(0,0).equals("Saved earlier"),"zero safe");
    check(Logic.toneHistoryTimeLabel(1000,1000+5*60000).equals("5 minutes ago"),"minutes ago");
    check(Logic.toneHistoryTimeLabel(1000,1000+3600000).equals("1 hour ago"),"hour ago");
    check(Logic.toneHistoryTimeLabel(1700000000000L,1700000000000L+3*86400000L).contains("2023"),"date label");
    // Registry: step 21 file-less Pro
    check(ToolRegistry.byId("resetTone").step==21,"registry step");
    check(ToolRegistry.byId("resetTone").kinds==ToolRegistry.NONE,"registry none");
    // Wiring: own engine
    String eng=read("app/src/main/java/com/zyro/compress/ToneRestoreEngine.java");
    check(eng.contains("class ToneRestoreEngine"),"own engine");
    check(eng.contains("implements ToolEngine"),"toolengine contract");
    check(eng.contains("return \"resetTone\""),"tool id");
    check(eng.contains("toneRestoreDecision"),"decision shared");
    check(eng.contains("toneUriExists"),"deleted preflight");
    check(eng.contains("getActualDefaultRingtoneUri")||eng.contains("currentRingtoneUri"),"read back");
    check(eng.contains("restoreSystemDefault"),"system default fallback");
    check(eng.contains("getDefaultUri"),"official default uri");
    check(eng.contains("DEFAULT_RINGTONE_URI"),"settings ringtone default");
    check(eng.contains("DEFAULT_NOTIFICATION_URI"),"settings notif default");
    check(eng.contains("DEFAULT_ALARM_ALERT_URI"),"settings alarm default");
    check(eng.contains("restoreAll"),"restore all");
    check(eng.contains("restoreAllSummary"),"restore all summary");
    check(eng.contains("removeFromHistory"),"remove record");
    check(!eng.contains(".delete("),"engine never deletes files");
    check(eng.contains("TONE_SRC_BEFORE_RESTORE"),"displaced recorded");
    // Shared storage + migration + set records history
    String nt=read("app/src/main/java/com/zyro/compress/NewTools.java");
    check(nt.contains("history_tone_"),"history prefs key");
    check(nt.contains("toneHistoryEncoded"),"history read");
    check(nt.contains("recordToneHistory"),"history record");
    check(nt.contains("removeToneHistory"),"history remove");
    check(nt.contains("syncToneLegacy"),"legacy sync");
    check(nt.contains("toneUriExists"),"exists helper");
    check(nt.contains("toneTitle"),"title helper");
    check(nt.contains("Saved earlier")||nt.contains("no date is invented"),"migration honesty");
    check(!nt.contains("remove(KEY_PREV_PREFIX + type)\n                .remove(KEY_OURS_PREFIX"),"records not deleted on restore");
    check(nt.contains("missing on"),"deleted message");
    check(nt.contains("Records change only after"),"verified-only records");
    check(nt.contains("SecurityException"),"unknown not deleted");
    check(nt.contains("Pick Ringtone, Notification or Alarm"),"invalid type guard");
    // Screen
    String scr=read("app/src/main/java/com/zyro/compress/ResetToneScreen.java");
    check(scr.contains("backHeader(\"Reset Tone\""),"one name header");
    check(scr.contains("Restore previous"),"restore previous");
    check(scr.contains("Restore all"),"restore all bar");
    check(scr.contains("History"),"history section");
    check(scr.contains("confirmDialog"),"confirmation");
    check(scr.contains("Use system default"),"system default offer");
    check(scr.contains("Remove from history"),"remove record");
    check(scr.contains("Nothing saved yet"),"empty state");
    check(scr.contains("Open Ringtone"),"empty cta");
    check(scr.contains("One permission needed"),"permission explanation");
    check(scr.contains("Modify system settings"),"permission named");
    check(scr.contains("PlaybackGuard"),"playback guard");
    check(scr.contains("USAGE_NOTIFICATION_RINGTONE"),"ringtone usage");
    check(scr.contains("USAGE_ALARM"),"alarm usage");
    check(scr.contains("30_000"),"preview cap");
    check(scr.contains("scrollY"),"scroll retained");
    check(scr.contains("generation"),"stale async guard");
    check(scr.contains("ACCENT_DEEP"),"blue accent deep");
    check(!scr.contains("0xFF7C4DFF")&&!scr.contains("0xFF22C55E"),"no purple green");
    check(scr.contains("Files are never"),"never delete stated");
    // Entries
    String screens=read("app/src/main/java/com/zyro/compress/Screens.java");
    check(screens.contains("ResetToneScreen.show(a)"),"home tile route");
    check(!screens.contains("resetRingtoneDirect"),"blind reset retired");
    check(!screens.contains("\"Reset ringtone\""),"one name premium");
    check(screens.contains("Open Reset Tone"),"result entry");
    String ring=read("app/src/main/java/com/zyro/compress/RingtoneScreen.java");
    check(ring.contains("ResetToneScreen.show(a, type)"),"ringtone seeded entry");
    check(!ring.contains("RingtoneEngine.restoreTone"),"no second restore behaviour");
    String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
    int bellAt=ui.indexOf("case \"ringtone\": case \"resetTone\"");
    String bell=ui.substring(bellAt,
      ui.indexOf("case \"presets\"",bellAt));
    check(bell.contains("ACCENT_DEEP"),"reset icon blue");
    check(!bell.contains("0xFF7C4DFF"),"reset bell not purple");
    check(!bell.contains("0xFF22C55E"),"reset arrow not green");
    // Held version + feed untouched
    String gradle=read("app/build.gradle");
    check(gradle.contains("versionCode 165")&&gradle.contains("1.14.85"),"held version");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(mf.contains("versionCode=\"165\"")&&mf.contains("1.14.85"),"manifest held");
    check(Logic.CHANGELOG_LINES[14].startsWith("v1.14.71:"),"changelog top");
    check(Logic.CHANGELOG_LINES[14].endsWith("Developer Zayed Ali."),"changelog credit");
    check(Logic.CHANGELOG_LINES[17].startsWith("v1.14.68:"),"changelog previous kept");
    String feed=read("update.json");
    check(feed.contains("\"versionCode\": 164"),"feed v1.14.84 published");
    check(feed.contains("1.14.84"),"feed v1.14.84 v1.14.84");
    System.out.println("Step21Test PASS "+n+" checks");
  }
}
