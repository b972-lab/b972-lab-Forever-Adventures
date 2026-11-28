#!/usr/bin/env python3
"""Generate authored structure placements, manifest, scenario and chapter illustration."""
import argparse
import runpy
import sys
from assemble_chapters import ROOT, write
from collections import defaultdict


def point(xyz):
    return dict(zip(('x', 'y', 'z'), xyz, strict=True))


def identifier(title):
    result = ''.join(ch if ch.isascii() and ch.isalnum() else ' ' for ch in title.lower())
    return '_'.join(result.split())


def voice(key, speaker, text):
    return {'speaker': speaker, 'text': text, 'voice': key, 'ticks': 40}


class Layout:
    def __init__(self):
        self.boxes = []

    def box(self, start, end, block):
        block = block if ':' in block else 'minecraft:' + block
        self.boxes.append({'from': point(start), 'to': point(end), 'block': block})

    def block(self, xyz, block):
        self.box(xyz, xyz, block)

    def column(self, x, base, z, top, block):
        self.box((x, base, z), (x, top, z), block)

    def pedestal(self, xyz, base, top):
        x, y, z = xyz
        self.block((x, y - 1, z), base)
        self.block(xyz, top)

    def import_structure(self, path, origin, rotation=0, include_air=False):
        from structure_import import load_structure
        for (x, y, z), block in load_structure(path, rotation, include_air).items():
            self.block((origin[0] + x, origin[1] + y, origin[2] + z), block)

    def compact(self):
        """Resolve overlaps in a bounded world and merge identical horizontal spans."""
        rows = defaultdict(dict)
        for placement in self.boxes:
            a, b, block = placement['from'], placement['to'], placement['block']
            for y in range(a['y'], b['y'] + 1):
                for z in range(a['z'], b['z'] + 1):
                    rows[y, z].update((x, block) for x in range(a['x'], b['x'] + 1))
        spans = defaultdict(list)
        for (y, z), row in sorted(rows.items()):
            first = previous = -2
            material = None
            for x, block in [*sorted(row.items()), (10**9, None)]:
                if x != previous + 1 or material != block:
                    if material is not None:
                        spans[y, first, previous, material].append(z)
                    first, material = x, block
                previous = x
        plates = defaultdict(list)
        for (y, x1, x2, block), values in spans.items():
            first = previous = values[0]
            for z in [*values[1:], 10**9]:
                if z != previous + 1:
                    plates[x1, x2, first, previous, block].append(y)
                    first = z
                previous = z
        self.boxes = []
        for (x1, x2, z1, z2, block), values in plates.items():
            values.sort()
            first = previous = values[0]
            for y in [*values[1:], 10**9]:
                if y != previous + 1:
                    self.box((x1, first, z1), (x2, previous, z2), block)
                    first = y
                previous = y

    def tree(self, x, y, z, height, wood):
        self.column(x, y, z, y + height, f'{wood}_log')
        for dy, radius in ((-2, 2), (-1, 2), (0, 1), (1, 0)):
            for dx in range(-radius, radius + 1):
                for dz in range(-radius, radius + 1):
                    if abs(dx) + abs(dz) > radius + 1 or dy <= 0 and dx == dz == 0:
                        continue
                    self.block((x + dx, y + height + dy, z + dz), f'{wood}_leaves[persistent=true]')


