"""Draw the pixel landscape for the in-game menu. No external artwork."""
from pathlib import Path
from random import Random
from math import hypot, sin
from PIL import Image, ImageDraw, ImageColor

out = Path(__file__).resolve().parents[1] / 'app/assets/menu-sunset.png'
rng = Random(49)
im = Image.new('RGB', (256, 72))
d = ImageDraw.Draw(im)
def rgb(s): return ImageColor.getrgb('#'+s)
def blend(a,b,t):
    t=max(0,min(1,t))
    return tuple(round(x+(y-x)*t) for x,y in zip(a,b))

stops=[(0,'102545'),(13,'21436a'),(25,'31648a'),(38,'cd7888'),
       (45,'ffb075'),(48,'fca56e'),(49,'446293'),(61,'19395d'),(71,'0a1c30')]
for (a,lo),(b,hi) in zip(stops,stops[1:]):
    for y in range(a,b+1):
        c=blend(rgb(lo),rgb(hi),int((y-a)/2)*2/(b-a))
        for x in range(256):
            glow=max(0,1-hypot(x-197,y-35)/37)**2 if y<49 else 0
            im.putpixel((x,y),blend(c,rgb('ff945a'),glow))
for i in range(46):
    x,y=rng.randrange(75,256),rng.randrange(1,30)
    d.point((x,y),rng.choice(['#76b2cd','#ffffcd','#a9ffff']))
for x,y in [(156,10),(224,15),(177,23),(128,19)]:
    d.line((x-1,y,x+1,y),'#bcf7f2')
    d.line((x,y-1,x,y+1),'#f4fff4')

# Low sun, with a few open scan lines.
for y in range(19,49):
    w=int(max(0,15**2-(y-34)**2)**.5)
    if y in (35,39,42,45,46):continue
    d.line((197-w,y,197+w,y),blend(rgb('fff5ac'),rgb('ff9552'),(y-23)/21))
for x,y,n in [(139,27,20),(170,32,23),(204,37,30),(230,27,16)]:
    d.line((x,y,x+n,y),'#ffae8d')
    d.line((x+n//3,y-1,x+2*n//3,y-1),'#ef9587')

def ridge(pts,base,shade,light):
    for (x1,y1),(x2,y2) in zip(pts,pts[1:]):
        for x in range(x1,x2):
            y=int(y1+(y2-y1)*(x-x1)/(x2-x1)+rng.random()*1.6)
            d.line((x,y,x,base),shade)
            if (y2-y1)*(197-x)>0 and rng.random()<.82:
                d.line((x,y,x,y+rng.randrange(1,3)),light)
ridge([(89,42),(123,39),(142,29),(152,35),(158,33),(171,39),(179,37),(193,46),
       (201,44),(211,39),(216,40),(227,30),(241,38),(256,28)],48,'#515487','#8e759e')
ridge([(98,41),(134,30),(145,40),(151,38),(171,45),(178,43),(192,48),(199,48),
       (211,45),(219,40),(222,41),(235,32),(256,39)],49,'#233e6a','#3a6591')
for i in range(255):
    x,y=rng.randrange(117,256),rng.randrange(50,71)
    d.line((x,y,x+rng.randrange(1,9),y),blend(im.getpixel((x,y)),rgb('59a2c2'),.21))
for y in range(50,68):
    for i in range(3):
        x=197+rng.randrange(-10,9)
        d.line((x,y,x+rng.randrange(2,10),y),blend(rgb('ffcd7d'),rgb('486093'),(y-49)/17))

def pine(x,y,h,c):
    d.line((x,y-h,x,y),c)
    for i in range(3):
        py=y-h+2+i*h//5
        w=max(1,int(h*(.1+i*.04)))
        d.polygon([(x,py-2),(x-w,py+h//3),(x+w,py+h//3)],fill=c)
for side in (-1,1):
    for i in range(55):
        x=196+side*(15+i)
        y=52-int(i*.27)
        d.line((x,y,x,52),'#123455')
        if i%3==1:pine(x,y,rng.randint(4,10),'#123455')
for side in (-1,1):
    for i in range(59):
        x=196+side*(18+i)
        y=67-int(i*.39+sin(i*.33)*1.4)
        d.line((x,y,x,71),'#091d34')
        if i>7 and i%4==0:pine(x,y,rng.randint(6,10)+i//5,'#091d34')
for x,y,h in [(240,60,29),(250,53,41),(228,62,15),(154,59,21),(141,53,34)]:
    pine(x,y,h,'#091a30')
for x in range(256):
    a=max(0,min(1,(x-72)/103))
    for y in range(72):
        bg=blend(rgb('112d43'),rgb('0a1b2e'),y/71)
        t=a*a*(3-2*a)*min(1,(71-y)/9)
        im.putpixel((x,y),blend(bg,im.getpixel((x,y)),t))
im.save(out,optimize=True)
