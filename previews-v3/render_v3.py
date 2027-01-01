#!/usr/bin/env python3
"""Zyro Compress design v3 - corrected presentation. ONE sans family (Noto Sans) everywhere.
Photographic-style thumbnail tiles are procedurally rendered scenes standing in for
actual device-media thumbnails (implementation binds real MediaStore thumbnails)."""
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import os, math, random
OUT=os.path.dirname(os.path.abspath(__file__))
S=2; W,H=412*S,892*S
FONTS={400:"/usr/share/fonts/truetype/noto/NotoSans-Regular.ttf",
       500:"/usr/share/fonts/truetype/noto/NotoSans-Medium.ttf",
       600:"/usr/share/fonts/truetype/noto/NotoSans-SemiBold.ttf",
       700:"/usr/share/fonts/truetype/noto/NotoSans-Bold.ttf"}
def F(sz,w=400): return ImageFont.truetype(FONTS[w],int(sz*S))
LIGHT=dict(bg=(246,243,238),surf=(255,253,250),surf2=(237,231,223),ink=(29,30,33),mut=(112,108,102),line=(224,218,208),acc=(169,108,64),accsoft=(242,230,218),hero=(31,32,36),heroin=(247,244,239),heromut=(180,176,170),ok=(62,122,82),bad=(176,64,52),warn=(154,102,28),warnsoft=(247,236,214))
DARK=dict(bg=(17,18,21),surf=(29,31,36),surf2=(37,39,46),ink=(241,239,235),mut=(160,158,153),line=(51,53,60),acc=(208,156,108),accsoft=(56,45,35),hero=(238,234,227),heroin=(27,28,31),heromut=(104,101,96),ok=(120,190,142),bad=(232,130,112),warn=(226,178,106),warnsoft=(58,48,32))
def rr(d,b,r,fill=None,outline=None,w=1): d.rounded_rectangle([x*S for x in b],radius=r*S,fill=fill,outline=outline,width=max(1,int(w*S)))
def tx(d,x,y,s,sz,c,w=400,anchor="la"):
    d.text((x*S,y*S),s,font=F(sz,w),fill=c,anchor=anchor)
def tw(d,s,sz,w=400): return d.textlength(s,font=F(sz,w))/S
def line(d,b,c,w=1): d.line([x*S for x in b],fill=c,width=max(1,int(w*S)))
def circ(d,cx,cy,r,fill=None,outline=None,w=1): d.ellipse([(cx-r)*S,(cy-r)*S,(cx+r)*S,(cy+r)*S],fill=fill,outline=outline,width=max(1,int(w*S)))
def wrap(d,s,sz,w,maxw):
    words=s.split(); lines=[]; cur=""
    for wd in words:
        t=(cur+" "+wd).strip()
        if tw(d,t,sz,w)<=maxw: cur=t
        else: lines.append(cur); cur=wd
    if cur: lines.append(cur)
    return lines

# ---------- photographic-style media artwork ----------
def scene(w,h,kind,seed=0):
    """Render a photographic-style scene tile (sky/sea/mountain/city/forest/desert/night/audio)."""
    rnd=random.Random(seed*97+13)
    im=Image.new("RGB",(int(w*S),int(h*S))); px=im.load()
    skies={"sea":((168,205,226),(240,226,196)),"mountain":((150,182,214),(238,232,220)),
           "desert":((244,205,150),(214,140,92)),"forest":((176,208,188),(70,110,84)),
           "city":((196,198,216),(120,122,150)),"night":((38,46,78),(96,84,120)),
           "sunset":((250,190,140),(190,96,96)),"snow":((206,226,242),(244,248,252)),
           "audio":((52,54,72),(30,31,44))}
    top,bot=skies.get(kind,skies["sea"])
    for y in range(im.height):
        t=y/max(1,im.height-1)
        col=tuple(int(top[i]+(bot[i]-top[i])*t) for i in range(3))
        for x in range(im.width): px[x,y]=col
    d=ImageDraw.Draw(im,"RGBA")
    if kind=="audio":
        for i in range(46):
            x=8+i*(w-16)/45; hh=(math.sin(i*0.9+seed)*0.5+0.5)*(h*0.55)+6
            d.rounded_rectangle([x*S,(h/2-hh/2)*S,(x+2.2)*S,(h/2+hh/2)*S],radius=2,fill=(232,196,158,220))
        circ(d,w*0.5,h*0.5,16,fill=(240,238,234,235))
        d.polygon([((w*0.5-4)*S,(h*0.5-6)*S),((w*0.5-4)*S,(h*0.5+6)*S),((w*0.5+7)*S,h*0.5*S)],fill=(40,41,48,255))
    else:
        # sun / moon glow
        sx,sy=w*(0.72 if seed%2 else 0.28),h*0.30
        for r,a in [(30,36),(20,60),(12,150)]:
            d.ellipse([(sx-r)*S,(sy-r)*S,(sx+r)*S,(sy+r)*S],fill=(255,244,214,a))
        # distant + near ridges / skyline / treeline
        for layer,(base,amp,alpha) in enumerate([(0.58,0.20,90),(0.74,0.16,150),(0.88,0.10,215)]):
            pts=[(0,h)]
            n=7
            for i in range(n+1):
                x=w*i/n; y=h*base-math.sin(i*1.7+seed+layer*2.1)*h*amp*0.5-rnd.uniform(0,h*0.05)
                if kind=="city": y=h*base-rnd.uniform(0,h*0.34)
                pts.append((x,y))
                if kind=="city" and i<n: pts.append((w*(i+1)/n,y))
            pts.append((w,h))
            shade={"sea":(46,84,104),"mountain":(70,88,110),"desert":(150,92,58),"forest":(34,72,52),
                   "city":(52,54,74),"night":(24,28,48),"sunset":(110,62,70),"snow":(150,176,204)}.get(kind,(60,70,90))
            d.polygon([(a*S,b*S) for a,b in pts],fill=shade+(alpha,))
        if kind in ("sea","snow"):
            for i in range(26):  # sparkle
                x,y=rnd.uniform(0,w),rnd.uniform(h*0.62,h*0.97)
                d.ellipse([x*S,y*S,(x+2)*S,(y+1)*S],fill=(255,255,255,120))
        if kind=="forest":
            for i in range(9):
                x=rnd.uniform(4,w-4); th=rnd.uniform(h*0.25,h*0.45)
                d.polygon([((x-7)*S,h*S),(x*S,(h-th)*S),((x+7)*S,h*S)],fill=(22,52,38,220))
    im=im.filter(ImageFilter.GaussianBlur(0.7))
    # film grain
    noise=Image.effect_noise(im.size,14).convert("L")
    im=Image.blend(im,Image.merge("RGB",(noise,noise,noise)),0.05)
    return im
