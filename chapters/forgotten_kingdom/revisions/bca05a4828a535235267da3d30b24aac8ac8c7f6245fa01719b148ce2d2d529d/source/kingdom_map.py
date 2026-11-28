"""Original block plans for the flooded valley, riverside village and Crownkeep."""
from dataclasses import dataclass
from math import hypot, sin
from pathlib import Path
from random import Random

from author_chapter import Layout
from map_composer import Composer, Entrance, Terrain, noise
from structure_import import DIRECTIONS, rotate_offset, write_java_structure
from construction import Occupancy, Volume, gable, translated, water_feature
from validate_chapters import World

CORE = (152, 64, 156)
SIZE = (416, 64, 416)
SHIFT = (115, 0, 112)
BASINS = []
START = (96, 12, 145)
SITES = {
    "inn": ((58, 10, 120), "east", (13, 10), "spruce", "dark_prismarine"),
    "kitchen": ((81, 10, 119), "west", (9, 8), "dark_oak", "brick"),
    "weaver": ((77, 10, 108), "south", (11, 8), "spruce", "dark_oak"),
    "boathouse": ((42, 10, 101), "east", (11, 9), "dark_oak", "dark_prismarine"),
    "pump": ((46, 11, 76), "south", (11, 10), "spruce", "brick"),
    "watch": ((72, 13, 65), "west", (9, 8), "dark_oak", "spruce"),
    "steward": ((126, 15, 32), "west", (10, 9), "dark_oak", "dark_prismarine"),
}
ROUTES = [
    [(96, 11, 145), (89, 9, 140), (80, 8, 135), (72, 8, 133), (68, 9, 126), (67, 9, 115),
     (60, 9, 111), (57, 9, 104), (49, 9, 99), (49, 9, 94)],
    [(49, 9, 79), (52, 10, 74), (54, 10, 67), (60, 11, 63), (66, 12, 65), (69, 12, 71),
     (75, 12, 73), (82, 13, 72), (85, 13, 65), (92, 13, 61), (99, 14, 56), (104, 14, 50), (104, 14, 44)],
]


def river(x):
    return 86 + round(3 * sin(x / 15) + 2 * sin(x / 7))


def river_reaches():
    return [Volume((x,6,river(x+5)-4),(min(x+11,141),6,river(x+5)+4)) for x in range(12,142,12)]


def segment(x, z, left, right):
    ax, ay, az = left
    bx, by, bz = right
    ratio = max(0, min(1, ((x-ax)*(bx-ax)+(z-az)*(bz-az))/((bx-ax)**2+(bz-az)**2)))
    return hypot(x-ax-ratio*(bx-ax), z-az-ratio*(bz-az)), ay+ratio*(by-ay)


ROAD_SEGMENTS = [(left, right) for route in ROUTES for left, right in zip(route, route[1:])]
PADS = [(37, 46, 94, 113, 8), (40, 55, 69, 78, 9), (52, 90, 103, 127, 8),
        (62, 83, 59, 73, 11), (82, 137, 12, 52, 13)]


