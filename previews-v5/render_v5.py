#!/usr/bin/env python3
from PIL import Image, ImageDraw, ImageFont
import os, math
OUT=os.path.dirname(os.path.abspath(__file__))
S=2; W,H=412*S,892*S
def F(sz,b=False):
    p="/usr/share/fonts/truetype/noto/NotoSans-SemiBold.ttf" if b else "/usr/share/fonts/truetype/noto/NotoSans-Regular.ttf"
    return ImageFont.truetype(p,int(sz*S))
def G(sz): return ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",int(sz*S))
def rr(d,box,r,fill=None,outline=None,w=1):
    d.rounded_rectangle([c*S for c in box],radius=r*S,fill=fill,outline=outline,width=int(w*S))
def tx(d,xy,s,sz,col,b=False,anchor="la"):
    d.text((xy[0]*S,xy[1]*S),s,font=F(sz,b),fill=col,anchor=anchor)
def wrap(d,s,sz,maxw):
    words=s.split(); lines=[]; cur=""
    for w in words:
        t=(cur+" "+w).strip()
        if d.textlength(t,font=F(sz,True))<=maxw*S: cur=t
        else: lines.append(cur); cur=w
    if cur: lines.append(cur)
    return lines
def grad(img,box,c1,c2):
    x0,y0,x1,y1=[int(c*S) for c in box]
    for x in range(x0,x1):
        t=(x-x0)/max(1,x1-x0)
        col=tuple(int(c1[i]+(c2[i]-c1[i])*t) for i in range(3))
        ImageDraw.Draw(img).line([(x,y0),(x,y1)],fill=col)
def clip_rr(img,box,r):
    m=Image.new("L",(W,H),0); ImageDraw.Draw(m).rounded_rectangle([c*S for c in box],radius=r*S,fill=255)
    img.putalpha(m)
def status(d,dark=True):
    c=(255,255,255) if dark else (20,22,40)
    tx(d,(20,14),"9:37",13,c,True); tx(d,(392,14),"62",12,c,True,"ra")