def thumb(base,x,y,w,h,kind,r=14,seed=0):
    im=scene(w,h,kind,seed); m=Image.new("L",im.size,0); md=ImageDraw.Draw(m)
    md.rounded_rectangle([0,0,im.width-1,im.height-1],radius=r*S,fill=255)
    base.paste(im,(int(x*S),int(y*S)),m)

# ---------- icons (one consistent 1.7 stroke set) ----------
def icon(d,cx,cy,kind,c):
    w=1.7
    if kind=="play": d.polygon([((cx-4)*S,(cy-6)*S),((cx-4)*S,(cy+6)*S),((cx+7)*S,cy*S)],fill=c)
    elif kind=="scan":
        for dx,dy in [(-7,-7),(7,-7),(-7,7),(7,7)]:
            line(d,(cx+dx,cy+dy,cx+dx-(4 if dx>0 else -4),cy+dy),c,w); line(d,(cx+dx,cy+dy,cx+dx,cy+dy-(4 if dy>0 else -4)),c,w)
        line(d,(cx-6,cy,cx+6,cy),c,w)
    elif kind=="batch":
        rr(d,(cx-8,cy-6,cx+3,cy+7),3,outline=c,w=w); rr(d,(cx-3,cy-9,cx+8,cy+4),3,outline=c,w=w)
    elif kind=="cut":
        circ(d,cx-5,cy+5,3,outline=c,w=w); circ(d,cx+5,cy+5,3,outline=c,w=w)
        line(d,(cx-4,cy+3,cx+7,cy-8),c,w); line(d,(cx+4,cy+3,cx-7,cy-8),c,w)
    elif kind=="merge":
        rr(d,(cx-9,cy-7,cx-1,cy+7),3,outline=c,w=w); rr(d,(cx+1,cy-7,cx+9,cy+7),3,outline=c,w=w)
    elif kind=="speed":
        d.arc([(cx-9)*S,(cy-8)*S,(cx+9)*S,(cy+10)*S],180,360,fill=c,width=int(w*S)); line(d,(cx,cy+2,cx+6,cy-5),c,w); circ(d,cx,cy+2,1.8,fill=c)
    elif kind=="music":
        line(d,(cx+5,cy-8,cx+5,cy+5),c,w); line(d,(cx+5,cy-8,cx-4,cy-6),c,w); line(d,(cx-4,cy-6,cx-4,cy+7),c,w)
        circ(d,cx-6,cy+7,3,fill=c); circ(d,cx+3,cy+5,3,fill=c)
    elif kind=="wave":
        for i,hh in enumerate([4,9,13,7,11,5]): line(d,(cx-8+i*3.2,cy-hh/2,cx-8+i*3.2,cy+hh/2),c,2)
    elif kind=="bell":
        d.arc([(cx-7)*S,(cy-9)*S,(cx+7)*S,(cy+7)*S],180,360,fill=c,width=int(w*S))
        line(d,(cx-7,cy-1,cx-7,cy+5),c,w); line(d,(cx+7,cy-1,cx+7,cy+5),c,w); line(d,(cx-9,cy+5,cx+9,cy+5),c,w); circ(d,cx,cy+9,2,fill=c)
    elif kind=="convert":
        d.arc([(cx-8)*S,(cy-8)*S,(cx+8)*S,(cy+8)*S],300,140,fill=c,width=int(w*S))
        d.arc([(cx-8)*S,(cy-8)*S,(cx+8)*S,(cy+8)*S],120,320,fill=c,width=int(w*S))
    elif kind=="fade":
        for i in range(5): line(d,(cx-9+i*4.5,cy+7,cx-9+i*4.5,cy+7-(3+i*3)),c,2.4)
    elif kind=="cover":
        rr(d,(cx-8,cy-9,cx+8,cy+9),3,outline=c,w=w); circ(d,cx-3,cy-3,2.4,fill=c)
        d.polygon([((cx-8)*S,(cy+9)*S),((cx-1)*S,(cy+1)*S),((cx+4)*S,(cy+5)*S),((cx+8)*S,(cy+2)*S),((cx+8)*S,(cy+9)*S)],fill=c)
    elif kind=="gif": rr(d,(cx-9,cy-7,cx+9,cy+7),3,outline=c,w=w); tx(d,cx,cy-5,"GIF",7,c,700,"ma")
    elif kind=="image": icon(d,cx,cy,"cover",c)
    elif kind=="compare":
        rr(d,(cx-9,cy-8,cx-1,cy+8),3,outline=c,w=w); rr(d,(cx+1,cy-8,cx+9,cy+8),3,fill=c)
    elif kind=="preset":
        for i,yy in enumerate([-6,0,6]): line(d,(cx-9,cy+yy,cx+9,cy+yy),c,w); circ(d,cx+(-3 if i!=1 else 4),cy+yy,2.6,fill=c)
    elif kind=="platform":
        rr(d,(cx-6,cy-10,cx+6,cy+10),3,outline=c,w=w); line(d,(cx-2,cy+6,cx+2,cy+6),c,w)
    elif kind=="search":
        circ(d,cx-2,cy-2,7,outline=c,w=w); line(d,(cx+3,cy+3,cx+9,cy+9),c,w)
    elif kind=="folder":
        rr(d,(cx-10,cy-6,cx+10,cy+8),3,outline=c,w=w); line(d,(cx-10,cy-6,cx-4,cy-10),c,w); line(d,(cx-4,cy-10,cx+2,cy-6),c,w)
    elif kind=="home":
        d.polygon([((cx-8)*S,cy*S),(cx*S,(cy-9)*S),((cx+8)*S,cy*S)],outline=c,width=int(w*S)); rr(d,(cx-6,cy-1,cx+6,cy+9),2,outline=c,w=w)
    elif kind=="check": line(d,(cx-6,cy,cx-1,cy+5),c,2.4); line(d,(cx-1,cy+5,cx+7,cy-6),c,2.4)
    elif kind=="chev": line(d,(cx-3,cy-6,cx+4,cy),c,w); line(d,(cx+4,cy,cx-3,cy+6),c,w)
    elif kind=="back": line(d,(cx+3,cy-6,cx-4,cy),c,w); line(d,(cx-4,cy,cx+3,cy+6),c,w)
    elif kind=="pause": rr(d,(cx-6,cy-7,cx-1,cy+7),1.5,fill=c); rr(d,(cx+2,cy-7,cx+7,cy+7),1.5,fill=c)
    elif kind=="crown":
        d.polygon([((cx-9)*S,(cy+6)*S),((cx-9)*S,(cy-3)*S),((cx-3)*S,(cy+1)*S),(cx*S,(cy-7)*S),((cx+3)*S,(cy+1)*S),((cx+9)*S,(cy-3)*S),((cx+9)*S,(cy+6)*S)],fill=c)
    elif kind=="warn":
        d.polygon([(cx*S,(cy-9)*S),((cx+9)*S,(cy+7)*S),((cx-9)*S,(cy+7)*S)],outline=c,width=int(w*S))
        line(d,(cx,cy-3,cx,cy+2),c,2); circ(d,cx,cy+5,1.4,fill=c)
    elif kind=="lock":
        rr(d,(cx-7,cy-1,cx+7,cy+9),3,outline=c,w=w); d.arc([(cx-5)*S,(cy-9)*S,(cx+5)*S,(cy+1)*S],180,360,fill=c,width=int(w*S))
    elif kind=="x": line(d,(cx-6,cy-6,cx+6,cy+6),c,2); line(d,(cx+6,cy-6,cx-6,cy+6),c,2)
    else: circ(d,cx,cy,7,outline=c,w=w)
