"""Compose terrain, anchored imports and walkable routes into a bounded chapter Layout."""
from dataclasses import dataclass
from heapq import heappop, heappush
from math import floor
from pathlib import Path

from author_chapter import Layout
from structure_import import DIRECTIONS, load_structure, rotate_offset
from validate_chapters import World, check


def noise(seed, x, z):
    def value(a, b):
        n = (seed ^ (a*374761393) ^ (b*668265263)) & 0xffffffff
        n = ((n ^ (n >> 13))*1274126177) & 0xffffffff
        return (n ^ (n >> 16))/2147483648-1

    a,b=floor(x),floor(z)
    t,u=x-a,z-b
    t,u=t*t*(3-2*t),u*u*(3-2*u)
    return (1-u)*((1-t)*value(a,b)+t*value(a+1,b))+u*((1-t)*value(a,b+1)+t*value(a+1,b+1))


@dataclass(frozen=True)
class Terrain:
    base: int
    relief: int
    seed: int
    surface: str = 'moss_block'
    fill: str = 'stone'
    detail: str = 'coarse_dirt'
    island: bool = False
    waterline: int | None = None
    water: str = 'blue_stained_glass'

    def sample(self, x, z, center, radius):
        level=self.base+self.relief*(.76*noise(self.seed,x/17,z/17)+.24*noise(self.seed+1,x/6,z/6))
        if self.island:
            distance=((x-center[0])/radius[0])**2+((z-center[1])/radius[1])**2
            if distance>1+.14*noise(self.seed+2,x/8,z/8):
                return None
            level-=max(0,distance-.50)*self.relief
        return round(level)


@dataclass(frozen=True)
class Entrance:
    feet: tuple[int,int,int]
    facing: str

    def __post_init__(self):
        check(self.facing in DIRECTIONS,'Use a cardinal direction pointing out of the entrance')

    @property
    def approach(self):
        dx,dz=((0,-1),(1,0),(0,1),(-1,0))[DIRECTIONS.index(self.facing)]
        x,y,z=self.feet
        return x+dx,y,z+dz


@dataclass(frozen=True)
class Placement:
    origin: tuple[int,int,int]
    rotation: int
    entrance: Entrance
    foundation_blocks: int
    approach: tuple[int,int,int]