def icon(d,cx,cy,kind,col,sz=15):
    # simple geometric glyphs
    x,y=cx*S,cy*S; u=sz*S/15
    if kind=="play": d.polygon([(x-7*u,y-10*u),(x-7*u,y+10*u),(x+10*u,y)],fill=col)
    elif kind=="music":
        d.ellipse([x-10*u,y+2*u,x-1*u,y+11*u],fill=col); d.rectangle([x-2*u,y-12*u,x+1*u,y+7*u],fill=col)
        d.polygon([(x-2*u,y-12*u),(x+11*u,y-8*u),(x+11*u,y-1*u),(x-2*u,y-5*u)],fill=col)
    elif kind=="cut":
        for dy in (-7,7):
            d.ellipse([x-12*u,y+dy*u-5*u,x-2*u,y+dy*u+5*u],outline=col,width=int(2.5*u))
            d.line([(x-3*u,y+dy*u),(x+13*u,y-dy*u)],fill=col,width=int(2.5*u))
    elif kind=="merge":
        rr(d,(cx-14,cy-10,cx+2,cy+8),4,outline=col,w=2.5); rr(d,(cx-2,cy-6,cx+14,cy+12),4,fill=col)
        d.polygon([(x+3*u,y-1*u),(x+3*u,y+7*u),(x+10*u,y+3*u)],fill=(255,255,255))
    elif kind=="speed":
        d.arc([x-13*u,y-11*u,x+13*u,y+13*u],180,360,fill=col,width=int(3*u))
        d.line([(x,y),(x+9*u,y-8*u)],fill=col,width=int(3*u)); d.ellipse([x-3*u,y-3*u,x+3*u,y+3*u],fill=col)
    elif kind=="compress":
        for sgn in (-1,1):
            d.line([(x-12*u,y+sgn*12*u),(x-3*u,y+sgn*3*u)],fill=col,width=int(3*u))
            d.line([(x+12*u,y+sgn*12*u),(x+3*u,y+sgn*3*u)],fill=col,width=int(3*u))
        d.polygon([(x-13*u,y-13*u),(x-4*u,y-13*u),(x-13*u,y-4*u)],fill=col)
        d.polygon([(x+13*u,y+13*u),(x+4*u,y+13*u),(x+13*u,y+4*u)],fill=col)
    elif kind=="scan":
        d.ellipse([x-11*u,y-11*u,x+6*u,y+6*u],outline=col,width=int(3*u)); d.line([(x+5*u,y+5*u),(x+13*u,y+13*u)],fill=col,width=int(3.5*u))
    elif kind=="batch":
        for i in range(3): rr(d,(cx-13+i*4,cy-10+i*4,cx+7+i*4,cy+8+i*4),3,outline=col,w=2.2)
    elif kind=="bell":
        d.pieslice([x-10*u,y-13*u,x+10*u,y+9*u],180,360,fill=col); d.rectangle([x-10*u,y-2*u,x+10*u,y+7*u],fill=col)
        d.ellipse([x-3*u,y+8*u,x+3*u,y+14*u],fill=col)
    elif kind=="convert":
        d.arc([x-12*u,y-12*u,x+12*u,y+12*u],-30,220,fill=col,width=int(3*u))
        d.polygon([(x+12*u,y-8*u),(x+5*u,y-13*u),(x+7*u,y-3*u)],fill=col)
    elif kind=="fade":
        for i,h in enumerate([5,9,14,9,5]): rr(d,(cx-13+i*6,cy-h,cx-9+i*6,cy+h),2,fill=col)
    elif kind=="image":
        rr(d,(cx-14,cy-11,cx+14,cy+11),3,outline=col,w=2.5); d.ellipse([x-9*u,y-7*u,x-3*u,y-1*u],fill=col)
        d.polygon([(x-12*u,y+10*u),(x-2*u,y-1*u),(x+4*u,y+5*u),(x+8*u,y),(x+12*u,y+10*u)],fill=col)
    elif kind=="gif": tx(d,(cx,cy),"GIF",10,col,True,"ma")
    elif kind=="compare":
        rr(d,(cx-14,cy-11,cx-1,cy+11),3,fill=col); rr(d,(cx+1,cy-11,cx+14,cy+11),3,outline=col,w=2.5)
    elif kind=="preset":
        for dy in (-8,0,8):
            d.line([(x-13*u,y+dy*u),(x+13*u,y+dy*u)],fill=col,width=int(2.5*u)); d.ellipse([x-3*u,y+dy*u-4*u,x+5*u,y+dy*u+4*u],fill=col)
    elif kind=="pass":
        d.ellipse([x-12*u,y-12*u,x+12*u,y+12*u],outline=col,width=int(3*u))
        d.line([(x-6*u,y),(x-1*u,y+6*u),(x+8*u,y-6*u)],fill=col,width=int(3*u))
    elif kind=="gear":
        d.text((x,y),"\u2699",font=G(sz+9),fill=col,anchor="mm")
    elif kind=="folder":
        rr(d,(cx-14,cy-8,cx+14,cy+11),3,fill=col); rr(d,(cx-14,cy-12,cx-2,cy-6),3,fill=col)
    elif kind=="home":
        d.polygon([(x,y-14*u),(x-13*u,y-2*u),(x-8*u,y-2*u),(x-8*u,y+12*u),(x+8*u,y+12*u),(x+8*u,y-2*u),(x+13*u,y-2*u)],fill=col)
    elif kind=="check":
        d.line([(x-9*u,y),(x-2*u,y+8*u),(x+11*u,y-9*u)],fill=col,width=int(4*u))
    else: d.ellipse([x-8*u,y-8*u,x+8*u,y+8*u],fill=col)

COLORS=[(56,189,248),(167,139,250),(52,211,153),(251,191,36),(244,114,182),(96,165,250),(45,212,191),(251,146,60)]
def tile(d,x,y,w,label,kind,col,dark,pro=False):
    bg=(30,36,64) if dark else (255,255,255)
    rr(d,(x,y,x+w,y+w),22,fill=bg,outline=None if dark else (232,228,240),w=1)
    icon(d,x+w/2,y+w/2-2,kind,col,16)
    if pro: rr(d,(x+w-30,y+6,x+w-6,y+22),8,fill=(217,70,180)); tx(d,(x+w-18,y+8),"Pro",9,(255,255,255),True,"ma")
    lines=wrap(d,label,11,w+2)
    for i,l in enumerate(lines[:2]): tx(d,(x+w/2,y+w+7+i*15),l,11.5,(235,238,255) if dark else (30,32,55),True,"ma")
    return y+w+7+len(lines[:2])*15