def status(d,t):
    tx(d,24,15,"9:41",13,t['ink'],600)
    for i in range(4): rr(d,(330+i*6,26-i*3,334+i*6,29),1,fill=t['ink'])
    rr(d,(362,17,388,29),4,outline=t['mut'],w=1); rr(d,(364,19,382,27),2,fill=t['ink'])
def dock(d,t,active=0):
    rr(d,(22,808,390,866),29,fill=t['surf'],outline=t['line'])
    for i,(k,lab) in enumerate([("home","Home"),("play","Compress"),("folder","Files"),("preset","Settings")]):
        cx=72+i*90; c=t['acc'] if i==active else t['mut']
        icon(d,cx,830,k,c); tx(d,cx,844,lab,10,c,600 if i==active else 500,"ma")
def pro(d,x,y,t):
    rr(d,(x,y,x+32,y+17),8,fill=t['accsoft']); tx(d,x+16,y+2,"PRO",8.5,t['acc'],700,"ma")
def screen(t):
    im=Image.new("RGB",(W,H),t['bg']); d=ImageDraw.Draw(im,"RGBA"); status(d,t); return im,d
def save(im,name): im.save(os.path.join(OUT,name)); print(name)
def header(d,t,title,sub=None,back=False):
    if back: icon(d,34,66,"back",t['ink']); tx(d,54,55,title,16,t['ink'],700)
    else:
        tx(d,24,50,title,27,t['ink'],700)
        if sub: tx(d,24,84,sub,12.5,t['mut'],500)

