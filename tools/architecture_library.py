"""Original block plans, placement metadata and supported settlement features."""
from dataclasses import dataclass
from pathlib import Path

from author_chapter import Layout, point
from construction import Volume, water_feature
from structure_import import load_structure, rotate_offset, write_java_structure


@dataclass(frozen=True)
class Architecture:
    purpose: str
    theme: str
    size: tuple[int, int, int]
    entry: tuple[int, int, int]
    rooms: tuple[Volume, ...]
    roof: Volume
    clearance: int
    furniture: tuple[tuple[int, int, int], ...]
    activity: tuple[tuple[int, int, int], ...]
    landscaping: str

    def definition(self):
        return {
            "purpose": self.purpose, "theme": self.theme, "size": point(self.size),
            "footprint": Volume((0, 0, 0), (self.size[0] - 1, 0, self.size[2] - 1)).definition(),
            "entrance": {"at": point(self.entry), "facing": "south"},
            "rooms": [v.definition() for v in self.rooms], "roof": self.roof.definition(),
            "clearance": self.clearance, "foundationDepth": 6,
            "furniture": [point(p) for p in self.furniture],
            "activity": [point(p) for p in self.activity],
            "rotations": [0, 90, 180, 270], "landscaping": self.landscaping,
            "neighbors": ["yard", "street", "garden"],
            "provenance": "Original Forever Adventures block plan",
        }


def flatten(plan):
    return {p: box["block"] for box in plan.boxes
            for p in Volume(tuple(box["from"][axis] for axis in "xyz"),
                            tuple(box["to"][axis] for axis in "xyz")).points()}


def shallow_gable(plan, x, z, width, depth, eave, roof, slab):
    """Two blocks of run per rise, with stepped eaves supported by rafter backing."""
    for xx in range(x, x + width):
        distance = min(xx - x, x + width - xx - 1)
        height = eave + distance // 2
        plan.box((xx, height, z), (xx, height, z + depth - 1),
                 roof if distance % 2 else slab + "[type=top]")
        for edge in (z + 1, z + depth - 2):
            plan.box((xx, eave - 1, edge), (xx, height - 1, edge), "spruce_planks")
        if height > eave:
            plan.box((xx, height - 1, z + 1), (xx, height - 1, z + depth - 2), roof)


def windmill():
    w = Layout()
    center, near = 8, 7
    w.box((2, 0, 1), (14, 0, 13), "tuff_bricks")
    w.box((3, 1, 2), (13, 5, 12), "air")
    for y in range(1, 13):
        radius = 5 if y < 5 else 4 if y < 10 else 3
        for x in range(center - radius, center + radius + 1):
            for z in range(near - radius, near + radius + 1):
                ax, az = abs(x - center), abs(z - near)
                if max(ax, az) == radius and ax + az <= 2 * radius - 1:
                    w.block((x, y, z), "stripped_spruce_log" if ax == 0 or az == 0
                            else "tuff_bricks" if y in (1, 5, 10) else "calcite")
        if y in (5, 10):
            r = radius + 1
            w.box((center-r, y-1, near-r+1), (center+r, y-1, near-r+1), "stripped_spruce_log[axis=x]")
    for y, radius in ((12, 4), (13, 3), (14, 2), (15, 1)):
        w.box((8-radius, y, 7-radius), (8+radius, y, 7+radius), "waxed_weathered_copper")
    w.box((7, 1, 11), (9, 3, 13), "air")
    w.box((7, 0, 12), (9, 0, 14), "polished_andesite")
    w.box((8, 10, 10), (8, 10, 13), "stripped_dark_oak_log[axis=z]")
    for dx, dy, weave in ((1, 0, (0, 1)), (0, 1, (-1, 0)), (-1, 0, (0, -1)), (0, -1, (1, 0))):
        for i in range(1, 8):
            w.block((8 + i * dx, 10 + i * dy, 13), "stripped_dark_oak_log")
            if 3 <= i <= 6:
                w.block((8 + i * dx + weave[0], 10 + i * dy + weave[1], 13),
                        "white_wool" if i < 6 else "light_gray_wool")
    w.block((8, 10, 14), "waxed_cut_copper")
    # Grinding bench, hopper substitute and sacks stay clear of the entrance.
    w.box((5, 1, 5), (6, 1, 7), "polished_andesite")
    w.block((6, 2, 6), "stonecutter")
    w.box((10, 1, 5), (11, 2, 6), "hay_block")
    w.block((10, 2, 9), "spruce_planks")
    w.block((10, 3, 9), "lantern[hanging=false]")
    return w, Architecture("windmill", "timber-and-chalk", (17,18,15), (8,1,12),
        (Volume((7,1,8), (9,2,10)),), Volume((4,12,3),(12,15,11)), 2,
        ((6,1,6),(10,1,6)), ((8,1,9),), "Keep the sails visible from the lane.")


