#!/usr/bin/env python3
"""Regression checks for chapter references, world geometry, voice inventory and catalog."""
import argparse
from collections import deque
from dataclasses import dataclass
from math import prod
from pathlib import Path
import re
import struct
import sys

from assemble_chapters import ROOT, MOD, definition_digest, read

IDENTIFIER = re.compile(r'[a-z0-9_]{1,64}')
PASSABLE = {'air', 'cave_air', 'torch', 'soul_torch', 'lantern', 'soul_lantern', 'fern', 'short_grass', 'tall_grass', 'oxeye_daisy', 'water', 'azure_bluet', 'poppy', 'red_carpet', 'brown_carpet'}
KNOWN_MECHANICS = {'talk', 'reach', 'combat', 'boss', 'sequence', 'attune', 'sustain', 'relay', 'linked_circuit'}
SWITCH_MECHANICS = {'sequence', 'attune', 'relay', 'linked_circuit'}
COMBAT_ROLES = {'guard','archer','heavy','assassin','mage','commander'}


def check(condition, message):
    if not condition:
        raise ValueError(message)


def point(node):
    check(isinstance(node, dict) and all(type(node.get(axis)) is int for axis in 'xyz'), f'Invalid point {node!r}')
    return tuple(node[axis] for axis in 'xyz')


@dataclass
class World:
    size: tuple[int, int, int]

    def __post_init__(self):
        self.blocks = {}
        self.cached_route = set()

    def inside(self, coords):
        return all(0 <= value < bound for value, bound in zip(coords, self.size, strict=True))

    def apply(self, box):
        self.cached_route = set()
        start, end = map(point, (box['from'], box['to']))
        check(self.inside(start) and self.inside(end) and all(a <= b for a, b in zip(start, end)), f'Invalid layout box {box}')
        check(re.fullmatch(r'minecraft:[a-z0-9_]+(?:\[[a-z0-9_=,]+\])?|forever_adventures:(?:wardstone|gate_winch)', box['block']), f'Invalid block selector {box["block"]}')
        material = box['block'].split(':', 1)[1].split('[', 1)[0]
        check(material not in {'lava','bubble_column'} and 'waterlogged=true' not in box['block'],
              f'Unsupported fluid state {box["block"]}')
        check(material not in {'sand', 'red_sand', 'gravel', 'anvil', 'chipped_anvil', 'damaged_anvil', 'dragon_egg'} and not material.endswith('_concrete_powder'), f'Unsafe layout block {material}')
        for x in range(start[0], end[0] + 1):
            for y in range(start[1], end[1] + 1):
                for z in range(start[2], end[2] + 1):
                    self.blocks[x, y, z] = material
        return prod(b - a + 1 for a, b in zip(start, end, strict=True))

    def passable(self, x, y, z):
        return self.blocks.get((x, y, z), 'air') in PASSABLE

    def stand(self, x, y, z):
        support = self.blocks.get((x, y - 1, z), 'air')
        return (self.inside((x, y, z)) and y >= 1 and not self.passable(x, y - 1, z)
                and not support.endswith(('_fence','_wall','_pane')) and support != 'iron_bars'
                and self.passable(x, y, z) and self.passable(x, y + 1, z)
                and all(self.blocks.get((x, level, z)) != 'water' for level in (y, y+1)))

    def neighbors(self, position):
        x,y,z=position
        for dx,dz in ((0,1),(0,-1),(1,0),(-1,0)):
            for dy in (0,1,-1):
                target=(x+dx,y+dy,z+dz)
                if not self.stand(*target):
                    continue
                if dy == 1 and not self.passable(x,y+2,z) or dy == -1 and not self.passable(x+dx,y+1,z+dz):
                    continue
                yield target

    def reachable(self, start, allowed=None):
        check(self.stand(*start), f'Invalid checkpoint floor or headroom at {start}')
        if allowed is None and start in self.cached_route:
            return self.cached_route
        visited={start}
        queue=deque((start,))
        while queue:
            for target in self.neighbors(queue.popleft()):
                if target not in visited and (allowed is None or allowed(target)):
                    visited.add(target)
                    queue.append(target)
        if allowed is None:
            self.cached_route = visited
        return visited


