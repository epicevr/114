# -*- coding: utf-8 -*-
from PIL import Image, ImageDraw, ImageFont
import math, os
S = 5
W, H = 132, 32
img = Image.new("RGBA", (W*S, H*S), (0,0,0,0)); d = ImageDraw.Draw(img, "RGBA")
F = "C:/Windows/Fonts/msyh.ttc"
f9 = ImageFont.truetype(F, 9*S); f8 = ImageFont.truetype(F, 8*S)
value, maxv, threshold = 78, 130, 60
ratio = value/maxv; sunny = value >= threshold
GOLD=(242,194,48,255); BLUE=(31,63,143,255); DEEP=(12,20,36,217); TRACK=(22,32,58,255)
def rr(x,y,w,h,r,fill=None,outline=None,width=1):
    d.rounded_rectangle([x*S,y*S,(x+w)*S,(y+h)*S], radius=r*S, fill=fill, outline=outline, width=width*S)
rr(0,0,W,H,6,DEEP)
rr(0,0,W-1,H-1,6,None,(242,194,48,0x44) if sunny else (63,111,216,0x44),1)
d.rounded_rectangle([1*S,8*S,2.5*S,(H-8)*S], radius=0, fill=GOLD if sunny else BLUE)
cx,cy,r = 16,16,10
d.ellipse([(cx-r)*S,(cy-r)*S,(cx+r)*S,(cy+r)*S], fill=(17,26,48,255))
segs=48; n=max(1,round(segs*max(0.02,ratio)))
for i in range(n+1):
    a=-math.pi/2+2*math.pi*(i/segs); px,py=cx+math.cos(a)*(r-1.0),cy+math.sin(a)*(r-1.0)
    d.ellipse([(px-1.05)*S,(py-1.05)*S,(px+1.05)*S,(py+1.05)*S], fill=GOLD if sunny else BLUE)
d.ellipse([(cx-2.4)*S,(cy-2.4)*S,(cx+2.4)*S,(cy+2.4)*S], fill=GOLD if sunny else BLUE)
d.text((30*S,2*S),"颜料",font=f9,fill=(245,241,230,255))
cnt=f"{value}/{maxv}"; w=d.textlength(cnt,font=f9)
d.text(((W-7)*S-w,2*S),cnt,font=f9,fill=GOLD if sunny else (245,241,230,255))
bx,by,bw,bh=30,15,W-38,4
d.rounded_rectangle([bx*S,by*S,(bx+bw)*S,(by+bh)*S],radius=2*S,fill=TRACK)
filled=bw*ratio
d.rounded_rectangle([bx*S,by*S,(bx+filled)*S,(by+bh)*S],radius=2*S,fill=GOLD if sunny else (63,111,216,255))
tx=bx+round(bw*threshold/maxv); d.line([(tx*S,(by-1)*S),(tx*S,(by+5)*S)],fill=(255,255,255,0xAA),width=1*S)
d.text((30*S,20*S),"向日葵 · 光" if sunny else "星夜 · 暗",font=f8,fill=GOLD if sunny else (127,164,232,255))
out=os.path.join(os.path.dirname(os.path.abspath(__file__)),"preview_hud.png")
img.resize((W*3,H*3),Image.LANCZOS).save(out); print(out)
