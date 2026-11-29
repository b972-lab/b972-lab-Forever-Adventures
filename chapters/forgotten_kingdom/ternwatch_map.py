"""Original Ternwatch map, authored on a new coordinate grid."""
from math import cos, hypot, sin
from pathlib import Path
from random import Random

from architecture_library import Settlement, original_assets, shoreline, terrace
from construction import Volume

SIZE = (432, 80, 432)
START = (54, 17, 108)
ALDREN = (67, 17, 115)
SQUARE = (95, 17, 131)
TESSA = (104, 17, 140)
LANDING = (133, 18, 176)
ROOK = (123, 18, 180)
FARM = (221, 19, 172)
NELLA = (230, 19, 164)
SIGNAL = (258, 24, 228)
SABLE = (276, 24, 231)
CASTLE_ENTRY = (294, 30, 274)
COURT = (312, 30, 273)
ARENA_ENTRY = (334, 30, 274)
ARENA = (351, 30, 274)
EDRIN = (355, 30, 274)
SLUICE = ((130, 18, 171), (133, 18, 171), (136, 18, 171))
BEACONS = ((251, 24, 225), (258, 24, 232), (265, 24, 225))
WEST_WINCH = (294, 30, 279)
INNER_SEALS = ((319, 30, 265), (319, 30, 282))
BRIDGE_GATE = ((145, 18, 181), (145, 21, 183))
OUTER_GATE = ((300, 30, 270), (300, 34, 278))
INNER_GATE = ((330, 30, 270), (330, 34, 278))
RUNE_RING = tuple((351 + x, 29, 274 + z) for x in range(-11, 12) for z in range(-11, 12)
                  if 105 <= x*x + z*z <= 119 and (x + z) % 2 == 0)
SPIRES = tuple((351 + x, y, 274 + z) for x, z in ((-10, -10), (-10, 10), (9, -10), (9, 10))
               for y in range(30, 35))
BRAZIERS = tuple((351 + x, 33, 274 + z) for x, z in ((-13, -11), (-13, 11), (13, -11), (13, 11)))
BASINS = []
SITES = []
LIBRARY = Path(__file__).with_name('structures') / 'workshops'

# X, Z and walkable floor. The ford and the keep are completely new sites.
ROAD = ((54, 108, 16), (72, 120, 16), (95, 131, 16), (94, 145, 16), (116, 149, 16), (127, 161, 17),
        (133, 176, 17), (141, 182, 17), (199, 182, 17), (212, 177, 18), (225, 172, 18),
        (236, 189, 19), (246, 207, 21), (253, 220, 23), (260, 229, 23), (270, 240, 24),
        (282, 255, 27), (288, 268, 29), (295, 274, 29), (330, 274, 29), (351, 274, 29))
PADS = ((49, 126, 102, 155, 16), (117, 143, 166, 187, 17), (205, 242, 153, 190, 18),
        (246, 282, 218, 239, 23), (293, 377, 243, 306, 29))


def road_sample(x, z):
    closest = (999, 0)
    for (ax, az, ay), (bx, bz, by) in zip(ROAD, ROAD[1:]):
        dx, dz = bx - ax, bz - az
        t = min(1, max(0, ((x - ax) * dx + (z - az) * dz) / (dx*dx + dz*dz)))
        d = hypot(x - (ax + dx*t), z - (az + dz*t))
        if d < closest[0]:
            closest = (d, round(ay + (by - ay)*t))
    return closest


def relief(x, z):
    return round(19 + .027 * (x - 160) + 3*sin(x*.043 + z*.018) + 3*cos(z*.052 - x*.015)
                 + 1.4*sin(x*.111 + z*.087) + 1.1*cos(z*.14 - x*.01))


