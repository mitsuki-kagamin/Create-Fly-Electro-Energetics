from PIL import Image, ImageDraw, ImageFont, ImageFilter
import math, os
SRC='/home/user/Create-Fly-Electro-Energetics/src/main/resources/assets/electroenergetics/textures/'
OUT='/home/user/Create-Fly-Electro-Energetics/docs/design/info-wire/'
os.makedirs(OUT, exist_ok=True)

def ramp(t, stops):
    # stops: list of (pos, (r,g,b)) pos in 0..1
    for (p0,c0),(p1,c1) in zip(stops, stops[1:]):
        if t <= p1:
            k = 0 if p1==p0 else (t-p0)/(p1-p0)
            return tuple(int(c0[i]+(c1[i]-c0[i])*k) for i in range(3))
    return stops[-1][1]

TEAL=[(0,(22,48,54)),(0.45,(70,150,160)),(0.8,(150,225,230)),(1,(235,252,252))]
def is_copper(c):
    r,g,b,a=c
    return a>0 and r > g+40 and r > b+50

def recolor(img, is_tip=is_copper):
    out=img.copy().convert('RGBA'); px=out.load()
    w,h=out.size
    for y in range(h):
        for x in range(w):
            c=px[x,y]
            if c[3]==0 or is_tip(c): continue
            lum=(0.3*c[0]+0.59*c[1]+0.11*c[2])/255
            px[x,y]=ramp(lum,TEAL)+(255,)
    return out

# 1. Item: loose wire strand (from insulated_wire silhouette, copper tip kept)
strand=recolor(Image.open(SRC+'item/insulated_wire.png'))
strand.save(OUT+'info_wire_item.png')

# 2. Item: spool (from copper spool; spool wood kept, wire turned teal)
def is_orange(c):
    r,g,b,a=c
    return a>0 and r>g+30 and r>b+30
spool=recolor(Image.open(SRC+'item/copper_wire_spool.png'), is_tip=lambda c: False)
# keep the brown wood unchanged
wood=Image.open(SRC+'item/copper_wire_spool.png').convert('RGBA')
sp=spool.load(); wp=wood.load()
for y in range(16):
    for x in range(16):
        c=wp[x,y]
        if c[3] and not is_orange(c) and c[0]<c[2]+40 and c[0]<120 and c[1]<=c[0]:
            sp[x,y]=c  # brown/dark wood stays
spool.save(OUT+'info_wire_spool_item.png')

# 3. Block: info bridge, based on converter texture (orange indicator -> cyan)
conv=Image.open(SRC+'block/converter.png').convert('RGBA')
bp=conv.load()
for y in range(conv.size[1]):
    for x in range(conv.size[0]):
        r,g,b,a=bp[x,y]
        if a and r>g+40 and r>b+40:
            bp[x,y]=(60,220,235,255)
conv.save(OUT+'info_bridge_block.png')

def scale(im, k): return im.resize((im.size[0]*k, im.size[1]*k), Image.NEAREST)
# Preview sheet: items + block, 8x
sheet=Image.new('RGBA',(1100,300),(58,58,66,255))
sheet.alpha_composite(scale(strand,8),(20,20))
sheet.alpha_composite(scale(spool,8),(170,20))
sheet.alpha_composite(scale(Image.open(SRC+'item/copper_wire.png').convert('RGBA'),8),(320,20))
sheet.alpha_composite(scale(conv,4),(480,40))
sheet.alpha_composite(scale(conv,4).point(lambda v:v),(0,0)) if False else None
sheet.save(OUT+'items_preview.png')

# 4. Strung scene: two poles, sagging info wire, contact clips, bridge + CC computer
W,H=1280,640
S=Image.new('RGB',(W,H),(0,0,0))
d=ImageDraw.Draw(S)
for y in range(H):
    t=y/H
    d.line([(0,y),(W,y)], fill=(int(120+60*t),int(160+50*t),int(210+30*t)))
# ground
d.rectangle([0,500,W,H], fill=(70,110,60))
d.polygon([(0,560),(W,520),(W,H),(0,H)], fill=(58,96,50))
try:
    font=ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf', 22)
    fontb=ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf', 26)
except Exception:
    font=ImageFont.load_default(); fontb=font
POLE_L=(200,250); POLE_R=(1080,250)
def pole(x,top):
    d.rectangle([x-14, top, x+14, 520], fill=(92,62,40))
    d.rectangle([x-14, top, x+14, top+10], fill=(70,46,30))
pole(*POLE_L[:1],POLE_L[1]); pole(POLE_R[0],POLE_R[1])
# wire sag: catenary between two contact points
def cat(t):
    x=POLE_L[0]+(POLE_R[0]-POLE_L[0])*t
    sag=150*4*t*(1-t)
    y=POLE_L[1]+60+sag
    return x,y
pts=[cat(i/200) for i in range(201)]
d.line(pts, fill=(20,30,32), width=9)      # outline
d.line(pts, fill=(150,225,230), width=5)   # info wire insulation
# copper tip clips at both ends
for (x,y) in [(POLE_L[0]+20, POLE_L[1]+60),(POLE_R[0]-20, POLE_R[1]+60)]:
    d.rectangle([x-9,y-7,x+9,y+7], fill=(231,124,86), outline=(90,40,30), width=2)
# bridge block on the left pole (like converter), wire enters its contact
bx,by=POLE_L[0]-70, 400
d.rectangle([bx,by,bx+90,by+90], fill=(140,150,150), outline=(60,64,64), width=4)
d.rectangle([bx+36,by-8,bx+54,by], fill=(60,220,235), outline=(20,60,60), width=2)  # cyan lamp
d.text((bx-4,by+100),"Info Bridge", font=font, fill=(20,20,20))
# link from contact clip down to the bridge
d.line([(POLE_L[0]+20, POLE_L[1]+67),(POLE_L[0]+20,by+30),(bx+90,by+30)], fill=(150,225,230), width=5)
# computer (CC) on the right side of the bridge
cx,cy=bx+260,by+10
d.rectangle([cx,cy,cx+120,cy+80], fill=(40,40,44), outline=(15,15,15), width=4)
d.rectangle([cx+12,cy+12,cx+108,cy+58], fill=(40,110,200))
d.text((cx-6,cy+96),"CC computer", font=font, fill=(20,20,20))
d.line([(bx+90,by+60),(cx,cy+60)], fill=(150,225,230), width=5)
# labels
d.text((40,30),"Info wire strung between poles", font=fontb, fill=(255,255,255))
d.text((40,66),"contact clip = copper tip (one per block)", font=font, fill=(255,255,255))
d.text((40,96),"lines: info network (no current)", font=font, fill=(255,255,255))
S.save(OUT+'strung_scene.png')

print('done', sorted(os.listdir(OUT)))
