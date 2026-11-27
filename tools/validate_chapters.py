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
PASSABLE = {'air', 'cave_air', 'torch', 'soul_torch', 'lantern', 'soul_lantern', 'fern', 'short_grass', 'tall_grass', 'oxeye_daisy', 'azure_bluet', 'poppy', 'red_carpet', 'brown_carpet'}
KNOWN_MECHANICS = {'talk', 'reach', 'combat', 'boss', 'sequence', 'attune', 'sustain', 'relay', 'linked_circuit'}
SWITCH_MECHANICS = {'sequence', 'attune', 'relay', 'linked_circuit'}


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

    def inside(self, coords):
        return all(0 <= value < bound for value, bound in zip(coords, self.size, strict=True))

    def apply(self, box):
        start, end = map(point, (box['from'], box['to']))
        check(self.inside(start) and self.inside(end) and all(a <= b for a, b in zip(start, end)), f'Invalid layout box {box}')
        check(re.fullmatch(r'minecraft:[a-z0-9_]+(?:\[[a-z0-9_=,]+\])?|forever_adventures:(?:wardstone|gate_winch)', box['block']), f'Invalid block selector {box["block"]}')
        material = box['block'].split(':', 1)[1].split('[', 1)[0]
        check(material not in {'sand', 'red_sand', 'gravel', 'anvil', 'chipped_anvil', 'damaged_anvil', 'dragon_egg'} and not material.endswith('_concrete_powder'), f'Unsafe layout block {material}')
        for x in range(start[0], end[0] + 1):
            for y in range(start[1], end[1] + 1):
                for z in range(start[2], end[2] + 1):
                    self.blocks[x, y, z] = material
        return prod(b - a + 1 for a, b in zip(start, end, strict=True))

    def passable(self, x, y, z):
        return self.blocks.get((x, y, z), 'air') in PASSABLE

    def stand(self, x, y, z):
        return (self.inside((x, y, z)) and y >= 1 and not self.passable(x, y - 1, z)
                and self.passable(x, y, z) and self.passable(x, y + 1, z))

    def reachable(self, start):
        check(self.stand(*start), f'Invalid checkpoint floor or headroom at {start}')
        visited = {start}
        queue = deque((start,))
        while queue:
            x, y, z = queue.popleft()
            for dx, dz in ((0, 1), (0, -1), (1, 0), (-1, 0)):
                for dy in (0, 1, -1):
                    target = (x + dx, y + dy, z + dz)
                    if target in visited or not self.stand(*target):
                        continue
                    # Head clearance for a one-block rise or drop.
                    if dy == 1 and not self.passable(x, y + 2, z):
                        continue
                    if dy == -1 and not self.passable(x + dx, y + 1, z + dz):
                        continue
                    visited.add(target)
                    queue.append(target)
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
        for line in lines([definition, scenario]):
            check(20 <= line['ticks'] <= 600 and len(line['text']) <= 300, f'Invalid line timing in {line["voice"]}')
            voice = line['voice']
            meaning = line['speaker'], line['text']
            check(voice not in clips or clips[voice] == meaning,
                  f'Voice {voice} changed across revisions. Choose a new voice ID for revised dialogue.')
            clips[voice] = meaning
    check(clips and None not in scores, 'Voices and score are required for full chapters')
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
    looks = {actor['look'] for actor in story['actors']} | {manifest['portal']['look']}
    looks |= {enemy['look'] for goal in story['goals'] for enemy in goal.get('enemies', []) if 'look' in enemy}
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


def validate_boss(moves):
    phases = moves['phases']
    check(1 <= len(phases) <= 5 and phases[0]['healthAtMost'] == 1, 'Invalid boss opening phase')
    upper = 2
    for phase in phases:
        limit, attacks = phase['healthAtMost'], phase['attacks']
        check(0 < limit < upper and 1 <= len(attacks) <= 8, 'Invalid boss phase')
        upper = limit
        for attack in attacks:
            kind, cooldown, windup, width = (attack[k] for k in ('kind','cooldown','windup','width'))
            check(kind in ('fan','burst','mark','lane') and 40 <= cooldown <= 600 and cooldown % 10 == 0
                  and 20 <= windup < cooldown and windup % 10 == 0 and 2 <= attack['range'] <= 16
                  and 0 < attack['damage'] <= 20 and 0 < len(attack['warning']) <= 130, 'Invalid boss attack')
            check(15 <= width <= 67 if kind == 'fan' else 1 <= width <= 5 if kind == 'lane' else width == 0,
                  'Invalid boss attack width')