# ---------- HOME (complete tool set, aligned 4-col grid) ----------
def home(t,name):
    im,d=screen(t)
    rr(d,(24,50,58,84),11,fill=t['ink']); icon(d,41,67,"play",t['bg'])
    tx(d,68,52,"Zyro Compress",17,t['ink'],700); tx(d,68,74,"Video and audio studio",11,t['mut'],500)
    pro(d,296,58,t); circ(d,362,67,17,fill=t['surf'],outline=t['line']); icon(d,362,67,"preset",t['ink'])
    # hero
    rr(d,(24,100,388,226),26,fill=t['hero'])
    tx(d,44,118,"PRIMARY TOOL",9.5,t['heromut'],700)
    tx(d,44,136,"Compress video",27,t['heroin'],700)
    tx(d,44,170,"Exact size. Measured result.",12,t['heromut'],500)
    d.arc([300*S,116*S,366*S,182*S],-90,225,fill=t['acc'],width=int(7*S))
    d.arc([300*S,116*S,366*S,182*S],225,270,fill=t['heromut'],width=int(7*S))
    tx(d,333,134,"12.4",17,t['heroin'],700,"ma"); tx(d,333,156,"GB saved*",10,t['heromut'],500,"ma")
    rr(d,(44,190,140,214),12,fill=t['acc']); tx(d,92,195,"Start",12.5,(255,255,255),700,"ma")
    tx(d,368,196,"*Your history",9.5,t['heromut'],500,"ra")
    for i,(k,ttl,sub) in enumerate([("scan","Smart Scan","Find large files"),("batch","Batch","Many at once")]):
        x=24+i*186; rr(d,(x,238,x+178,300),20,fill=t['surf'],outline=t['line'])
        icon(d,x+28,264,k,t['acc']); tx(d,x+48,252,ttl,14,t['ink'],700); tx(d,x+24,278,sub,11,t['mut'],500)
        icon(d,x+158,269,"chev",t['mut'])
    sections=[("VIDEO",[("platform","Platform Pass",0),("cut","Video Cutter",0),("merge","Video Merger",1),("speed","Video Speed",0)]),
              ("AUDIO",[("music","Video to Audio",0),("cut","Audio Cutter",0),("merge","Audio Merger",1),("speed","Audio Speed",0),("bell","Set Ringtone",0)]),
              ("MORE",[("convert","Audio Converter",0),("fade","Fade In / Out",1),("cover","Cover Change",1),("gif","GIF Maker",0),("image","Image Tools",0),("compare","Compare",0),("preset","Presets",0)])]
    y=316
    for sec,tools in sections:
        tx(d,24,y,sec,10.5,t['mut'],700); line(d,(86,y+7,388,y+7),t['line'])
        rows=[tools[i:i+4] for i in range(0,len(tools),4)]
        ry=y+18
        for row in rows:
            for i,(k,lab,p) in enumerate(row):
                cx=62+i*96
                rr(d,(cx-26,ry,cx+26,ry+50),17,fill=t['surf'],outline=t['line'])
                icon(d,cx,ry+25,k,t['ink'])
                if p: circ(d,cx+23,ry+3,8,fill=t['acc']); tx(d,cx+23,ry-2,"P",8,(255,255,255),700,"ma")
                for j,ln in enumerate(wrap(d,lab,11,600,88)): tx(d,cx,ry+55+j*13,ln,11,t['ink'],600,"ma")
            ry+=86
        y=ry+6
    dock(d,t,0); save(im,name)

FILES=[("Vikings_S04_E14.mp4","45:04","210 MB","mountain"),("Dhurandhar_1080P.mp4","3:52:24","2.52 GB","desert"),
("New_Year_Status.mp4","0:38","84 MB","sunset"),("Family_Trip_2026.mp4","12:18","640 MB","sea"),
("ElevenLabs_voice.mp3","3:26","3.2 MB","audio"),("Screen_Recording.mp4","0:56","40.3 MB","city")]
def tabs(d,t,active):
    x=24
    for i,tab in enumerate(["Recent","Videos","Audio","Folders"]):
        w=tw(d,tab,12.5,600)+30
        rr(d,(x,158,x+w,190),16,fill=t['ink'] if i==active else t['surf'],outline=t['line'])
        tx(d,x+w/2,166,tab,12.5,t['bg'] if i==active else t['ink'],600,"ma"); x+=w+8