def next_to(reachable, coords, radius=2):
    x, y, z = coords
    return any((x + dx, y + dy, z + dz) in reachable for dx in range(-radius, radius + 1)
               for dz in range(-radius, radius + 1) for dy in (0, -1, 1)
               if abs(dx) + abs(dz) <= radius)


def lines(node):
    if isinstance(node, dict):
        if {'speaker', 'text', 'voice', 'ticks'} <= node.keys():
            yield node
        else:
            for value in node.values():
                yield from lines(value)
    elif isinstance(node, list):
        for value in node:
            yield from lines(value)


def validate_media(folder, manifest, story):
    key = manifest['id']
    art = (folder / 'assets' / 'textures' / 'chapter' / (key + '.png')).read_bytes()
    check(art.startswith(b'\x89PNG\r\n\x1a\n') and struct.unpack('>II', art[16:24]) == (128, 108), 'Artwork must be a 128 x 108 PNG')
    sounds = read(folder / 'assets' / 'sounds.json')
    revisions = [(manifest, story)]
    archived = folder / 'revisions'
    if archived.is_dir():
        for path in sorted(archived.iterdir()):
            if path.is_dir():
                check(path.name == definition_digest(path), f'Archived revision changed: {path.name}')
                revisions.append((read(path / 'manifest.json'), read(path / 'scenario.json')))
    clips = {}
    scores = set()
    for definition, scenario in revisions:
        scores.add(scenario['score'])
        scores.update((scenario.get('music') or {}).values())
        scores.discard(None)
        for line in lines([definition, scenario]):
            check(20 <= line['ticks'] <= 600 and len(line['text']) <= 300, f'Invalid line timing in {line["voice"]}')
            voice = line['voice']
            meaning = line['speaker'], line['text']
            check(voice not in clips or clips[voice] == meaning,
                  f'Voice {voice} changed across revisions. Choose a new voice ID for revised dialogue.')
            clips[voice] = meaning
    check(clips and scores, 'Voices and score are required for full chapters')
    expected = set(clips) | scores
    check(set(sounds) == {f'{key}.{sound}' for sound in expected}, 'Sound events differ from chapter references')
    for name in expected:
        entry = sounds[f'{key}.{name}']['sounds'][0]
        path = entry if isinstance(entry, str) else entry['name']
        check(path == f'{MOD}:{key}/{name}', f'Wrong resource name for {name}')
        data = (folder / 'assets' / 'sounds' / key / (name + '.ogg')).read_bytes()
        check(data.startswith(b'OggS') and b'\x01vorbis' in data[:128] and len(data) >= 4096, f'Invalid Ogg Vorbis file {name}')
    return len(expected)


def validate_actor_assets(folder, manifest, story):
    chapter_assets = folder / 'assets'
    core = ROOT / 'src' / 'main' / 'resources' / 'assets' / MOD
    looks = actor_looks(manifest, story)
    for path in (folder / 'revisions').glob('*/manifest.json'):
        looks.update(actor_looks(read(path), read(path.with_name('scenario.json'))))
    looks.discard(None)
    for look in looks:
        check(IDENTIFIER.fullmatch(look), f'Invalid look ID {look}')
        relative = Path('textures/entity/actor') / (look + '.png')
        texture = next((root / relative for root in (chapter_assets, core) if (root / relative).is_file()), None)
        check(texture is not None, f'Missing actor texture {look}')
        png = texture.read_bytes()
        check(png.startswith(b'\x89PNG\r\n\x1a\n') and struct.unpack('>II', png[16:24]) == (64, 64),
              f'Actor texture must be 64 x 64: {look}')
    joints = {'head', 'body', 'left_arm', 'right_arm', 'left_leg', 'right_leg'}
    for path in (chapter_assets / 'actor_models').glob('*.json'):
        check(path.stem in looks, f'Unreferenced actor model {path.name}')
        model = read(path)['boxes']
        check(1 <= len(model) <= 32, 'Actor model must have one to 32 cuboids')
        for box in model:
            check(box['joint'] in joints, f'Unknown model joint {box["joint"]}')
            check(all(-24 <= box[key] <= 24 for key in 'xyz'), 'Model cuboid positions are outside the rig')
            w, h, d = (box[key] for key in ('width', 'height', 'depth'))
            u, v = box['u'], box['v']
            check(1 <= w <= 20 and 1 <= h <= 24 and 1 <= d <= 20 and 0 <= u <= 64 - 2 * (w + d)
                  and 0 <= v <= 64 - h - d, 'Cuboid or UV bounds are invalid')


