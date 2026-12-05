from PIL import Image
import json, os
ROOT='/home/user/Create-Fly-Electro-Energetics/src/main/resources/assets/electroenergetics/'
T=ROOT+'textures/'; M=ROOT+'models/'; I=ROOT+'items/'
def ramp(t,stops):
    for (p0,c0),(p1,c1) in zip(stops,stops[1:]):
        if t<=p1:
            k=0 if p1==p0 else (t-p0)/(p1-p0)
            return tuple(int(c0[i]+(c1[i]-c0[i])*k) for i in range(3))
    return stops[-1][1]
TEAL=[(0,(22,48,54)),(0.45,(70,150,160)),(0.8,(150,225,230)),(1,(235,252,252))]
GOLD=[(0,(70,46,8)),(0.45,(190,140,30)),(0.8,(250,205,70)),(1,(255,245,170))]
AMBER=[(0,(60,22,6)),(0.45,(170,80,20)),(0.8,(240,150,40)),(1,(255,225,130))]
def copper(c): return c[3] and c[0]>c[1]+40 and c[0]>c[2]+50
def recolor(img, stops, keep_tip=True):
    out=img.convert('RGBA').copy(); px=out.load()
    for y in range(out.size[1]):
        for x in range(out.size[0]):
            c=px[x,y]
            if not c[3] or (keep_tip and copper(c)): continue
            lum=(0.3*c[0]+0.59*c[1]+0.11*c[2])/255
            px[x,y]=ramp(lum,stops)+(255,)
    return out
types={'info_wire':TEAL,'gold_fast_wire':GOLD,'gold_power_wire':AMBER}
for name,stops in types.items():
    # item strand + spool
    strand=recolor(Image.open(T+'item/insulated_wire.png'),stops)
    strand.save(T+f'item/{name}.png')
    sp=Image.open(T+'item/copper_wire_spool.png').convert('RGBA'); wood=sp.copy()
    out=recolor(sp,stops,keep_tip=False); op=out.load(); wp=wood.load()
    for y in range(16):
        for x in range(16):
            c=wp[x,y]
            if c[3] and not(c[0]>c[1]+30 and c[0]>c[2]+30) and c[0]<120 and c[1]<=c[0]: op[x,y]=c
    out.save(T+f'item/{name}_spool.png')
    # in-world segment texture, rows 0-1 of wire.png recolored (rest transparent)
    w=Image.open(T+'block/wire.png').convert('RGBA'); seg=Image.new('RGBA',(16,16),(0,0,0,0))
    for y in (0,1):
        for x in range(16):
            c=w.getpixel((x,y)); lum=(0.3*c[0]+0.59*c[1]+0.11*c[2])/255
            seg.putpixel((x,y), ramp(min(1,lum*3.2),stops)+(255,))
    # accent stripe for tiers: fast = bright cyan dashes, power = hot red dashes
    acc={'gold_fast_wire':(120,240,255,255),'gold_power_wire':(255,70,40,255)}.get(name)
    if acc:
        for x in range(0,16,4): seg.putpixel((x,0),acc); seg.putpixel((x+1,0),acc)
    seg.save(T+f'block/{name}.png')
    # segment model
    j=json.load(open(M+'block/duplex_wire_segment.json'))
    j['textures']={'0':f'electroenergetics:block/{name}','particle':f'electroenergetics:block/{name}'}
    json.dump(j,open(M+f'block/{name}_segment.json','w'),indent='\t')
    for nm in (name, name+'_spool'):
        json.dump({'parent':'minecraft:item/generated','textures':{'layer0':f'electroenergetics:item/{nm}'}},open(M+f'item/{nm}.json','w'),indent=2)
        json.dump({'model':{'type':'minecraft:model','model':f'electroenergetics:item/{nm}'}},open(I+f'{nm}.json','w'),indent=2)

# Info bridge block: 16x16 textures from converter art
conv=Image.open(T+'block/converter.png').convert('RGBA')
side=conv.crop((0,0,16,16)); top=conv.crop((16,0,32,16))
def tint_lamp(im):
    im=im.copy(); p=im.load()
    for y in range(16):
        for x in range(16):
            r,g,b,a=p[x,y]
            if a and r>g+40 and r>b+40: p[x,y]=(60,220,235,255)
    return im
side=tint_lamp(conv.crop((0,16,16,32))); top=tint_lamp(conv.crop((16,16,32,32)))
# copper contact pin + cyan lamp on the front/top
for (x,y) in [(7,7),(8,7),(7,8),(8,8)]: side.putpixel((x,y),(231,124,86,255))
for (x,y) in [(6,6),(9,6),(6,9),(9,9)]: side.putpixel((x,y),(91,41,36,255))
for (x,y) in [(7,6),(8,6),(7,9),(8,9),(6,7),(9,7),(6,8),(9,8)]: side.putpixel((x,y),(60,64,64,255))
for (x,y) in [(7,7),(8,7),(7,8),(8,8)]: top.putpixel((x,y),(60,220,235,255))
side.save(T+'block/info_bridge_side.png'); top.save(T+'block/info_bridge_top.png')
json.dump({'parent':'minecraft:block/cube_bottom_top','textures':{'top':'electroenergetics:block/info_bridge_top','bottom':'electroenergetics:block/info_bridge_top','side':'electroenergetics:block/info_bridge_side','particle':'electroenergetics:block/info_bridge_side'}},open(M+'block/info_bridge.json','w'),indent=2)
json.dump({'parent':'electroenergetics:block/info_bridge'},open(M+'item/info_bridge.json','w'),indent=2)
json.dump({'model':{'type':'minecraft:model','model':'electroenergetics:item/info_bridge'}},open(I+'info_bridge.json','w'),indent=2)
os.makedirs(ROOT+'blockstates',exist_ok=True)
json.dump({'variants':{'':{'model':'electroenergetics:block/info_bridge'}}},open(ROOT+'blockstates/info_bridge.json','w'),indent=2)
print('ok')
