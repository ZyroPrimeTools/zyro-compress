#!/usr/bin/env python3
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import os, math
OUT=os.path.dirname(os.path.abspath(__file__))
S=2; W,H=412*S,892*S
def F(sz,b=False,serif=False):
    p="/usr/share/fonts/truetype/dejavu/DejaVuSerif-Bold.ttf" if serif else ("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf" if b else "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf")
    return ImageFont.truetype(p,int(sz*S))
LIGHT=dict(bg=(246,243,238),surf=(255,253,250),surf2=(238,233,226),ink=(28,29,32),mut=(116,112,106),line=(226,220,211),acc=(176,116,72),accsoft=(243,231,220),hero=(30,31,35),heroin=(247,244,239),heromut=(178,174,168))
DARK=dict(bg=(18,19,22),surf=(30,32,37),surf2=(38,40,47),ink=(240,238,234),mut=(158,156,151),line=(52,54,61),acc=(205,154,106),accsoft=(58,47,38),hero=(238,234,227),heroin=(27,28,31),heromut=(105,102,97))
def rr(d,b,r,fill=None,outline=None,w=1):
    d.rounded_rectangle([x*S for x in b],radius=r*S,fill=fill,outline=outline,width=int(w*S))
def tx(d,x,y,s,sz,c,b=False,anchor="la",serif=False,spacing=0):
    if spacing:
        cx=x
        for ch in s:
            d.text((cx*S,y*S),ch,font=F(sz,b,serif),fill=c,anchor="la")
            cx+=d.textlength(ch,font=F(sz,b,serif))/S+spacing
        return cx-x
    d.text((x*S,y*S),s,font=F(sz,b,serif),fill=c,anchor=anchor)
def tw(d,s,sz,b=False): return d.textlength(s,font=F(sz,b))/S
def line(d,b,c,w=1): d.line([x*S for x in b],fill=c,width=int(w*S))
def circ(d,cx,cy,r,fill=None,outline=None,w=1): d.ellipse([(cx-r)*S,(cy-r)*S,(cx+r)*S,(cy+r)*S],fill=fill,outline=outline,width=int(w*S))
def grad(w,h,c1,c2):
    im=Image.new("RGB",(int(w*S),int(h*S)))
    px=im.load()
    for y in range(im.height):
        t=y/max(1,im.height-1)
        col=tuple(int(c1[i]+(c2[i]-c1[i])*t) for i in range(3))
        for x in range(im.width): px[x,y]=col
    return im
def thumb(base,x,y,w,h,c1,c2,r=14,seed=0):
    im=grad(w,h,c1,c2); m=Image.new("L",im.size,0); md=ImageDraw.Draw(m)
    md.rounded_rectangle([0,0,im.width,im.height],radius=r*S,fill=255)
    d=ImageDraw.Draw(im,"RGBA")
    # abstract landscape: sun + ridges
    sx,sy=w*(0.68 if seed%2 else 0.3),h*0.32
    d.ellipse([(sx-13)*S,(sy-13)*S,(sx+13)*S,(sy+13)*S],fill=(255,255,255,90))
    for i,off in enumerate([0.62,0.78]):
        pts=[(0,h),(0,h*off),(w*0.35,h*(off-0.16)),(w*0.62,h*off),(w,h*(off-0.1)),(w,h)]
        d.polygon([(a*S,b*S) for a,b in pts],fill=(20,24,30,70+i*45))
    base.paste(im,(int(x*S),int(y*S)),m)