def manager(t,name,selected=(),mode="grid"):
    im,d=screen(t)
    header(d,t,"Library","Choose media for your tool")
    circ(d,362,64,18,fill=t['surf'],outline=t['line']); icon(d,362,64,"search",t['ink'])
    rr(d,(24,108,388,148),20,fill=t['surf'],outline=t['line']); icon(d,48,128,"search",t['mut'])
    tx(d,68,119,"Search name, folder or size",12.5,t['mut'],500)
    tabs(d,t,3 if mode=="folders" else 0)
    if mode=="folders":
        y=210
        for nm,cnt,sz,kind in [("Camera","1,248 files","18.6 GB","sea"),("WhatsApp Video","864 files","9.4 GB","forest"),
                               ("Download","312 files","6.1 GB","city"),("Movies","96 files","22.8 GB","sunset"),
                               ("ZyroCompress","58 files","1.9 GB","mountain"),("Screen recordings","41 files","3.3 GB","night")]:
            rr(d,(24,y,388,y+78),20,fill=t['surf'],outline=t['line'])
            thumb(im,36,y+10,58,58,kind,13,hash(nm)%9); d=ImageDraw.Draw(im,"RGBA")
            tx(d,108,y+16,nm,15,t['ink'],700); tx(d,108,y+41,cnt+"  ·  counted on device",11,t['mut'],500)
            tx(d,372,y+16,sz,12.5,t['ink'],700,"ra"); icon(d,372,y+50,"chev",t['mut']); y+=92
        dock(d,t,2); save(im,name); return
    if mode=="empty":
        circ(d,206,330,52,fill=t['surf'],outline=t['line']); icon(d,206,330,"folder",t['mut'])
        tx(d,206,404,"No media here yet",18,t['ink'],700,"ma")
        tx(d,206,432,"Videos and audio on this device",12.5,t['mut'],500,"ma")
        tx(d,206,452,"will appear in your library.",12.5,t['mut'],500,"ma")
        rr(d,(106,492,306,544),24,fill=t['ink']); tx(d,206,507,"Browse with system picker",13.5,t['bg'],600,"ma")
        dock(d,t,2); save(im,name); return
    if mode=="denied":
        circ(d,206,320,52,fill=t['warnsoft']); icon(d,206,320,"lock",t['warn'])
        tx(d,206,394,"Media access is off",18,t['ink'],700,"ma")
        for i,ln in enumerate(wrap(d,"Zyro needs permission to show your videos and audio in this library. Nothing leaves your phone.",12.5,500,300)):
            tx(d,206,424+i*19,ln,12.5,t['mut'],500,"ma")
        rr(d,(86,500,326,552),24,fill=t['acc']); tx(d,206,515,"Allow media access",14,(255,255,255),700,"ma")
        rr(d,(86,564,326,612),24,fill=t['surf'],outline=t['line']); tx(d,206,578,"Use system picker instead",13.5,t['ink'],600,"ma")
        dock(d,t,2); save(im,name); return
    # storage strip, labelled source
    rr(d,(24,204,388,270),20,fill=t['surf'],outline=t['line'])
    d.arc([40*S,216*S,86*S,262*S],-90,195,fill=t['acc'],width=int(6*S))
    tx(d,63,230,"70%",12.5,t['ink'],700,"ma")
    tx(d,102,218,"Media on this device",14,t['ink'],700)
    tx(d,102,241,"2,619 files  ·  62.1 GB  ·  counted live",11,t['mut'],500)
    tx(d,372,218,"Newest",12.5,t['acc'],700,"ra"); tx(d,372,241,"Sort",11,t['mut'],500,"ra")
    items=FILES
    if mode=="large":
        items=[("A_very_long_holiday_video_name_final_cut_2026.mp4","18:42","1.84 GB","sea"),
               ("WhatsApp_Video_2026-12-30_at_21.47.03.mp4","2:14","96 MB","forest"),
               ("ElevenLabs_2026-12-29_full_narration_take_03.mp3","11:37","10.8 MB","audio"),
               ("Dhurandhar_2_[Hindi]_1080P_directors_cut.mp4","3:52:24","2.52 GB","desert"),
               ("Screen_Recording_20261230_215843.mp4","0:56","40.3 MB","city"),
               ("New_Year_greeting_for_family_group.mp4","0:38","84 MB","sunset")]
        tx(d,24,278,"2,619 items  ·  scroll stays put while selecting",11,t['mut'],600)
    y=296 if mode=="large" else 284
    for i,(nm,dur,sz,kind) in enumerate(items):
        col=i%2; row=i//2; x=24+col*186; yy=y+row*162
        sel=i in selected
        rr(d,(x,yy,x+178,yy+150),20,fill=t['surf'],outline=t['acc'] if sel else t['line'],w=2 if sel else 1)
        thumb(im,x+8,yy+8,162,84,kind,14,i+2); d=ImageDraw.Draw(im,"RGBA")
        rr(d,(x+14,yy+66,x+22+tw(d,dur,10,700),yy+86),10,fill=(16,17,20,195)); tx(d,x+20,yy+69,dur,10,(255,255,255),700)
        if sel: circ(d,x+156,yy+24,13,fill=t['acc']); icon(d,x+156,yy+24,"check",(255,255,255))
        else: circ(d,x+156,yy+24,11,fill=(16,17,20,90),outline=(255,255,255),w=1.4)
        lines=wrap(d,nm.replace("_","_ "),11,600,158)[:2]
        lines=[ln.replace("_ ","_") for ln in lines]
        for j,ln in enumerate(lines): tx(d,x+12,yy+98+j*14,ln,11,t['ink'],600)
        tx(d,x+12,yy+128,sz,11,t['mut'],500)
    if selected:
        rr(d,(24,742,388,798),24,fill=t['ink'])
        tx(d,44,754,f"{len(selected)} selected",14.5,t['bg'],700); tx(d,44,776,"2.73 GB total  ·  order kept",11,t['heromut'] if t is DARK else (170,166,160),500)
        rr(d,(286,754,372,786),16,fill=t['acc']); tx(d,329,761,"Next",13,(255,255,255),700,"ma")
    else: dock(d,t,2)
    save(im,name)

