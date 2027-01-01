package com.zyro.compress;
import java.nio.file.*;
import java.util.*;
public class Step24Test {
  static int n=0;
  static void check(boolean c,String m){n++;if(!c)throw new AssertionError("FAIL: "+m);}
  static String read(String p)throws Exception{
    return new String(Files.readAllBytes(Paths.get(p)),"UTF-8");}
  public static void main(String[]a)throws Exception{
    // Tabs + labels + formats
    check(Logic.IMAGE_TAB_NAMES.length==4,"four tabs");
    check(Logic.IMAGE_TAB_NAMES[0].equals("Compress")
      &&Logic.IMAGE_TAB_NAMES[3].equals("Compare"),"tab order");
    check(Logic.imageToolLabel(0).equals("Compress Image"),"label compress");
    check(Logic.imageToolLabel(1).equals("Resize Image"),"label resize");
    check(Logic.imageToolLabel(2).equals("Convert Image"),"label convert");
    check(Logic.imageFormatName(Logic.IMAGE_WEBP).equals("WebP"),"WebP name");
    check(Logic.imageFormatMime(Logic.IMAGE_AVIF).equals("image/avif"),"avif mime");
    check(Logic.imageFormatExtension(Logic.IMAGE_JPEG).equals("jpg"),"jpg ext");
    check(Logic.clampImageMode(9)==0&&Logic.clampImageFormat(-1)==0,"clamps");
    // AVIF gate: Android 14+ AND encoder
    check(!Logic.imageAvifAvailable(33,true),"avif sdk33 no");
    check(!Logic.imageAvifAvailable(34,false),"avif no encoder no");
    check(Logic.imageAvifAvailable(34,true),"avif sdk34 encoder yes");
    check(Logic.imageAvifAvailable(36,true),"avif sdk36 yes");
    check(Logic.imageAvifUnavailableNote(33).contains("Android 14"),"avif note sdk");
    check(Logic.imageAvifUnavailableNote(36).contains("cannot save AVIF"),"avif note phone");
    // Auto format: alpha keeps WebP, photo JPEG, small PNG stays
    check(Logic.imageAutoFormat(true,"image/png",1000,100,100)==Logic.IMAGE_WEBP,"auto alpha webp");
    check(Logic.imageAutoFormat(false,"image/jpeg",100000,100,100)==Logic.IMAGE_JPEG,"auto photo jpeg");
    check(Logic.imageAutoFormat(false,"image/png",1000,400,400)==Logic.IMAGE_PNG,"auto small png");
    check(Logic.imageAutoFormat(false,"image/png",900000,400,400)==Logic.IMAGE_JPEG,"auto big png jpeg");
    // Presets quality-first, cap labelled in plan
    check(Arrays.equals(Logic.imagePresetPlan(0),new int[]{90,0}),"preset high original");
    check(Arrays.equals(Logic.imagePresetPlan(1),new int[]{82,2560}),"preset balanced");
    check(Arrays.equals(Logic.imagePresetPlan(2),new int[]{68,1600}),"preset smallest");
    check(Logic.imagePresetFor(82,2560)==1,"preset for");
    check(Logic.imagePresetFor(85,2560)==-1,"preset custom");
    // EXIF display size: quarter turns swap, flips do not
    check(Arrays.equals(Logic.imageDisplaySize(4000,3000,1),new int[]{4000,3000}),"orient normal");
    check(Arrays.equals(Logic.imageDisplaySize(4000,3000,2),new int[]{4000,3000}),"orient flip h");
    check(Arrays.equals(Logic.imageDisplaySize(4000,3000,3),new int[]{4000,3000}),"orient 180");
    check(Arrays.equals(Logic.imageDisplaySize(4000,3000,4),new int[]{4000,3000}),"orient flip v");
    check(Arrays.equals(Logic.imageDisplaySize(4000,3000,5),new int[]{3000,4000}),"orient transpose");
    check(Arrays.equals(Logic.imageDisplaySize(4000,3000,6),new int[]{3000,4000}),"orient 90");
    check(Arrays.equals(Logic.imageDisplaySize(4000,3000,7),new int[]{3000,4000}),"orient transverse");
    check(Arrays.equals(Logic.imageDisplaySize(4000,3000,8),new int[]{3000,4000}),"orient 270");
    // Long edge exact, never upscale
    check(Arrays.equals(Logic.imageLongEdgeSize(4032,3024,1920),new int[]{1920,1440}),"long edge exact");
    check(Arrays.equals(Logic.imageLongEdgeSize(1280,960,1920),new int[]{1280,960}),"no upscale");
    check(Arrays.equals(Logic.imageLongEdgeSize(1000,333,500),new int[]{500,167}),"long edge rounding");
    check(Arrays.equals(Logic.imageLongEdgeSize(4032,3024,0),new int[]{4032,3024}),"no cap");
    // Percent exact
    check(Arrays.equals(Logic.imagePercentSize(4032,3024,50),new int[]{2016,1512}),"percent 50");
    check(Arrays.equals(Logic.imagePercentSize(1000,333,25),new int[]{250,83}),"percent rounding");
    check(Arrays.equals(Logic.imagePercentSize(100,100,150),new int[]{100,100}),"percent clamp no upscale");
    // Custom + lock shape, never upscale
    check(Arrays.equals(Logic.imageCustomSize(4000,3000,2000,0,true),new int[]{2000,1500}),"custom lock width");
    check(Arrays.equals(Logic.imageCustomSize(4000,3000,0,1500,true),new int[]{2000,1500}),"custom lock height");
    check(Arrays.equals(Logic.imageCustomSize(4000,3000,2000,2000,true),new int[]{2000,1500}),"custom lock fit both");
    check(Arrays.equals(Logic.imageCustomSize(4000,3000,2000,2000,false),new int[]{2000,2000}),"custom stretch");
    check(Arrays.equals(Logic.imageCustomSize(4000,3000,8000,6000,false),new int[]{4000,3000}),"custom no upscale");
    // Memory-safe sample: 50MP sampled, small untouched
    check(Logic.imageSampleSize(8160,6120,0)>=2,"50mp sampled");
    check(Logic.imageSampleSize(1920,1080,0)==1,"small sample 1");
    check(Logic.imageSampleSize(4032,3024,720)>=4,"preview sampled");
    long px=(long)(8160/Logic.imageSampleSize(8160,6120,0))
      *(6120/Logic.imageSampleSize(8160,6120,0));
    check(px<=Logic.IMAGE_MAX_DECODE_PIXELS,"decoded pixels capped");
    // Quality search binary steps
    int next=Logic.imageNextQuality(30,95,82,900000,500000);
    check(next>30&&next<82,"search down when over");
    next=Logic.imageNextQuality(30,95,50,300000,500000);
    check(next>50&&next<=95,"search up when under");
    check(Logic.imageNextQuality(30,95,30,900000,500000)==-1,"search floor done");
    check(Logic.imageNextQuality(30,95,95,100000,500000)==-1,"search ceiling done");
    // Simulate search convergence on a fake encoder curve
    int lo=30,hi=95,q=82,bestQ=-1;long target=500000;
    for(int i=0;i<10;i++){
      long bytes=100000L+(long)q*q*120L;
      if(bytes<=target)bestQ=q;
      int nx=Logic.imageNextQuality(lo,hi,q,bytes,target);
      if(nx<0)break;
      if(bytes>target)hi=Math.min(hi,q-1);else lo=Math.max(lo,q+1);
      q=nx;
    }
    check(bestQ>0&&100000L+(long)bestQ*bestQ*120L<=target,"search converges under target");
    // Target decision + never bigger
    check(Logic.imageTargetDecision(400000,500000,false)==0,"target fits");
    check(Logic.imageTargetDecision(600000,500000,false)==1,"target retry");
    check(Logic.imageTargetDecision(600000,500000,true)==2,"target honest fail");
    check(Logic.imageCompressAcceptable(400000,800000,500000),"accept smaller under target");
    check(!Logic.imageCompressAcceptable(800000,800000,0),"equal not acceptable");
    check(!Logic.imageCompressAcceptable(900000,800000,0),"bigger not acceptable");
    check(!Logic.imageCompressAcceptable(600000,800000,500000),"over target not acceptable");
    check(!Logic.imageCompressAcceptable(0,800000,0),"zero not acceptable");
    // Estimate labelled, PNG bigger than JPEG same pixels
    long jpg=Logic.imageEstimateBytes(1920,1440,Logic.IMAGE_JPEG,82,false);
    long png=Logic.imageEstimateBytes(1920,1440,Logic.IMAGE_PNG,82,false);
    long webp=Logic.imageEstimateBytes(1920,1440,Logic.IMAGE_WEBP,82,false);
    long avif=Logic.imageEstimateBytes(1920,1440,Logic.IMAGE_AVIF,82,false);
    check(jpg>0&&png>jpg&&webp<jpg&&avif<webp,"estimate ordering");
    check(Logic.imageEstimateBytes(0,0,0,82,false)==-1,"estimate unknown");
    // EXIF policy
    check(Logic.clampImageExifPolicy(9)==Logic.IMAGE_EXIF_NO_LOCATION,"exif default remove location");
    check(Logic.imageExifTagKept("GPSLatitude",Logic.IMAGE_EXIF_KEEP),"gps kept only keep");
    check(!Logic.imageExifTagKept("GPSLatitude",Logic.IMAGE_EXIF_NO_LOCATION),"gps removed");
    check(!Logic.imageExifTagKept("GPSLongitude",Logic.IMAGE_EXIF_NONE),"gps none");
    check(Logic.imageExifTagKept("DateTimeOriginal",Logic.IMAGE_EXIF_NO_LOCATION),"date kept no-location");
    check(!Logic.imageExifTagKept("DateTimeOriginal",Logic.IMAGE_EXIF_NONE),"date removed none");
    check(Logic.imageExifTagKept("Make",Logic.IMAGE_EXIF_KEEP),"make kept");
    check(!Logic.imageExifTagKept("Orientation",Logic.IMAGE_EXIF_KEEP),"orientation rewritten");
    check(!Logic.imageExifTagKept("PixelXDimension",Logic.IMAGE_EXIF_KEEP),"pixels rewritten");
    check(Logic.imageExifPolicyLabel(1).equals("Remove location"),"exif label");
    // Animated honesty
    check(Logic.imageAnimatedLikely("image/gif","a.gif"),"gif animated");
    check(!Logic.imageAnimatedLikely("image/jpeg","a.jpg"),"jpeg not animated");
    check(Logic.imageAnimatedNote(24).contains("24 frames"),"animated frames note");
    check(Logic.imageAnimatedNote(24).contains("first frame only"),"animated first frame");
    // Background choices
    check(Logic.IMAGE_BG_NAMES.length==4,"bg choices");
    check(Logic.clampImageBg(9)==0,"bg clamp");
    // Output suffix distinct by settings
    String s1=Logic.imageOutputSuffix(0,0,82,0,1920,1440,1,0);
    String s2=Logic.imageOutputSuffix(0,0,68,0,1920,1440,1,0);
    String s3=Logic.imageOutputSuffix(0,0,82,0,1920,1440,0,0);
    check(!s1.equals(s2)&&!s1.equals(s3),"suffix distinct settings");
    check(s1.endsWith(".jpg")&&s1.contains("nolocation"),"suffix words");
    check(Logic.imageOutputSuffix(1,2,90,0,1920,1440,1,0)
      .contains("1920x1440"),"resize suffix dims");
    check(Logic.imageOutputSuffix(2,3,90,0,0,0,1,0)
      .endsWith(".avif"),"convert suffix avif");
    // Exact size line measured bytes
    String exact=Logic.imageExactSizeLine(4213056,798112);
    check(exact.contains("4,213,056")&&exact.contains("798,112"),"exact bytes line");
    check(exact.contains("81%"),"exact saving pct");
    check(Logic.imageExactSizeLine(800000,2400000).contains("bigger"),"exact bigger honest");
    // Plan line estimate labelled, bigger never saving
    String plan=Logic.imagePlanLine(2,1,1920,1440,2400000,800000);
    check(plan.contains("estimated")&&plan.contains("bigger"),"plan bigger labelled");
    check(!plan.contains("Saves"),"plan bigger not saving");
    // Registry: image multi batch now
    ToolRegistry.ToolDef def=ToolRegistry.byId("image");
    check(def!=null&&def.multi,"registry image multi");
    check(def.step==24,"registry step 24");
    String[][] sel=Logic.selectionTools("image",5);
    boolean hasImage=false;
    for(String[]r:sel)if(r[0].equals("image"))hasImage=true;
    check(hasImage,"selection many images has Image");
    // Output filters + canonical + files match
    List<String> filters=Arrays.asList(Logic.OUTPUT_TOOL_FILTERS);
    check(filters.contains("Compress Image")
      &&filters.contains("Resize Image")
      &&filters.contains("Convert Image"),"output filters image");
    check(Logic.outputLabelMatches("Resize Image","Resize Image","x.jpg"),"output match resize");
    check(Logic.filesMediaMatches("x.unknown","Resize Image","Image"),"files match resize label");
    check(Logic.filesMediaMatches("x.unknown","Convert Image","Image"),"files match convert label");
    check(Logic.historyType("photo.avif").equals("Image"),"avif history image");
    // Viewer order preserved Step 31
    String[][] tools=Logic.playerTools("image");
    check(tools.length==4&&tools[0][1].equals("Compress")
      &&tools[1][1].equals("Resize")&&tools[2][1].equals("Convert")
      &&tools[3][1].equals("Compare"),"viewer order");
    // Source wiring
    String engine=read("app/src/main/java/com/zyro/compress/ImageEngine.java");
    check(engine.contains("implements ToolEngine"),"engine toolengine");
    check(engine.contains("ORIENTATION_TRANSPOSE"),"all orientations");
    check(engine.contains("WEBP_LOSSLESS"),"webp lossless explicit");
    check(engine.contains("AvifWriter"),"avif writer");
    check(engine.contains("imageCompressAcceptable"),"never bigger gate");
    check(engine.contains("Location could not be removed"),"exif verify fail");
    check(engine.contains("jpegli"),"jpegli evaluated documented");
    String screen=read("app/src/main/java/com/zyro/compress/ImageScreen.java");
    check(screen.contains("IMAGE_COMPARE"),"screen compare tab");
    check(screen.contains("Remove location"),"screen exif choice");
    check(screen.contains("Transparent areas"),"screen transparency");
    check(screen.contains("Add images"),"screen batch add");
    String main=read("app/src/main/java/com/zyro/compress/MainActivity.java");
    check(main.contains("executeImageJob"),"queue image job");
    check(main.contains("\"imageMode\""),"queue image persisted");
    check(main.contains("SaveVerify.saveImageVariant"),"save pictures verify");
    check(!main.contains("cap the long edge at 1920"),"blind cap retired");
    String screens=read("app/src/main/java/com/zyro/compress/Screens.java");
    check(!screens.contains("imageResizeSheet"),"resize sheet retired");
    check(screens.contains("ImageScreen.show"),"screens route image");
    check(screens.contains("data.image ? Logic.imageFormatMime"),"result mime image");
    // Deps + licenses
    String gradle=read("app/build.gradle");
    check(gradle.contains("heifwriter:heifwriter:1.1.0"),"gradle heifwriter");
    check(gradle.contains("exifinterface:exifinterface:1.3.6"),"gradle exifinterface");
    check(read("deps.sha256").contains("heifwriter-1.1.0.aar"),"deps sha heifwriter");
    boolean license=false;
    for(String l:Logic.LICENSE_LINES)if(l.contains("HeifWriter"))license=true;
    check(license,"license line heifwriter");
    // Held version + feed untouched
    check(gradle.contains("versionCode 161")&&gradle.contains("1.14.81"),"held version");
    String mf=read("app/src/main/AndroidManifest.xml");
    check(mf.contains("versionCode=\"161\"")&&mf.contains("1.14.81"),"manifest held");
    check(Logic.CHANGELOG_LINES[10].startsWith("v1.14.71:"),"changelog top");
    check(Logic.CHANGELOG_LINES[10].endsWith("Developer Zayed Ali."),"changelog credit");
    check(Logic.CHANGELOG_LINES[11].startsWith("v1.14.70:"),"changelog previous kept");
    String feed=read("update.json");
    check(feed.contains("\"versionCode\": 161"),"feed v1.14.81 published");
    check(feed.contains("1.14.81"),"feed v1.14.81 v1.14.81");
    System.out.println("Step24Test PASS "+n+" checks");
  }
}