def icon(d,cx,cy,kind,c,sz=11):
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
    elif kind=="gif": rr(d,(cx-9,cy-7,cx+9,cy+7),3,outline=c,w=w); tx(d,cx,cy-5,"GIF",7,c,True,"ma")
    elif kind=="image": icon(d,cx,cy,"cover",c)
    elif kind=="compare":
        rr(d,(cx-9,cy-8,cx-1,cy+8),3,outline=c,w=w); rr(d,(cx+1,cy-8,cx+9,cy+8),3,fill=c)
    elif kind=="preset":
        for i,yy in enumerate([-6,0,6]): line(d,(cx-9,cy+yy,cx+9,cy+yy),c,w); circ(d,cx+(-3 if i!=1 else 4),cy+yy,2.6,fill=c)
    elif kind=="platform":
        rr(d,(cx-6,cy-10,cx+6,cy+10),3,outline=c,w=w); line(d,(cx-2,cy+6,cx+2,cy+6),c,w)
    elif kind=="gear":
        circ(d,cx,cy,4,outline=c,w=w)
        for a in range(0,360,45):
            x1,y1=cx+7*math.cos(math.radians(a)),cy+7*math.sin(math.radians(a)); x2,y2=cx+10*math.cos(math.radians(a)),cy+10*math.sin(math.radians(a)); line(d,(x1,y1,x2,y2),c,w)
    elif kind=="search":
        circ(d,cx-2,cy-2,7,outline=c,w=w); line(d,(cx+3,cy+3,cx+9,cy+9),c,w)
    elif kind=="folder":
        rr(d,(cx-10,cy-6,cx+10,cy+8),3,outline=c,w=w); line(d,(cx-10,cy-6,cx-4,cy-10),c,w); line(d,(cx-4,cy-10,cx+2,cy-6),c,w)
    elif kind=="home":
        d.polygon([((cx-8)*S,cy*S),(cx*S,(cy-9)*S),((cx+8)*S,cy*S)],outline=c,width=int(w*S)); rr(d,(cx-6,cy-1,cx+6,cy+9),2,outline=c,w=w)
    elif kind=="files": icon(d,cx,cy,"folder",c)
    elif kind=="check": line(d,(cx-6,cy,cx-1,cy+5),c,2.4); line(d,(cx-1,cy+5,cx+7,cy-6),c,2.4)
    elif kind=="chev": line(d,(cx-3,cy-6,cx+4,cy),c,w); line(d,(cx+4,cy,cx-3,cy+6),c,w)
    elif kind=="back": line(d,(cx+3,cy-6,cx-4,cy),c,w); line(d,(cx-4,cy,cx+3,cy+6),c,w)
    elif kind=="pause": rr(d,(cx-6,cy-7,cx-1,cy+7),1.5,fill=c); rr(d,(cx+2,cy-7,cx+7,cy+7),1.5,fill=c)
    elif kind=="crown":
        d.polygon([((cx-9)*S,(cy+6)*S),((cx-9)*S,(cy-3)*S),((cx-3)*S,(cy+1)*S),(cx*S,(cy-7)*S),((cx+3)*S,(cy+1)*S),((cx+9)*S,(cy-3)*S),((cx+9)*S,(cy+6)*S)],fill=c)
    else: circ(d,cx,cy,7,outline=c,w=w)
def status(d,t):
    tx(d,24,16,"9:41",13,t['ink'],True)
    for i in range(4): rr(d,(330+i*6,26-i*3,334+i*6,29),1,fill=t['ink'])
    rr(d,(362,17,388,29),4,outline=t['mut'],w=1); rr(d,(364,19,382,27),2,fill=t['ink'])
def dock(d,t,active=0):
    rr(d,(22,806,390,866),30,fill=t['surf'],outline=t['line'],w=1)
    items=[("home","Home"),("play","Compress"),("files","Files"),("preset","Settings")]
    for i,(k,lab) in enumerate(items):
        cx=72+i*90; c=t['acc'] if i==active else t['mut']
        if i==active: circ(d,cx,830,3,fill=t['acc'])
        icon(d,cx,832,k,c); tx(d,cx,846,lab,10,c,i==active,"ma")
def pro(d,x,y,t):
    rr(d,(x,y,x+30,y+16),8,fill=t['accsoft']); tx(d,x+15,y+2,"PRO",8,t['acc'],True,"ma")
def screen(t):
    im=Image.new("RGB",(W,H),t['bg']); d=ImageDraw.Draw(im,"RGBA"); status(d,t); return im,d
