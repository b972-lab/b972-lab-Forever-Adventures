"""The road from Thornmere village to the king's abandoned castle."""
from math import cos, sin, hypot
from pathlib import Path
from random import Random
from PIL import Image, ImageDraw
from kingdom_assets import character_models

ID = 'forgotten_kingdom'
SIZE = (156, 70, 160)
COMPACT_LAYOUT = True
VOICE_PREFIX = 'kingdom2_'
VOICES = {'Sir Aldren': ('bm_george', .95), 'Mara': ('af_heart', .98),
          'Oren': ('am_michael', 1.02), 'King Edrin': ('bm_lewis', .95)}
MUSIC = {'chords': [(38, 45, 50, 57), (41, 45, 48, 55), (36, 43, 48, 55), (43, 50, 55, 59)],
         'seed': 835, 'bell': .14}
ROAD = ((9,55),(19,52),(27,56),(37,60),(46,66),(55,68),(63,76),(70,88),
        (78,96),(88,96),(96,91),(104,85),(112,84),(153,84))
STONE = ('stone_bricks','cracked_stone_bricks','andesite','mossy_stone_bricks')
VILLAGE = ((45,30,13,11,'dark_oak','survivor'),(76,31,13,12,'spruce','smith'),
           (33,42,11,9,'spruce','ruin'),(82,46,12,10,'dark_oak','chapel'),
           (52,47,10,8,'spruce','ruin'),(37,52,10,9,'spruce','mill'))

