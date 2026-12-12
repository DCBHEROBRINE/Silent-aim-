#!/usr/bin/env python3
"""Rebuild Minecraft resource pack models and zombie skin; Pillow is required."""
import base64, io, json, zipfile
from pathlib import Path
from PIL import Image, ImageDraw

ROOT=Path(__file__).resolve().parents[1]
archive=ROOT/'frontier-arsenal.zip.base64'
with zipfile.ZipFile(io.BytesIO(base64.b64decode(archive.read_bytes()))) as z:
    files={name:z.read(name) for name in z.namelist() if not name.endswith('/')}

def put_json(path,obj): files[path]=(json.dumps(obj,indent=2)+'\n').encode()
def put_png(path,img):
    out=io.BytesIO(); img.save(out,format='PNG'); files[path]=out.getvalue()

# Atlas swatches: iron blue-black, charcoal, walnut, brass, dark walnut, highlights.
palette=[(33,39,42),(54,63,67),(83,96,98),(120,136,135),(49,37,27),(99,60,36),(151,101,61),(194,145,85),(108,83,43),(184,146,67),(215,180,100),(17,22,24),(68,72,65),(110,110,94),(177,177,150),(231,219,178)]
atlas=Image.new('RGBA',(16,16)); px=atlas.load()
for y in range(16):
    for x in range(16): px[x,y]=(*palette[x],255)
put_png('assets/brineland/textures/item/gun_materials.png',atlas)

def cuboid(a,b,shade):
    # UV points to a solid swatch; side/top differences give depth in-game.
    def face(i): return {'texture':'#material','uv':[i,0,i+1,1]}
    return {'from':a,'to':b,'faces':{'north':face(shade),'south':face(shade),'east':face(max(0,shade-1)),'west':face(max(0,shade-1)),'up':face(min(15,shade+1)),'down':face(max(0,shade-1))}}

def body(kind):
    # +X is muzzle; +Y up. Each distinct silhouette uses cuboids and small details.
    c=[]
    def part(a,b,k): c.append(cuboid(a,b,k))
    if kind=='revolver':
        part([5,7,7],[10.5,10,9],1); part([10,8,7.4],[15.5,9,8.6],2)
        part([5.3,4,7.2],[7,7.6,8.8],5); part([6,3.6,7.1],[7.7,4.2,8.9],6)
        part([7,7,6.7],[10,9.4,9.3],2); part([9.2,9.5,7.3],[10.3,10.4,8.7],11)
        part([8.2,5.8,7.7],[8.6,7.4,8.3],9); part([7.5,5.6,7.6],[9.2,5.9,8.4],9)
        part([13.5,9,7.7],[14.1,9.4,8.3],3)
    elif kind=='minigun':
        part([3.5,7,6.5],[9,10,9.5],1); part([2,8,7.3],[4,9,8.7],2)
        for y,z in [(7.4,7.3),(7.4,8.7),(8.8,7.3),(8.8,8.7)]: part([8.5,y,z],[15.6,y+0.55,z+0.55],2)
        part([13.1,7.1,6.8],[14.1,9.8,9.8],11); part([5.2,4.6,7.2],[6.5,7.2,8.8],1)
        part([4,10,7.2],[8,10.5,8.8],2); part([5,10.5,7.5],[6.7,11.2,8.5],11)
        part([7,5.6,7.2],[9,7,8.8],8)
    else:
        # Receiver, stock, forestock and barrel.
        part([5,7,7],[10.3,9.4,9],1); part([2,7.1,7.35],[5.2,8.7,8.65],5 if kind in ('ak47','shotgun','sniper') else 1)
        part([1.5,6.6,7.4],[2.2,8.8,8.6],6 if kind in ('ak47','shotgun','sniper') else 11)
        part([9.7,7.8,7.55],[15.2,8.5,8.45],2)
        part([9.8,7.1,7.15],[12.3,8.3,8.85],5 if kind in ('ak47','shotgun') else 1)
        part([6.1,5,7.2],[7.1,7.2,8.8],5 if kind=='ak47' else 11)
        part([7.4,6,7.15],[8.7,7.2,8.85],11)
        part([13.8,8.5,7.7],[14.3,9.1,8.3],2)
        if kind in ('ak47','assault_rifle','mp5'):
            part([8,4.8,7.1],[9.1,7.1,8.9],1); part([8.4,4.3,7.15],[9.4,4.9,8.85],2)
        if kind=='sniper':
            part([6,10,7.25],[10.2,10.85,8.75],11); part([5.4,9.8,7.3],[6.5,11,8.7],2); part([9.7,9.8,7.3],[10.8,11,8.7],2)
            part([12.5,7.5,7.5],[15.8,8.6,8.5],2)
        elif kind=='shotgun':
            part([10.8,7.2,7.5],[15.4,7.8,8.5],2); part([10,6.9,7.05],[12.8,8,8.95],6)
        elif kind=='mp5':
            part([12.8,7.5,7.5],[14,8.7,8.5],11); part([5.3,9.4,7.6],[8.6,10.1,8.4],2)
        elif kind=='assault_rifle':
            part([5.5,9.4,7.4],[9.5,9.9,8.6],11); part([10,7.1,6.9],[12,8.5,9.1],12)
            part([6,10,7.35],[9.4,10.85,8.65],2); part([6.6,10.85,7.5],[8.8,11.1,8.5],11)
        elif kind=='ak47':
            part([5.7,9.4,7.2],[8.8,9.75,8.8],11); part([14.8,7.7,7.4],[15.6,8.6,8.6],11)
            part([6.3,9.8,7.35],[9.2,10.65,8.65],2); part([6.7,10.65,7.5],[8.8,10.9,8.5],11)
    return c

