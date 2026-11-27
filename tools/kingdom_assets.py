"""Original pixel skins, articulated costume parts and the modeled stone arch."""
from pathlib import Path
from random import Random
from PIL import Image, ImageDraw
from actor_textures import make_skin
from assemble_chapters import write

CAST = {
    'kingdom_aldren': ('#cb9270','#72889a','#313d4b','#e1ba76','#bd914d','aldren'),
    'kingdom_mara': ('#b9805f','#586248','#553238','#ebbc86','#7d4d57','mara'),
    'kingdom_oren': ('#9a644f','#54656a','#394133','#d8ba7b','#815d36','oren'),
    'kingdom_edrin': ('#ce9c7e','#203b56','#352c41','#f7c35b','#84464c','king'),
    'kingdom_cursed': ('#6b6c89','#2f354b','#232132','#f4ac51','#6b3c79','cursed'),
}

def character_models(folder):
    actors = folder / 'textures/entity/actor'
    actors.mkdir(parents=True, exist_ok=True)
    for key,(skin,coat,base,trim,accent,role) in CAST.items():
        image=make_skin((skin,coat,base,trim),key)
        d=ImageDraw.Draw(image)
        d.rectangle((8,8,15,9),fill=base)
        d.line((8,10,9,10),fill=base)
        d.line((14,10,15,10),fill=base)
        d.rectangle((9,11,14,11),fill='#342a39')
        eyes='#e5f9fe' if role=='cursed' else '#fcf5e9'
        for x in (9,14):
            d.point((x,11),fill=eyes)
        d.line((11,12,12,12),fill=skin)
        d.line((10,14,13,14),fill='#79545c')
        if role in ('aldren','oren','king','cursed'):
            d.rectangle((8,15,15,15),fill=base)
            d.point((9,14),fill=base)
            d.point((14,14),fill=base)
        d.rectangle((20,27,27,29),fill=base)
        d.rectangle((23,27,24,29),fill=trim)
        for y in (20,23,25):
            d.point((25,y),fill=trim)
        if role=='mara':
            d.polygon(((20,22),(27,25),(27,31),(20,31)),fill=accent)
            d.line((20,21,27,24),fill=trim)
        if role=='oren':
            d.line((20,21,26,29),fill=accent,width=2)
        d.line((20,30,27,30),fill=accent)
        # Bottom-right atlas region provides trim on the cloak and sculpted armor.
        for y in range(32,48):
            for x in range(64):
                tone=(x+2*y)%11
                color=trim if tone==0 else coat if tone<5 else accent
                d.point((x,y),fill=color)
        d.rectangle((36,32,55,42),fill=trim)
        for x in (39,43,47,51):
            d.point((x,37),fill='#f4f2ce' if role!='cursed' else '#89efff')
        boxes=[part('body',0,32,-4,0,2,8,13,1),
               part('left_arm',20,32,-2,-2,-2,5,3,5),
               part('right_arm',20,32,-3,-2,-2,5,3,5)]
        if role in ('king','cursed'):
            boxes += [part('head',22,32,-5,-9,-5,10,2,10)]
            boxes += [part('head',36,32,x,-12,-5,2,3,2) for x in (-5,-1,3)]
            boxes += [part('head',36,32,x,-11,3,2,2,2) for x in (-5,3)]
        elif role=='aldren':
            boxes += [part('head',20,32,-5,-9,-4,10,2,8),
                      part('head',20,32,-5,-7,2,10,4,3)]
        elif role=='oren':
            boxes += [part('head',18,32,-5,-10,-5,10,2,10),part('head',18,32,-4,-12,-4,8,3,8)]
        else:
            boxes += [part('head',10,32,-4,-8,3,8,11,2),part('body',0,32,-4,5,-3,8,7,1)]
        image.save(actors/f'{key}.png')
        if role!='cursed':
            d.line((9,11,14,11),fill=base)
            image.save(actors/f'{key}_blink.png')
        write(folder/'actor_models'/f'{key}.json',{'boxes':boxes})

def part(joint,u,v,x,y,z,width,height,depth):
    return dict(joint=joint,u=u,v=v,x=x,y=y,z=z,width=width,height=height,depth=depth)

def stone_arch(path):
    from nbtlib import File, List, Compound, Int, String
    palette = ['stone_bricks','polished_andesite','cracked_stone_bricks','chiseled_stone_bricks',
               'ochre_froglight','deepslate_bricks']
    cells={}
    for x in range(13):
        for y in range(10):
            for z in range(2):
                if abs(x-6)<=2 and y<3 or abs(x-6)<=3 and 3<=y<5 or abs(x-6)<=2 and y==5: continue
                block=1 if abs(x-6) in (4,5) and y<6 else (2 if (x*17+y*19+z)%7<2 else 0)
                if y==6 and x in (4,6,8): block=3
                if y==6 and x in (3,9): block=4
                if y in (8,9): block=5 if (x+y)%3 else 1
                cells[x,y,z]=block
    root=File({
        'DataVersion':Int(3955),'size':List[Int]([13,10,2]),
        'palette':List[Compound]([Compound({'Name':String('minecraft:'+name)}) for name in palette]),
        'blocks':List[Compound]([Compound({'pos':List[Int](coords),'state':Int(index)}) for coords,index in sorted(cells.items())]),
        'entities':List[Compound]([]),
    },gzipped=True)
    path.parent.mkdir(parents=True,exist_ok=True)
    import gzip
    # Fixed timestamp makes the authored template reproducible.
    with path.open('wb') as target, gzip.GzipFile(fileobj=target, mode='wb', mtime=0, filename='') as output:
        root.write(output)

if __name__=='__main__':
    stone_arch(Path(__file__).resolve().parents[1]/'chapters/forgotten_kingdom/structures/keep_arch.nbt')