def preview(t,name):
    im,d=screen(t); header(d,t,"Preview",back=True)
    thumb(im,24,92,364,292,"mountain",24,3); d=ImageDraw.Draw(im,"RGBA")
    circ(d,206,238,34,fill=(18,19,22,175)); icon(d,206,238,"pause",(255,255,255))
    rr(d,(44,340,368,346),3,fill=(255,255,255,95)); rr(d,(44,340,178,346),3,fill=t['acc']); circ(d,178,343,7,fill=(255,255,255))
    tx(d,44,354,"12:40",11,(255,255,255),600); tx(d,368,354,"45:04",11,(255,255,255),600,"ra")
    tx(d,24,404,"Vikings_S04_E14.mp4",19,t['ink'],700)
    tx(d,24,434,"45:04  ·  210 MB  ·  1280 × 720  ·  H.264",12.5,t['mut'],500)
    y=472
    for k,v in [("Folder","Download"),("Audio","AAC 128 kbps"),("Frame rate","25 fps"),("Date","30 Dec 2026")]:
        line(d,(24,y,388,y),t['line']); tx(d,24,y+13,k,13,t['mut'],500); tx(d,388,y+13,v,13,t['ink'],600,"ra"); y+=50
    rr(d,(24,686,388,742),24,fill=t['ink']); tx(d,206,702,"Use this video",15,t['bg'],700,"ma")
    rr(d,(24,754,388,798),22,fill=t['surf'],outline=t['line']); tx(d,206,766,"Choose another",14,t['ink'],600,"ma")
    save(im,name)

def compression(t,name):
    im,d=screen(t); header(d,t,"Compress",back=True); pro(d,330,54,t)
    thumb(im,24,92,364,188,"desert",24,5); d=ImageDraw.Draw(im,"RGBA")
    circ(d,206,186,27,fill=(18,19,22,175)); icon(d,206,186,"play",(255,255,255))
    tx(d,24,294,"Dhurandhar_1080P.mp4",17,t['ink'],700)
    tx(d,24,319,"3:52:24  ·  2.52 GB  ·  1920 × 800  ·  H.264",12,t['mut'],500)
    tx(d,24,352,"TARGET SIZE",10.5,t['mut'],700)
    x=24
    for i,c in enumerate(["64 MB","200 MB","250 MB","300 MB"]):
        rr(d,(x,372,x+84,410),19,fill=t['ink'] if i==2 else t['surf'],outline=t['line'])
        tx(d,x+42,382,c,13,t['bg'] if i==2 else t['ink'],600,"ma"); x+=96
    # preset + stats like reference, honest values
    rr(d,(24,426,388,516),22,fill=t['surf'],outline=t['line'])
    tx(d,44,442,"Planned output",12.5,t['mut'],600); tx(d,368,438,"about 232 MB",16,t['ink'],700,"ra")
    line(d,(44,470,368,470),t['line'])
    for i,(lab,val) in enumerate([("Resolution","344 × 144"),("Frame rate","24 fps"),("Audio","16 kbps")]):
        x=44+i*112; tx(d,x,480,lab,10.5,t['mut'],600); tx(d,x,496,val,12.5,t['ink'],700)
    # extreme disclosure
    rr(d,(24,530,388,622),22,fill=t['warnsoft'])
    icon(d,50,556,"warn",t['warn']); tx(d,70,544,"Very small picture at this target",14,t['ink'],700)
    for i,ln in enumerate(wrap(d,"250 MB for a 3:52:24 video means 344 × 144. Text and faces will look soft. A larger target keeps more detail.",12,500,300)):
        tx(d,70,568+i*17,ln,12,t['mut'],500)
    tx(d,24,642,"BITRATE  ·  AUTO BY TARGET",10.5,t['mut'],700)
    rr(d,(24,664,388,668),2,fill=t['surf2']); rr(d,(24,664,250,668),2,fill=t['acc']); circ(d,250,666,11,fill=t['surf'],outline=t['line'])
    tx(d,388,640,"117 kbps",12.5,t['acc'],700,"ra")
    rr(d,(24,692,388,752),26,fill=t['acc']); tx(d,206,710,"Compress to 250 MB",16,(255,255,255),700,"ma")
    tx(d,206,764,"PASS only after the saved file is measured",11,t['mut'],500,"ma")
    save(im,name)