def actor_looks(manifest, story):
    looks = {actor['look'] for actor in story['actors']} | {manifest['portal']['look']}
    looks |= {enemy.get('look') or 'combat_' + enemy['type'] for goal in story['goals'] for enemy in goal.get('enemies', [])
              if enemy.get('look') or enemy['type'] in COMBAT_ROLES}
    for goal in story['goals']:
        moves = goal.get('boss') or {}
        for moment in [moves.get('intro'),*(phase.get('entrance') for phase in moves.get('phases',[]))]:
            if moment and moment.get('look'):
                looks.add(moment['look'])
    return looks


def validate_camera(cut,world,actors):
    frames=cut['frames']
    check(2 <= len(frames) <= 12 and frames[0]['tick']==0 and 15<=frames[-1]['tick']<=300,'Invalid camera length')
    check(all(a['tick']<b['tick'] for a,b in zip(frames,frames[1:])),'Camera keyframes must increase')
    check(3<=cut['audienceRadius']<=24 and 0<=cut.get('letterbox',11)<=22 and 0<=cut.get('fade',6)<=24,
          'Invalid camera audience, fade or letterbox')
    for frame in frames:
        check(frame.get('track',None) in actors | {None}, 'Unknown camera tracking actor')
        check(frame.get('easing','smooth') in {'linear','smooth','ease_in','ease_out','cut'},'Unknown camera easing')
        check(25<=frame.get('fov',70)<=105,'Camera field of view is outside 25 to 105')
    for a,b in zip(frames,frames[1:]):
        offsets=(0,16) if b.get('easing')=='cut' else range(17)
        for step in offsets:
            x,y,z=(int(a[axis]+step/16*(b[axis]-a[axis])) for axis in 'xyz')
            check(world.inside((x,y,z)) and world.passable(x,y,z),f'Camera collides at {(x,y,z)}')
    previous=0
    cues=cut.get('cues',[])
    check(len(cues)<=16,'Too many cinematic cues')
    for cue in cues:
        kind=cue['kind']
        check(previous<=cue['tick']<=frames[-1]['tick'],'Invalid cinematic cue order or timing')
        previous=cue['tick']
        check(kind in {'pose','move','turn','animate','transform','voice','sound','music','particle'},'Unknown cinematic cue kind')
        if kind in {'pose','move','turn','animate'}:
            check(cue.get('actor') in actors,'Unknown cinematic cue actor')
        if kind=='transform':
            check(10<=cue['duration']<=300 and cue['changes'],'Invalid cinematic transformation')
            for edit in cue['changes']:
                check(point(edit['at']) in world.blocks,'Cinematic transformation must target authored blocks')
        if kind=='move':
            check(world.stand(*point(cue['at'])),'Cinematic movement destination lacks floor or headroom')
        if kind in {'particle','sound','music'}:
            check(world.inside(point(cue['at'])),'Cinematic effect outside the map')