def market(color):
    w = Layout()
    w.box((0, 0, 0), (6, 0, 5), "packed_mud")
    for x in (1, 5):
        for z in (1, 4):
            w.column(x, 1, z, 4, "stripped_spruce_log")
    for x in range(7):
        for z in range(6):
            tone = color if x % 3 != 1 else "white"
            w.block((x, 4 if z in (0,5) else 5, z), tone + "_wool")
            if z in (1,4):
                w.block((x,4,z), "spruce_slab[type=top]")
    w.box((2, 1, 1), (4, 1, 1), "spruce_slab[type=top]")
    w.block((2, 2, 1), "pumpkin")
    w.block((4, 2, 1), "hay_block")
    w.block((5, 2, 4), "lantern[hanging=false]")
    return w, Architecture("market stall", "timber-and-canvas", (7,6,6), (3,1,5),
        (Volume((2,1,3),(4,2,4)),), Volume((0,4,0),(6,5,5)), 1,
        ((2,1,1),(4,1,1)), ((3,1,3),), "Face the pedestrian side of the market.")


def framed_house(width, depth, finish, roof, slab, purpose):
    w = Layout()
    end, far, center = width - 1, depth - 1, width // 2
    w.box((1,0,1),(end-1,0,far-1),"spruce_planks")
    w.box((2,1,2),(end-2,5,far-2),"air")
    for x in (1,end-1):
        w.box((x,1,1),(x,5,far-1),finish)
        for z in range(1,far,4):
            w.column(x,1,z,5,"stripped_dark_oak_log")
        for z in range(3,far-2,4):
            w.box((x,2,z),(x,3,z+1),"yellow_stained_glass")
            w.box((x,4,z),(x,4,z+1),"stripped_spruce_log[axis=z]")
    for z in (1,far-1):
        w.box((1,1,z),(end-1,5,z),finish)
        w.box((1,5,z),(end-1,5,z),"stripped_dark_oak_log[axis=x]")
        for x in (1,end-1):
            w.column(x,1,z,5,"stripped_dark_oak_log")
        for x in (3,end-4):
            w.box((x,2,z),(x+1,3,z),"yellow_stained_glass")
    w.box((center-1,1,far-1),(center+1,3,far),"air")
    w.box((center-1,0,far),(center+1,0,far),"polished_andesite")
    shallow_gable(w,0,0,width,depth,6,roof,slab)
    for z in range(4,far-2,4):
        w.box((2,5,z),(end-2,5,z),"stripped_spruce_log[axis=x]")
        w.block((center,4,z),"lantern[hanging=true]")
    if purpose=="inn":
        w.box((2,1,2),(end-2,1,3),"polished_tuff")
        w.box((3,2,2),(5,2,2),"bookshelf")
        w.box((3,1,6),(4,1,far-3),"dark_oak_stairs[facing=east]")
        for z in range(6,far-2,4):
            w.box((end-4,1,z),(end-3,1,z+1),"spruce_slab[type=top]")
            w.box((end-2,1,z),(end-2,1,z+1),"dark_oak_stairs[facing=west]")
        w.box((center-1,1,far-5),(center+1,1,far-2),"red_carpet")
    elif purpose=="smithy":
        w.box((2,1,2),(4,1,4),"polished_blackstone")
        w.block((3,2,3),"ochre_froglight")
        w.box((end-3,1,3),(end-2,1,far-3),"polished_andesite")
        w.block((end-2,2,4),"stonecutter")
    else:
        w.box((2,1,2),(end-2,2,2),"bookshelf")
        for z in range(4,far-2,3):
            w.block((2,1,z),"hay_block")
            w.block((end-2,1,z),"spruce_slab[type=top]")
    return w, Architecture(purpose, "timber-and-masonry", (width,8+width//4,depth),
        (center,1,far-1), (Volume((center-1,1,4),(center+1,2,far-2)),),
        Volume((0,6,0),(end,6+width//4,far)), 2,
        ((2,1,2),(end-3,1,4)), ((center,1,5),), "Allow an apron and a path to the door.")


def original_assets():
    return {
        "stone_mill": windmill(),
        "ochre_stall": market("orange"), "moss_stall": market("green"), "red_stall": market("red"),
        "quay_inn": framed_house(17,19,"calcite","bricks","brick_slab","inn"),
        "quay_smithy": framed_house(13,15,"light_gray_terracotta","deepslate_tiles","deepslate_tile_slab","smithy"),
        "quay_store": framed_house(11,15,"white_terracotta","spruce_planks","spruce_slab","storage"),
        "croft_house": framed_house(11,13,"mud_bricks","spruce_planks","spruce_slab","farmhouse"),
        "guardhouse": framed_house(13,11,"tuff_bricks","waxed_weathered_cut_copper","waxed_weathered_cut_copper_slab","guardroom"),
    }


class Settlement:
    def __init__(self, layout, heights):
        self.layout = layout
        self.heights = heights
        self.sites = []

    def plant(self, name, template, asset, origin, rotation=0):
        """Use a catalogued NBT plan and connect each floor to the sampled terrain."""
        blocks = load_structure(template, rotation, include_air=True)
        dx, dy, dz = origin
        end = tuple(max(p[i] for p in blocks) + origin[i] for i in range(3))
        footprint = Volume(origin, end)
        entry_offset = rotate_offset(asset.entry, rotation)
        entry = tuple(a+b for a,b in zip(origin,entry_offset,strict=True))
        for existing in self.sites:
            other = existing["volume"]
            gap = max(asset.clearance, existing["clearance"])
            crosses = all(footprint.start[i] <= other.end[i] + gap and footprint.end[i] >= other.start[i] - gap
                          for i in (0,2))
            if crosses:
                raise ValueError(f"{name} clearance overlaps {existing['id']} at {origin}")
        for x,y,z in sorted(blocks):
            state = blocks[x,y,z]
            tx, ty, tz = x+dx, y+dy, z+dz
            if y==0 and state!="minecraft:air":
                ground = self.heights.get((tx,tz))
                if ground is None or ty-ground > 6:
                    raise ValueError(f"{name} unsupported footprint at {(tx,ty,tz)}")
                if ground < ty-1:
                    self.layout.column(tx,ground+1,tz,ty-1,"tuff_bricks")
            self.layout.block((tx,ty,tz),state)
        self.sites.append(dict(id=name, volume=footprint, clearance=asset.clearance, entrance=entry,
                               asset=asset, origin=origin, rotation=rotation))

    def validation(self):
        result=[]
        for site in self.sites:
            origin, asset, rotation = site["origin"], site["asset"], site["rotation"]
            def relocate(p):
                return tuple(a+b for a,b in zip(origin,rotate_offset(p,rotation),strict=True))
            def volume(v):
                a,b=relocate(v.start),relocate(v.end)
                return Volume(tuple(map(min,a,b)),tuple(map(max,a,b))).definition()
            result.append(dict(id=site["id"], footprint=site["volume"].definition(), clearance=asset.clearance,
                 roomClearance=[volume(v) for v in asset.rooms], entries=[point(site["entrance"])],
                 roofs=[volume(asset.roof)],
                 rotation=rotation, purpose=asset.purpose))
        return result


def terrace(layout, heights, corners, floor_y, surface):
    """Build a shallow retaining foundation under a crop bed, yard or fence apron."""
    (x0,z0),(x1,z1)=corners
    for x in range(x0,x1+1):
        for z in range(z0,z1+1):
            height=heights[x,z]
            if height < floor_y:
                layout.column(x,height+1,z,floor_y,"stone")
            elif height > floor_y:
                layout.column(x,floor_y+1,z,height,"air")
            layout.block((x,floor_y,z),surface)


def shoreline(layout, basins, heights, bands, level, lining):
    volumes = [Volume((x0, level-depth+1, z0),(x1,level,z1)) for x0,x1,z0,z1,depth in bands]
    for v in volumes:
        for x in range(v.start[0],v.end[0]+1):
            for z in range(v.start[2],v.end[2]+1):
                if heights[x,z]>level:
                    layout.column(x,level+1,z,heights[x,z],"air")
    water_feature(layout,basins,volumes,lining,(p for v in volumes for p in v.points()))


def export_originals(directory):
    from assemble_chapters import write
    directory=Path(directory)
    directory.mkdir(parents=True, exist_ok=True)
    for key,(plan,meta) in original_assets().items():
        write_java_structure(directory/(key+".nbt"),flatten(plan))
        write(directory/(key+".json"),meta.definition())


if __name__=="__main__":
    import argparse
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory",type=Path)
    export_originals(parser.parse_args().directory)