class Chapter:
    def __init__(self, key, size):
        self.key = key
        self.size = size
        self.voice_prefix = ''
        self.metadata = None
        self.scenario = {'actors': [], 'goals': [], 'secrets': []}

    def manifest(self, title, summary, start, npc, look, particle, sound, invitation, requires=None, max_players=5,
                 inventory='keep', equipment=None, scaling=None):
        self.metadata = {
            'schema': 1, 'id': self.key, 'title': title, 'summary': summary, 'requires': requires,
            'maxPlayers': max_players, 'size': point(self.size), 'start': point(start), 'inventory': inventory,
            'portal': {'npc': npc, 'look': look, 'invitation': invitation, 'particle': 'minecraft:' + particle,
                       'sound': 'minecraft:' + sound, 'seconds': 135, 'voice': voice(self.voice_prefix + 'portal', npc, invitation)}
        }

        if equipment is not None:
            self.metadata['equipment'] = equipment
        if scaling is not None:
            self.metadata['scaling'] = scaling

    def actor(self, key, name, look, xyz, greeting=None, lore=None, companion=False, shop=None, first_objective=None):
        self.scenario['actors'].append({
            'id': key, 'name': name, 'look': look, 'at': point(xyz), 'companion': companion,
            'greeting': voice(self.voice_prefix + key + '_greeting', name, greeting) if greeting else None,
            'lore': voice(self.voice_prefix + key + '_lore', name, lore) if lore else None
        })
        if first_objective is not None:
            self.scenario['actors'][-1]['firstObjective'] = first_objective
        if shop is not None:
            self.scenario['actors'][-1]['shop'] = shop

    def goal(self, title, kind, target, checkpoint, hint, **fields):
        key = fields.pop('id', identifier(title))
        goal = {'id': key, 'title': title, 'kind': kind, 'target': point(target),
                'checkpoint': point(checkpoint), 'hint': hint}
        for field, value in fields.items():
            if field in ('cue', 'outcome'):
                goal[field] = voice(self.voice_prefix + key + '_' + field, *value)
            elif field == 'switches':
                goal[field] = [point(location) for location in value]
            elif field == 'enemies':
                goal[field] = [dict(enemy, at=point(enemy['at'])) for enemy in value]
            elif field == 'circuit':
                goal[field] = dict(value, indicators=[dict(signal, at=point(signal['at'])) for signal in value['indicators']])
            elif field == 'decorate':
                goal[field] = [dict(edit, at=point(edit['at'])) for edit in value]
            elif field == 'open':
                goal[field] = [{'from': point(box['from']), 'to': point(box['to']), 'block': 'minecraft:' + box['block']} for box in value]
            else:
                goal[field] = value
        self.scenario['goals'].append(goal)

    def secret(self, key, xyz, name, speaker, clue):
        self.scenario['secrets'].append({'id': key, 'at': point(xyz), 'name': name, 'clue': voice(self.voice_prefix + key, speaker, clue)})

    def finish(self, trophy, score):
        self.scenario.update(trophy=trophy, score=score, scoreTicks=960)


def load_author(folder):
    """Run a chapter recipe with its local companion modules available."""
    sys.path.insert(0, str(folder))
    try:
        return runpy.run_path(str(folder / 'author.py'))
    finally:
        sys.path.pop(0)


def generate(key):
    folder = ROOT / 'chapters' / key
    source = load_author(folder)
    if key != source['ID']:
        raise ValueError(f'Authoring ID differs from folder: {key}')
    layout = Layout()
    chapter = Chapter(key, source['SIZE'])
    source['build'](layout)
    if source.get('COMPACT_LAYOUT'):
        layout.compact()
    chapter.voice_prefix = source.get('VOICE_PREFIX', '')
    source['story'](chapter)
    write(folder / 'manifest.json', chapter.metadata)
    write(folder / 'layout.json', layout.boxes)
    write(folder / 'scenario.json', chapter.scenario)
    if 'navigation' in source:
        write(folder / 'navigation.json', source['navigation']())
    if 'architecture' in source:
        write(folder / 'architecture.json', source['architecture']())
    if 'tests' in source:
        write(folder / 'tests.json', source['tests'](chapter))
    artwork = folder / 'assets' / 'textures' / 'chapter' / (key + '.png')
    artwork.parent.mkdir(parents=True, exist_ok=True)
    source['artwork']().save(artwork)
    if 'actor_assets' in source:
        source['actor_assets'](folder / 'assets')
    print(f'Generated {key} with {len(layout.boxes)} placements and {len(chapter.scenario["goals"])} objectives.')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('chapter')
    generate(parser.parse_args().chapter)
