package com.zyro.compress;
/** v1.11.3 wide player + logo declutter (user marked screenshot). */
public final class Ui1113Test {
 static int passed=0;
 static void check(boolean c,String n){if(!c)throw new AssertionError("FAIL: "+n);passed++;}
 static String read(String p)throws Exception{return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(p)),java.nio.charset.StandardCharsets.UTF_8);}
 static int count(String s,String needle){int n=0,i=0;while((i=s.indexOf(needle,i))>=0){n++;i+=needle.length();}return n;}
 public static void main(String[] a)throws Exception{
  String s=read("app/src/main/java/com/zyro/compress/Screens.java");
  String ui=read("app/src/main/java/com/zyro/compress/Ui.java");
  String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
  // Crossed setup head gone, only small label remains.
  check(!s.contains("\"Ready to shrink\""),"ready headline removed");
  check(!s.contains("Pick a size, keep the quality"),"subtitle removed");
  check(!s.contains("\"Send it anywhere\""),"platform headline removed");
  check(s.contains("? \"PLATFORM PASS\" : \"SETUP\""),"small label only");
  // Logo exactly one in-app place: Home header.
  check(Logic.LOGO_IN_APP_PLACES==1,"one logo place");
  check(count(main,"Ui.logo(")==1,"one logo call main");
  check(count(s,"Ui.logo(")==0,"no logo calls screens");
  check(count(ui,"new LogoView")==1,"logo factory only, no button/art logo");
  check(s.contains("a.header(\"\", true)"),"home header logo");
  check(main.contains("header(String subtitle, boolean showLogo)"),"header logo gate");
  check(main.contains("if (showLogo)"),"logo conditional");
  check(!ui.contains("white squeeze mark circle"),"button logo gone");
  check(ui.contains("Balanced empty slot"),"button balanced slot");
  check(!ui.contains("float barW = cardW"),"empty art logo bars gone");
  // Wide aspect-fit player maths.
  check(Logic.PLAYER_SIDE_PAD_DP==8,"screen padding only");
  int[] land=Logic.playerBoxDp(360,1280,720);
  check(land[0]==344&&land[1]==194,"16:9 wide no bars "+land[0]+"x"+land[1]);
  int[] port=Logic.playerBoxDp(360,720,1280);
  check(port[1]==Logic.PLAYER_MAX_HEIGHT_DP&&port[0]<344,"portrait capped narrower");
  check(Math.abs(port[0]/(double)port[1]-720.0/1280)<0.01,"portrait aspect kept");
  int[] unknown=Logic.playerBoxDp(360,0,0);
  check(unknown[0]==344&&unknown[1]==194,"unknown assumes 16:9");
  int[] wide=Logic.playerBoxDp(360,2560,1080);
  check(wide[0]==344&&wide[1]==145,"21:9 fits wide");
  int[] square=Logic.playerBoxDp(360,1080,1080);
  check(square[0]==344&&square[1]==344,"square aspect kept");
  // Player out of card, same component everywhere.
  int pc=s.indexOf("static View playerCard");
  int chip=s.indexOf("static View platformChip");
  String player=s.substring(pc,chip);
  check(!player.contains("Ui.card("),"player not in card");
  check(!player.contains("Ui.logo("),"player no logo");
  check(player.contains("Logic.playerBoxDp(screenWidthDp"),"aspect box wired");
  check(player.contains("20 - Logic.PLAYER_SIDE_PAD_DP"),"breakout to screen pad");
  check(count(s,"playerCard(a, info)")==4,"setup tools audio same player");
  check(s.contains("samplePlayer.setPlayerSize(sampleBox[0]"),"sample wide player");
  String cmp=read("app/src/main/java/com/zyro/compress/CompareScreen.java");
  check(cmp.contains("widthDp / aspect(true)"),"compare real aspect box");
  check(s.contains("Logic.compareBoxDp(wipeAvailDp, 0, 0)"),"result wipe real aspect box");
  // Mini player controls: play/pause/stop/seek/time, auto-hide.
  check(ui.contains("case \"stop\""),"stop icon");
  check(ui.contains("iconCtrl(c, \"stop\", \"Stop\")"),"stop control");
  check(ui.contains("public void stopNow()"),"stop action");
  check(ui.contains("controlsHideDue"),"controls auto-hide");
  check(ui.contains("CENTER_INSIDE"),"poster no crop distortion");
  check(ui.contains("setPlayerSize(int widthDp, int heightDp)"),"exact size");
  check(main.contains("obtainPlayer(Uri uri, int widthDp, int heightDp)"),"reuse sized player");
  check(Logic.CHANGELOG_LINES[76].startsWith("v1.14.3"),"changelog first");
  System.out.println("Ui1113Test: "+passed+" passed");
 }
}