def progress(t,name,state="run"):
    im,d=screen(t)
    header(d,t,"Converting" if state=="run" else ("Needs attention" if state=="fail" else "Done"),
           "Background keeps working while you use your phone" if state=="run" else None)
    rr(d,(24,124,388,316),26,fill=t['surf'],outline=t['line'])
    thumb(im,44,146,92,92,"mountain",18,2); d=ImageDraw.Draw(im,"RGBA")
    tx(d,152,150,"Vikings_S04_E14.mp4",14,t['ink'],700)
    if state=="run":
        tx(d,152,176,"210 MB  to  about 64 MB",12,t['mut'],500)
        tx(d,152,204,"68%",32,t['ink'],700); tx(d,368,216,"About 2 min left",12,t['acc'],700,"ra")
        rr(d,(44,266,368,276),5,fill=t['surf2']); rr(d,(44,266,264,276),5,fill=t['acc'])
        tx(d,44,286,"Elapsed 4:12  ·  measured from real progress",11,t['mut'],500)
        y=344
        for s,st in [("Preparing","Done"),("Compressing","In progress"),("Saving and measuring","Waiting")]:
            circ(d,44,y+12,12,fill=t['accsoft'] if st!="Waiting" else t['surf2'])
            if st=="Done": icon(d,44,y+12,"check",t['acc'])
            elif st=="In progress": circ(d,44,y+12,4,fill=t['acc'])
            tx(d,70,y,s,15,t['ink'],600); tx(d,388,y+2,st,12,t['mut'],500,"ra"); y+=56
        rr(d,(24,540,388,600),24,fill=t['ink']); tx(d,206,558,"Background convert",15,t['bg'],700,"ma")
        rr(d,(24,614,388,666),24,fill=t['surf'],outline=t['line']); tx(d,206,629,"Cancel job",14,t['ink'],600,"ma")
        tx(d,206,682,"Cancel stops the encoder. Partial file is removed.",11,t['mut'],500,"ma")
    elif state=="fail":
        tx(d,152,176,"Quick Compress",12,t['mut'],500)
        circ(d,198,238,26,fill=t['warnsoft']); icon(d,198,238,"warn",t['warn'])
        tx(d,206,340,"Save did not finish",19,t['ink'],700,"ma")
        for i,ln in enumerate(wrap(d,"Your compressed file is kept safely in Zyro. Retry saving only, no need to compress again.",12.5,500,320)):
            tx(d,206,370+i*19,ln,12.5,t['mut'],500,"ma")
        rr(d,(24,452,388,512),24,fill=t['acc']); tx(d,206,470,"Retry save",15,(255,255,255),700,"ma")
        rr(d,(24,526,388,578),24,fill=t['surf'],outline=t['line']); tx(d,206,541,"Dismiss",14,t['ink'],600,"ma")
        tx(d,206,600,"Original video was not changed.",11.5,t['mut'],500,"ma")
    else:
        tx(d,152,176,"Saved to Movies / ZyroCompress",12,t['mut'],500)
        circ(d,198,238,26,fill=t['accsoft']); icon(d,198,238,"check",t['ok'])
        tx(d,206,340,"63.8 MB  ·  PASS",24,t['ink'],700,"ma")
        tx(d,206,374,"Measured from the saved file, under 64 MB",12.5,t['mut'],500,"ma")
        rr(d,(24,420,388,506),22,fill=t['surf'],outline=t['line'])
        for i,(lab,val) in enumerate([("Original","210 MB"),("Saved","63.8 MB"),("Time","6:04")]):
            x=44+i*112; tx(d,x,438,lab,11,t['mut'],600); tx(d,x,458,val,15,t['ink'],700)
        rr(d,(24,530,388,590),24,fill=t['ink']); tx(d,206,548,"Share result",15,t['bg'],700,"ma")
        rr(d,(24,604,388,656),24,fill=t['surf'],outline=t['line']); tx(d,206,619,"Open in Files",14,t['ink'],600,"ma")
    dock(d,t,1); save(im,name)

def premium(t,name):
    im,d=screen(t)
    rr(d,(24,50,388,232),28,fill=t['hero'])
    circ(d,66,90,22,fill=t['accsoft']); icon(d,66,90,"crown",t['acc'])
    tx(d,100,70,"Zyro Premium",24,t['heroin'],700); tx(d,100,102,"Open for testing",12.5,t['heromut'],600)
    tx(d,44,144,"Every Pro tool is unlocked while each",13.5,t['heroin'],500)
    tx(d,44,166,"feature is verified on real files.",13.5,t['heroin'],500)
    rr(d,(44,194,168,218),12,fill=t['acc']); tx(d,106,198,"TESTING OPEN",9.5,(255,255,255),700,"ma")
    feats=[("batch","Batch convert","Many videos to audio at once"),("merge","Batch merge","Audio and video, in your order"),
           ("fade","Unlimited fade","Fade in and out, any length"),("cover","Cover change","Your image on the audio file"),
           ("bell","Reset ringtone","Back to the original tone"),("preset","Unlimited presets","Exact targets, saved your way")]
    y=252
    for k,ttl,sub in feats:
        rr(d,(24,y,388,y+62),18,fill=t['surf'],outline=t['line'])
        rr(d,(40,y+13,76,y+49),12,fill=t['accsoft']); icon(d,58,y+31,k,t['acc'])
        tx(d,90,y+11,ttl,14.5,t['ink'],700); tx(d,90,y+34,sub,11.5,t['mut'],500); pro(d,338,y+22,t); y+=74
    rr(d,(24,704,388,758),22,fill=t['surf'],outline=t['line'])
    tx(d,44,714,"Redeem code",13.5,t['ink'],700); tx(d,44,734,"Activates after owner confirmation",11,t['mut'],500)
    tx(d,368,722,"Locked",12.5,t['mut'],700,"ra")
    dock(d,t,3); save(im,name)