def terrain(world):
    heights, roads = {}, set()
    for x in range(23, 404):
        for z in range(73, 352):
            coast = min(((x - 212)/192)**2 + ((z - 212)/144)**2,
                        ((x - 82)/54)**2 + ((z - 131)/53)**2)
            if coast > 1 + .055*sin(z*.08)*cos(x*.047):
                continue
            y = relief(x, z)
            for x0, x1, z0, z1, floor in PADS:
                away = max(x0 - x, x - x1, z0 - z, z - z1, 0)
                if away < 8:
                    y = round((y*away + floor*(8-away))/8)
            distance, path_y = road_sample(x, z)
            if distance < 7:
                blend = max(0, (distance - 2.5)/4.5)
                y = round(y*blend + path_y*(1 - blend))
            stone = 'tuff' if sin(x*.08 + z*.06) > .22 else 'stone'
            top = 'moss_block'
            if distance <= 2.55:
                roads.add((x, z))
                top = 'packed_mud' if (x+z) % 7 < 5 else 'coarse_dirt'
            elif coast > .88 or sin(x*.11 + z*.07) + cos(z*.135) > 1.10:
                top = 'rooted_dirt' if y < 27 else 'tuff'
            if coast > .91:
                y -= round((coast - .91)*36)
            heights[x, z] = y
            world.column(x, max(5, y-4), z, y-1, stone)
            world.block((x, y, z), top)
    return heights, roads


def landscape(world, heights, roads):
    rng = Random(638161)
    woods = ((79, 177, 29), (112, 232, 37), (209, 231, 30), (256, 149, 34),
             (296, 167, 38), (335, 217, 26), (273, 304, 32), (345, 323, 28))
    planted = []
    for x, z, radius in woods:
        for _ in range(73):
            a, b = x+rng.randint(-radius,radius), z+rng.randint(-radius,radius)
            if hypot(a-x,b-z) > radius or (a,b) not in heights or heights[a,b] < 15:
                continue
            if any(x0-5 <= a <= x1+5 and z0-5 <= b <= z1+5 for x0,x1,z0,z1,_ in PADS):
                continue
            if 141 <= a <= 205 and 174 <= b <= 223:
                continue
            if any((a+dx,b+dz) in roads for dx in range(-3,4) for dz in range(-3,4)):
                continue
            if any(hypot(a-c,b-d) < 6 for c,d in planted):
                continue
            y = heights[a,b]
            species = 'spruce' if y >= 23 or rng.random() < .48 else 'oak'
            world.tree(a,y+1,b,rng.choice((4,5,6,7)),species)
            planted.append((a,b))
    for a,b in ((85,185),(111,213),(198,230),(236,224),(247,172),(273,211),(289,288),(352,316)):
        if (a,b) not in heights:
            continue
        y = heights[a,b]
        for dx,dz,high in ((0,0,3),(-2,0,1),(1,0,2),(0,-2,1),(0,1,2),(1,2,1)):
            if (a+dx,b+dz) in roads or (a+dx,b+dz) not in heights:
                continue
            world.column(a+dx, min(y,heights[a+dx,b+dz])-1, b+dz, y+high-1,
                         'mossy_cobblestone' if high == 1 else 'andesite')


def pennant(world, x, y, z, color):
    world.column(x,y,z,y+3,'stripped_dark_oak_log')
    world.block((x,y+4,z),'lantern')
    world.box((x+1,y+2,z),(x+2,y+3,z),color+'_wool')


def houses(world, plots, heights):
    assets = original_assets()
    for site, asset, at in (
        ('tern-inn','quay_inn',(96,16,127)), ('fish-shop','quay_store',(82,16,146)),
        ('west-stall','moss_stall',(82,16,122)), ('lamp-stall','ochre_stall',(99,16,114)),
        ('ferry-shelter','quay_smithy',(117,17,169)),
        ('orchard-house','croft_house',(223,18,154)), ('ridge-guardhouse','guardhouse',(270,23,224)),
    ):
        plots.plant(site,LIBRARY/(asset+'.nbt'),assets[asset][1],at)
    # An open common surrounded by the market and permanent white arrival pennants.
    for x,z in ((89,131),(93,134)):
        pennant(world,x,17,z,'white')
    for x,z in ((51,108),(66,113),(115,145),(125,164),(137,177),(218,177),
                (238,191),(250,215),(268,237),(281,254),(292,273)):
        y=heights[x,z]
        world.column(x,y+1,z,y+2,'stripped_spruce_log')
        world.block((x,y+3,z),'lantern')
    for x,z in ((88,138),(121,176),(209,165),(233,179)):
        y=heights[x,z]
        world.block((x,y+1,z),'stripped_spruce_wood[axis=y]')
    terrace(world,heights,((208,157),(217,167)),18,'rooted_dirt')
    for x in (209,212,215):
        for z in (158,161,164):
            world.block((x,19,z),'pumpkin' if (x+z)%2 else 'hay_block')
    for z in (157,167):
        world.box((208,19,z),(217,19,z),'spruce_fence')
    world.box((208,19,158),(208,19,166),'spruce_fence')
    for x,z in ((205,162),(219,155),(238,168),(240,178)):
        world.tree(x,heights[x,z]+1,z,4,'oak')