def save(im,name): im.save(os.path.join(OUT,name)); print(name)
def home(t,name):
    im,d=screen(t)
    # header: logo once
    rr(d,(24,52,58,86),11,fill=t['ink']); icon(d,41,69,"play",t['bg'])
    tx(d,68,54,"Zyro Compress",17,t['ink'],True); tx(d,68,76,"Video and audio studio",11,t['mut'])
    pro(d,300,58,t); circ(d,362,69,17,fill=t['surf'],outline=t['line']); icon(d,362,69,"preset",t['ink'])
    tx(d,24,112,"Good evening",26,t['ink'],False,serif=True)
    tx(d,24,146,"Make it smaller. Keep it beautiful.",12.5,t['mut'])
    # hero
    rr(d,(24,178,388,318),26,fill=t['hero'])
    tx(d,44,198,"PRIMARY",9,t['heromut'],True,spacing=2)
    tx(d,44,218,"Compress",30,t['heroin'],True); tx(d,44,254,"video",30,t['heroin'],False,serif=True)
    tx(d,44,292,"Exact size, measured result",11.5,t['heromut'])
    # ring
    d.arc([292*S,202*S,368*S,278*S],-90,235,fill=t['acc'],width=int(7*S))
    d.arc([292*S,202*S,368*S,278*S],235,270,fill=t['heromut'],width=int(7*S))
    tx(d,330,224,"12.4",18,t['heroin'],True,"ma"); tx(d,330,248,"GB saved",10,t['heromut'],False,"ma")
    rr(d,(292,288,368,306),9,fill=t['acc']); tx(d,330,291,"Start",11,(255,255,255),True,"ma")
    # smart/batch split
    for i,(k,ttl,sub) in enumerate([("scan","Smart Scan","Find large files"),("batch","Batch","Many at once")]):
        x=24+i*186; rr(d,(x,332,x+178,398),20,fill=t['surf'],outline=t['line'])
        icon(d,x+28,356,k,t['acc']); tx(d,x+50,344,ttl,14,t['ink'],True); tx(d,x+24,372,sub,11,t['mut']); icon(d,x+158,365,"chev",t['mut'])
    sections=[("VIDEO",[("platform","Platform\nPass",0),("cut","Video\nCutter",0),("merge","Video\nMerger",1),("speed","Video\nSpeed",0)]),
              ("AUDIO",[("music","Video to\nAudio",0),("cut","Audio\nCutter",0),("merge","Audio\nMerger",1),("bell","Set\nRingtone",0)]),
              ("MORE",[("convert","Audio\nConverter",0),("fade","Fade\nIn / Out",1),("cover","Cover\nChange",1),("preset","Presets",0)])]
    y=420
    for sec,tools in sections:
        tx(d,24,y,sec,10,t['mut'],True,spacing=2.4); line(d,(92,y+7,388,y+7),t['line'])
        for i,(k,lab,p) in enumerate(tools):
            cx=62+i*96
            rr(d,(cx-27,y+22,cx+27,y+76),18,fill=t['surf'],outline=t['line'])
            icon(d,cx,y+49,k,t['ink'])
            if p: circ(d,cx+24,y+25,8,fill=t['acc']); tx(d,cx+24,y+20,"P",8,(255,255,255),True,"ma")
            for j,ln in enumerate(lab.split("\n")): tx(d,cx,y+82+j*14,ln,11,t['ink'],False,"ma")
        y+=126
    dock(d,t,0); save(im,name)
