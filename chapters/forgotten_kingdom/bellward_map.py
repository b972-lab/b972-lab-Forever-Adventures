"""Original Bellward watershed and buildings. Coordinates are absolute chapter-local blocks."""
from math import atan2, exp, sin, cos, hypot
from random import Random
from pathlib import Path
from architecture_library import Settlement, original_assets, shoreline, terrace

from author_chapter import point
from construction import Volume, gable, water_feature

SIZE = (432, 80, 432)
START = (356, 17, 369)
BASINS = []
SITES = []
LIBRARY = Path(__file__).with_name("structures") / "workshops"
ARRIVAL = (335,14,348)
ARENA_RUNES = [(253+dx,29,103+dz) for dx,dz in (
    (0,4),(4,0),(0,-4),(-4,0),(4,4),(4,-4),(-4,4),(-4,-4),
    (0,8),(8,0),(0,-8),(-8,0),(6,6),(6,-6),(-6,6),(-6,-6),
    (0,12),(12,0),(0,-12),(-12,0),(9,9),(9,-9),(-9,9),(-9,-9))]
ARENA_SPIRES = [(253+dx,y,103+dz) for dx,dz in ((-16,-4),(16,4),(-4,16),(4,-16))
                for y in range(30,34)]

ROUTE = [
    (356,369,16),(350,358,15),(338,350,13),(313,343,13),(285,347,13),
    (261,355,14),(233,357,15),(197,345,16),(167,328,17),(139,316,18),(111,305,18),
    (94,285,19),(90,265,20),(95,247,20),(107,227,21),(124,211,22),(148,201,22),
    (130,175,23),(113,156,24),(113,136,25),(132,122,26),(153,116,27),
    (170,106,29),(181,103,29),(217,103,29),(250,103,29),
]
PADS = [
    (310,337,34,30,13), (113,304,27,22,18), (89,245,20,22,20),
    (146,201,28,25,22), (148,137,21,12,26), (237,103,70,52,29),
]
# The quarry gallery and the two castle gates have independent shapes and access.
QUARRY_DOOR = ((124,19,298),(124,22,302))
CASTLE_GATE = ((181,30,99),(181,34,107))
KEEP_GATE = ((229,30,99),(229,34,107))
MILL_WHEELS = [(332,14,340),(334,14,354)]
QUARRY_WHEELS = [(105,19,305),(115,19,298),(119,19,308)]
BELL_STONES = [(138,23,196),(156,23,199),(147,23,214)]
OUTER_WINCH = (175,30,108)
KEEP_SEALS = [(209,30,91),(214,30,112)]
ARENA = (253,30,103)
ARENA_LIGHTS = [(253+dx, y, 103+dz) for dx,dz in [(14,0),(-14,0),(0,14),(0,-14)]
                for y in (31,35,40)]
QUAY_LIGHTS = [(337,17,342),(338,17,353)]
BELL_LIGHTS = [(145,28,198),(150,28,198),(145,28,206),(150,28,206)]


def box(a,b,block="air"):
    return {"from":a,"to":b,"block":block}


def smooth(distance, solid, edge):
    blend=max(0,min(1,(edge-distance)/(edge-solid)))
    return blend*blend*(3-2*blend)


def route_grid():
    profile={}
    for (x0,z0,y0),(x1,z1,y1) in zip(ROUTE,ROUTE[1:]):
        dx,dz=x1-x0,z1-z0
        denominator=dx*dx+dz*dz
        for x in range(min(x0,x1)-11,max(x0,x1)+12):
            for z in range(min(z0,z1)-11,max(z0,z1)+12):
                t=max(0,min(1,((x-x0)*dx+(z-z0)*dz)/denominator))
                distance=hypot(x-x0-t*dx,z-z0-t*dz)
                if distance<11 and ((x,z) not in profile or profile[x,z][0]>distance):
                    profile[x,z]=(distance,y0+(y1-y0)*t)
    return profile