def marsh(world, heights):
    bands = [(168,176,176,177,1),(162,182,178,180,2),(156,187,181,183,2),
             (151,191,184,188,3),(149,195,189,193,4),(151,197,194,201,4),
             (152,196,202,206,4),(157,192,207,211,3),(163,188,212,215,2),(169,178,216,217,1)]
    shoreline(world,BASINS,heights,bands,13,'andesite')
    world.box((143,17,180),(202,17,184),'spruce_planks')
    for x in range(145,201,6):
        for z in (180,184):
            world.column(x,14,z,17,'stripped_spruce_log')
            world.column(x,18,z,19,'stripped_dark_oak_log')
            world.block((x,20,z),'lantern')
    for a,b in zip(range(145,199,6),range(151,205,6)):
        for z in (180,184):
            world.box((a+1,18,z),(b-1,18,z),'spruce_fence')
    world.box(*BRIDGE_GATE,'iron_bars')
    world.box((145,22,181),(145,25,183),'air')
    for z in (180,184):
        world.column(145,18,z,27,'stripped_dark_oak_log')
    world.box((145,27,180),(145,27,184),'stripped_spruce_log[axis=z]')
    for x,z in ((152,177),(159,214),(178,220),(196,208),(201,196),(147,193)):
        y=heights[x,z]
        world.box((x-1,y,z),(x+1,y,z+1),'andesite')
        world.block((x,y+1,z),'short_grass')
    # Three sluice controls with corresponding signal lamps in front of the ferry shed.
    for (x,y,z), state in zip(SLUICE,('deepslate_bricks','waxed_cut_copper','calcite'),strict=True):
        world.block((x,y-1,z),state)
        world.block((x,y,z),'lever[face=floor,facing=south,powered=false]')
        world.column(x,y,z-2,y+1,state)
        world.block((x,y+2,z-2),'dark_prismarine')


def signal_court(world):
    world.box((249,23,222),(267,23,233),'polished_tuff')
    world.box((252,23,227),(264,23,230),'polished_andesite')
    for x in (249,267):
        for z in (222,233):
            world.column(x,24,z,29,'tuff_bricks')
            world.block((x,30,z),'lantern')
    for x,y,z in BEACONS:
        world.block((x,y-1,z),'amethyst_block')
        world.block((x,y,z),'forever_adventures:wardstone')
        world.column(x,y,z-2,y+1,'tuff_bricks')
        world.block((x,y+2,z-2),'dark_prismarine')
    for x in range(254,263):
        world.block((x,23,227),'waxed_weathered_cut_copper')
    world.box((255,24,222),(261,24,222),'tuff_bricks')
    for x in (255,261):
        world.column(x,25,222,29,'stripped_spruce_log')
    world.box((255,29,222),(261,29,222),'stripped_spruce_log[axis=x]')
    world.box((257,27,222),(259,28,222),'waxed_cut_copper')


def wall(world, x0, x1, z0, z1):
    world.box((x0,30,z0),(x1,38,z1),'tuff_bricks')
    for y in (30,34,38):
        world.box((x0,y,z0),(x1,y,z1),'polished_tuff')
    for x in range(x0,x1+1,2):
        for z in range(z0,z1+1,2):
            world.block((x,39,z),'tuff_bricks')