FILES=[("Vikings_S04_E14.mp4","45:04","210 MB",(86,104,128),(38,48,66)),
("Dhurandhar_1080P.mp4","3:52:24","2.52 GB",(196,150,104),(92,64,48)),
("New_Year_Status.mp4","0:38","84 MB",(112,132,116),(44,66,58)),
("Family_Trip_2026.mp4","12:18","640 MB",(150,118,140),(70,54,82)),
("ElevenLabs_voice.mp3","3:26","3.2 MB",(120,116,150),(58,56,88)),
("Screen_Recording.mp4","0:56","40.3 MB",(104,126,150),(48,62,86))]
def manager(t,name,selected=(),folder=False):
    im,d=screen(t)
    tx(d,24,52,"Library",28,t['ink'],False,serif=True)
    tx(d,24,88,"Choose media for your tool",12,t['mut'])
    circ(d,362,66,18,fill=t['surf'],outline=t['line']); icon(d,362,66,"search",t['ink'])
    rr(d,(24,112,388,154),21,fill=t['surf'],outline=t['line']); icon(d,48,133,"search",t['mut'])
    tx(d,68,124,"Search name, folder or size",12.5,t['mut'])
    tabs=["Recent","Videos","Audio","Folders"]
    x=24
    for i,tab in enumerate(tabs):
        w=tw(d,tab,12,True)+28
        rr(d,(x,168,x+w,200),16,fill=t['ink'] if (i==3 if folder else i==0) else t['surf'],outline=t['line'])
        tx(d,x+w/2,176,tab,12,t['bg'] if (i==3 if folder else i==0) else t['ink'],True,"ma"); x+=w+8
    if folder:
        folders=[("Camera","1,248 files","18.6 GB"),("WhatsApp Video","864 files","9.4 GB"),("Download","312 files","6.1 GB"),("Movies","96 files","22.8 GB"),("ZyroCompress","58 files","1.9 GB"),("Screen recordings","41 files","3.3 GB")]
        y=222
        for nm,cnt,sz in folders:
            rr(d,(24,y,388,y+76),20,fill=t['surf'],outline=t['line'])
            rr(d,(40,y+16,84,y+60),13,fill=t['accsoft']); icon(d,62,y+38,"folder",t['acc'])
            tx(d,98,y+16,nm,15,t['ink'],True); tx(d,98,y+40,cnt,11.5,t['mut'])
            tx(d,372,y+16,sz,12.5,t['ink'],True,"ra"); icon(d,372,y+48,"chev",t['mut']); y+=90
        dock(d,t,2); save(im,name); return
    # storage strip
    rr(d,(24,214,388,282),20,fill=t['surf'],outline=t['line'])
    d.arc([40*S,228*S,88*S,276*S],-90,190,fill=t['acc'],width=int(6*S))
    tx(d,64,240,"70%",13,t['ink'],True,"ma")
    tx(d,104,230,"Media library",14,t['ink'],True); tx(d,104,252,"2,619 files  ·  62.1 GB",11.5,t['mut'])
    tx(d,372,230,"Newest",12,t['acc'],True,"ra"); tx(d,372,252,"Sort",11,t['mut'],False,"ra")
    y=298
    for i,(nm,dur,sz,c1,c2) in enumerate(FILES):
        col=i%2; row=i//2; x=24+col*186; yy=y+row*158
        rr(d,(x,yy,x+178,yy+146),20,fill=t['surf'],outline=t['acc'] if i in selected else t['line'],w=2 if i in selected else 1)
        thumb(im,x+8,yy+8,162,82,c1,c2,14,i)
        d=ImageDraw.Draw(im,"RGBA")
        rr(d,(x+14,yy+64,x+14+tw(d,dur,10,True)+16,yy+84),10,fill=(18,19,22,190)); tx(d,x+22,yy+67,dur,10,(255,255,255),True)
        if i in selected:
            circ(d,x+156,yy+24,13,fill=t['acc']); icon(d,x+156,yy+24,"check",(255,255,255))
        # name two lines max, full for short names
        nm2=nm if len(nm)<=24 else nm[:23]+"…"
        tx(d,x+12,yy+98,nm2,11.5,t['ink'],True); tx(d,x+12,yy+120,sz,11,t['mut'])
    if selected:
        rr(d,(24,742,388,798),24,fill=t['ink'])
        tx(d,44,756,f"{len(selected)} selected",14,t['bg'],True); tx(d,44,776,"2.73 GB total",11,t['mut'])
        rr(d,(286,754,372,786),16,fill=t['acc']); tx(d,329,761,"Next",13,(255,255,255),True,"ma")
    else: dock(d,t,2)
    save(im,name)