def validate_boss(moves,world=None,actors=None):
    phases = moves['phases']
    check(1 <= len(phases) <= 5 and phases[0]['healthAtMost'] == 1, 'Invalid boss opening phase')
    upper = 2
    managed=moves.get('managed',False)
    moments=[moves.get('intro'),*(phase.get('entrance') for phase in phases)]
    for moment in (item for item in moments if item):
        check(managed and 20<=moment['ticks']<=300,'Boss entrance requires managed behavior and 20 to 300 ticks')
        check(.8<=moment.get('scale',1)<=1.7,'Boss moment scale is outside supported bounds')
        check(.5<=moment.get('lift',1)<=5,'Boss lift exceeds the managed movement envelope')
        if moment.get('transform') and world:
            check(len(moment['transform'])<=72,'Too many boss transform cells')
            for edit in moment['transform']:
                check(point(edit['at']) in world.blocks,'Boss transforms outside authored footprint')
        if moment.get('camera') and world:
            validate_camera(moment['camera'],world,actors|{'boss'})
            check(moment['ticks']>=moment['camera']['frames'][-1]['tick'],'Boss becomes active before its entrance ends')
    for phase in phases:
        limit, attacks = phase['healthAtMost'], phase['attacks']
        check(0 < limit < upper and 1 <= len(attacks) <= 8, 'Invalid boss phase')
        upper = limit
        for attack in attacks:
            kind, cooldown, windup, width = (attack[k] for k in ('kind','cooldown','windup','width'))
            known={'fan','burst','mark','lane'}
            if managed:
                known|={'sweep','slam','shockwave','charge','leap','volley','beam','blast'}
            if moves.get('precision'): known.add('combo')
            check(kind in known and 40 <= cooldown <= 600 and cooldown % 10 == 0
                  and 20 <= windup < cooldown and windup % 10 == 0 and 2 <= attack['range'] <= 16
                  and 0 < attack['damage'] <= 20 and 0 < len(attack['warning']) <= 130, 'Invalid boss attack')
            check(15 <= width <= 67 if kind in {'fan','sweep','combo'} else 1 <= width <= 5 if kind in {'lane','charge','leap','beam'} else width == 0,
                  'Invalid boss attack width')