def terrain(w):
    route=route_grid()
    heights={}
    grass=set()
    for x in range(3,429):
        for z in range(3,429):
            # An eroded watershed outline and enclosing ridge break up the void edge.
            eastness,northness=(x-218)/211,(z-215)/211
            angle=atan2(northness,eastness)
            outline=abs(eastness)**3.2+abs(northness)**3.2
            edge=1+.047*sin(angle*9)+.032*cos(angle*17)
            if outline>edge:
                continue
            # Four distinctive landforms and a cut quarry shelf.
            west=12*exp(-((x-60)/53)**2-((z-121)/112)**2)
            north=13*exp(-((x-250)/94)**2-((z-64)/54)**2)
            east=13*exp(-((x-383)/35)**2-((z-230)/103)**2)
            valley=-4*exp(-((x-263)/54)**2-((z-262)/98)**2)
            rim=(14+6*cos(angle*3)+3*sin(angle*7))*exp(-max(0,edge-outline)*5.2)
            height=14+west+north+east+valley+rim+2*sin(x*.038+z*.015)+1.55*cos(z*.060-x*.024) + .95*sin(.22*x+.08*z)*cos(.13*z)
            road=route.get((x,z))
            for px,pz,rx,rz,y in PADS:
                dist=max(abs(x-px)/rx,abs(z-pz)/rz)
                fade=smooth(dist,.81,1.23)
                height += (y-height)*fade
            if road:
                distance,y=road
                height += (y-height)*smooth(distance,3.1,11)
            if 228<=x<=306 and 269<=z<=320:
                fade=smooth(max(abs(x-267)/38,abs(z-294)/25),.86,1.16)
                height += (11-height)*fade
            y=round(height)
            heights[x,z]=y
            noise=.51+.25*sin(x*.127+z*.085)+.18*cos(z*.149-x*.11)+.05*sin((x+z)*1.3)
            if road and road[0]<3.25:
                ground="mud_bricks" if noise<.13 else "packed_mud" if noise<.62 else "coarse_dirt"
            elif y<13:
                ground="rooted_dirt" if noise<.22 else "moss_block"
            elif x<160 and z>284 and 17<y<27:
                ground="tuff" if noise<.33 else "grass_block"
            elif y>31:
                ground="stone" if noise<.52 else "andesite" if noise<.85 else "moss_block"
            else:
                ground="grass_block" if noise<.83 else "moss_block"
            if ground=="grass_block":
                grass.add((x,z))
            w.column(x,y-2,z,y-1,"stone" if y>=22 else "rooted_dirt")
            w.block((x,y,z),ground)
    return heights,route,grass


def water(w,heights):
    bands=[
        (265,277,279,280,1),(259,282,281,282,1),(253,290,283,284,2),
        (250,295,285,287,2),(245,297,288,290,2),(242,300,291,294,3),
        (238,299,295,297,3),(239,296,298,300,3),(243,299,301,303,2),
        (248,293,304,305,2),(253,289,306,307,2),(255,286,308,309,2),
        (257,283,310,311,1),(263,278,312,313,1)]
    shoreline(w,BASINS,heights,bands,10,"andesite")
    for x,z in ((264,278),(250,284),(237,295),(299,300),(281,314)):
        h=heights[x,z]
        w.block((x,h,z),"coarse_dirt")
        w.block((x,h+1,z),"short_grass")
    # Two decorative mill races and the abbey's protected spring.
    for cx,y,cz in ((341,12,335),(161,21,214)):
        pool=Volume((cx-2,y,cz-2),(cx+2,y,cz+2))
        neck=Volume((cx,y+1,cz),(cx,y+3,cz))
        water_feature(w,BASINS,[pool,neck],"polished_andesite",[
            (cx,y+3,cz),*(p for p in pool.points())
        ])


def frame_window(w,x,y,z,axis,glass="yellow_stained_glass",width=3,height=2):
    if axis=="x":
        w.box((x,y,z),(x+width-1,y+height-1,z),glass)
        w.box((x-1,y-1,z),(x+width,y-1,z),"polished_diorite")
    else:
        w.box((x,y,z),(x,y+height-1,z+width-1),glass)
        w.box((x,y-1,z-1),(x,y-1,z+width),"polished_diorite")