def grade(z):
    return 9 if z < 19 else 10 if z < 24 else 11 if z < 56 else min(14, 11 + (z-54)//4) if z < 88 else min(20, 14+(z-88)//4)

def foot(x,z):
    return x, grade(z)+1, z

def road(z):
    for (a,x),(b,y) in zip(ROAD, ROAD[1:]):
        if a <= z <= b: return x + (y-x)*(z-a)/(b-a)
    return ROAD[0 if z < ROAD[0][0] else -1][1]

def ellipse(x,z):
    return ((x-76)/69)**2 + ((z-78)/80)**2

def masonry(x,y,z):
    patch = sin(x*.26+z*.19+y*.12)*cos(y*.59+z*.11)
    if patch>.78 and y<27: return STONE[3]
    if patch<-.85: return STONE[2]
    if (x*131+y*19+z*67)%41==4: return STONE[1]
    return STONE[0]

def build(w):
    rng=Random(13444)
    for z in range(1,160):
        for x in range(3,153):
            edge = ellipse(x,z)
            if edge > 1.015 + .071*sin(z*.13) + .051*cos(x*.16+z*.08): continue
            distance=abs(x-road(z))
            village=28 <= z <= 62 and 31 <= x <= 99
            castle_terrace=106 <= z <= 154 and 55 <= x <= 116
            rough=sin(x*.16+z*.065)*1.7+cos(z*.21-x*.06)*1.5+sin(x*.43-z*.35)*.7
            bluff=max(0,(distance-21)*.23)*min(1.0,max(0.0,(edge-.45)*3))
            y=grade(z) if village or castle_terrace or distance<=4 else grade(z)+round(rough+bluff)
            dry_river = 49<=x<=127 and abs(z-(82 + 2*sin(x*.085))) < 3.1
            if dry_river: y=10 if distance>4 else 11
            patch=sin(x*.2+z*.18)*cos(z*.28-x*.1)
            # Moss and coarse dirt retain their authored states during random ticks.
            top = 'coarse_dirt' if patch<-.84 else 'moss_block'
            if dry_river: top='blue_stained_glass' if patch>.1 else 'light_blue_stained_glass' if patch<-.55 else 'dark_prismarine'
            elif distance <= 1.9 and 6<=z<=111:
                top='packed_mud' if patch>-.55 else 'coarse_dirt' if patch>-.8 else 'cobblestone'
            elif edge>.84 and not village and not castle_terrace and distance>8:
                top='andesite' if patch>.52 else 'mossy_cobblestone' if patch<-.62 else 'stone'
            depth = min(y, 3 + round(2*sin(z*.13)**2 + 3*edge))
            rock = 'tuff' if edge>.83 and patch<-.3 else 'andesite' if edge>.86 and patch>.26 else 'stone'
            w.column(x,max(0,y-depth),z,y-2,rock)
            w.block((x,y-1,z),'coarse_dirt' if not dry_river else 'prismarine')
            w.block((x,y,z),top)
            if not dry_river and (distance>5 or z<7) and not village and not castle_terrace and rng.random()<.12:
                w.block((x,y+1,z),rng.choice(('short_grass','fern','short_grass','azure_bluet','oxeye_daisy')))
            if distance>8 and 4<z<109 and not village and not dry_river and edge<.95 and rng.random()<.014:
                tree(w,x,y+1,z,rng)
    # Three layers of embankment and the bridge deck make the water crossing legible.
    for z in range(78,88):
        w.box((94,14,z),(98,14,z),'spruce_planks')
        w.block((94,15,z),'spruce_fence[north=true,south=true]')
        w.block((98,15,z),'spruce_fence[north=true,south=true]')
        for x in (94,98):
            if z in (79,85):
                w.column(x,11,z,14,'stripped_spruce_log')
                w.block((x,16,z),'lantern')
    barrier(w,96,86,15,'iron_bars[east=true,west=true]',2)
    for x in (92,100):
        w.column(x,14,86,18,'stripped_dark_oak_log')
    w.box((92,18,86),(100,18,86),'stripped_dark_oak_log[axis=x]')
    for x,z in ((53,14),(54,22),(58,27),(63,39),(69,48),(67,54),(74,62),(85,67),(94,75),(96,90),(91,99),(87,105)):
        lantern(w,x,grade(z)+1,z)
    for x,z,width,length,wood,style in VILLAGE:
        cottage(w,x,11,z,width,length,wood,style,rng)
    # Dark spokes and amber paddle ends make the mill a landmark from the wardstone path.
    for dy in range(-3,4):
        for dz in range(-3,4):
            radius=hypot(dy,dz)
            if 2.55 <= radius <= 3.25 or (dy==0 or dz==0) and radius<2.55:
                wood='dark_oak_planks' if dy==0 or dz==0 else 'stripped_spruce_log[axis=x]'
                w.block((47,16+dy,56+dz),wood)
    w.block((47,16,56),'stripped_dark_oak_log[axis=x]')
    # The well anchors the village square. The rope and wheel face the road.
    w.box((62,11,37),(80,11,48),'cobblestone')
    for x in range(62,81):
        for z in range(37,49):
            if rng.random()<.35: w.block((x,11,z),rng.choice(('andesite','mossy_cobblestone','stone_bricks')))
    w.box((69,12,39),(72,12,42),'cobblestone_wall')
    w.box((70,12,40),(71,12,41),'blue_stained_glass')
    w.column(69,13,40,15,'stripped_spruce_log')
    w.column(72,13,40,15,'stripped_spruce_log')
    w.box((68,16,39),(73,16,42),'dark_oak_slab[type=bottom]')
    w.block((70,15,40),'chain')
    w.block((70,14,40),'lantern[hanging=true]')
    for x,z,material in ((48,52,'tuff'),(74,43,'andesite'),(87,44,'calcite')):
        w.block((x,11,z),material)
        w.block((x,12,z),'forever_adventures:wardstone')
        for offset in (-1,1): w.block((x+offset,11,z),'mossy_stone_bricks')
    w.block((95,15,76),'forever_adventures:gate_winch')
    w.block((86,15,69),'chiseled_stone_bricks')
    w.block((86,16,69),'amethyst_block')
    w.block((87,21,121),'chiseled_stone_bricks')
    w.block((87,22,121),'amethyst_block')
    # Chapel path and orchard distinguish the east side. A ruined cart breaks the square.
    w.box((76,11,45),(85,11,46),'stone_bricks')
    for x,z in ((31,47),(61,31),(91,38),(85,56),(95,46),(45,65),(111,92)):
        tree(w,x,grade(z)+1,z,rng,wood='oak')
    w.box((63,12,46),(64,12,47),'dark_oak_slab[type=bottom]')
    for x in (62,65): w.block((x,12,46),'spruce_trapdoor[half=bottom,open=true,facing=south]')
    w.block((63,13,47),'hay_block')
    for x in range(61,65):
        w.column(x,12,56,14,'mossy_cobblestone')
    for x in range(71,76):
        w.column(x,12,56,14,'mossy_cobblestone')
    barrier(w,68,56,12,'spruce_planks',2)
    w.box((65,15,56),(70,15,56),'stripped_spruce_log[axis=x]')
    castle(w)

def lantern(w,x,y,z):
    w.column(x,y,z,y+1,'spruce_fence')
    w.block((x,y+2,z),'lantern')

def tree(w,x,y,z,rng,wood=None):
    wood=wood or ('oak' if rng.random()>.3 else 'spruce')
    if not (8<x<149 and 6<z<152): return
    trunk=f'{wood}_log'
    leaves=f'{wood}_leaves[persistent=true]'
    h=rng.randint(5,8)
    w.column(x,y,z,y+h,trunk)
    if wood=='spruce':
        for layer,radius in ((h-3,3),(h-1,2),(h+1,2),(h+2,1),(h+3,0)):
            for dx in range(-radius,radius+1):
                for dz in range(-radius,radius+1):
                    if abs(dx)+abs(dz)<=radius+1 and (dx or dz or layer>h):
                        w.block((x+dx,y+layer,z+dz),leaves)
        return
    sway=rng.choice((-1,1))
    w.box((min(x,x+sway*2),y+h-2,z),(max(x,x+sway*2),y+h-2,z),f'{trunk}[axis=x]')
    w.column(x+sway*2,y+h-1,z,y+h,trunk)
    w.box((x,y+h-2,z-2),(x,y+h-2,z),f'{trunk}[axis=z]')
    for cx,cy,cz,r in ((x-1,y+h,z-2,3),(x+sway*2,y+h+1,z+1,3),(x,y+h+3,z,2)):
        for dx in range(-r,r+1):
            for dz in range(-r,r+1):
                for dy in range(-1,3):
                    if (dx*dx+dz*dz+dy*dy*2.2)>r*r+.25 or rng.random()<.12: continue
                    if dx==0 and dz==0 and cy+dy<=y+h and (cx,cz) in ((x,z),(x+sway*2,z)): continue
                    w.block((cx+dx,cy+dy,cz+dz),leaves)

def cottage(w,x,y,z,width,length,wood,style,rng):
    ex,ez=x+width-1,z+length-1
    mid=x+width//2
    intact=style!='ruin'
    tile='deepslate_tile' if style in ('chapel','smith') else wood
    wall='packed_mud' if style in ('ruin','smith','mill') else 'white_terracotta'
    w.box((x,y,z),(ex,y,ez),'spruce_planks')
    w.box((x+1,y+1,z+1),(ex-1,y+4,ez-1),'air')
    for px in range(x,ex+1):
        for pz in range(z,ez+1):
            if px not in (x,ex) and pz not in (z,ez): continue
            if px==mid and pz==z: continue
            beam=(px-x)%4==0 if pz in (z,ez) else (pz-z)%4==0
            for py in range(1,6 if intact else rng.randint(2,6)):
                if py==1:
                    material=rng.choice(('cobblestone','mossy_cobblestone','andesite'))
                elif beam:
                    material=f'stripped_{wood}_log'
                elif py in (3,4) and (pz in (z,ez) and px in (x+2,ex-2) or px in (x,ex) and pz==z+3):
                    material='orange_stained_glass'
                else: material=wall
                w.block((px,y+py,pz),material)
    if intact:
        w.block((mid,y+3,z),'stripped_spruce_log[axis=x]')
        w.block((mid,y+4,z),'lantern[hanging=true]')
        for i in range((width+1)//2):
            for xx,facing in ((x+i,'east'),(ex-i,'west')):
                if xx==mid:
                    w.box((xx,y+6+i,z-1),(xx,y+6+i,ez+1),'dark_oak_slab[type=bottom]')
                else:
                    w.box((xx,y+6+i,z-1),(xx,y+6+i,ez+1),f'{tile}_stairs[facing={facing}]')
                    for end in (z,ez):
                        for py in range(y+5,y+6+i):
                            if py in (y+5,y+8):
                                material=f'stripped_{wood}_log[axis=x]'
                            elif py==y+5+i or i in (2,4):
                                material=f'stripped_{wood}_log'
                            elif style=='survivor' and i==3 and py>=y+7:
                                material='yellow_stained_glass'
                            else:
                                material=wall
                            w.block((xx,py,end),material)
        for end in (z,ez):
            w.column(mid,y+5,end,y+4+width//2,f'stripped_{wood}_log')
        if style=='survivor':
            w.box((mid-2,y+5,z-2),(mid+2,y+5,z-1),'dark_oak_slab[type=top]')
            for side in (-2,2):
                w.column(mid+side,y+1,z-1,y+4,'stripped_dark_oak_log')
                w.block((mid+side,y+4,z-2),'lantern[hanging=true]')
        if style=='chapel':
            for px in range(mid-2,mid+3):
                for pz in range(ez-3,ez+1):
                    if px not in (mid-2,mid+2) and pz not in (ez-3,ez): continue
                    w.column(px,y+9,pz,y+15,'stone_bricks')
                    if px==mid: w.column(px,y+11,pz,y+13,'blue_stained_glass')
            for rise,width in enumerate((2,2,1,1,0)):
                w.box((mid-width,y+16+rise,ez-1-width),(mid+width,y+16+rise,ez-1+width),'deepslate_tiles')
            w.block((mid,y+21,ez-1),'lightning_rod')
    else:
        for i in range(2):
            w.box((x+i,y+5+i,z+5),(x+i,y+5+i,ez+1),f'{wood}_stairs[facing=east]')
        w.box((ex-2,y+1,ez-3),(ex-1,y+1,ez-1),'mossy_cobblestone')
        w.block((x+1,y+1,z+1),'spruce_trapdoor[half=bottom,open=false,facing=east]')
    # Counter, benches, bedding and pantry shelving. All are ordinary non-inventory blocks.
    if intact:
        w.box((x+1,y+1,ez-1),(x+3,y+1,ez-1),'bookshelf')
        w.box((ex-3,y+1,ez-1),(ex-1,y+1,ez-1),'spruce_slab[type=top]')
        w.block((ex-1,y+2,ez-1),'lantern')
        w.block((x+1,y+1,z+2),'spruce_stairs[facing=east]')
        w.block((x+3,y+1,z+2),'oak_stairs[facing=west]')
        w.block((x+2,y+1,z+2),'dark_oak_fence')
        w.block((x+2,y+2,z+2),'spruce_pressure_plate')
        for px in range(mid-1,mid+2):
            for pz in range(z+3,ez-1):
                w.block((px,y+1,pz),'brown_carpet' if style=='smith' else 'red_carpet')
        if style in ('smith','survivor'):
            w.column(ex-2,y+5,ez-2,y+11,'cobbled_deepslate')
            w.block((ex-2,y+12,ez-2),'stone_brick_slab[type=bottom]')
    for px,pz in ((x-1,z+1),(ex+1,z+2)):
        w.block((px,y+1,pz),'coarse_dirt')
        w.block((px,y+2,pz),'poppy' if intact else 'short_grass')

def barrier(w,x,z,y,block,width):
    w.box((x-width,y,z),(x+width,y+2,z),block)

def gate(x,z,y,width=2):
    return {'from':(x-width,y,z),'to':(x+width,y+2,z),'block':'air'}

def castle(w):
    w.box((62,20,109),(106,20,154),'stone_bricks')
    w.box((80,19,107),(88,19,107),'stone_brick_stairs[facing=south]')
    w.box((80,20,108),(88,20,108),'stone_brick_stairs[facing=south]')
    for x in range(63,106):
        for z in range(111,154):
            if (x*31+z*19)%13<3 and 113<=z<=126:
                w.block((x,20,z),'cracked_stone_bricks')
    for x,z,r in ((66,112,5),(102,112,5),(65,149,5),(103,149,5),(76,110,4),(92,110,4)):
        tower(w,x,z,r,21,37 if z<120 else 41)
    for x in (62,106):
        for z in range(114,150):
            for y in range(21,33):
                if y==32 and z%4 in (1,2): continue
                w.block((x,y,z),masonry(x,y,z))
            w.block((x+(1 if x==62 else -1),30,z),'stone_brick_slab[type=top]')
    for x in range(66,103):
        for y in range(21,34):
            if 80<=x<=88 and (y<=25 or y<=27 and 82<=x<=86): continue
            w.block((x,y,110),masonry(x,y,110))
    for x in (80,88):
        w.column(x,21,109,25,'polished_andesite')
        w.block((x,25,108),'lantern[hanging=true]')
    for x,z in ((72,116),(96,118),(76,121),(91,122)):
        w.box((x,21,z),(x+1,22,z+1),'cobblestone')
        w.block((x,23,z),'mossy_cobblestone_wall')
    for x,z,q in ((64,118,13),(94,116,10)):
        w.box((x,20,z),(x+5,20,z+q),'polished_andesite')
        w.box((x,22,z+5),(x+4,22,z+q),'spruce_planks')
        for a in range(3):
            w.box((x,21+a,z+2+a),(x+4,21+a,z+2+a),'spruce_stairs[facing=south]')
        for zz in range(z+5,z+q+1):
            w.block((x,23,zz),'spruce_fence[north=true,south=true]')
        w.block((x+1,23,z+q-1),'lantern')
    # Imported original stone gate arch. Its geometry was modeled as a vanilla structure template.
    w.import_structure(Path(__file__).with_name('structures') / 'keep_arch.nbt', (78,21,124))
    barrier(w,84,124,21,'dark_oak_planks',2)
    # Great hall, side ambulatories, tall stained-glass bays and a stone rib vault.
    for x in (68,100):
        inner=x+(1 if x==68 else -1)
        for z in range(126,155):
            for y in range(21,43):
                bay=(z-127)%7
                if bay in (2,3,4) and (27<=y<=36 or y==37 and bay==3):
                    w.block((x,y,z), ('cyan_stained_glass','light_blue_stained_glass','purple_stained_glass')[(y+z)%3])
                else:
                    w.block((x,y,z),masonry(x,y,z))
            if (z-126)%7==0:
                w.column(inner,21,z,41,'polished_andesite')
                w.column(inner+(1 if x==68 else -1),21,z,27,'stone_bricks')
                w.block((inner+(2 if x==68 else -2),26,z),'soul_lantern[hanging=true]')
    for z in (126,133,140,147,154):
        for x in range(69,100):
            rise=min(x-69,99-x)
            y=41+rise//2
            w.block((x,y,z),'polished_andesite')
            w.block((x,y+1,z),'stone_brick_wall')
    for x in range(68,101):
        rise=min(x-68,100-x)
        for z in range(125,156):
            w.block((x,43+rise//2,z),'deepslate_tiles' if z%5 else 'polished_deepslate')
        for y in range(21,43+rise//2):
            if z==155 and 78 <= x <= 90 and 30 <= y <= 40 and hypot(x-84,y-35)<6:
                material = 'orange_stained_glass' if abs(x-84)>2 else 'yellow_stained_glass'
            else: material=masonry(x,y,155)
            w.block((x,y,155),material)
            if y>=28 or not (81<=x<=87 and y<=25):
                w.block((x,y,126),masonry(x,y,126))
    # Raised facade piers and rose tracery break the large field of masonry above the imported arch.
    for x in (70,76,92,98):
        w.column(x,21,125,42,'polished_andesite')
        w.column(x,30,124,42,'polished_andesite')
        w.block((x,43,125),'chiseled_stone_bricks')
    for x in range(78,91):
        for y in range(31,44):
            ring=hypot(x-84,y-37)
            if ring>6: continue
            if ring>5 or x==84 or y==37:
                material='polished_deepslate'
            else:
                material=('purple_stained_glass','magenta_stained_glass','orange_stained_glass')[(x+y)%3]
            w.block((x,y,126),material)
    w.box((72,29,125),(96,29,125),'chiseled_stone_bricks')
    for x in (67,101):
        for z in (133,140,147):
            w.column(x,21,z,40,'polished_andesite')
            w.block((x,41,z),'stone_brick_wall')
    for z in range(128,153):
        for x in range(70,99):
            if abs(x-84) in (5,6) or (z%5==0 and abs(x-84)<5):
                w.block((x,20,z),'polished_deepslate')
            elif abs(x-84)<3:
                w.block((x,20,z),'cut_red_sandstone')
    for x in (74,94):
        for z in (133,141,149):
            w.column(x,21,z,23,'chiseled_stone_bricks')
            w.block((x,24,z),'crying_obsidian')
            w.block((x,21,z+1),'stone_brick_stairs[facing=south]')
    w.box((78,21,150),(90,21,154),'polished_andesite')
    w.box((80,22,151),(88,22,154),'polished_andesite')
    w.box((82,23,152),(86,23,154),'red_wool')
    w.box((82,24,154),(86,28,154),'polished_blackstone_bricks')
    w.box((83,25,153),(85,25,153),'dark_oak_slab[type=bottom]')
    for x in (72,96):
        w.box((x,21,128),(x+1,21,130),'spruce_stairs[facing=south]')
        w.block((x,22,130),'lantern')

def tower(w,x,z,r,base,top):
    for dz in range(-r,r+1):
        for dx in range(-r,r+1):
            d=hypot(dx,dz)
            if d>r+.18: continue
            w.block((x+dx,30,z+dz),'spruce_planks')
            w.block((x+dx,top,z+dz),'polished_andesite')
            if d<r-1.25: continue
            for y in range(base,top):
                if dx==0 and dz<0 and y in range(base+6,base+10): continue
                w.block((x+dx,y,z+dz),masonry(x+dx,y,z+dz))
            if (dx+dz)%3: w.column(x+dx,top+1,z+dz,top+2,'stone_bricks')
    for layer in range(r+1):
        rad=r-layer
        for dx in range(-rad,rad+1):
            for dz in range(-rad,rad+1):
                if hypot(dx,dz)<=rad+.2: w.block((x+dx,top+2+layer,z+dz),'deepslate_tiles')
    w.block((x,top+r+3,z),'lightning_rod')

def enemy(kind,x,z,name,health,y=None,look=None):
    result={'type':kind,'at':(x,y or grade(z)+1,z),'health':health,'name':name}
    if look: result['look']=look
    return result

VILLAGE_COMBAT = ((56,10,33),(84,18,53))
COURTYARD_COMBAT = ((73,19,108),(103,29,124))

def soldier(role, position, name, health, area, patrol=(), posts=(), squad=None, **options):
    def point(p): return dict(zip('xyz',p))
    combat = dict(area=dict(zip(('from','to'),map(point,area))), **options)
    if patrol: combat['patrol'] = [point(p) for p in patrol]
    if posts: combat['posts'] = [point(p) for p in posts]
    if squad: combat['squad'] = dict(id=squad,range=18,haste=.25)
    return dict(type=role,at=position,name=name,health=health,combat=combat)

def attack(kind,cooldown,windup,reach,width,damage,warning):
    return dict(kind=kind,cooldown=cooldown,windup=windup,range=reach,width=width,damage=damage,warning=warning)

def royal_fight():
    introduction = {
        'speaker':'King Edrin',
        'text':'Please, stay back. When the crown flares, it can make me strike. Watch the floor. Move as soon as you see the warning.',
        'voice':'kingdom2_enter_the_throne_hall_outcome',
        'ticks':157,
    }
    return {
        'managed':True,'leash':17,'recovery':26,
        'intro':{
            'ticks':165,'pose':'seated','dialogue':introduction,
            'camera':{'audienceRadius':20,'letterbox':12,'fade':8,
                'frames':[
                    {'tick':0,'x':81.2,'y':23.1,'z':133.7,'yaw':-24,'pitch':0,'fov':72,'track':'boss'},
                    {'tick':72,'x':82.1,'y':23.3,'z':138.2,'yaw':-30,'pitch':0,'fov':56,'track':'boss','easing':'ease_out'},
                    {'tick':165,'x':87.1,'y':23.25,'z':139.1,'yaw':48,'pitch':0,'fov':58,'track':'boss','easing':'smooth'},
                ],
                'cues':[
                    {'tick':82,'kind':'pose','actor':'boss','pose':'stand'},
                    {'tick':110,'kind':'particle','at':{'x':84,'y':22,'z':142},'asset':'minecraft:witch','count':28},
                ]},
        },
        'phases':[
            {'healthAtMost':1,'attacks':[attack('slam',100,30,6,0,5,'Step back from the ground slam.'),
                                         attack('sweep',90,30,4.1,60,4,'Circle behind Edrin.'),
                                         attack('charge',110,40,11,1.4,5,'Step out of the charge lane.')]},
            {'healthAtMost':.52,'entrance':{'ticks':36,'pose':'cast'},
             'attacks':[attack('volley',100,40,12,0,4,'Find cover from the arrow volley.'),
                        attack('beam',90,30,10,1.2,5,'Leave the beam lane.'),
                        attack('blast',100,40,3.3,0,5,'Leave the marked circle.')]},
        ],
    }


def story(c):
    c.manifest('The Forgotten Kingdom',
        'Help a village trapped by a curse. Follow its survivors to the castle and bring their king home. Bring a sword, shield and food.',
        foot(55,9),'Sir Aldren','kingdom_aldren','wax_on','block.amethyst_block.chime',
        'King Edrin shut himself in the castle to save us. Now the curse is using him. Bring a sword and shield, then meet me at the lantern on the other side.',
        scaling={'easy':.60,'normal':1.0,'hard':1.35,'perExtraPlayer':.22})
    c.actor('aldren','Sir Aldren','kingdom_aldren',foot(51,15),
        greeting='Take a breath. We will get the village out of this.',
        lore='The king stayed behind when the rest of us fled. I should have gone back for him.')
    c.actor('mara','Mara','kingdom_mara',(51,12,37),
        greeting='If you are here to help, lower your sword. You are safe in my inn.',
        lore='The well was the last place we all met before the curse. Now nobody dares leave their house.')
    c.actor('oren','Oren','kingdom_oren',foot(90,71),
        greeting='Watch that step. The ground has washed out beneath the old bridge.',
        lore='I fixed the bridge wheel yesterday. The purple handle on the near bank still works.')
    c.actor('king','King Edrin','kingdom_edrin',(84,22,150),
        greeting='I owe the village an explanation. Will you come with me?', first_objective=10)
    g=c.goal
    g('Meet Sir Aldren','talk',foot(51,15),foot(55,9),
      'Follow the lampposts along the path. Right-click Sir Aldren to talk.',actor='aldren',
      outcome=('Sir Aldren','The curse has turned our guards against us. Follow the road down to the inn with the warm windows. Mara knows which villagers are still inside.'))
    g('Find Mara at the inn','talk',(51,12,37),foot(55,26),
      'Find the inn with gold windows and a timber porch. Right-click Mara inside.',actor='mara',
      outcome=('Mara','The old guards are surrounding the well. Clear them out so the families can reach the forest shelter. Keep your shield up when they get close.'))
    g('Clear the village square','combat',foot(67,43),foot(59,37),
      'Defeat the cursed guards around the square. Use the well and cart to break up the group.',
      enemies=[soldier('guard',(64,12,39),'Cursed guard',16,VILLAGE_COMBAT,patrol=((63,12,37),(65,12,43)),pursuit=18),
               soldier('heavy',(77,12,39),'Cursed heavy',20,VILLAGE_COMBAT,posts=((80,12,38),),detection=12,pursuit=19),
               soldier('assassin',(79,12,44),'Cursed ambusher',14,VILLAGE_COMBAT,posts=((79,12,46),),pursuit=22),
               soldier('guard',(66,12,48),'Cursed guard',16,VILLAGE_COMBAT,patrol=((62,12,48),(66,12,48)),pursuit=18)],
      outcome=('Mara','Good. There are three purple wardstones. Right-click each one to light it. Look by the mill, beside the well, and outside the chapel. The order does not matter.'))
    g('Light the village wardstones','attune',(74,12,43),foot(67,45),
      'Right-click the purple wardstone by the mill, the well and the chapel. Lit stones turn amber.',
      switches=[(48,12,52),(74,12,43),(87,12,44)], labels=['Mill wardstone','Well wardstone','Chapel wardstone'],
      open=[gate(68,56,12)],outcome=('Mara','All three are lit. The families can cross now. Follow the lanterns through the trees and find Oren at the bridge.'))
    g('Find Oren at the bridge','talk',foot(90,71),foot(73,59),
      'Follow the lantern path uphill. Right-click Oren on the near bank of the bridge.',actor='oren',
      outcome=('Oren','The king locked himself in to keep the curse away from us. I saw it take him by the throne. Turn the purple wheel here and the bridge gate will lift.'))
    g('Open the bridge gate','attune',(95,15,76),foot(93,73),
      'Right-click the wheel with the purple hub before the bridge. The gate rises when it locks into place.',
      switches=[(95,15,76)],labels=['Bridge winch'],open=[gate(96,86,15)],
      outcome=('Oren','There you go. Follow the path to the castle. The archers are inside the gate, so cross the yard from cover to cover.'))
    g('Clear the castle courtyard','combat',(84,21,119),foot(84,112),
      'Defeat the courtyard squad. Use the stone screens for cover. Look for the archer on the raised platform.',
      enemies=[soldier('archer',(81,21,118),'Cursed archer',16,COURTYARD_COMBAT,posts=((78,21,117),(80,21,122)),squad='castle_watch'),
               soldier('mage',(88,21,122),'Cursed mage',16,COURTYARD_COMBAT,posts=((87,21,120),),squad='castle_watch'),
               soldier('archer',(96,23,123),'Cursed archer',16,COURTYARD_COMBAT,posts=((96,23,121),(97,23,123)),squad='castle_watch'),
               soldier('commander',(90,21,119),'Cursed captain',20,COURTYARD_COMBAT,posts=((93,21,120),),squad='castle_watch')],
      open=[gate(84,124,21)],outcome=('Sir Aldren','The hall is open. Edrin is still in there. Break the crown’s hold on him, and we can bring him home.'))
    g('Enter the throne hall','reach',(84,21,130),(84,21,127),
      'Walk under the carved arch and approach the throne.')
    g('Break the crown’s hold','boss',(84,21,139),(84,21,130),
      'Dodge Edrin’s attacks, then strike while he recovers.',
      enemies=[enemy('duelist',84,142,'King Edrin · Cursed Crown',70,y=21,look='kingdom_cursed')],
      boss=royal_fight(),
      outcome=('King Edrin','It is gone. I can hear my own voice again. Come to the steps. Please tell me the village is safe.'))
    g('Speak to the king','talk',(84,22,150),(84,21,144),
      'Right-click King Edrin on the lower throne steps.',actor='king',
      cutscene={'audienceRadius':16,'frames':[
          {'tick':0,'x':85.5,'y':24.4,'z':146.2,'yaw':10,'pitch':11},
          {'tick':110,'x':90.0,'y':27.5,'z':145.4,'yaw':48,'pitch':15},
          {'tick':175,'x':88.5,'y':28.7,'z':146.1,'yaw':37,'pitch':5}]},
      decorate=[{'at':(x,24,z),'block':'ochre_froglight'} for x in (74,94) for z in (133,141,149)],
      outcome=('King Edrin','I thought keeping everyone out would keep them safe. You came back for me anyway. Let us go to Thornmere. I should be the one to open the doors this time.'))
    c.secret('memorial',(86,16,69),'The names in the stone','Oren',
             'Those are the names of the old watch. Mara put them there so we would remember the people we were trying to save.')
    c.secret('tribute',(87,22,121),'The jar by the stairs','Sir Aldren',
             'The king kept this little tribute from the village. It was a reminder of whom the castle was built to protect.')
    c.finish('The Dawn Seal','kingdom2_thornmere_at_dawn')

def actor_assets(folder):
    character_models(folder)

def artwork():
    im=Image.new('RGB',(128,108),'#162735')
    d=ImageDraw.Draw(im)
    for y in range(108):
        t=y/108
        d.line((0,y,127,y),fill=(int(25+t*152),int(43+t*68),int(63+t*25)))
    d.ellipse((73,14,104,45),fill='#f5ce89')
    d.polygon([(0,72),(20,33),(42,57),(59,33),(86,57),(102,39),(128,68),(128,108),(0,108)],fill='#475b62')
    d.polygon([(0,91),(21,63),(48,69),(69,62),(102,70),(128,57),(128,108),(0,108)],fill='#304648')
    for x,y,h in ((60,69,32),(76,68,44),(89,68,35),(102,70,29)):
        d.rectangle((x,y-h,x+9,y),fill='#202b37')
        d.polygon([(x-1,y-h),(x+4,y-h-11),(x+10,y-h)],fill='#19242e')
        d.rectangle((x+4,y-h+5,x+5,y-h+8),fill='#fcc775')
    d.rectangle((59,61,112,75),fill='#232d34')
    d.polygon([(0,96),(28,78),(66,87),(100,78),(127,84),(127,108),(0,108)],fill='#233938')
    d.polygon([(39,107),(52,97),(43,91),(69,87),(58,97),(65,107)],fill='#a19071')
    d.rectangle((0,0,127,107),outline='#283131')
    d.rectangle((2,2,125,105),outline='#d2a265')
    return im