def castle(world):
    for a,b,c,d in ((300,330,257,258),(300,330,290,291),(299,300,257,291),(329,330,257,291)):
        wall(world,a,b,c,d)
    for cx,cz in ((300,258),(300,290),(330,258),(330,290)):
        for x in range(cx-4,cx+5):
            for z in range(cz-4,cz+5):
                d=abs(x-cx)+abs(z-cz)
                if 5<=d<=6:
                    world.column(x,30,z,43,'tuff_bricks')
                if d<=6:
                    world.block((x,43,z),'waxed_oxidized_cut_copper')
                    if d in (5,6) and (x+z)%2:
                        world.block((x,44,z),'tuff_bricks')
    world.box((296,29,267),(334,29,281),'polished_andesite')
    for a,b in (OUTER_GATE,INNER_GATE):
        x,_,z=a
        world.box((x-1,30,z),(x+1,40,b[2]),'air')
        world.box(a,b,'iron_bars')
        for edge in (z-1,b[2]+1):
            world.box((x-1,30,edge),(x+1,39,edge),'polished_tuff')
        world.box((x-1,40,z-1),(x+1,40,b[2]+1),'polished_tuff')
    for x,z in ((309,266),(309,281),(314,267),(314,281),(321,259),(321,288)):
        world.box((x-1,30,z-1),(x+1,31,z+1),'tuff_bricks')
        world.block((x,32,z),'lantern')
    for x,y,z in (WEST_WINCH,*INNER_SEALS):
        world.block((x,y-1,z),'polished_tuff')
        world.block((x,y,z),'forever_adventures:'+('gate_winch' if (x,y,z)==WEST_WINCH else 'wardstone'))
    chamber(world)


def chamber(world):
    cx,_,cz=ARENA
    for dx in range(-21,22):
        for dz in range(-21,22):
            outer = dx*dx + dz*dz
            if outer>410:
                continue
            x,z=cx+dx,cz+dz
            world.block((x,29,z),'polished_deepslate' if (abs(dx)+abs(dz))%5 else 'polished_tuff')
            if outer>=343 and not (dx<0 and abs(dz)<=4):
                world.column(x,30,z,44,'calcite' if abs(dx)%5<2 else 'tuff_bricks')
                for y in (32,37,43):
                    world.block((x,y,z),'polished_tuff')
                if (abs(dx)+abs(dz))%7<3:
                    world.column(x,38,z,41,'cyan_stained_glass')
            elif outer<343:
                world.box((x,30,z),(x,32,z),'air')
            if outer>=20:
                shell = 45+max(0,4-int(hypot(dx,dz))//4)
                roof = ('cyan_stained_glass' if abs(dz)<=2 and abs(dx)<15 else
                        'waxed_oxidized_cut_copper' if (dx+dz)%3 else 'waxed_weathered_cut_copper')
                world.block((x,shell,z),roof)
            else:
                world.block((x,50,z),'cyan_stained_glass')
    for x,z in ((339,267),(339,281),(363,267),(363,281),(349,260),(349,288)):
        world.box((x-1,30,z-1),(x+1,40,z+1),'polished_andesite')
        world.block((x,41,z),'ochre_froglight')
    for pos in BRAZIERS:
        x,y,z=pos
        world.column(x,30,z,y-1,'tuff_bricks')
        world.block(pos,'ochre_froglight')
    for x,y,z in RUNE_RING:
        world.block((x,y,z),'polished_deepslate')
    for x,y,z in SPIRES:
        world.block((x,y,z),'air')
    world.box((348,29,271),(355,29,277),'polished_tuff')
    world.box((362,30,272),(364,30,276),'polished_tuff')
    world.column(364,31,274,33,'waxed_cut_copper')


def architecture():
    return [*SITES,
        {'id':'crossing-deck','approaches':[Volume((146,18,182),(200,18,182)).definition()]},
        {'id':'orchard-fence','supports':[Volume((208,19,157),(217,19,157)).definition()]},
        {'id':'lantern-hall-aisle','approaches':[Volume((334,30,274),(347,30,274)).definition()]}]


def build(world):
    BASINS.clear()
    heights,roads=terrain(world)
    landscape(world,heights,roads)
    plots=Settlement(world,heights)
    houses(world,plots,heights)
    SITES[:]=plots.validation()
    marsh(world,heights)
    signal_court(world)
    castle(world)