def village(w, settlement, assets):
    sites = (
        ("quay-inn","quay_inn",(300,13,316)),
        ("quay-smithy","quay_smithy",(276,13,327)),
        ("quay-store","quay_store",(323,13,312)),
        ("south-stall","moss_stall",(302,13,348)),
        ("east-stall","ochre_stall",(318,13,346)),
        ("west-stall","red_stall",(294,13,340)),
        ("stone-windmill","stone_mill",(336,13,342)),
    )
    for name,key,origin in sites:
        settlement.plant(name,LIBRARY/(key+".nbt"),assets[key][1],origin)
    # The always-visible mill flags bracket the arrival lane. The turn wheels are separate.
    for x,z in ((334,344),(334,352)):
        w.column(x,13,z,16,"stripped_dark_oak_log")
        w.block((x,17,z),"lantern")
        w.box((x,16,z),(x+1,16,z),"orange_wool")
    for p in QUAY_LIGHTS:
        x,y,z=p
        w.column(x,y-3,z,y-1,"tuff_bricks")
        w.block(p,"dark_prismarine")


def quarry(w):
    # Stepped excavation benches with an open machine yard and a walled mine.
    w.box((87,17,294),(139,18,322),"tuff")
    for x,top in ((89,24),(94,23),(99,21)):
        w.box((x-3,19,291),(x,top,302),"tuff_bricks")
        w.box((x-3,top,291),(x,top,302),"polished_tuff")
    for x in (103,109,127,133):
        w.column(x,19,310,23,"stripped_dark_oak_log")
        w.box((x-1,23,309),(x+1,23,311),"dark_oak_planks")
    w.box((102,23,309),(134,23,311),"dark_oak_log[axis=x]")
    for x in (109,127):
        w.column(x,19,310,22,"chain")
    for x in (108,117,132):
        w.box((x,18,297),(x,18,318),"polished_andesite")
    w.box((124,19,293),(138,24,293),"tuff_bricks")
    w.box((124,19,307),(138,24,307),"tuff_bricks")
    w.box((138,19,294),(138,25,306),"tuff_bricks")
    w.box((124,19,294),(124,24,306),"tuff_bricks")
    w.box((124,25,293),(139,25,307),"tuff_bricks")
    for zz in (295,300,305):
        w.column(137,19,zz,22,"stripped_dark_oak_log")
        w.block((135,23,zz),"lantern")
    w.box(*QUARRY_DOOR,"iron_bars")
    w.box((124,23,298),(124,26,302),"air")
    for z in (297,303):
        w.column(124,25,z,26,"tuff_bricks")
    w.box((123,27,297),(125,27,303),"tuff_bricks")
    w.box((125,18,295),(137,18,305),"spruce_planks")
    w.box((128,19,296),(135,19,296),"bookshelf")
    w.box((132,19,304),(136,19,305),"spruce_slab[type=top]")


def crofts(w, settlement, assets, heights):
    for name, origin in (("west-croft",(74,20,249)),("east-croft",(97,20,234))):
        settlement.plant(name,LIBRARY/"croft_house.nbt",assets["croft_house"][1],origin)
    terrace(w,heights,((69,263),(83,275)),20,"moss_block")
    terrace(w,heights,((104,258),(120,274)),20,"coarse_dirt")
    for a,b in ((70,81),(105,118)):
        for x in range(a,b+1,3):
            w.box((x,20,264),(x+1,20,272),"rooted_dirt")
            for z in range(264,273,3):
                w.block((x,21,z),"hay_block")
    w.box((69,21,263),(83,21,263),"oak_fence")
    w.box((69,21,275),(83,21,275),"oak_fence")
    for x in (69,83):
        w.box((x,21,264),(x,21,274),"oak_fence")