def home(dark):
    img=Image.new("RGB",(W,H),(13,16,38) if dark else (247,247,251)); d=ImageDraw.Draw(img)
    fg=(255,255,255) if dark else (22,24,48); mut=(170,176,205) if dark else (110,114,140)
    status(d,dark)
    # logo Z once
    rr(d,(18,48,50,80),10,fill=(255,77,94)); tx(d,(34,52),"Z",19,(255,255,255),True,"ma")
    tx(d,(60,54),"Zyro Compress",19,fg,True)
    rr(d,(240,52,280,76),12,fill=(217,70,180)); tx(d,(260,57),"Pro",11,(255,255,255),True,"ma")
    icon(d,312,64,"bell",fg,13)
    d.ellipse([320*S,50*S,330*S,60*S],fill=(255,77,94),outline=(13,16,38) if dark else (247,247,251),width=3)
    icon(d,356,64,"gear",fg,13)
    tx(d,(388,57),"",11,fg)
    # hero + right stacked
    hero=Image.new("RGB",(W,H),(0,0,0)); grad(hero,(18,98,252,268),(255,77,94),(255,138,76))
    mask=Image.new("L",(W,H),0); ImageDraw.Draw(mask).rounded_rectangle([18*S,98*S,252*S,268*S],radius=24*S,fill=255)
    img.paste(hero,(0,0),mask); d=ImageDraw.Draw(img)
    icon(d,135,160,"compress",(255,255,255),26); tx(d,(135,205),"Compress Video",18,(255,255,255),True,"ma")
    tx(d,(135,232),"Pick a video. Choose a size.",11.5,(255,235,235),False,"ma")
    for i,(lab,kind,sub) in enumerate([("Smart Scan","scan","Find large files"),("Batch","batch","Many at once")]):
        y=98+i*88; bg=(30,36,64) if dark else (255,255,255)
        rr(d,(264,y,394,y+80),22,fill=bg,outline=None if dark else (232,228,240))
        icon(d,329,y+28,kind,COLORS[i*2],15); tx(d,(329,y+48),lab,12.5,fg,True,"ma")
    def section(y,title,items):
        tx(d,(18,y),title,14,fg,True); y+=28; maxb=y
        for i,(lab,kind,pro) in enumerate(items):
            x=18+i*96; b=tile(d,x,y,82,lab,kind,COLORS[(i+ (0 if title=="Video" else 3))%8],dark,pro); maxb=max(maxb,b)
        return maxb+14
    y=section(288,"Video",[("Platform Pass","pass",False),("Video Cutter","cut",False),("Video Merger","merge",True),("Video Speed","speed",False)])
    # audio 5 -> 4 + ringtone second row start? Use 4 then MORE includes ringtone? Requirement AUDIO 5. Do 5 smaller? Keep 4-col, second row 1 + note scroll. Instead audio row: Video to Audio, Audio Cutter, Audio Merger, Audio Speed; next section MORE first Set Ringtone labelled? Better: AUDIO row2 single tile + MORE heading beside? Simple: 5 tiles width 68
    tx(d,(18,y),"Audio",14,fg,True); y+=28; maxb=y
    audio=[("Video to Audio","music",False),("Audio Cutter","cut",False),("Audio Merger","merge",True),("Audio Speed","speed",False),("Set Ringtone","bell",False)]
    for i,(lab,kind,pro) in enumerate(audio):
        b=tile(d,18+i*76,y,66,lab,kind,COLORS[(i+2)%8],dark,pro); maxb=max(maxb,b)
    y=maxb+14
    tx(d,(18,y),"More tools",14,fg,True); y+=28
    more=[("Converter","convert",False),("Fade","fade",True),("Cover","image",True),("GIF","gif",False),("Image","image",False),("Compare","compare",False),("Presets","preset",True)]
    for i,(lab,kind,pro) in enumerate(more):
        tile(d,22+(i%4)*96,y+(i//4)*100,74,lab,kind,COLORS[(i+5)%8],dark,pro)
    # bottom nav
    rr(d,(0,812,412,892),0,fill=(18,21,46) if dark else (255,255,255))
    for i,(lab,kind) in enumerate([("Home","home"),("Compress","compress"),("Files","folder")]):
        cx=412*(i+0.5)/3; col=(255,77,94) if i==0 else mut; icon(d,cx,838,kind,col,13); tx(d,(cx,856),lab,11,col,True,"ma")
    return img

def white_base(title):
    img=Image.new("RGB",(W,H),(255,255,255)); d=ImageDraw.Draw(img); status(d,False)
    tx(d,(18,52),"‹",26,(40,42,70)); tx(d,(52,56),title,20,(25,27,50),True); return img,d

def thumb(d,x,y,w,h,c1,c2,label=""):
    # gradient-ish scene
    for i in range(int(h*S)):
        t=i/(h*S); col=tuple(int(c1[j]+(c2[j]-c1[j])*t) for j in range(3))
        d.line([(x*S,(y*S)+i),((x+w)*S,(y*S)+i)],fill=col)
    d.ellipse([(x+w*0.62)*S,(y+8)*S,(x+w*0.82)*S,(y+8+w*0.2)*S],fill=(255,240,200))
    d.polygon([((x)*S,(y+h)*S),((x+w*0.4)*S,(y+h*0.45)*S),((x+w*0.7)*S,(y+h)*S)],fill=(30,50,70))
    d.polygon([((x+w*0.45)*S,(y+h)*S),((x+w*0.78)*S,(y+h*0.55)*S),((x+w)*S,(y+h)*S)],fill=(20,38,58))
    if label:
        rr(d,(x+w-52,y+h-24,x+w-6,y+h-6),6,fill=(0,0,0)); tx(d,(x+w-29,y+h-22),label,10,(255,255,255),True,"ma")

def file_manager():
    img,d=white_base("Choose a file")
    rr(d,(18,98,394,146),24,fill=(244,244,248)); tx(d,(42,112),"Search your videos and audio",13,(130,134,155))
    tabs=["Recent","Videos","Audio","Folders"]
    for i,t in enumerate(tabs):
        x=18+i*96; sel=i==0
        rr(d,(x,160,x+86,196),18,fill=(255,77,94) if sel else (244,244,248))
        tx(d,(x+43,169),t,12,(255,255,255) if sel else (60,63,90),True,"ma")
    tx(d,(18,212),"Newest first · 2,619 files",11.5,(130,134,155))
    items=[("Vikings_S04_E14_720p.mp4","45:04 · 210 MB",(70,130,200),(240,180,120),"45:04",True),
           ("Dhurandhar_2_1080P.mp4","3:52:24 · 2.52 GB",(40,90,160),(250,200,140),"3:52:24",False),
           ("Family_trip_2026.mp4","02:18 · 84 MB",(90,170,190),(250,220,170),"02:18",True),
           ("Voice_note_final.m4a","11:37 · 10.8 MB",(150,110,200),(250,180,200),"11:37",False)]
    y=240
    for name,meta,c1,c2,dur,sel in items:
        thumb(d,18,y,104,72,c1,c2,dur)
        tx(d,(136,y+4),name,13.5,(25,27,50),True); tx(d,(136,y+30),meta,12,(130,134,155))
        if sel:
            d.ellipse([(356)*S,(y+18)*S,388*S,(y+50)*S],fill=(255,77,94)); icon(d,372,y+34,"check",(255,255,255),12)
        else: d.ellipse([356*S,(y+18)*S,388*S,(y+50)*S],outline=(200,203,218),width=3)
        y+=92
    rr(d,(18,764,394,828),24,fill=(22,24,48))
    tx(d,(38,782),"2 selected · 294 MB",14,(255,255,255),True)
    rr(d,(282,778,376,816),19,fill=(255,77,94)); tx(d,(329,787),"Next",14,(255,255,255),True,"ma")
    return img

def merge():
    img,d=white_base("Merge audio")
    files=[("1. Voice_part_1.mp3","03:26  3.2 MB"),("2. Voice_part_2.mp3","03:58  3.7 MB"),("3. Voice_part_3.mp3","04:12  3.9 MB")]
    y=120
    for i,(n,m) in enumerate(files):
        d.ellipse([22*S,y*S,74*S,(y+52)*S],outline=(40,42,70),width=3); icon(d,48,y+26,"play",(25,27,50),12)
        if i==0: rr(d,(86,y+2,90,y+50),2,fill=(255,77,94))
        tx(d,(102,y+4),n,15,(25,27,50),True); tx(d,(102,y+30),m,12.5,(130,134,155))
        d.line([(344*S,(y+20)*S),(360*S,(y+20)*S)],fill=(90,94,120),width=4); d.line([(344*S,(y+28)*S),(360*S,(y+28)*S)],fill=(90,94,120),width=4)
        for dy in (16,26,36): d.ellipse([380*S,(y+dy)*S,386*S,(y+dy+6)*S],fill=(90,94,120))
        y+=86
    tx(d,(206,430),"Drag to change the order.",12,(150,154,175),False,"ma")
    # bottom player
    rr(d,(0,620,412,892),28,fill=(250,250,252),outline=(235,235,242))
    d.ellipse([330*S,592*S,390*S,652*S],fill=(255,77,94)); tx(d,(360,606),"+",28,(255,255,255),False,"ma")
    segs=[(24,140,(255,170,180)),(140,260,(255,220,150)),(260,330,(255,200,160))]
    for a,b,c in segs: rr(d,(a,676,b,686),5,fill=c)
    d.ellipse([24*S,668*S,48*S,692*S],fill=(255,255,255),outline=(220,220,230),width=2)
    tx(d,(394,668),"00:00 / 11:37",11,(130,134,155),False,"ra")
    icon(d,110,730,"play",(200,203,218),14); 
    d.ellipse([176*S,700*S,236*S,760*S],outline=(255,77,94),width=4); icon(d,206,730,"play",(255,77,94),16)
    icon(d,302,730,"play",(255,77,94),14)
    rr(d,(24,790,388,848),29,fill=(255,77,94)); tx(d,(206,806),"Merge files",17,(255,255,255),True,"ma")
    return img

def converting():
    img=Image.new("RGB",(W,H),(255,255,255)); d=ImageDraw.Draw(img); status(d,False)
    tx(d,(18,52),"×",24,(60,63,90)); tx(d,(62,56),"Converting",20,(25,27,50),True)
    rr(d,(18,112,394,252),22,fill=(246,246,249))
    rr(d,(38,140,98,200),10,fill=(55,58,75)); icon(d,68,170,"music",(180,184,205),16)
    tx(d,(116,146),"3FilesMerged_30122026.mp3",14.5,(25,27,50),True); tx(d,(116,174),"11:37 · Audio merge",12,(130,134,155))
    rr(d,(38,218,320,226),4,fill=(225,226,235)); rr(d,(38,218,38+282*0.16,226),4,fill=(55,58,75))
    tx(d,(394,210),"16%",13,(130,134,155),False,"ra")
    tx(d,(38,272),"About 40 seconds left",12,(130,134,155))
    rr(d,(196,312,412,364),26,fill=(14,165,233)); tx(d,(304,328),"Run in background",14,(255,255,255),True,"ma")
    rr(d,(24,790,388,844),27,fill=(244,244,248)); tx(d,(206,806),"Cancel",15,(60,63,90),True,"ma")
    return img

def compression():
    img,d=white_base("Compress Video")
    thumb(d,18,100,376,170,(60,120,190),(250,190,130),"45:04")
    tx(d,(18,284),"Vikings_S04_E14_720p.mp4",15,(25,27,50),True); tx(d,(18,310),"210 MB · 1280 × 720 · 45:04",12.5,(130,134,155))
    tx(d,(18,348),"Target size",14,(25,27,50),True)
    for i,t in enumerate(["25 MB","50 MB","100 MB","250 MB"]):
        x=18+i*96; sel=i==1; rr(d,(x,378,x+86,420),16,fill=(255,77,94) if sel else (244,244,248))
        tx(d,(x+43,390),t,13,(255,255,255) if sel else (60,63,90),True,"ma")
    rr(d,(18,440,394,548),20,fill=(246,246,249))
    tx(d,(38,456),"Estimated result",13,(130,134,155),True)
    tx(d,(38,482),"About 47 MB · 854 × 480 · 30 fps",15,(25,27,50),True)
    tx(d,(38,512),"Pass is shown after the saved file is checked.",11.5,(130,134,155))
    rr(d,(18,566,394,640),20,fill=(255,244,230))
    tx(d,(38,580),"Small target, softer picture",13.5,(160,90,20),True)
    tx(d,(38,604),"At this size it becomes 344 × 144. Faces may look soft.",11.5,(160,90,20))
    rr(d,(18,780,394,840),30,fill=(255,77,94)); tx(d,(206,798),"Compress",17,(255,255,255),True,"ma")
    return img

def premium():
    img=Image.new("RGB",(W,H),(16,14,38)); d=ImageDraw.Draw(img)
    grad_img=Image.new("RGB",(W,H)); grad(grad_img,(0,0,412,892),(90,40,140),(18,14,48)); img.paste(grad_img,(0,0)); d=ImageDraw.Draw(img)
    status(d,True); tx(d,(20,54),"Zyro Compress",22,(255,255,255),True)
    rr(d,(196,56,240,84),9,fill=(217,70,180)); tx(d,(218,62),"Pro",12,(255,255,255),True,"ma")
    tx(d,(20,100),"All Pro tools are open while testing.",13,(220,210,255))
    feats=[("batch","Batch convert videos"),("fade","Unlimited fade effect"),("merge","Batch merge audio files"),("merge","Batch merge video files"),("image","Change cover"),("speed","Premium exact targets"),("bell","Reset original ringtone"),("preset","Unlimited presets")]
    y=160
    for kind,label in feats:
        d.ellipse([20*S,y*S,56*S,(y+36)*S],fill=(255,255,255)); icon(d,38,y+18,kind,(40,35,80),11)
        tx(d,(72,y+7),label,15,(255,255,255)); y+=58
    rr(d,(20,760,392,820),30,fill=(255,77,94)); tx(d,(206,778),"Start using Pro",15,(255,255,255),True,"ma")
    tx(d,(206,838),"Redeem codes open after your confirmation.",11,(180,176,210),False,"ma")
    return img

def result():
    img=Image.new("RGB",(W,H),(255,255,255)); d=ImageDraw.Draw(img); status(d,False)
    d.ellipse([156*S,120*S,256*S,220*S],fill=(34,197,94)); icon(d,206,170,"check",(255,255,255),28)
    tx(d,(206,244),"Saved. Size checked.",22,(25,27,50),True,"ma")
    rr(d,(196,286,252,318),16,fill=(220,252,231)); tx(d,(224,293),"Pass",13,(22,140,70),True,"ma")
    # center pass pill fix: redraw centered
    rr(d,(172,286,240,318),16,fill=(220,252,231)); tx(d,(206,293),"Pass",13,(22,140,70),True,"ma")
    thumb(d,58,348,296,166,(70,130,200),(240,180,120),"45:04")
    tx(d,(206,536),"210 MB  to  47.2 MB",20,(25,27,50),True,"ma")
    tx(d,(206,572),"78% smaller · Saved in Movies/ZyroCompress",12.5,(130,134,155),False,"ma")
    for i,(lab,fill,fg) in enumerate([("Share",(255,77,94),(255,255,255)),("Open",(244,244,248),(40,42,70)),("Done",(244,244,248),(40,42,70))]):
        x=24+i*128; rr(d,(x,760,x+112,816),28,fill=fill); tx(d,(x+56,778),lab,15,fg,True,"ma")
    return img


def notifications():
    img,d=white_base("Notifications")
    tx(d,(388,60),"Clear",12.5,(255,77,94),True,"ra")
    groups=[("Today",[("check",(34,197,94),"Compression finished","Vikings_S04_E14 is now 47.2 MB.","9:31"),
                      ("compress",(255,77,94),"Update available","Version 1.11.9 is ready to install.","8:04")]),
            ("Yesterday",[("merge",(96,165,250),"Merge finished","3 files became one audio file, 11:37 long.","6:42 PM"),
                          ("scan",(251,191,36),"Large files found","Smart Scan found 2.1 GB you can shrink.","11:15 AM")])]
    y=104
    for g,items in groups:
        tx(d,(20,y),g,13,(130,134,155),True); y+=32
        for kind,col,title,body,time in items:
            d.ellipse([20*S,y*S,64*S,(y+44)*S],fill=col); icon(d,42,y+22,kind,(255,255,255),12)
            tx(d,(80,y+2),title,14.5,(25,27,50),True); tx(d,(392,y+4),time,11,(150,154,175),False,"ra")
            tx(d,(80,y+26),body,12,(110,114,140))
            y+=68
            d.line([(80*S,y*S),(392*S,y*S)],fill=(238,238,244),width=2); y+=16
        y+=12
    rr(d,(20,724,392,792),20,fill=(246,246,249))
    tx(d,(40,740),"Only useful alerts",13.5,(25,27,50),True)
    tx(d,(40,764),"Finished jobs and app updates. Nothing else.",12,(110,114,140))
    return img

screens=[("01-home-dark",home(True)),("02-home-light",home(False)),("03-notifications",notifications()),("04-file-manager",file_manager()),
("05-merge-list",merge()),("06-compression-setup",compression()),
("07-premium-pro",premium()),("08-result",result()),("09-converting",converting())]
for name,img in screens: img.save(os.path.join(OUT,name+".png"))
for si in range(2):
    part=screens[si*4:(si+1)*4]
    sheet=Image.new("RGB",(4*430*S//2,470*S),(240,240,244))
    # simpler: 2x2
    sheet=Image.new("RGB",(860,1880),(238,238,242))
    for i,(name,img) in enumerate(part):
        small=img.resize((412,892))
        sheet.paste(small,((i%2)*430+9,(i//2)*910+9))
    sheet.save(os.path.join(OUT,f"contact-sheet-{si+1}.png"))
print("done",[n for n,_ in screens])