class Composer:
    def __init__(self, size, layout=None):
        self.layout=layout if layout is not None else Layout()
        self.world=World(size)
        for edit in self.layout.boxes:
            self.world.apply(edit)

    def preview(self, edits):
        world=World(self.world.size)
        world.blocks=self.world.blocks.copy()
        for edit in edits.boxes:
            world.apply(edit)
        return world

    def commit(self, edits):
        self.world=self.preview(edits)
        self.layout.boxes.extend(edits.boxes)

    def terrain(self, profile, start, end):
        x0,z0=start
        x1,z1=end
        check(profile.relief>=0 and 0<=x0<x1<self.world.size[0] and 0<=z0<z1<self.world.size[2],
              'Terrain region is outside the map')
        check(profile.waterline is None or 1<=profile.waterline<self.world.size[1]-2,'Waterline is outside the map')
        edits=Layout()
        for x in range(x0,x1+1):
            for z in range(z0,z1+1):
                y=profile.sample(x,z,((x0+x1)/2,(z0+z1)/2),((x1-x0)/2,(z1-z0)/2))
                if y is None:
                    continue
                check(1<=y<self.world.size[1]-2,f'Terrain height outside the map at {(x,z)}')
                top=max(y,profile.waterline or y)
                check(all(self.world.passable(x,k,z) for k in range(top+1)),f'Terrain overlaps a feature at {(x,z)}')
                edits.column(x,0,z,y-1,profile.fill)
                material=profile.detail if noise(profile.seed+3,x/4,z/4)>.42 or top>y else profile.surface
                edits.block((x,y,z),material)
                if top>y:
                    edits.column(x,y+1,z,top,profile.water)
        self.commit(edits)

    def carve(self, samples, radius):
        check(1<=radius<=7,'Passage radius must be one to seven blocks')
        cells={(x+dx,y+dy,z+dz) for x,y,z in samples for dx in range(-radius,radius+1)
               for dy in range(-radius,radius+1) for dz in range(-radius,radius+1)
               if dx*dx+dy*dy+dz*dz<=radius*radius}
        edits=Layout()
        for p in sorted(cells):
            check(p[1]>0 and self.world.inside(p) and p in self.world.blocks,f'Passage exits authored terrain at {p}')
            edits.block(p,'air')
        self.commit(edits)

    def place(self, path, entrance, align, rotations=(0,90,180,270), support='stone_bricks',
              max_foundation=5, include_air=True, manual=False, radius=0, mirror=False):
        """Fit a threshold at or near the requested site. A zero radius keeps exact alignment."""
        check(0<=max_foundation<=12 and bool(rotations) and 0<=radius<=4,'Invalid rotations, search radius or foundation height')
        candidates=[]
        rejected=[]
        for rotation in rotations:
            facing=DIRECTIONS.index(entrance.facing)*(-1 if mirror else 1)
            direction=DIRECTIONS[(facing+rotation//90)%4]
            if direction!=align.facing:
                continue
            blocks=load_structure(Path(path),rotation,include_air,mirror)
            local=rotate_offset(entrance.feet,rotation,mirror)
            shifts=[(dx,dy,dz) for dx in range(-radius,radius+1) for dz in range(-radius,radius+1)
                    if dx*dx+dz*dz<=radius*radius for dy in range(-min(radius,2),min(radius,2)+1)]
            for shift in shifts:
                target=Entrance(tuple(a+b for a,b in zip(align.feet,shift,strict=True)),direction)
                origin=tuple(a-b for a,b in zip(target.feet,local,strict=True))
                try:
                    edits,score,approach=self.fit(blocks,origin,target,support,max_foundation,manual)
                    rank=score+3*(abs(shift[0])+abs(shift[2]))+6*abs(shift[1])
                    candidates.append((rank,score,rotation,origin,target,approach,edits))
                except ValueError as exc:
                    if len(rejected)<5: rejected.append(f'{target.feet}: {exc}')
        reason='; '.join(rejected) or 'no allowed rotation faces the requested direction'
        check(bool(candidates),f'Cannot fit {Path(path).name} near {align.feet}. {reason}')
        _,score,rotation,origin,target,approach,edits=min(candidates,key=lambda candidate:candidate[:4])
        self.commit(edits)
        return Placement(origin,rotation,target,score,approach)

    def fit(self, blocks, origin, entrance, support, max_foundation, manual):
        edits=Layout()
        bottoms={}
        for (x,y,z),state in blocks.items():
            target=x+origin[0],y+origin[1],z+origin[2]
            check(self.world.inside(target),f'Imported block outside map at {target}')
            check(manual or self.world.passable(*target),f'Collision at {target}')
            edits.block(target,state)
            if state!='minecraft:air':
                a,b,c=target
                bottoms[a,c]=min(b,bottoms.get((a,c),b))
        foundations=0
        if not manual:
            for (x,z),y in sorted(bottoms.items()):
                depth=0
                while y-depth>0 and self.world.passable(x,y-depth-1,z):
                    depth+=1
                    check(depth<=max_foundation,f'Unsupported floor at {(x,y,z)}')
                check(y-depth>0,f'Foundation reaches void at {(x,y,z)}')
                if depth:
                    foundations+=depth
                    edits.column(x,y-depth,z,y-1,support)
        trial=self.preview(edits)
        x,y,z=entrance.approach
        reachable=set(trial.neighbors(entrance.feet)) if trial.stand(*entrance.feet) else set()
        approach=next((p for p in ((x,y,z),(x,y-1,z),(x,y+1,z)) if p in reachable),None)
        check(approach is not None,f'Entrance or approach is blocked or unsupported at {entrance.feet}')
        return edits,foundations,approach

    def road(self, start, end, surface='packed_mud', allowed=None):
        check(self.world.stand(*start),f'Road start is obstructed at {start}')
        check(self.world.stand(*end),f'Road end is obstructed at {end}')
        scores={start:0}
        previous={}
        queue=[(0,0,start)]
        while queue:
            _,cost,p=heappop(queue)
            if cost!=scores[p]:
                continue
            if p==end:
                break
            for neighbor in self.world.neighbors(p):
                if allowed is not None and neighbor != end and not allowed(neighbor):
                    continue
                score=cost+1+2*abs(p[1]-neighbor[1])
                if score<scores.get(neighbor,10**9):
                    scores[neighbor]=score
                    previous[neighbor]=p
                    guess=sum(abs(a-b) for a,b in zip(neighbor,end,strict=True))
                    heappush(queue,(score+guess,score,neighbor))
        check(end in scores,f'No walkable route from {start} to {end}')
        route=[end]
        while route[-1]!=start:
            route.append(previous[route[-1]])
        route.reverse()
        edits=Layout()
        for x,y,z in route:
            pos=x,y-1,z
            if surface is not None and not self.world.blocks[pos].endswith(('_stairs','_slab')):
                edits.block(pos,surface)
        self.commit(edits)
        return route

    def bridge(self,start,end,deck='spruce_planks',foundation='stone_bricks',pier_spacing=5):
        x0,y,z0=start
        x1,y1,z1=end
        check(start!=end and y==y1 and (x0==x1 or z0==z1) and (pier_spacing is None or 2<=pier_spacing<=12),'Bridge needs level cardinal landings')
        check(self.world.stand(*start) and self.world.stand(*end),'Bridge landings need walkable floors')
        length=abs(x1-x0)+abs(z1-z0)
        dx,dz=(x1-x0)//length,(z1-z0)//length
        edits=Layout()
        for step in range(1,length):
            x,z=x0+dx*step,z0+dz*step
            check(self.world.inside((x,y+1,z)) and self.world.passable(x,y,z) and self.world.passable(x,y+1,z),
                  f'Bridge lacks clearance at {(x,y,z)}')
            check(self.world.passable(x,y-1,z),f'Bridge deck collides at {(x,y-1,z)}')
            edits.block((x,y-1,z),deck)
            if pier_spacing is not None and step%pier_spacing==0:
                ground=next((k for k in range(y-2,-1,-1) if not self.world.passable(x,k,z)),None)
                check(ground is not None,f'No ground for bridge pier at {(x,z)}')
                if ground<y-2:
                    edits.column(x,ground+1,z,y-2,foundation)
        self.commit(edits)