def abbey(w):
    # A vaulted apse, perpendicular transept, and an open lantern court.
    facades="polished_diorite"
    for x0,x1,z0,z1 in ((123,171,182,191),(125,170,220,224),(123,128,191,218),(168,172,191,218)):
        w.box((x0,20,z0),(x1,22,z1),"stone_bricks")
        w.box((x0,23,z0),(x1,29,z1),facades)
    w.box((129,22,192),(167,22,219),"smooth_sandstone")
    for x in (130,135,160,165):
        for z in (194,218):
            w.column(x,23,z,28,"stone_bricks")
            w.block((x,29,z),"chiseled_stone_bricks")
    w.box((123,23,199),(128,26,205),"air")
    w.box((148,23,220),(154,26,224),"air")
    w.box((133,22,183),(163,22,189),"polished_andesite")
    w.box((133,23,185),(163,26,189),"air")
    w.box((137,23,190),(159,26,191),"air")
    for x in (135,143,152,160):
        frame_window(w,x,25,182,"x","blue_stained_glass")
    for z in (192,207):
        for x in (123,172):
            frame_window(w,x,25,z,"z","cyan_stained_glass",width=3,height=3)
    for z in (182,215):
        gable(w,Volume((129,30,z),(165,30,z+9)),147,"dark_prismarine_stairs","dark_prismarine")
    for x in (123,168):
        w.box((x,30,191),(x+4,30,216),"waxed_weathered_cut_copper")
    # Bell pavilion leaves the lantern court open to daylight.
    for x in (142,152):
        for z in (194,210):
            w.column(x,23,z,36,"polished_diorite")
    w.box((140,36,192),(154,36,212),"deepslate_tiles")
    w.box((141,37,193),(153,37,211),"dark_prismarine")
    w.box((142,38,194),(152,38,210),"waxed_oxidized_copper")
    w.box((146,33,199),(148,35,203),"gold_block")
    w.box((145,32,198),(149,32,204),"waxed_cut_copper")
    w.box((137,22,195),(157,22,213),"polished_andesite")
    w.box((137,22,202),(157,22,205),"smooth_sandstone")
    for p in BELL_LIGHTS:
        w.block(p,"dark_prismarine")
    for x in (135,158):
        for z in (195,209):
            w.box((x,23,z),(x+2,23,z+1),"dark_oak_stairs[facing=east]")
            w.block((x,24,z),"moss_block")


def polygon(x,z,cx,cz,r,chamfer):
    dx,dz=abs(x-cx),abs(z-cz)
    return max(dx,dz)<=r and dx+dz <= 2*r-chamfer