display={
 'gui':{'rotation':[20,-35,0],'translation':[0,0,0],'scale':[0.92,0.92,0.92]},
 'ground':{'translation':[0,2,0],'scale':[0.5,0.5,0.5]},
 'fixed':{'rotation':[0,0,0],'translation':[0,0,0],'scale':[0.8,0.8,0.8]},
 'thirdperson_righthand':{'rotation':[0,90,-35],'translation':[0,2,0],'scale':[0.72,0.72,0.72]},
 'thirdperson_lefthand':{'rotation':[0,-90,35],'translation':[0,2,0],'scale':[0.72,0.72,0.72]},
 'firstperson_righthand':{'rotation':[0,90,0],'translation':[1.13,3.2,1.13],'scale':[0.7,0.7,0.7]},
 'firstperson_lefthand':{'rotation':[0,-90,0],'translation':[1.13,3.2,1.13],'scale':[0.7,0.7,0.7]}}
for gun in ['ak47','mp5','shotgun','sniper','revolver','assault_rifle','minigun']:
    put_json(f'assets/brineland/models/item/{gun}.json', {'textures':{'material':'brineland:item/gun_materials','particle':'brineland:item/gun_materials'},'elements':body(gun),'display':display})

# Original zombie skin on the vanilla 64x64 humanoid texture layout. This intentionally
# changes every normal zombie seen by the client: vanilla cannot select by plugin tag.
skin=Image.new('RGBA',(64,64),(0,0,0,0)); d=ImageDraw.Draw(skin)
def rect(box,color): d.rectangle(box,fill=color)
# All base-layer face rectangles are opaque, overlays remain transparent.
# Head: top, bottom, left, front, right, back
for b in [(8,0,15,7),(16,0,23,7),(0,8,7,15),(8,8,15,15),(16,8,23,15),(24,8,31,15)]: rect(b,'#ba865c')
for b in [(8,0,15,1),(0,8,31,9)]: rect(b,'#30251e')
rect((8,8,15,9),'#3a2920'); rect((9,10,10,11),'#252526'); rect((13,10,14,11),'#252526')
rect((8,12,15,15),'#7c2826'); rect((10,12,13,12),'#d3a68a'); rect((8,13,15,13),'#a93a30'); rect((11,14,12,14),'#d6a586')
# Torso/arms: sand shirt, dark brown vest, copper neckerchief, gold belt.
for b in [(20,16,35,19),(16,20,39,31),(44,16,51,19),(40,20,55,31),(36,48,43,51),(32,52,47,63)]: rect(b,'#c7aa79')
rect((20,20,27,31),'#67402a'); rect((20,20,21,30),'#4a3023'); rect((26,20,27,30),'#4a3023')
rect((22,20,25,22),'#a33c30'); rect((23,23,24,25),'#c15d40'); rect((20,29,27,31),'#39291e'); rect((23,29,24,30),'#d1a34d')
for b in [(40,20,43,22),(48,20,51,22),(36,52,39,54),(44,52,47,54)]: rect(b,'#765035')
# Legs: blue-grey trousers and brown boots. right and left Minecraft skin UVs
for b in [(4,16,11,19),(0,20,15,31),(20,48,27,51),(16,52,31,63)]: rect(b,'#414d52')
for b in [(0,28,15,31),(16,60,31,63)]: rect(b,'#493225')
rect((4,20,4,27),'#596466'); rect((20,52,20,59),'#596466')
# Correct arm overlays, kept transparent otherwise; add cuffs.
for b in [(40,28,55,31),(36,60,51,63)]: rect(b,'#705039')
# Flat outer-head layer forms a hat-like crown/band (vanilla model: no wide brim).
for b in [(40,0,47,7),(32,8,63,9)]: rect(b,'#57331f')
rect((32,10,63,10),'#b88944')
# Stitching, vest buttons and a shoulder patch in the existing UV layout.
for x,y in [(21,23),(21,26),(26,23),(26,26),(40,23),(51,23)]: rect((x,y,x,y),'#d6b47a')
rect((24,24,24,24),'#e1be77'); rect((24,27,24,27),'#e1be77')
put_png('assets/minecraft/textures/entity/zombie/zombie.png',skin)
# A husk uses the same humanoid texture layout. Skeletons use a skull face.
put_png('assets/minecraft/textures/entity/zombie/husk.png',skin)
skull=skin.copy(); sd=ImageDraw.Draw(skull)
for b in [(8,0,15,7),(16,0,23,7),(0,8,7,15),(8,8,15,15),(16,8,23,15),(24,8,31,15)]: sd.rectangle(b,fill='#c4bd9d')
sd.rectangle((8,8,15,9),fill='#44352b')
sd.rectangle((9,10,10,11),fill='#241f1b'); sd.rectangle((13,10,14,11),fill='#241f1b')
sd.rectangle((8,12,15,15),fill='#6f2925'); sd.rectangle((9,12,14,12),fill='#baaa85')
sd.rectangle((10,13,13,13),fill='#d8cfab')
put_png('assets/minecraft/textures/entity/skeleton/skeleton.png',skull)
# Piglin textures use the game's piglin model UV; a brown bandana and clothing
# are drawn on top of a pink face. This changes ALL piglins for pack users.
pig=skin.copy(); pd=ImageDraw.Draw(pig)
for b in [(8,0,15,7),(16,0,23,7),(0,8,7,15),(8,8,15,15),(16,8,23,15),(24,8,31,15)]: pd.rectangle(b,fill='#c99082')
pd.rectangle((8,8,15,9),fill='#795343'); pd.rectangle((9,10,10,11),fill='#392c29');pd.rectangle((13,10,14,11),fill='#392c29')
pd.rectangle((8,12,15,15),fill='#7c2826');pd.rectangle((10,12,13,12),fill='#d7a395')
# Additional pink snout/ear regions used by the piglin head model.
pd.rectangle((31,1,46,6),fill='#bc8477');pd.rectangle((51,6,63,15),fill='#bb8275')
put_png('assets/minecraft/textures/entity/piglin/piglin.png',pig)
zpig=pig.copy(); zd=ImageDraw.Draw(zpig);zd.rectangle((9,10,10,11),fill='#587145');zd.rectangle((13,10,14,11),fill='#587145')
put_png('assets/minecraft/textures/entity/piglin/zombified_piglin.png',zpig)

out=io.BytesIO()
with zipfile.ZipFile(out,'w',zipfile.ZIP_DEFLATED,compresslevel=9) as z:
    for path,data in sorted(files.items()):
        info=zipfile.ZipInfo(path,(2026,1,1,0,0,0)); info.compress_type=zipfile.ZIP_DEFLATED; info.external_attr=0o644<<16; z.writestr(info,data)
archive.write_bytes(base64.encodebytes(out.getvalue()))
print(f'Wrote {archive}: {len(files)} files, {len(out.getvalue())} bytes')