def preview(t,name):
    im,d=screen(t)
    icon(d,36,66,"back",t['ink']); tx(d,58,54,"Preview",15,t['ink'],True)
    thumb(im,24,96,364,300,(86,104,128),(30,40,58),24,1); d=ImageDraw.Draw(im,"RGBA")
    circ(d,206,246,34,fill=(20,21,24,170)); icon(d,206,246,"pause",(255,255,255))
    rr(d,(44,352,368,358),3,fill=(255,255,255,90)); rr(d,(44,352,176,358),3,fill=t['acc']); circ(d,176,355,7,fill=(255,255,255))
    tx(d,24,416,"Vikings_S04_E14.mp4",19,t['ink'],True)
    tx(d,24,446,"45:04  ·  210 MB  ·  1280 × 720  ·  H.264",12.5,t['mut'])
    rows=[("Folder","Download"),("Audio","AAC 128 kbps"),("Frame rate","25 fps")]
    y=486
    for k,v in rows:
        line(d,(24,y,388,y),t['line']); tx(d,24,y+14,k,13,t['mut']); tx(d,388,y+14,v,13,t['ink'],True,"ra"); y+=52
    rr(d,(24,664,388,720),24,fill=t['ink']); tx(d,206,680,"Use this video",15,t['bg'],True,"ma")
    rr(d,(24,734,388,786),24,fill=t['surf'],outline=t['line']); tx(d,206,749,"Choose another",14,t['ink'],True,"ma")
    dock(d,t,2); save(im,name)
def tool(t,name):
    im,d=screen(t)
    icon(d,36,66,"back",t['ink']); tx(d,58,54,"Compress",15,t['ink'],True); pro(d,330,56,t)
    thumb(im,24,96,364,206,(196,150,104),(92,64,48),24,0); d=ImageDraw.Draw(im,"RGBA")
    circ(d,206,199,28,fill=(20,21,24,170)); icon(d,206,199,"play",(255,255,255))
    tx(d,24,318,"Dhurandhar_1080P.mp4",17,t['ink'],True); tx(d,24,344,"3:52:24  ·  2.52 GB  ·  1920 × 800",12,t['mut'])
    tx(d,24,384,"TARGET SIZE",10,t['mut'],True,spacing=2.2)
    chips=["64 MB","200 MB","250 MB","300 MB"]
    x=24
    for i,c in enumerate(chips):
        w=82; rr(d,(x,406,x+w,444),19,fill=t['ink'] if i==2 else t['surf'],outline=t['line'])
        tx(d,x+w/2,416,c,13,t['bg'] if i==2 else t['ink'],True,"ma"); x+=w+12
    rr(d,(24,462,388,552),22,fill=t['surf'],outline=t['line'])
    tx(d,44,480,"Planned result",13,t['mut']); tx(d,368,476,"about 232 MB",16,t['ink'],True,"ra")
    line(d,(44,512,368,512),t['line'])
    tx(d,44,524,"344 × 144  ·  24 fps  ·  H.264  ·  Audio 16 kbps",11.5,t['mut'])
    tx(d,24,574,"QUALITY",10,t['mut'],True,spacing=2.2)
    for i,c in enumerate(["Balanced","Smallest","Keep quality"]):
        x=24+i*124; rr(d,(x,596,x+116,634),19,fill=t['accsoft'] if i==0 else t['surf'],outline=t['line'])
        tx(d,x+58,606,c,12,t['ink'],True,"ma")
    rr(d,(24,686,388,746),26,fill=t['acc']); tx(d,206,704,"Compress to 250 MB",16,(255,255,255),True,"ma")
    tx(d,206,758,"PASS is shown only after measuring the saved file",11,t['mut'],False,"ma")
    dock(d,t,1); save(im,name)