def tower(w,cx,cz,y,r,top,wall,roof):
    for x in range(cx-r,cx+r+1):
        for z in range(cz-r,cz+r+1):
            if not polygon(x,z,cx,cz,r,r//2):
                continue
            w.block((x,y-1,z),"polished_andesite")
            if not polygon(x,z,cx,cz,r-2,r//2):
                w.column(x,y,z,top,wall)
                if (x+z)%3==0:
                    w.block((x,top+1,z),wall)
            if (x+z)%37==0:
                w.block((x,top-5,z),"blue_stained_glass")
            if polygon(x,z,cx,cz,r-1,r//2):
                w.block((x,top-1,z),"polished_andesite")
    for offset in range(r+1):
        n=r-offset
        for x in range(cx-n,cx+n+1):
            for z in range(cz-n,cz+n+1):
                if polygon(x,z,cx,cz,n,n//2) and not polygon(x,z,cx,cz,n-1,n//2):
                    w.block((x,top+offset+1,z),roof)
    w.column(cx,top+1,cz,top+r+3,"lightning_rod")


def castle(w, settlement, assets):
    # Long curtain bends around the rock, with a ceremonial western barbican.
    for x in range(180,298):
        for z in range(56,151):
            a=polygon(x,z,238,103,58,32) and 57<=z<=149
            b=polygon(x,z,238,103,55,32) and 60<=z<=146
            if a:
                w.column(x,28,z,29,"polished_andesite")
                if not b:
                    w.column(x,30,z,42,"stone_bricks" if (x+z)%7 else "mossy_stone_bricks")
                    w.block((x,40,z),"polished_diorite")
                    if (x+z)%3!=0:
                        w.block((x,43,z),"tuff_bricks")
    for x,z in ((188,84),(188,124),(216,60),(264,60),(287,85),(287,126),(261,146),(217,146)):
        tower(w,x,z,30,7,48,"tuff_bricks","waxed_weathered_copper")
    w.box((177,30,99),(184,39,107),"air")
    w.box((180,29,98),(184,29,108),"polished_andesite")
    w.box(*CASTLE_GATE,"iron_bars")
    w.box((179,40,97),(185,47,109),"tuff_bricks")
    for z in (95,111):
        w.box((175,28,z-2),(186,41,z+2),"tuff_bricks")
        w.box((174,42,z-3),(187,43,z+3),"polished_tuff")
    # Muster yard and open colonnades, with shelter at the edge of combat.
    for x in range(190,226):
        for z in range(88,119):
            if x%4==0 or z%4==0:
                w.block((x,29,z),"deepslate_tiles")
    for z in (86,120):
        w.box((193,34,z-2),(222,34,z+2),"waxed_exposed_copper")
        for x in range(193,224,5):
            w.column(x,30,z,33,"polished_diorite")
    for x,z in ((196, 92),(204, 111),(220, 94),(215, 114)):
        w.box((x-1,29,z-2),(x+1,29,z+2),"tuff_bricks")
        w.box((x-1,30,z),(x+1,30,z),"stone_brick_wall")
    settlement.plant("castle-guardhouse",LIBRARY/"guardhouse.nbt",assets["guardhouse"][1],(192,29,124))
    for z in (92,114):
        w.box((184,29,z),(189,29,z+3),"tuff_bricks")
        for x in (186,189):
            w.column(x,30,z,33,"polished_diorite")
            w.block((x,34,z),"lantern")
    lantern_keep(w)


def lantern_keep(w):
    """Octagonal two-height nave and pierced lantern crown."""
    cx,cz=253,103
    for x in range(229,278):
        for z in range(79,128):
            if not polygon(x,z,cx,cz,24,13):
                continue
            r=hypot(x-cx,z-cz)
            floor="calcite" if abs(r-16)<.65 or abs(r-7)<.50 else "polished_deepslate" if r>5 else "polished_diorite"
            w.block((x,29,z),floor)
            if not polygon(x,z,cx,cz,22,13):
                w.column(x,30,z,48,"tuff_bricks")
                if (x+z)%9 in (0,1,2):
                    w.column(x,34,z,42,"cyan_stained_glass")
                w.block((x,43,z),"polished_diorite")
                w.block((x,47,z),"polished_tuff")
    for step in range(11):
        radius=25-step
        y=49+step
        for x in range(cx-radius,cx+radius+1):
            for z in range(cz-radius,cz+radius+1):
                if polygon(x,z,cx,cz,radius,max(6,radius//2)) and not polygon(x,z,cx,cz,radius-2,max(6,radius//2)):
                    rib=abs(x-cx)<=1 or abs(z-cz)<=1 or abs(abs(x-cx)-abs(z-cz))<2
                    w.block((x,y,z),"polished_diorite" if rib else "waxed_oxidized_copper")
    for x in range(cx-14,cx+15):
        for z in range(cz-14,cz+15):
            if polygon(x,z,cx,cz,14,7):
                w.block((x,60,z),"cyan_stained_glass")
    for dx,dz in ((15,9),(15,-9),(-15,9),(-15,-9),(9,15),(-9,15),(9,-15),(-9,-15)):
        for xx in range(cx+dx-1,cx+dx+2):
            for zz in range(cz+dz-1,cz+dz+2):
                w.column(xx,30,zz,48,"polished_diorite")
                if (xx+zz)%2==0:
                    w.block((xx,33,zz),"tuff_bricks")
    w.box((229,30,99),(230,39,107),"air")
    w.box(*KEEP_GATE,"iron_bars")
    for x,y,z in ARENA_LIGHTS:
        w.column(x,30,z,43,"polished_diorite")
    for p in ARENA_LIGHTS:
        w.block(p,"sea_lantern")
    for x,z in ((274,100),(274,106),(268,90),(268,116)):
        w.box((x-1,30,z-1),(x+1,30,z+1),"polished_tuff")
        w.block((x,31,z),"ochre_froglight")

    for spire in ARENA_SPIRES:
        w.block(spire,"air")


def landscape(w,heights,roads):
    rng=Random(88401)
    for x in range(8,426,8):
        for z in range(8,426,8):
            xx,zz=x+rng.randint(-3,3),z+rng.randint(-3,3)
            if (xx,zz) not in heights or (xx,zz) in roads or any(abs(xx-cx)<rx+7 and abs(zz-cz)<rz+7 for cx,cz,rx,rz,_ in PADS):
                continue
            if 222<=xx<=309 and 266<=zz<=326 or 138<=xx<=170 and 119<=zz<=155:
                continue
            h=heights[xx,zz]
            density=.47+.30*sin(xx*.046+zz*.018)+.21*cos(zz*.057-xx*.031)
            dense=max(.10,min(.86,density))
            if h<29 and rng.random()<dense:
                crown=rng.choice((4,5,7,9))
                w.tree(xx,h+1,zz,crown,"spruce" if xx<110 or h>=23 else "oak")
                if (xx+2,zz+2) not in roads and (xx+2,zz+2) in heights:
                    w.block((xx+2,heights[xx+2,zz+2]+1,zz+2),"fern" if dense>.43 else "azure_bluet")
    # Lanterns follow the main route near decision points. Shelters are visible from the road.
    for index,(x,z,y) in enumerate(ROUTE[:22]):
        if index in (10,15,16,20):continue
        x+=4 if index%2==0 else -4
        h=heights[x,z]
        if any(px-3<=x<=px+3 and pz-3<=z<=pz+3 for px,_,pz in [*MILL_WHEELS,*QUARRY_WHEELS,*BELL_STONES]):
            continue
        if (274<=x<=351 and 315<=z<=353) or (88<=x<=139 and 290<=z<=325):
            continue
        w.column(x,h+1,z,h+3,"stripped_dark_oak_log")
        w.block((x,h+4,z),"lantern")
    # Orchard distinct from the natural forest.
    for x in (140,148,156,164):
        for z in (126,135,144):
            if (x,z) not in roads:
                w.tree(x,heights[x,z]+1,z,4,"oak")


def controls(w):
    for p in [*MILL_WHEELS,OUTER_WINCH]:
        w.pedestal(p,"waxed_copper_block","forever_adventures:gate_winch")
    for p, color in zip(QUARRY_WHEELS, ("slate", "copper", "chalk"), strict=True):
        base={"slate":"polished_deepslate", "copper":"waxed_copper_block", "chalk":"calcite"}[color]
        w.pedestal(p,base,"lever[face=floor,facing=east,powered=false]")
    for p in [*BELL_STONES,*KEEP_SEALS]:
        w.pedestal(p,"chiseled_tuff","forever_adventures:wardstone")


def stabilize_covered_ground(w, heights, grass, feature_start):
    """Keep buried soil from turning into an unowned state during random ticks."""
    exposed_then_covered=set()
    for placement in w.boxes[feature_start:]:
        a,b=placement["from"],placement["to"]
        block=placement["block"]
        for x in range(a["x"],b["x"]+1):
            for z in range(a["z"],b["z"]+1):
                column=(x,z)
                if column not in grass:
                    continue
                y=heights[column]
                if a["y"]<=y<=b["y"]:
                    # A later feature owns this cell. Leave its material alone.
                    grass.discard(column)
                    exposed_then_covered.discard(column)
                elif a["y"]<=y+1<=b["y"]:
                    if block=="minecraft:air":
                        exposed_then_covered.discard(column)
                    else:
                        exposed_then_covered.add(column)
    for x,z in sorted(exposed_then_covered):
        w.block((x,heights[x,z],z),"moss_block")


def build(w):
    BASINS.clear()
    heights,roads,grass=terrain(w)
    feature_start=len(w.boxes)
    landscape(w,heights,roads)
    assets=original_assets()
    settlement=Settlement(w,heights)
    village(w,settlement,assets)
    quarry(w)
    crofts(w,settlement,assets,heights)
    abbey(w)
    castle(w,settlement,assets)
    SITES[:]=settlement.validation()
    water(w,heights)
    # Supported external landings and clearance at all intended entries.
    for x,z,y in ((356,369,16),(348,359,15),(313,343,13),(110,305,18),(76,245,20),
                  (108,226,21),(149,213,22),(130,177,23),(146,124,26),(172,105,29)):
        w.box((x-2,y-1,z-2),(x+2,y,z+2),"packed_mud")
        w.box((x-2,y+1,z-2),(x+2,y+3,z+2),"air")
    ax,ay,az=ARRIVAL
    terrace(w,heights,((ax-1,az-3),(ax+1,az+3)),ay-1,"packed_mud")
    w.box((ax-1,ay,az-2),(ax+1,ay+2,az+2),"air")
    controls(w)
    stabilize_covered_ground(w,heights,grass,feature_start)


def architecture():
    return [*SITES,
        {"id":"western-keep-door", "approaches":[Volume((174,30,103),(177,30,103)).definition()]},
        {"id":"quarry-entry-lintel","supports":[Volume((124,27,297),(124,27,297)).definition(),
                  Volume((124,27,303),(124,27,303)).definition()]},
        {"id":"supported-crofts","supports":[Volume((69,21,263),(83,21,263)).definition(),
                  Volume((69,21,275),(83,21,275)).definition()]}]