def validate_combat(world, enemy, goal):
    role = enemy['type']
    if role not in COMBAT_ROLES:
        check('combat' not in enemy, 'Legacy enemies cannot use a combat profile')
        return set()
    check(goal['kind'] == 'combat', 'Combat profiles require a combat objective')
    profile = enemy['combat']
    start, end = (point(profile['area'][key]) for key in ('from','to'))
    check(world.inside(start) and world.inside(end)
          and all(0 <= b-a <= limit for a,b,limit in zip(start,end,(48,20,48),strict=True)), 'Invalid enemy area')
    home = point(enemy['at'])
    leash = profile.get('pursuit',22)
    check(5 <= leash <= 36 and 4 <= profile.get('detection',16) <= 36, 'Invalid detection or pursuit distance')
    check(.12 <= profile.get('speed',.27) <= .45 and .5 <= profile.get('damage',4) <= 18, 'Invalid combat attributes')
    squad = profile.get('squad')
    if squad is not None:
        check(IDENTIFIER.fullmatch(squad['id']) and 4 <= squad['range'] <= 26
              and 0 <= squad['haste'] <= .45, 'Invalid enemy squad')

    def allowed(p):
        return (all(a <= v <= b for a,v,b in zip(start,p,end,strict=True))
                and (home[0]-p[0])**2+(home[2]-p[2])**2 <= leash**2)

    check(allowed(home), 'Enemy home is outside the encounter area')
    for key in ('patrol','posts'):
        route = [point(p) for p in profile.get(key,[])]
        if route:
            connected = world.reachable(home,allowed)
            check(len(route) <= 10 and all(p in connected for p in route), f'{enemy["name"]} has an unreachable {key} waypoint')

    attacks = profile.get('attacks')
    if attacks is not None:
        check(1 <= len(attacks) <= 6, 'Invalid enemy attack list')
        for attack in attacks:
            kind = attack['kind']
            check(kind in {'slash','cleave','lunge','arrow','bolt','rally'}, f'Unknown enemy attack {kind}')
            low,high = (1.7,5) if kind in {'slash','cleave','lunge'} else (4,28)
            check(low <= attack['range'] <= high and 4 <= attack['windup'] <= 60 and 10 <= attack['cooldown'] <= 200
                  and .4 <= attack['multiplier'] <= 2.5, 'Invalid attack range, timing or damage')
        required = {'archer':'arrow','mage':'bolt','commander':'rally'}.get(role)
        check(required is None or any(attack['kind'] == required for attack in attacks), f'{role} requires its signature attack')

    return {(x,z) for x in range(start[0]//16,end[0]//16+1) for z in range(start[2]//16,end[2]//16+1)}


def navigation_graph(folder, goals):
    path=folder/'navigation.json'
    if not path.is_file(): return {},[]
    plan=read(path)
    nodes={}
    for entry in plan['landmarks']:
        key=entry['id']
        check(IDENTIFIER.fullmatch(key) and key not in nodes,'Duplicate or invalid landmark id')
        check(entry.get('after') in {None,*goals},f'Unknown unlock stage for landmark {key}')
        nodes[key]=entry
    links=plan.get('links',[])
    for link in links:
        check(link['from'] in nodes and link['to'] in nodes and link['from']!=link['to']
              and link.get('after') in {None,*goals},'Invalid landmark link')
    return nodes,links


def validate_landmarks(world,graph,stage,completed,reachable):
    nodes,links=graph
    for key,entry in nodes.items():
        if entry.get('locked', False) and entry.get('after') not in completed:
            check(point(entry['at']) not in reachable, f'Locked landmark {key} is reachable before {entry["after"]}')
        if entry.get('after') == stage:
            position=point(entry['at'])
            check(world.stand(*position),f'Landmark {key} lacks floor or headroom')
            if entry.get('required',True):
                check(position in reachable,f'Landmark {key} is unreachable after {stage or "entry"}')
    for link in links:
        if link.get('after') != stage: continue
        start,end=(nodes[link[key]] for key in ('from','to'))
        check(all(node.get('after') is None or node['after'] in completed for node in (start,end)),
              f'Link {link["from"]} to {link["to"]} opens before its endpoint')
        check(point(end['at']) in world.reachable(point(start['at'])),
              f'Broken route from {link["from"]} to {link["to"]} after {stage or "entry"}')


def validate_water(world, basins, story):
    from construction import OUTLETS, Volume, add
    check(len(basins)<=24,'Too many water basin volumes')
    wet=set()
    for area in basins:
        a,b=(point(area[key]) for key in ('from','to'))
        mx,my,mz=world.size
        check(2<=a[0]<=b[0]<mx-2 and 1<=a[1]<=b[1]<my-1 and 2<=a[2]<=b[2]<mz-2,
              f'Water basin crosses chapter boundary at {a} to {b}')
        check(prod(bb-aa+1 for aa,bb in zip(a,b,strict=True))<=8192,'Water basin exceeds the cell budget')
        wet.update(Volume(a,b).points())
        check(len(wet)<=8192,'Combined water exceeds the cell budget')
    check(all(p in wet for p,material in world.blocks.items() if material=='water'),'Water outside a declared basin')
    altered=set()
    for goal in story['goals']:
        for b in goal.get('open',[]):
            a,end=(point(b[key]) for key in ('from','to'))
            if goal.get('motion'):
                end=(end[0],2*end[1]-a[1]+1,end[2])
            altered.update(Volume(a,end).points())
        altered.update(point(d['at']) for d in goal.get('decorate',[]))
        altered.update(point(d['at']) for d in (goal.get('circuit') or {}).get('indicators',[]))
    for cell in wet:
        check(world.blocks.get(cell) in {'air','water'} and cell not in altered,f'Unowned wet cell {cell}')
        for side in OUTLETS:
            liner=add(cell,side)
            if liner in wet:
                continue
            block=world.blocks.get(liner,'air')
            check(not world.passable(*liner) and liner not in altered and block not in {'grass_block','iron_bars','wardstone','gate_winch'}
                  and not block.endswith(('_stairs','_slab','_pane','_fence','_wall')),f'Open or mutable water boundary at {liner}')


def validate_gate(world, goal):
    from construction import Volume
    check(len(goal.get('open',[]))==1 and 16<=goal['motion']['ticks']<=160,'Invalid animated gate')
    a,b=(point(goal['open'][0][key]) for key in ('from','to'))
    height=b[1]-a[1]+1
    shaft=(b[0],b[1]+height,b[2])
    check((a[0]==b[0] or a[2]==b[2]) and height<=7 and max(b[0]-a[0],b[2]-a[2])<14
          and world.inside(shaft), 'Portcullis dimensions are outside limits')
    for p in Volume(a,shaft).points():
        check(world.blocks.get(p)==('iron_bars' if p[1]<=b[1] else 'air'),
              f'{goal["id"]} gate opening or shaft has incorrect material at {p}')


def validate_chapter(folder):
    manifest, story, layout, cases = [read(folder / f'{name}.json') for name in ('manifest', 'scenario', 'layout', 'tests')]
    check(manifest['id'] == folder.name and IDENTIFIER.fullmatch(folder.name), 'Folder and stable ID must agree')
    check(manifest['schema'] == 1 and manifest['inventory'] in {'keep', 'temporary', 'empty'}, 'Unknown schema or inventory policy')
    size = point(manifest['size'])
    check(8 <= size[0] <= 448 and 4 <= size[1] <= 80 and 8 <= size[2] <= 448, 'World size is outside engine limits')
    world = World(size)
    operations = sum(world.apply(box) for box in layout)
    check(0 < operations <= 720_000, 'Layout exceeds write budget')
    validate_water(world, manifest.get('basins',[]), story)
    architecture = folder/'architecture.json'
    if architecture.is_file():
        from construction import validate_architecture
        validate_architecture(world, read(architecture))
    current = point(manifest['start'])
    actors = {actor['id']: actor for actor in story['actors']}
    check(len(actors) == len(story['actors']), 'Duplicate actors')
    for actor in story['actors']:
        if 'routine' not in actor:
            continue
        home=point(actor['at'])
        route=actor['routine']['stops']
        if actor.get('firstObjective') is None:
            check(world.stand(*home), f'{actor["id"]} invalid resident home at {home}')
            visited=world.reachable(home, lambda p: sum((a-b)**2 for a,b in zip(p,home)) <= 26**2)
            for stop in route:
                target=point(stop['at'])
                check(target in visited,f'{actor["id"]} route cannot reach {target} from {home}')
        for stop in route:
            if stop.get('clip'):
                model=read(folder/'assets'/'actor_models'/(actor['look']+'.json'))
                check(stop['clip'] in model.get('animations',{}),f'{actor["id"]} missing activity clip {stop["clip"]}')
    check(story['goals'], 'Missing objectives')
    goals = [goal['id'] for goal in story['goals']]
    check(goals == cases['expectedObjectiveOrder'], 'Objective sequence changed from the chapter regression fixture')
    check(len(set(goals)) == len(goals), 'Duplicate objective ID')
    check(cases['minimumSecrets'] <= len(story['secrets']), 'A hidden discovery was lost')
    check(cases['expectedTrophy'] == story['trophy'], 'Trophy identity changed')
    graph=navigation_graph(folder,goals)
    completed=set()
    stage=None
    labels = set()
    combat_roles = set()
    for goal in story['goals']:
        kind = goal['kind']
        check(kind in KNOWN_MECHANICS, f'Unknown mechanic in {goal["id"]}')
        reachable = world.reachable(current)
        validate_landmarks(world,graph,stage,completed,reachable)
        target = point(goal['target'])
        check(next_to(reachable, target, 3), f'{goal["id"]} target is unreachable at {target}')
        checkpoint = point(goal['checkpoint'])
        check(checkpoint in reachable, f'{goal["id"]} checkpoint is unreachable at {checkpoint}')
        if 'arrivalRadius' in goal:
            check(kind == 'reach' and 2 <= goal['arrivalRadius'] <= 12 and target in reachable,
                  f'{goal["id"]} arrival must center on a reachable standing cell at {target}')
        if kind == 'talk':
            if goal.get('proximity') is not None:
                check(2<=goal['proximity']<=10 and goal.get('outcome'),f'Invalid proximity conversation in {goal["id"]}')
            position = point(actors[goal['actor']]['at'])
            check(world.stand(*position) and next_to(reachable, position), f'{goal["id"]} actor is unreachable')
        if kind in SWITCH_MECHANICS:
            check(goal['switches'], f'{goal["id"]} requires a switch')
            switches = [point(value) for value in goal['switches']]
            if goal.get('labels') is not None:
                check(kind in {'attune', 'relay'} and len(goal['labels']) == len(switches) and all(0 < len(name) <= 40 for name in goal['labels']),
                      'Labeled controls must match attune or relay switches')
                for pos in switches:
                    check(pos not in labels and world.blocks.get(pos) in {'wardstone','gate_winch','lever'}, f'Invalid control block at {pos}')
                    labels.add(pos)
            check(len(set(switches)) == len(switches), f'{goal["id"]} repeats a switch position')
            for x, y, z in switches:
                check(not world.passable(x, y, z) and next_to(reachable, (x, y, z)), f'{goal["id"]}: inaccessible switch at {(x, y, z)}')
        circuit = goal.get('circuit')
        if circuit:
            masks = {0}
            check(kind == 'linked_circuit' and len(circuit['effects']) == len(goal['switches']), 'Circuit effect count mismatch')
            for effect in circuit['effects']:
                masks |= {mask ^ effect for mask in masks}
            check(circuit['desired'] in masks and circuit['desired'] != 0, 'Unsolvable circuit')
            for signal in circuit['indicators']:
                check(point(signal['at']) in world.blocks, 'Circuit indicator must occupy the authored footprint')
        for edit in goal.get('decorate', []):
            check(point(edit['at']) in world.blocks, 'Decoration must occupy the authored footprint')
        if goal.get('cutscene'):
            validate_camera(goal['cutscene'],world,set(actors))
        if goal.get('boss'):
            validate_boss(goal['boss'],world,set(actors))
        combat_chunks = set()
        for enemy in goal.get('enemies', []):
            position = point(enemy['at'])
            check(world.stand(*position) and position in reachable, f'{goal["id"]}: unsafe enemy spawn at {position}')
            combat_chunks |= validate_combat(world,enemy,goal)
            if enemy['type'] in COMBAT_ROLES:
                combat_roles.add(enemy['type'])
        check(len(combat_chunks) <= 36, 'Combat arenas exceed the encounter chunk budget')
        if goal.get('motion') is not None:
            validate_gate(world,goal)
        for change in goal.get('open', []):
            check(change['block'] == 'minecraft:air', 'Door scripts must clear blocks')
            world.apply(change)
        current = checkpoint
        stage=goal["id"]
        completed.add(stage)
    validate_landmarks(world,graph,stage,completed,world.reachable(current))
    check({pos for pos, block in world.blocks.items() if block in {'wardstone','gate_winch'}} <= labels,
          'Each custom control needs exactly one labeled objective')
    if 'expectedEnemyRoles' in cases:
        check(combat_roles == set(cases['expectedEnemyRoles']), 'Encounter roles changed from the chapter regression fixture')
    reachable = world.reachable(current)
    for secret in story['secrets']:
        check(next_to(reachable, point(secret['at'])), f'Secret {secret["id"]} cannot be found')
    validate_actor_assets(folder, manifest, story)
    sounds = validate_media(folder, manifest, story)
    return len(goals), len(layout), operations, sounds


def catalog():
    path = ROOT / 'chapters' / 'catalog.json'
    entries = read(path)
    by_id = {entry['id']: entry for entry in entries}
    check(len(by_id) == len(entries), 'Duplicate adventure catalog ID')
    for key, entry in by_id.items():
        check((entry.get('kind') == 'verification' or entry['targetMinutes'] == [45, 60]) and len(entry['signature']) >= 2, f'Missing target or signature mechanics for {key}')
        for earlier_key, earlier in by_id.items():
            if earlier_key == key:
                break
            overlap = set(entry['signature']) & set(earlier['signature'])
            check(len(overlap) * 2 < len(set(entry['signature']) | set(earlier['signature'])),
                  f'Excessive signature mechanic overlap between {key} and {earlier_key}: {sorted(overlap)}')
    return by_id


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('chapters', nargs='*')
    args = parser.parse_args()
    try:
        indexed = catalog()
        chapters = sorted(path.name for path in (ROOT / 'chapters').iterdir() if path.is_dir())
        check(set(indexed) == set(chapters), 'Catalog must index every chapter folder')
        for key in args.chapters or chapters:
            check(key in indexed, f'Unknown chapter {key}')
            result = validate_chapter(ROOT / 'chapters' / key)
            print(f'PASS {key}: {result[0]} objectives, {result[1]} placements, {result[2]} writes, {result[3]} audio events')
    except (OSError, ValueError, KeyError, TypeError) as exception:
        print(f'FAIL {exception}', file=sys.stderr)
        sys.exit(1)


if __name__ == '__main__':
    main()
