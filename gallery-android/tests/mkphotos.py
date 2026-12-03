#!/usr/bin/env python3
"""시험용 가짜 사진(풍경·음식·화면 캡처 느낌)을 그려서 폴더에 저장해요. 사람 얼굴·실제 사진은 쓰지 않아요."""
import os, random, math, sys
from PIL import Image, ImageDraw, ImageFilter
OUT=sys.argv[1] if len(sys.argv)>1 else '/workspace/nvtmp/gal/img'
os.makedirs(OUT,exist_ok=True)
def lerp(a,b,t): return tuple(int(a[i]+(b[i]-a[i])*t) for i in range(3))
def grad(w,h,top,bot):
    im=Image.new('RGB',(w,h)); d=ImageDraw.Draw(im)
    for y in range(h): d.line([(0,y),(w,y)],fill=lerp(top,bot,y/h))
    return im
def landscape(seed,w,h):
    r=random.Random(seed)
    skies=[((255,170,110),(120,150,230)),((90,170,240),(200,230,255)),((40,40,90),(230,120,120)),((150,200,255),(255,235,200)),((30,60,110),(110,170,200))]
    t,b=r.choice(skies); im=grad(w,h,t,b); d=ImageDraw.Draw(im)
    sx,sy=r.randint(w//5,w*4//5),r.randint(h//8,h//3); rad=r.randint(h//14,h//8)
    for k in range(6,0,-1): d.ellipse([sx-rad*k//2,sy-rad*k//2,sx+rad*k//2,sy+rad*k//2],fill=lerp(b,(255,250,220),0.12*(7-k)))
    d.ellipse([sx-rad,sy-rad,sx+rad,sy+rad],fill=(255,248,225))
    base=r.choice([(40,70,60),(30,50,80),(60,40,70),(35,80,50)])
    for layer in range(4):
        col=lerp(base,(220,230,240),0.6-layer*0.17); y0=h*(0.45+layer*0.13); pts=[(0,h)]
        ph=r.random()*6
        for x in range(0,w+20,20): pts.append((x,y0+math.sin(x/w*6+ph+layer)*h*0.07+math.sin(x/w*17+layer)*h*0.02))
        pts.append((w,h)); d.polygon(pts,fill=col)
    return im.filter(ImageFilter.GaussianBlur(0.8))
def food(seed,w,h):
    r=random.Random(seed); im=grad(w,h,(90,60,40),(50,30,20)); d=ImageDraw.Draw(im)
    for k in range(60): x,y=r.randint(0,w),r.randint(0,h); d.line([(x,y),(x+r.randint(-90,90),y+r.randint(-90,90))],fill=(110+r.randint(-15,15),75,50),width=r.randint(2,6))
    cx,cy,R=w//2,h//2,min(w,h)*0.38
    d.ellipse([cx-R,cy-R,cx+R,cy+R],fill=(240,240,235)); d.ellipse([cx-R*.88,cy-R*.88,cx+R*.88,cy+R*.88],fill=(250,250,248))
    cols=[(200,70,50),(240,180,60),(90,150,70),(230,120,70),(180,60,90)]
    for k in range(14):
        a=r.random()*6.28; rr=r.random()*R*.6; x,y=cx+math.cos(a)*rr,cy+math.sin(a)*rr; s=r.randint(int(R*.1),int(R*.24))
        d.ellipse([x-s,y-s,x+s,y+s],fill=r.choice(cols))
    return im.filter(ImageFilter.GaussianBlur(0.6))
def screenshot(seed,w,h):
    r=random.Random(seed); bg=r.choice([(250,250,252),(24,26,34),(245,240,230)]); fg=(30,30,40) if sum(bg)>400 else (230,230,240)
    im=Image.new('RGB',(w,h),bg); d=ImageDraw.Draw(im)
    d.rectangle([0,0,w,int(h*.06)],fill=lerp(bg,(120,140,255),.25))
    y=int(h*.09)
    for k in range(r.randint(5,9)):
        hh=r.randint(int(h*.05),int(h*.11)); d.rounded_rectangle([int(w*.06),y,int(w*(.5+r.random()*.44)),y+hh],radius=int(hh*.3),fill=lerp(bg,(120,150,255) if k%2 else (150,150,160),.35)); 
        for j in range(2): d.line([(int(w*.1),y+hh*(.35+.3*j)),(int(w*(.3+r.random()*.3)),y+hh*(.35+.3*j))],fill=fg,width=max(2,w//160))
        y+=hh+int(h*.02)
    return im
def street(seed,w,h):
    r=random.Random(seed); im=grad(w,h,(70,80,120),(200,190,170)); d=ImageDraw.Draw(im)
    x=0
    while x<w:
        bw=r.randint(w//10,w//5); bh=r.randint(h//4,int(h*.75)); col=r.choice([(60,60,80),(90,80,90),(50,70,90),(110,100,100)])
        d.rectangle([x,h-bh,x+bw,h],fill=col)
        for wy in range(h-bh+12,h-10,26):
            for wx in range(x+8,x+bw-14,22):
                if r.random()<.55: d.rectangle([wx,wy,wx+10,wy+14],fill=(255,225,150))
        x+=bw+r.randint(0,6)
    return im
def build():
    specs=[('l',landscape,1200,900),('lp',landscape,900,1200),('f',food,1000,1000),('s',screenshot,720,1560),('st',street,1200,900),('lw',landscape,1600,900),('fp',food,900,1200),('s2',screenshot,720,1560)]
    n=0
    for i in range(24):
        key,fn,w,h=specs[i%len(specs)]
        im=fn(i*13+5,w,h); im.save(f'{OUT}/p{i:02d}.jpg',quality=88); n+=1
    print('made',n,'photos in',OUT)
if __name__=='__main__': build()