def responsive(name):
    def BF(sz,w=400): return ImageFont.truetype(FONTS[w],int(sz))
    board=Image.new("RGB",(1240,780),(235,232,227)); bd=ImageDraw.Draw(board)
    bd.text((30,20),"Responsive checks  -  same layout, no overlap",font=BF(26,700),fill=(29,30,33))
    specs=[("360 dp  -  small phone",330,1.0),("412 dp  -  standard",380,1.0),("412 dp  -  font 1.3x",380,1.3)]
    x=30
    for label,pw,fs in specs:
        t=LIGHT; ph=650
        bd.rounded_rectangle([x,64,x+pw,64+ph],radius=28,fill=t['bg'],outline=t['line'],width=2)
        bd.text((x+20,84),"Zyro Compress",font=BF(20*fs,700),fill=t['ink'])
        bd.text((x+20,84+30*fs),"Compress video",font=BF(27*fs,700),fill=t['ink'])
        hy=84+76*fs
        bd.rounded_rectangle([x+20,hy,x+pw-20,hy+86],radius=20,fill=t['hero'])
        bd.text((x+38,hy+30),"Exact size. Measured result.",font=BF(14*fs,500),fill=t['heroin'])
        tools=["Platform Pass","Video Cutter","Video Merger","Video Speed","Video to Audio","Audio Cutter","Audio Merger","Audio Speed"]
        gy=hy+112; colw=(pw-40)/4
        for i,lab in enumerate(tools):
            cx=x+20+(i%4)*colw; cy=gy+(i//4)*(118*fs)
            bd.rounded_rectangle([cx+6,cy,cx+colw-6,cy+52],radius=15,fill=t['surf'],outline=t['line'],width=2)
            # wrap manually by words, centred, fits column
            words=lab.split(); lines=[]; cur=""
            for wd in words:
                tt=(cur+" "+wd).strip()
                if bd.textlength(tt,font=BF(13*fs,600))<=colw-4: cur=tt
                else: lines.append(cur); cur=wd
            if cur: lines.append(cur)
            for j,ln in enumerate(lines[:2]):
                bd.text((cx+colw/2,cy+60+j*17*fs),ln,font=BF(13*fs,600),fill=t['ink'],anchor="ma")
        bd.text((x+pw/2,736),label,font=BF(17,700),fill=(29,30,33),anchor="ma")
        x+=pw+30
    board.save(os.path.join(OUT,name)); print(name)

home(LIGHT,"01-home-light.png"); home(DARK,"02-home-dark.png")
manager(LIGHT,"03-file-manager-light.png"); manager(DARK,"04-file-manager-dark.png")
manager(DARK,"05-selected-file.png",selected=(0,1))
manager(LIGHT,"06-folder-browsing.png",mode="folders")
preview(DARK,"07-media-preview.png"); compression(LIGHT,"08-compression-quality.png")
progress(DARK,"09-conversion-progress.png"); premium(LIGHT,"10-premium-testing-open.png")
manager(LIGHT,"11-empty-library.png",mode="empty")
manager(DARK,"12-large-collection-long-names.png",mode="large")
manager(LIGHT,"13-permission-denied.png",mode="denied")
progress(LIGHT,"14-failure-recovery.png",state="fail")
progress(DARK,"15-success-verified.png",state="done")
responsive("16-responsive-font-scaling.png")
names=[f"{i:02d}-"+n for i,n in [(1,"home-light.png"),(2,"home-dark.png"),(3,"file-manager-light.png"),(4,"file-manager-dark.png"),
(5,"selected-file.png"),(6,"folder-browsing.png"),(7,"media-preview.png"),(8,"compression-quality.png"),
(9,"conversion-progress.png"),(10,"premium-testing-open.png"),(11,"empty-library.png"),(12,"large-collection-long-names.png"),
(13,"permission-denied.png"),(14,"failure-recovery.png"),(15,"success-verified.png")]]
for sheet,group in [("contact-sheet-1.png",names[:5]),("contact-sheet-2.png",names[5:10]),("contact-sheet-3.png",names[10:])]:
    thumbs=[Image.open(os.path.join(OUT,n)).resize((412,892)) for n in group]
    cs=Image.new("RGB",(412*5+40,892+20),(235,232,227))
    for i,im in enumerate(thumbs): cs.paste(im,(10+i*420,10))
    cs.save(os.path.join(OUT,sheet)); print(sheet)