def progress(t,name):
    im,d=screen(t)
    tx(d,24,56,"Converting",28,t['ink'],False,serif=True); tx(d,24,94,"Keep using your phone. We will finish in background.",12,t['mut'])
    rr(d,(24,140,388,330),26,fill=t['surf'],outline=t['line'])
    thumb(im,44,162,92,92,(86,104,128),(38,48,66),18,1); d=ImageDraw.Draw(im,"RGBA")
    tx(d,152,166,"Vikings_S04_E14.mp4",14,t['ink'],True); tx(d,152,192,"210 MB  →  about 64 MB",12,t['mut'])
    tx(d,152,222,"68%",30,t['ink'],True); tx(d,368,232,"About 2 min left",12,t['acc'],True,"ra")
    rr(d,(44,282,368,292),5,fill=t['surf2']); rr(d,(44,282,264,292),5,fill=t['acc'])
    steps=[("Preparing","Done"),("Compressing","In progress"),("Saving and measuring","Waiting")]
    y=362
    for s,st in steps:
        circ(d,44,y+12,12,fill=t['accsoft'] if st!="Waiting" else t['surf2'])
        if st=="Done": icon(d,44,y+12,"check",t['acc'])
        elif st=="In progress": circ(d,44,y+12,4,fill=t['acc'])
        tx(d,70,y,s,15,t['ink'],True); tx(d,388,y+2,st,12,t['mut'],False,"ra"); y+=58
    rr(d,(24,560,388,620),24,fill=t['ink']); tx(d,206,578,"Background convert",15,t['bg'],True,"ma")
    rr(d,(24,634,388,686),24,fill=t['surf'],outline=t['line']); tx(d,206,649,"Cancel",14,t['ink'],True,"ma")
    dock(d,t,1); save(im,name)
def premium(t,name):
    im,d=screen(t)
    rr(d,(24,52,388,238),28,fill=t['hero'])
    circ(d,66,92,22,fill=t['accsoft']); icon(d,66,92,"crown",t['acc'])
    tx(d,100,72,"Zyro Premium",24,t['heroin'],True); tx(d,100,104,"Testing open for everyone",12,t['heromut'])
    tx(d,44,152,"Every Pro tool is unlocked while we verify",13,t['heroin'])
    tx(d,44,176,"each feature on real files.",13,t['heroin'])
    rr(d,(44,202,150,224),11,fill=t['acc']); tx(d,97,205,"TESTING OPEN",9,(255,255,255),True,"ma")
    feats=[("batch","Batch convert","Many videos to audio at once"),("merge","Batch merge","Audio and video, in your order"),("fade","Unlimited fade","Fade in and out, any length"),("cover","Cover change","Your image on the audio file"),("bell","Reset ringtone","Back to the original tone"),("preset","Unlimited presets","Exact targets, saved your way")]
    y=262
    for k,ttl,sub in feats:
        rr(d,(24,y,388,y+64),18,fill=t['surf'],outline=t['line'])
        rr(d,(40,y+14,76,y+50),12,fill=t['accsoft']); icon(d,58,y+32,k,t['acc'])
        tx(d,90,y+12,ttl,14.5,t['ink'],True); tx(d,90,y+36,sub,11.5,t['mut']); pro(d,338,y+24,t); y+=76
    rr(d,(24,730,388,782),22,fill=t['surf'],outline=t['line'])
    tx(d,44,744,"Have a redeem code?",13,t['ink'],True); tx(d,368,744,"Enter code",13,t['acc'],True,"ra")
    dock(d,t,3); save(im,name)
home(LIGHT,"01-home-light.png"); home(DARK,"02-home-dark.png")
manager(LIGHT,"03-file-manager-light.png"); manager(DARK,"04-file-manager-dark.png")
manager(DARK,"05-selected-file.png",selected=(0,1))
manager(LIGHT,"06-folder-browsing.png",folder=True)
preview(DARK,"07-media-preview.png"); tool(LIGHT,"08-tool-processing.png")
progress(DARK,"09-conversion-progress.png"); premium(LIGHT,"10-premium.png")
# contact sheets
names=["01-home-light.png","02-home-dark.png","03-file-manager-light.png","04-file-manager-dark.png","05-selected-file.png","06-folder-browsing.png","07-media-preview.png","08-tool-processing.png","09-conversion-progress.png","10-premium.png"]
for sheet,group in [("contact-sheet-1.png",names[:5]),("contact-sheet-2.png",names[5:])]:
    thumbs=[Image.open(os.path.join(OUT,n)).resize((412,892)) for n in group]
    cs=Image.new("RGB",(412*5+40,892+20),(235,232,227))
    for i,im in enumerate(thumbs): cs.paste(im,(10+i*420,10))
    cs.save(os.path.join(OUT,sheet)); print(sheet)