def plots():
    for feet,facing,(width,depth),_,_ in SITES.values():
        turn=DIRECTIONS.index(facing)*90
        corners=[rotate_offset((x-width//2,0,z),turn)
                 for x in (0,width-1) for z in (0,depth-1)]
        x,y,z=feet
        yield (x+min(a for a,_,_ in corners), x+max(a for a,_,_ in corners),
               z+min(b for _,_,b in corners), z+max(b for _,_,b in corners),y-2)


PLOTS=list(plots())


@dataclass(frozen=True)
class Valley(Terrain):
    def sample(self, x, z, center, radius):
        # Slope rises toward Crownkeep. The valley floor has two side ridges and a river incision.
        oval = ((x-center[0])/radius[0])**2 + ((z-center[1])/radius[1])**2
        if oval > 1.07 + noise(52,x/10,z/10)*.11 and not (32 < x < 119 and z > 129):
            return None
        broad = noise(74, x/17,z/17)*3.9 + noise(101,x/6,z/6)*1.45
        bank = abs(z-river(x))
        rise = max(0,(90-z)/19)
        outer = max(0,abs(x-76)-33)*.16
        value = 8 + rise + broad + outer
        if bank <= 5:
            return 3 + int(noise(11,x/6,z/7) > .28)
        if bank <= 9:
            value = max(8, min(value + 1, 8 + (bank-5)*.95))
        # Softly blend manually leveled village sites and the ridge under the keep.
        for x0,x1,z0,z1,grade in PADS:
            delta = hypot(max(x0-x,0,x-x1),max(z0-z,0,z-z1))
            if delta < 8 and bank > 5:
                weight = max(0,1-delta/8)
                value = value*(1-weight)+grade*weight
        distance, grade = min(segment(x,z,a,b) for a,b in ROAD_SEGMENTS)
        if distance < 6 and (bank > 5 or distance <= 1.6):
            weight = min(1,(6-distance)/4.2)
            value = value*(1-weight)+grade*weight
        for x0,x1,z0,z1,grade in PLOTS:
            delta=hypot(max(x0-x,0,x-x1),max(z0-z,0,z-z1))
            if delta<2:
                value=value*(delta/2)+grade*(1-delta/2)
        return max(3,min(18,round(value)))


def turn(state, facing, half="bottom"):
    return f"{state}[facing={facing},half={half}]"


def bars(x0,x1,y0,y1,z):
    return [{"from":(x0,y0,z),"to":(x1,y1,z),"block":"air"}]


def house(key, width, depth, wood, roof):
    """A floor plan with one room, furniture, leaded windows, and a timber roof."""
    w=Layout()
    center=width//2
    plank=f"{wood}_planks"
    beam=f"stripped_{wood}_log"
    w.box((0,0,0),(width-1,0,depth-1), "stone_bricks")
    w.box((1,0,1),(width-2,0,depth-2), plank)
    if key in {"inn","watch","steward"}:
        # The beams under the upper gallery read from both the doorway and the road.
        for x in (2,width-3):
            w.box((x,3,1),(x,3,depth-2),beam+"[axis=z]")
            w.box((x,4,2),(x,4,depth-3),plank)
    if key in {"kitchen","pump"}:
        for x in range(2,width-2):
            w.block((x,0,1),"polished_andesite" if x%2 else "stone_bricks")
    for z in range(depth):
        for x in range(width):
            front=z==0
            if x not in (0,width-1) and z not in (0,depth-1):
                continue
            for y in range(1,5):
                end=x in (0,width-1)
                jamb=z in (0,depth-1) and x in (center-2,center+2)
                pillar=end and (z in (0,depth-1) or z==depth//2) or jamb
                if front and x in (center,center+1) and y<=3:
                    continue
                if y<=1 and not pillar:
                    material="mossy_stone_bricks" if (x+z)%5==0 else "stone_bricks"
                elif pillar or y==4:
                    material=beam + ("[axis=x]" if y==4 and z in (0,depth-1) and not end else "")
                elif y in (2,3) and (z in (2,depth-3) and end or x in (2,width-3) and not end):
                    material="orange_stained_glass" if key=="inn" else "white_stained_glass"
                else:
                    material="mud_bricks" if (x+z+y)%5==0 else "packed_mud"
                w.block((x,y,z),material)
    # Gable cross section. Stairs read as a thick clay, shingle or slate roof.
    stair={"brick":"brick_stairs","dark_prismarine":"dark_prismarine_stairs",
           "spruce":"spruce_stairs","dark_oak":"dark_oak_stairs"}[roof]
    block={"brick":"bricks","dark_prismarine":"dark_prismarine",
           "spruce":"spruce_planks","dark_oak":"dark_oak_planks"}[roof]
    roof_height = 5 if key not in {"watch","steward"} else 6
    if roof_height == 6:
        w.box((0,5,0),(0,5,depth-1),beam)
        w.box((width-1,5,0),(width-1,5,depth-1),beam)
        for z in (0,depth-1):
            w.box((0,5,z),(width-1,5,z),beam+"[axis=x]")
    gable(w,Volume((0,roof_height,0),(width-1,roof_height,depth-1)),center,stair,block)
    if key=="inn":
        w.box((center-2,5,0),(center+2,5,0),beam+"[axis=x]")
        w.box((center-1,6,0),(center+1,7,0),"orange_stained_glass")
        w.box((center-2,8,0),(center+2,8,0),"spruce_planks")
    if key=="boathouse":
        for x in (center-2,center+2):
            w.column(x,1,0,3,"stripped_dark_oak_log")
        w.box((center-2,4,0),(center+2,4,0),"waxed_oxidized_cut_copper")
    for z in (1,depth-2):
        for x in range(1,width-1):
            w.block((x,4,z),beam+"[axis=x]")
    w.column(1,1,depth-2,7,"bricks")
    w.block((1,8,depth-2),"brick_slab")
    for p in ((2,3,2),(width-3,3,depth-3)):
        w.block(p,"lantern[hanging=true]")
        w.block((p[0],4,p[2]),plank)
    for x in (center-1,center+2):
        w.block((x,3,0),"ochre_froglight")
    w.box((2,1,depth-2),(width-3,1,depth-2),turn(f"{wood}_stairs","south"))
    w.box((width-2,1,3),(width-2,1,depth-3),f"{wood}_slab[type=top]")
    w.block((width-2,2,depth-3),"light_blue_stained_glass")
    if key == "inn":
        for z in (3,6):
            w.box((2,1,z),(2,1,z+1),"stripped_oak_log")
            w.box((2,2,z),(3,2,z+1),"oak_trapdoor[half=top]")
            w.block((4,1,z),turn("oak_stairs","west"))
        w.box((3,1,depth-3),(width-4,1,depth-3),"red_carpet")
    elif key in {"boathouse","pump"}:
        for z in (3,5,7):
            w.block((width-2,2,z),"copper_block")
            w.block((width-3,1,z),"waxed_oxidized_cut_copper")
        w.box((2,1,depth-3),(5,1,depth-3),"smooth_stone")
        w.block((5,2,depth-3),"ochre_froglight")
    else:
        w.box((2,1,3),(2,1,5),"bookshelf")
        w.box((3,1,4),(5,1,4),"brown_carpet")
    return w


def export(layout, path):
    states={}
    for b in layout.boxes:
        a,z=b["from"],b["to"]
        for x in range(a["x"],z["x"]+1):
            for y in range(a["y"],z["y"]+1):
                for zz in range(a["z"],z["z"]+1):
                    states[x,y,zz]=b["block"]
    write_java_structure(path, states)


def ground(composer,x,z):
    return next((y for y in range(45,1,-1) if composer.world.stand(x,y,z)),None)


def paving(composer, points, rng):
    w=Layout()
    for i,(x,y,z) in enumerate(points):
        for dx,dz in ((0,0),(1,0),(-1,0),(0,1),(0,-1)):
            if dx==dz==0 or rng.random()>.14:
                nearby=next((j for j in (y,y-1,y+1) if composer.world.stand(x+dx,j,z+dz)),None)
                if nearby is not None:
                    material=rng.choice(("coarse_dirt","packed_mud","rooted_dirt","packed_mud"))
                    w.block((x+dx,nearby-1,z+dz),material)
    composer.commit(w)


def lamppost(w,x,y,z,material="spruce_fence"):
    w.column(x,y,z,y+2,material)
    w.block((x,y+3,z),"lantern")


def riverside_detail(w, composer):
    # The failed ferry is visible off the bridge and from its reveal shot.
    for z in range(81,91):
        center = 40 + (z-81)//4
        span = 1 if z in (81,90) else 2
        w.box((center-span,7,z),(center+span,7,z),"dark_oak_planks")
        if z not in (83,89):
            for x, facing in ((center-span,"east"),(center+span,"west")):
                w.block((x,8,z),turn("dark_oak_stairs",facing))
    w.column(41,8,86,14,"spruce_log")
    w.box((40,13,86),(43,13,86),"spruce_log[axis=x]")
    w.box((41,12,86),(43,12,86),"white_wool")
    w.block((42,11,86),"white_wool")
    w.block((41,15,86),"lantern")
    # Stone water race and a copper sluice beside the pump house.
    race=Volume((43,8,77),(43,8,82))
    water_feature(w,BASINS,[race],"mossy_stone_bricks",[(43,8,77)])
    w.column(42,9,79,12,"stripped_spruce_log")
    w.column(44,9,79,12,"stripped_spruce_log")
    w.box((42,12,79),(44,12,79),"waxed_oxidized_cut_copper")
    for x,z in ((55,62),(56,59),(60,58),(65,59),(68,58),(72,58)):
        y=ground(composer,x,z)
        if y is not None:
            w.tree(x,y,z,4,"oak")
    # A broken roadside colonnade introduces the masonry seen again at Crownkeep.
    for x,z,remaining in ((103,145,5),(102,141,3),(99,136,2),(105,138,2)):
        y=ground(composer,x,z)
        if y is not None:
            w.column(x,y,z,y+remaining,"mossy_stone_bricks")
            w.block((x,y+remaining+1,z),"stone_brick_slab")


def fortress(w):
    # Irregular curtain wall with towers. The entrance reads as two layers rather than a single box.
    rng=Random(749)
    for x in range(83,138):
        for z in range(13,52):
            inset=max(0,18-z,z-46)
            if not 83+inset<=x<=137-inset:
                continue
            edge=x in (83+inset,84+inset,136-inset,137-inset) or z in (13,14,50,51)
            for y in range(14,22):
                gate=100<=x<=108 and z>=50 and y<=18
                if edge and not gate:
                    w.block((x,y,z),rng.choice(("stone_bricks","stone_bricks","andesite","cracked_stone_bricks","tuff_bricks")))
            if edge:
                if (x+z)%4<=1 and not (101<x<108 and z>=50):
                    w.column(x,22,z,23,"polished_tuff")
    for x0,z0 in ((86,47),(133,47),(87,16),(133,17),(96,51),(111,51)):
        for x in range(x0-4,x0+5):
            for z in range(z0-4,z0+5):
                d=hypot(x-x0,z-z0)
                if 3.08 <= d <= 4.65:
                    for y in range(14,27):
                        if y in (19,20) and (x==x0 or z==z0):
                            continue
                        w.block((x,y,z),rng.choice(("tuff_bricks","stone_bricks","cracked_stone_bricks")))
                    if (x+z)%3!=0:
                        w.column(x,27,z,28,"polished_tuff")
                if d <= 4.5:
                    w.block((x,25,z),"dark_oak_planks")
    # Broad voussoirs around the portcullis and raised path into the ward.
    w.box((100,15,51),(108,18,51),"iron_bars")
    w.box((100,19,51),(108,22,51),"air")
    w.box((100,23,51),(108,23,51),"chiseled_tuff")
    for x in (99,109):
        w.column(x,17,51,23,"chiseled_stone_bricks")
        w.block((x,21,52),"lantern")
    for y in range(14,23):
        offset=5 if y<19 else 4 if y<21 else 3 if y<22 else 2
        for x in (104-offset,104+offset):
            w.box((x,y,49),(x,y,52),"chiseled_stone_bricks")
    w.box((101,14,51),(107,14,55),"stone_bricks")
    # Courtyard paths, covered benches and a central fountain.
    for x in range(85,136):
        for z in range(15,51):
            if 17<=z<=36 and 89<=x<=123:
                continue
            w.block((x,13,z),rng.choice(("cobbled_deepslate","cracked_stone_bricks","mossy_stone_bricks","stone_bricks")))
    w.box((100,14,39),(102,14,43),"polished_andesite")
    for x in (99,103):
        for z in (39,43):
            w.column(x,14,z,16,"chiseled_tuff")
    fountain = [Volume((100,15,39),(102,15,43)), Volume((101,16,41),(101,18,41))]
    water_feature(w,BASINS,fountain,"polished_andesite",[(101,18,41)])
    for x in (100,102):
        w.block((x,19,41),"lantern")
    w.block((101,19,41),"chiseled_tuff")
    for x in (89,94,114,119,130):
        for z in (38,45):
            w.box((x,14,z),(x+2,14,z),turn("spruce_stairs","north"))
    # Stair to the audience hall, supported with solid stairs and retaining walls.
    for step in range(5):
        z=44-step
        for x in range(105,112):
            if step:
                w.column(x,14,z,13+step,"stone_bricks")
            w.block((x,14+step,z),turn("polished_tuff_stairs","north"))
        for x in (104,112):
            w.column(x,14,z,15+step,"polished_tuff")
    w.box((105,18,37),(111,18,39),"polished_tuff")
    # Great hall interior. Columns, crossing ribs, side light and a stepped throne wall.
    for x in range(89,124):
        for z in range(16,38):
            w.column(x,14,z,17,"tuff_bricks")
            floor="polished_blackstone" if (x+z)%2==0 else "polished_deepslate"
            if abs(x-106)<4:
                floor="crimson_planks" if (x+z)%3 else "dark_oak_planks"
            if (x-106)**2+(z-27)**2 in range(46,65):
                floor="weathered_cut_copper"
            w.block((x,18,z),floor)
            for y in range(19,32):
                if x not in (89,90,122,123) and z not in (16,17,36,37):
                    continue
                if 105<=x<=111 and z>=36 and y<=24:
                    continue
                window=(x in (89,90,122,123) and z in (21,22,27,28,32,33) or z in (16,17) and abs(x-106)<=3)
                w.block((x,y,z),"cyan_stained_glass" if window and 24<=y<=29 else rng.choice(
                    ("deepslate_bricks","polished_tuff","tuff_bricks","cracked_deepslate_bricks")))
    # Raised aedicule behind the king. Its trim frames the center, while the floor is fully open.
    for x in (93,97,115,119):
        for z in (19,25,31,34):
            w.column(x,19,z,30,"polished_tuff")
            w.block((x,25,z),"chiseled_tuff")
            w.block((x,24,z+1),"soul_lantern")
    for z in (19,25,31,35):
        for x in range(90,123):
            y=31+max(0,(16-abs(x-106))//4)
            w.block((x,y,z),"polished_deepslate")
            roof=33+max(0,(17-abs(x-106))//3)
            if roof>y+1:
                w.column(x,y+1,z,roof-1,"polished_tuff")
    for x in range(89,124):
        y=33+max(0,(17-abs(x-106))//3)
        w.box((x,y,16),(x,y,37),"oxidized_cut_copper")
        if y>33:
            w.box((x,32,16),(x,y-1,16),"polished_tuff")
            w.box((x,32,37),(x,y-1,37),"polished_tuff")
            w.box((x,y-1,17),(x,y-1,36),"oxidized_cut_copper")
        else:
            w.box((x,32,16),(x,32,37),"tuff_bricks")
    for x in (102,110):
        w.column(x,19,19,30,"chiseled_tuff")
        w.block((x,23,20),"sea_lantern")
    w.box((103,19,18),(109,19,19),"polished_tuff")
    w.box((105,20,18),(107,23,18),"gilded_blackstone")
    w.box((105,25,17),(107,28,17),"gold_block")
    # The approach arch is clear once the courtyard battle lowers its grille.
    w.box((105,19,37),(111,22,37),"iron_bars")
    w.box((105,23,37),(111,26,37),"air")
    for x in (105,111):
        w.column(x,23,37,28,"chiseled_tuff")
    w.box((105,27,37),(111,27,37),"polished_tuff")
    w.box((100,19,51),(108,22,51),"air")
    w.box((105,23,37),(111,26,37),"air")
    for x,z in ((91,33),(121,33),(91,21),(121,21)):
        w.block((x,19,z),"obsidian")
        w.block((x,20,z),"crying_obsidian")


def build_core(layout):
    composer=Composer(CORE, layout)
    composer.terrain(Valley(base=8,relief=7,seed=74,surface="moss_block",detail="coarse_dirt"),(2,2),(149,153))
    rng=Random(8829)
    # Layer rock and earth into the exposed banks and landscape. Finish with ground cover.
    garnish=Layout()
    for x in range(8,145):
        for z in range(10,149):
            y=ground(composer,x,z)
            if y is None:
                continue
            bank=abs(z-river(x))
            base=composer.world.blocks.get((x,y-1,z))
            if base in ("moss_block","coarse_dirt") and (bank<10 or noise(201,x/11,z/11)>.33):
                garnish.block((x,y-1,z),rng.choice(("mossy_cobblestone","andesite","tuff","moss_block","coarse_dirt")))
            elif base=="moss_block" and (x+z)%11!=0:
                garnish.block((x,y-1,z),rng.choice(("grass_block","grass_block","moss_block","podzol")))
    composer.commit(garnish)
    riverbed=Layout()
    reaches=river_reaches()
    source_cells={p for reach in reaches for p in reach.points()}
    water_feature(riverbed,BASINS,reaches,"andesite",source_cells)
    composer.commit(riverbed)
    # Landings and the grade specified by the level plan; the middle is bridged by the composer.
    works=Layout()
    for x in range(47,52):
        works.column(x,7,79,9,"mossy_stone_bricks")
        works.column(x,7,94,9,"mossy_stone_bricks")
        for z in range(80,94):
            for y in (9,10,11):
                works.block((x,y,z),"air")
    # The path leading off the bridge is one block higher on the north bank.
    works.box((47,9,77),(52,9,78),"stone_bricks")
    works.box((48,9,95),(50,9,99),"packed_mud")
    composer.commit(works)
    for x in range(48,51):
        composer.bridge((x,10,79),(x,10,94), "dark_oak_planks","stone_bricks",None)
    details=Layout()
    for z in range(79,95):
        for x in (47,51):
            details.block((x,8,z),"stripped_dark_oak_log[axis=z]")
            details.block((x,9,z),"spruce_planks")
            details.block((x,10,z),"dark_oak_fence")
            if z%4==1:
                details.block((x,11,z),"lantern")
    details.box((48,10,92),(50,12,92),"iron_bars")
    details.box((48,13,92),(50,15,92),"air")
    for x in (47,51):
        details.column(x,10,92,16,"stripped_dark_oak_log")
    details.box((47,16,92),(51,16,92),"stripped_dark_oak_log[axis=x]")
    composer.commit(details)
    folder=Path(__file__).parent/"structures"/"river_march"
    folder.mkdir(parents=True,exist_ok=True)
    for key,(feet,facing,(width,depth),wood,roof) in SITES.items():
        template=folder/f"{key}.nbt"
        if not template.exists():
            export(house(key,width,depth,wood,roof),template)
        placed=composer.place(template,Entrance((width//2,1,0),"north"),Entrance(feet,facing),max_foundation=5)
        outside=placed.approach
        paths={"inn":(67,10,120),"kitchen":(75,10,119),"weaver":(74,10,110),
               "boathouse":(49,10,101),"pump":(49,10,78),"watch":(66,13,65),"steward":(124,14,32)}
        tx,ty,tz=paths[key]
        ground_at=next((j for j in (ty,ty-1,ty+1) if composer.world.stand(tx,j,tz)),None)
        if ground_at is not None:
            route=composer.road((tx,ground_at,tz),outside,None)
            paving(composer,route,rng)
    # Place the main road after the village imports. Grade limits disallow jumps over a drop.
    route_points=[]
    for route in ROUTES:
        for a,b in zip(route,route[1:]):
            aa=(a[0],ground(composer,a[0],a[2]),a[2])
            bb=(b[0],ground(composer,b[0],b[2]),b[2])
            try:
                route_points.extend(composer.road(aa,bb,None,lambda p: segment(p[0],p[2],a,b)[0]<=12))
            except ValueError as exc:
                raise ValueError(f"Main road from {aa} to {bb}: {exc}") from exc
    paving(composer,route_points,rng)
    final=Layout()
    riverside_detail(final,composer)
    # Terraced lookout, orchard, small work sites and lamps that mark the intended route.
    for x,z in ((92,142),(84,135),(74,128),(66,123),(69,107),(59,103),(45,96),(55,75),(60,67),
                (69,62),(79,65),(89,60),(98,56),(111,54),(81,116),(71,113)):
        yy=ground(composer,x,z)
        if yy:
            lamppost(final,x,yy,z)
    for x,z in ((73,118),(76,116),(71,119),(75,123)):
        yy=ground(composer,x,z)
        if yy:
            final.block((x,yy,z),"stripped_spruce_log")
            final.block((x,yy+1,z),"spruce_slab[type=top]")
    for x,z in ((64,113),(69,113),(67,116),(62,116)):
        yy=ground(composer,x,z)
        if yy:
            final.block((x,yy,z),"flowering_azalea")
    for x,z in ((38,139),(45,135),(32,130),(112,136),(121,123),(132,111),(29,70),(32,63),(35,54),(76,42)):
        yy=ground(composer,x,z)
        if yy:
            for j in range(10):
                dx,dz=rng.randrange(-3,4),rng.randrange(-3,4)
                if abs(dx)+abs(dz)<=4:
                    by=ground(composer,x+dx,z+dz)
                    if by:
                        final.column(x+dx,by,z+dz,by+rng.randrange(1,4),"tuff")
    # Clear the learning and combat lanes using placement ownership, then add story controls.
    fortress(final)
    final.block((43,9,100),"copper_block")
    final.block((43,10,100),"waxed_cut_copper")
    final.block((46,10,100),"forever_adventures:gate_winch")
    final.block((44,9,96),"mossy_stone_bricks")
    final.block((44,10,96),"forever_adventures:wardstone")
    final.block((53,10,95),"forever_adventures:wardstone")
    final.block((47,11,73),"forever_adventures:gate_winch")
    final.block((52,10,78),"mossy_stone_bricks")
    final.block((52,11,78),"forever_adventures:wardstone")
    final.block((63,12,64),"forever_adventures:wardstone")
    final.block((68,13,70),"forever_adventures:wardstone")
    final.block((81,13,63),"stone_bricks")
    final.block((81,14,63),"forever_adventures:wardstone")
    final.block((96,14,56),"forever_adventures:gate_winch")
    final.block((125,14,36),"forever_adventures:wardstone")
    final.block((55,10,115),"chiseled_stone_bricks")
    final.block((54,11,68),"chiseled_tuff")
    final.block((129,14,31),"chiseled_deepslate")
    composer.commit(final)
    occupancy=Occupancy(composer)
    for i, (x0,x1,z0,z1,grade) in enumerate(PLOTS):
        occupancy.reserve(f"building-{i}",Volume((x0-2,grade,z0-2),(x1+2,grade+15,z1+2)))
    occupancy.reserve("keep",Volume((80,12,11),(140,40,54)))
    for x,y,z in set(route_points):
        occupancy.reserve("lantern-road",Volume((x-1,y,z-1),(x+1,y+3,z+1)))
    for i in range(125):
        x,z=rng.randrange(12,141),rng.randrange(20,151)
        yy=ground(composer,x,z)
        if not yy or abs(z-river(x))<8 or (34<x<90 and 94<z<130):
            continue
        if min(segment(x,z,a,b)[0] for a,b in ROAD_SEGMENTS)<5:
            continue
        occupancy.tree((x,yy,z),rng.randrange(4,8),"spruce" if x%3 else "dark_oak")
    # Covered grass naturally decays to dirt. Use stable ground under the
    # structures so the journal can still identify the exact authored state.
    underlay = Layout()
    for (x,y,z),material in composer.world.blocks.items():
        if material == "grass_block" and not composer.world.passable(x,y+1,z):
            underlay.block((x,y,z),"rooted_dirt")
    composer.commit(underlay)



def build(layout):
    """Regenerate the playable districts and surround them with a larger, budgeted valley."""
    BASINS.clear()
    core = Layout()
    build_core(core)
    core.compact()
    occupied=World(CORE)
    for box in core.boxes:
        occupied.apply(box)
    active={(x,z) for (x,y,z),state in occupied.blocks.items() if y<=18 and state!='air'}
    ox,_,oz=SHIFT
    rng=Random(26301)
    landscape=Layout()
    for x in range(4,SIZE[0]-4):
        for z in range(4,SIZE[2]-4):
            oval=((x-208)/201)**2+((z-208)/195)**2
            if oval>1+noise(721,x/20,z/20)*.1 or (x-ox,z-oz) in active:
                continue
            local_x,local_z=x-ox,z-oz
            near=max(0,min(local_x,CORE[0]-1-local_x,local_z,CORE[2]-1-local_z))
            hills= max(0, (oval-.39))*24
            relief=noise(91,x/33,z/33)*5+noise(17,x/13,z/13)*2.5
            height=max(5,round(8+relief+hills-near*.027))
            if abs(local_z-river(local_x))<6 and 4<local_x<145:
                height=min(height,8)
            rock="tuff" if noise(11,x/21,z/21)>.17 else "andesite"
            mesa=rock if height>20 else ("moss_block" if noise(612,x/18,z/18)>.03 else "podzol")
            landscape.column(x,height-2,z,height-1,rock)
            landscape.block((x,height,z),mesa)
            if oval>.40 and height<21 and x%5==z%5==0 and rng.random()<.06:
                landscape.tree(x,height+1,z,rng.randrange(4,7),"spruce")
    layout.boxes.extend(landscape.boxes)
    layout.boxes.extend(translated(core.boxes,SHIFT))
    reaches=river_reaches()
    start_z,end_z=reaches[0].start[2],reaches[0].end[2]
    entry=Volume((4-ox,5,start_z),(11,6,end_z))
    start_z,end_z=reaches[-1].start[2],reaches[-1].end[2]
    outlet=Volume((142,5,start_z),(411-ox,6,end_z))
    deep=[Volume((v.start[0],5,v.start[2]),v.end) for v in reaches]
    channels=[entry,*deep,outlet]
    water = Layout()
    for reach in (entry,outlet):
        a,b=reach.start,reach.end
        water.box((a[0],7,a[2]),(b[0],30,b[2]),"air")
    del BASINS[:len(reaches)]
    sources={p for reach in channels for p in reach.points() if p[1]==6}
    water_feature(water,BASINS,channels,"andesite",sources)
    layout.boxes.extend(translated(water.boxes,SHIFT))
