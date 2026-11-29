"""Reusable authored volumes, contained water, and architectural checks."""
from collections import deque
from dataclasses import dataclass
from itertools import product

from author_chapter import Layout, point
from validate_chapters import check

NEIGHBORS = ((1,0,0), (-1,0,0), (0,1,0), (0,-1,0), (0,0,1), (0,0,-1))
OUTLETS = tuple(d for d in NEIGHBORS if d != (0,1,0))


def add(a, b):
    return tuple(x+y for x,y in zip(a,b,strict=True))


@dataclass(frozen=True)
class Volume:
    start: tuple[int,int,int]
    end: tuple[int,int,int]

    def matches(self, p):
        return all(a <= x <= b for a,x,b in zip(self.start,p,self.end,strict=True))

    def points(self):
        return product(*(range(a,b+1) for a,b in zip(self.start,self.end,strict=True)))

    def definition(self):
        return {'from':point(self.start),'to':point(self.end)}


class Occupancy:
    def __init__(self, composer):
        self.composer = composer
        self.reserved = []

    def reserve(self, name, volume):
        self.reserved.append((name,volume))

    def tree(self, feet, height, wood):
        """Try a full tree silhouette and preserve the proposed soil and occupied volumes."""
        x,y,z = feet
        if self.composer.world.blocks.get((x,y-1,z)) not in {'rooted_dirt','podzol','grass_block','coarse_dirt','moss_block'}:
            return False
        edits = Layout()
        edits.tree(x,y,z,height,wood)
        for box in edits.boxes:
            a,b = (tuple(box[key][i] for i in 'xyz') for key in ('from','to'))
            for cell in Volume(a,b).points():
                if not self.composer.world.inside(cell) or not self.composer.world.passable(*cell):
                    return False
                if any(v.matches(cell) for _,v in self.reserved):
                    return False
        for box in edits.boxes:
            self.composer.world.apply(box)
        self.composer.layout.boxes.extend(edits.boxes)
        return True


def water_feature(layout, basins, wet_volumes, material, sources):
    """Place a solid basin lining and authored wet cells for a finite water feature."""
    wet = set().union(*(set(volume.points()) for volume in wet_volumes))
    sources = set(sources)
    check(wet and sources and sources <= wet, 'Water source outside wet volume')
    for cell in sorted(wet):
        for side in OUTLETS:
            liner=add(cell,side)
            if liner not in wet:
                layout.block(liner,material)
        layout.block(cell,'water' if cell in sources else 'air')
    basins.extend(volume.definition() for volume in wet_volumes)


def gable(layout, volume, ridge_x, stair, fill):
    """Lay a continuous roof on matching wall tops, with backing under stair risers."""
    x0,y0,z0=volume.start
    x1,_,z1=volume.end
    check(x0<ridge_x<x1,'Roof ridge must be inside its span')
    for x in range(x0,x1+1):
        height=y0+min(x-x0,x1-x)
        if x==ridge_x:
            layout.box((x,height,z0),(x,height,z1),fill)
        else:
            facing='east' if x<ridge_x else 'west'
            layout.box((x,height,z0),(x,height,z1),f'{stair}[facing={facing},half=bottom]')
        if height>y0:
            layout.box((x,y0,z0),(x,height-1,z0),fill)
            layout.box((x,y0,z1),(x,height-1,z1),fill)
        if x!=ridge_x and height>y0+1:
            layout.box((x,height-1,z0),(x,height-1,z1),fill)


def validate_architecture(world, entries):
    from validate_chapters import point as read_point
    plots=[]
    for entry in entries:
        name=entry['id']
        if "footprint" in entry:
            raw=entry["footprint"]
            bounds=Volume(read_point(raw["from"]),read_point(raw["to"]))
            clearance=entry.get("clearance",0)
            check(0<=clearance<=12 and world.inside(bounds.start) and world.inside(bounds.end),f"{name} invalid plot")
            for prior,other,gap in plots:
                minimum=max(gap,clearance)
                overlaps=all(bounds.start[i]<=other.end[i]+minimum and bounds.end[i]>=other.start[i]-minimum for i in (0,2))
                check(not overlaps,f"{name} overlaps {prior} clearance at {bounds.start}")
            plots.append((name,bounds,clearance))
        for raw in entry.get("entries",[]):
            entrance=read_point(raw)
            check(world.stand(*entrance) and any(world.neighbors(entrance)),f"{name} blocked entry at {entrance}")
        for raw in entry.get("roomClearance",[]):
            area=Volume(read_point(raw["from"]),read_point(raw["to"]))
            for p in area.points():
                check(world.inside(p) and world.passable(*p),f"{name} terrain or furnishing intrudes into room at {p}")
        for raw in entry.get("supports",[]):
            for p in Volume(read_point(raw["from"]),read_point(raw["to"])).points():
                check(not world.passable(*add(p,(0,-1,0))),f"{name} unsupported block at {p}")
        for raw in entry.get('windows',[]):
            frame=Volume(read_point(raw['from']),read_point(raw['to']))
            checked=set(frame.points())
            check(len(checked)>0 and len(checked)<=256,f'{name} invalid window volume')
            for p in checked:
                material=world.blocks.get(p,'air')
                check('glass' in material, f'{name} incomplete window at {p}')
                x0,_,z0=frame.start
                x1,_,z1=frame.end
                in_plane=((-1,0,0),(1,0,0)) if z0==z1 else ((0,0,-1),(0,0,1))
                for d in (*in_plane,(0,1,0),(0,-1,0)):
                    anchor=add(p,d)
                    if anchor not in checked:
                        check(not world.passable(*anchor),f'{name} incomplete frame at {anchor}')
        for raw in entry.get('roofs',[]):
            volume=Volume(read_point(raw['from']),read_point(raw['to']))
            check(all(world.inside(p) for p in (volume.start,volume.end)), f'{name} roof lies outside the map')
            roof={pos for pos in volume.points() if not world.passable(*pos)}
            check(roof and len(roof)<=10000,f'{name} missing or oversized roof volume')
            supported={p for p in roof if add(p,(0,-1,0)) not in roof and not world.passable(*add(p,(0,-1,0)))}
            queue=deque(supported)
            while queue:
                p=queue.popleft()
                for n in NEIGHBORS:
                    nxt=add(p,n)
                    if nxt in roof and nxt not in supported:
                        supported.add(nxt)
                        queue.append(nxt)
            check(roof==supported,f'{name} detached roof at {min(roof-supported) if roof-supported else None}')
        for raw in entry.get('approaches',[]):
            a,b=(read_point(raw[k]) for k in ('from','to'))
            check(world.stand(*a) and world.stand(*b) and b in world.reachable(a),
                  f'{name} invalid entrance route from {a} to {b}')


def translated(value, delta):
    """Translate authored coordinates in layout boxes, actors, landmarks and camera frames."""
    if isinstance(value,list):
        return [translated(element,delta) for element in value]
    if not isinstance(value,dict):
        return value
    result={key:translated(element,delta) for key,element in value.items()}
    if all(axis in value for axis in 'xyz'):
        for axis,distance in zip('xyz',delta,strict=True):
            result[axis]=value[axis]+distance
    return result