def validate_chapter(folder):
    manifest, story, layout, cases = [read(folder / f'{name}.json') for name in ('manifest', 'scenario', 'layout', 'tests')]
    check(manifest['id'] == folder.name and IDENTIFIER.fullmatch(folder.name), 'Folder and stable ID must agree')
    check(manifest['schema'] == 1 and manifest['inventory'] in {'keep', 'temporary', 'empty'}, 'Unknown schema or inventory policy')
    size = point(manifest['size'])
    check(8 <= size[0] <= 160 and 4 <= size[1] <= 80 and 8 <= size[2] <= 160, 'World size is outside engine limits')
    world = World(size)
    operations = sum(world.apply(box) for box in layout)
    check(0 < operations <= 360_000, 'Layout exceeds write budget')
    current = point(manifest['start'])
    actors = {actor['id']: actor for actor in story['actors']}
    check(len(actors) == len(story['actors']), 'Duplicate actors')
    check(story['goals'], 'Missing objectives')
    goals = [goal['id'] for goal in story['goals']]
    check(goals == cases['expectedObjectiveOrder'], 'Objective sequence changed from the chapter regression fixture')
    check(len(set(goals)) == len(goals), 'Duplicate objective ID')
    check(cases['minimumSecrets'] <= len(story['secrets']), 'A hidden discovery was lost')
    check(cases['expectedTrophy'] == story['trophy'], 'Trophy identity changed')
    labels = set()
    for goal in story['goals']:
        kind = goal['kind']
        check(kind in KNOWN_MECHANICS, f'Unknown mechanic in {goal["id"]}')
        reachable = world.reachable(current)
        target = point(goal['target'])
        check(next_to(reachable, target, 3), f'{goal["id"]} target is unreachable at {target}')
        checkpoint = point(goal['checkpoint'])
        check(checkpoint in reachable, f'{goal["id"]} checkpoint is unreachable at {checkpoint}')
        if kind == 'talk':
            position = point(actors[goal['actor']]['at'])
            check(world.stand(*position) and next_to(reachable, position), f'{goal["id"]} actor is unreachable')
        if kind in SWITCH_MECHANICS:
            check(goal['switches'], f'{goal["id"]} requires a switch')
            switches = [point(value) for value in goal['switches']]
            if goal.get('labels') is not None:
                check(kind == 'attune' and len(goal['labels']) == len(switches) and all(0 < len(name) <= 40 for name in goal['labels']),
                      'Labeled controls must match attune switches')
                for pos in switches:
                    check(pos not in labels and world.blocks.get(pos) in {'wardstone','gate_winch'}, f'Invalid control block at {pos}')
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
            frames = goal['cutscene']['frames']
            check(len(frames) >= 2 and frames[0]['tick'] == 0, 'Cutscene requires at least two keyframes starting at 0')
            check(all(a['tick'] < b['tick'] for a, b in zip(frames, frames[1:])), 'Cutscene keyframes must increase in time')
            for a, b in zip(frames, frames[1:]):
                for step in range(17):
                    x, y, z = (int(a[axis] + step / 16 * (b[axis] - a[axis])) for axis in 'xyz')
                    check(world.inside((x, y, z)) and world.passable(x, y, z), f'Camera collides at {(x, y, z)}')
        if goal.get('boss'):
            validate_boss(goal['boss'])
        for enemy in goal.get('enemies', []):
            position = point(enemy['at'])
            check(world.stand(*position) and position in reachable, f'{goal["id"]}: unsafe enemy spawn at {position}')
        for change in goal.get('open', []):
            check(change['block'] == 'minecraft:air', 'Door scripts must clear blocks')
            world.apply(change)
        current = checkpoint
    check(labels == {pos for pos, block in world.blocks.items() if block in {'wardstone','gate_winch'}},
          'Each custom control needs exactly one labeled objective')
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
