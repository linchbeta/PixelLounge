"""Draw original, ROM-independent front-end art from primitives."""
from PIL import Image, ImageDraw, ImageFont, ImageColor
from pathlib import Path
from random import Random
from math import sin
from zipfile import ZipFile, ZIP_DEFLATED
from io import BytesIO
import runpy

root=Path(__file__).resolve().parents[1]
out=root/'app/assets'
res=root/'app/res/drawable-nodpi'
res.mkdir(parents=True,exist_ok=True)
out.mkdir(parents=True,exist_ok=True)
runpy.run_path(str(root/'tools/landscape.py'))
mint='#50f4d7'
cream='#fff6d8'
ink='#071a32'
white='#ebf6ff'
def label(d,xy,s,size,color=white):
    glyphs={'A':'0e11111f111111','B':'1e11111e11111e','C':'0f10101010100f',
        'E':'1f10101e10101f','F':'1f10101e101010','G':'0f10101311110f',
        'I':'1f04040404041f','L':'1010101010101f','N':'11191915131311',
        'O':'0e11111111110e','P':'1e11111e101010','U':'1111111111110e',
        'X':'11110a040a1111',' ':'00000000000000'}
    step=max(1,size//7)
    for i,ch in enumerate(s.upper()):
        for y,bits in enumerate(bytes.fromhex(glyphs[ch])):
            for x in range(5):
                if bits & (16>>x):
                    l=xy[0]+(x+i*6-3*len(s))*step
                    t=xy[1]+(y-3)*step
                    d.rectangle((l,t,l+step-1,t+step-1),fill=color)

def tv(d,x,y,r,col=mint):
    def box(left,top,right,bottom,c):
        d.rectangle((x+left*r,y+top*r,x+right*r-1,y+bottom*r-1),fill=c)
    box(-7,-5,7,5,ink);box(-6,5,6,6,ink)
    box(-6,-5,6,4,col);box(-7,-4,7,3,col)
    box(-5,-4,5,3,ink);box(-6,-3,6,2,ink)
    box(-3,-2,-2,0,cream);box(2,-2,3,0,cream)
    box(-1,0,1,1,col);box(-3,5,3,6,col)
    box(-3,-7,-2,-6,col);box(2,-7,3,-6,col);box(-2,-6,-1,-5,col);box(1,-6,2,-5,col)
def view(top,bottom,accent,seed):
    rng=Random(35+seed)
    im=Image.new('RGB',(192,192))
    d=ImageDraw.Draw(im)
    a,b=map(ImageColor.getrgb,(top,bottom))
    for i in range(192):
        t=min(i/115,1)
        d.line((0,i,192,i),tuple(int(x*(1-t)+y*t) for x,y in zip(a,b)))
    for i in range(65):
        x=rng.randrange(190);y=rng.randrange(105)
        d.point((x,y),cream)
        if i%9==0:
            d.line((x-1,y,x+1,y),cream);d.line((x,y-2,x,y+2),cream)
    x=47+seed*15
    d.ellipse((x-29,45,x+29,103),cream)
    for j in range(3):
        for i in range(192):
            y=103+j*16+int(9*sin(i*.066+j+seed)+8*sin(i*.12+seed*.8)+rng.random()*3)
            d.line((i,y,i,192),['#475078','#263859',ink][j])
    tv(d,96,94,6,accent)
    return im.resize((576,576),Image.Resampling.NEAREST)
sets=[('all','ALL','#062043','#17b69e',mint),('fc','FC','#24184e','#dc5360','#ffb184'),
      ('gb','GB','#112c35','#85b760','#bfe276'),('gbc','GBC','#271c68','#708bf4','#d0abff'),
      ('gba','GBA','#102676','#12bcd0','#7de7ff'),('pce','PCE','#401654','#f39260','#ffc570')]
for i,(name,code,top,bottom,color) in enumerate(sets):
    im=view(top,bottom,color,i)
    bg=im.crop((0,68,576,392)).resize((1280,720))
    bg.save(out/f'wide-{name}.jpg',quality=90)
    d=ImageDraw.Draw(im)
    label(d,(288,473),code,64)
    d.line((206,528,370,528),color,4)
    im.save(out/f'poster-{name}.webp',lossless=True)
    im.resize((384,384)).save(out/f'ic-{name}.png')
    if not i:
        test=bg.copy()
        for j in range(8):
            scene=Image.new('RGB',(640,360),ink)
            width=[470,640,480,470,448,448,470,470][j]
            scene.paste(test.resize((width,360)),((640-width)//2,0))
            if j==3:
                for line in range(0,360,3):ImageDraw.Draw(scene).line((0,line,639,line),ink)
            scene.save(out/f'view-{j}.png')
        for j,w in enumerate([540,580,640]):
            scene=Image.new('RGB',(640,360),ink);scene.paste(test.resize((w,360)),((640-w)//2,0));scene.save(out/f'height-{j}.png')
        ico=Image.new('RGB',(512,512),ink);tv(ImageDraw.Draw(ico),256,260,26)
        ico.save(res/'icon.png')
        banner=Image.new('RGB',(640,360),ink);d=ImageDraw.Draw(banner);tv(d,320,157,16)
        label(d,(320,295),'Pixel Lounge',47)
        banner.resize((320,180)).save(res/'banner.png')
for name in ['favorites','games','best','recent','settings']:
    im=Image.new('RGBA',(72,72));d=ImageDraw.Draw(im)
    if name=='recent':
        d.ellipse((9,9,63,63),outline=white,width=4);d.line((36,19,36,36,49,43),white,4)
    if name=='favorites':
        d.line([(36,6),(45,25),(65,27),(50,42),(54,63),(36,53),(18,63),(22,42),(7,27),(27,25),(36,6)],white,5)
    if name=='best':
        d.rounded_rectangle((12,12,60,60),9,outline=white,width=4);d.polygon([(29,23),(29,49),(49,36)],white)
    if name=='games':
        d.rounded_rectangle((4,16,68,56),16,outline=white,width=4)
        d.line((14,36,32,36),white,4);d.line((23,27,23,45),white,4)
        d.ellipse((43,36,49,42),white);d.ellipse((52,28,58,34),white)
    if name=='settings':
        for y,x in [(16,25),(36,48),(56,31)]:
            d.line((9,y,63,y),white,4);d.ellipse((x-6,y-6,x+6,y+6),white)
    im.save(out/f'nav-{name}.png')
def overlay(name,w,h,crt,write):
    im=Image.new('RGBA',(1920,1080),ink)
    d=ImageDraw.Draw(im)
    x=(1920-w)//2;y=(1080-h)//2
    for i in range(0,min(x,170),10):
        for a in (i,1919-i):d.line((a,0,a,1080),'#102a41',2)
    d.rectangle((x,y,x+w-1,y+h-1),(0,0,0,0))
    if crt:
        for j in range(y,y+h,3):d.line((x,j,x+w-1,j),(0,0,0,52))
    data=BytesIO();im.save(data,format='PNG')
    write(name+'.png',data.getvalue())
    write(name+'.cfg',('overlays = 1\noverlay0_overlay = "'+name+'.png"\noverlay0_full_screen = true\noverlay0_rect = "0.0,0.0,1.0,1.0"\noverlay0_descs = 0\n').encode())
with ZipFile(out/'runtime.zip','w',ZIP_DEFLATED) as z:
    for f in sorted((root/'profiles').glob('*.cfg')):
        data=f.read_text('utf8')
        z.writestr('autoconfig/android/'+f.name,data)
        if f.name.startswith(('Xbox_One_', 'Xbox_Series_')):
            for button,old,new in [('a',97,96),('b',96,97),('x',100,99),('y',99,100)]:
                data=data.replace(f'input_{button}_btn = "{old}"',f'input_{button}_btn = "{new}"')
                data=data.replace(f'input_{button}_btn_label = "{dict(a="B",b="A",x="Y",y="X")[button]}"',f'input_{button}_btn_label = "{button.upper()}"')
        z.writestr('autoconfig-xbox-labels/android/'+f.name,data)
    # Android framework key codes (Group the DS4 hardware revisions separately).
    standard=(root/'profiles/Xbox_One_BLE_0b20.cfg').read_text('utf8')
    bindings='\n'.join(row for row in standard.splitlines() if row.startswith('input_')
                        and '_label' not in row and not row.startswith(('input_device','input_product_id','input_vendor_id','input_driver')))
    for product,display in [(1476,'DualShock 4'),(2508,'DualShock 4 v2'),(3302,'DualSense')]:
        cfg=f'input_driver = "android"\ninput_device = "Wireless Controller"\ninput_device_display_name = "{display}"\ninput_vendor_id = "1356"\ninput_product_id = "{product}"\n'+bindings+'\n'
        for base in ['autoconfig','autoconfig-xbox-labels']:
            z.writestr(f'{base}/android/Pad_{product}.cfg',cfg)
    for name,width,wide in [('fc',1411,1516),('gba',1620,1740),('gb',1200,1288),('gbc',1200,1288),('pce',1152,1238)]:
        for mode in ('smart','crt'):
            overlay(mode+'-'+name,width,1080,mode=='crt',lambda key,data:z.writestr('bezel/'+key,data))
        for folder in ('wideframe','integer'):(out/folder).mkdir(exist_ok=True)
        overlay(name,wide,1080,False,lambda key,data:(out/'wideframe'/key).write_bytes(data))
        if name!='pce':
            w,h=(256,224) if name=='fc' else (240,160) if name=='gba' else (160,144)
            for scale in sorted({720//h,1080//h,1440//h,2160//h}):
                # Overlay is normalized to a 16:9 display.
                target=next(v for v in (720,1080,1440,2160) if v//h==scale)
                width,height=round(w*scale*1080/target),round(h*scale*1080/target)
                overlay(f'{name}-{height}',width,height,False,lambda key,data:(out/'integer'/key).write_bytes(data))
