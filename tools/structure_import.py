"""Import bounded block-only Java structure NBT and Sponge v2/v3 schematics."""
from math import prod
from pathlib import Path
import re

MAX_INPUT = 16 * 1024 * 1024
MAX_VOLUME = 360_000
AIR = {'minecraft:air', 'minecraft:cave_air', 'minecraft:void_air', 'minecraft:structure_void'}
DIRECTIONS = ('north', 'east', 'south', 'west')
BLOCK = re.compile(r'minecraft:[a-z0-9_]+(?:\[[a-z0-9_=,]+\])?')


def write_java_structure(path, blocks):
    """Export an original block plan for reuse as a vanilla Java template."""
    import nbtlib as nbt
    if not blocks or any(min(pos) < 0 or not BLOCK.fullmatch(state) for pos, state in blocks.items()):
        raise ValueError('Java template requires nonnegative coordinates and valid block states')
    size = dimensions(max(pos[i] for pos in blocks) + 1 for i in range(3))
    states = sorted(set(blocks.values()))
    indexes = {state: i for i, state in enumerate(states)}
    palette = []
    for state in states:
        name, _, properties = state.partition('[')
        entry = nbt.Compound({'Name': nbt.String(name)})
        if properties:
            entry['Properties'] = nbt.Compound({
                key: nbt.String(value) for key, value in
                (prop.split('=', 1) for prop in properties[:-1].split(','))
            })
        palette.append(entry)
    nbt.File({
        'DataVersion': nbt.Int(3955),
        'size': nbt.List[nbt.Int](size),
        'palette': nbt.List[nbt.Compound](palette),
        'blocks': nbt.List[nbt.Compound]([
            nbt.Compound({'pos': nbt.List[nbt.Int](pos), 'state': nbt.Int(indexes[state])})
            for pos, state in sorted(blocks.items())
        ]),
        'entities': nbt.List[nbt.Compound]([]),
    }).save(path, gzipped=True)


def dimensions(size):
    result = tuple(map(int, size))
    if len(result) != 3 or any(n <= 0 or n > 160 for n in result) or prod(result) > MAX_VOLUME:
        raise ValueError('Structure dimensions exceed the adventure import bounds')
    return result


def vanilla(root):
    sizes = dimensions(root['size'])
    if root.get('entities') or 'palettes' in root:
        raise ValueError('Vanilla structure must contain one palette and no entities')
    palette = []
    for entry in root['palette']:
        properties = ','.join(f'{k}={v}' for k, v in sorted(entry.get('Properties', {}).items()))
        palette.append(str(entry['Name']) + (f'[{properties}]' if properties else ''))
    for item in root['blocks']:
        coords = tuple(map(int, item['pos']))
        if len(coords) != 3 or any(not 0 <= pos < n for pos, n in zip(coords, sizes)) or item.get('nbt'):
            raise ValueError('Structure has an invalid position or block entity data')
        state = int(item['state'])
        if not 0 <= state < len(palette):
            raise ValueError('Invalid structure palette index')
        yield coords, palette[state]


def palette_ids(data):
    result = shift = 0
    for value in data:
        value = int(value) & 255
        result |= (value & 127) << shift
        if value & 128:
            shift += 7
            if shift >= 35:
                raise ValueError('Invalid Sponge palette VarInt')
        else:
            yield result
            result = shift = 0
    if shift:
        raise ValueError('Truncated Sponge palette VarInt')


def sponge(root):
    version = int(root.get('Version', 0))
    if version not in (2, 3):
        raise ValueError('Use Sponge schematic version 2 or 3 or a Java structure NBT file')
    w, h, l = dimensions(root[k] for k in ('Width', 'Height', 'Length'))
    blocks = root['Blocks'] if version == 3 else root
    if root.get('Entities') or blocks.get('BlockEntities') or 'Biomes' in root or 'BiomeData' in root:
        raise ValueError('Remove entities, block entities and biome overrides before importing')
    palette = {int(value): str(state) for state, value in blocks['Palette'].items()}
    if len(palette) != len(blocks['Palette']):
        raise ValueError('Duplicate schematic palette index')
    indexes = list(palette_ids(blocks['Data' if version == 3 else 'BlockData']))
    if len(indexes) != w*h*l:
        raise ValueError('Sponge block stream length does not match its dimensions')
    for i, state in enumerate(indexes):
        if state not in palette:
            raise ValueError('Unknown Sponge palette index')
        yield (i % w, i // (w*l), (i // w) % l), palette[state]


def rotate_state(state, turns, mirror=False):
    block, bracket, values = state.partition('[')
    if not bracket or not turns and not mirror:
        return state
    rotated = {name: DIRECTIONS[((-i if mirror else i)+turns)%4] for i,name in enumerate(DIRECTIONS)}
    properties = {}
    for field in values.rstrip(']').split(','):
        key, value = field.split('=')
        if key == 'facing':
            value = rotated.get(value, value)
        elif key == 'axis' and turns%2 and value in ('x','z'):
            value = 'x' if value == 'z' else 'z'
        elif key == 'rotation':
            value = str((int(value)*(-1 if mirror else 1)+4*turns)%16)
        elif key == 'shape':
            if value.startswith('ascending_'):
                value = 'ascending_' + rotated[value[10:]]
            elif value in ('north_south','east_west') and turns%2:
                value = 'east_west' if value == 'north_south' else 'north_south'
            elif value in ('north_east','north_west','south_east','south_west'):
                a,b = (rotated[direction] for direction in value.split('_'))
                value = '_'.join(sorted((a,b), key=lambda direction: direction not in ('north','south')))
            elif mirror and value.endswith(('_left','_right')):
                prefix,side=value.rsplit('_',1)
                value=prefix+('_right' if side=='left' else '_left')
        elif mirror and key == 'hinge' and value in ('left','right'):
            value = 'right' if value == 'left' else 'left'
        properties[rotated.get(key,key)] = value
    return block+'['+','.join(f'{k}={v}' for k,v in sorted(properties.items()))+']'


def rotate_offset(coords, rotation, mirror=False):
    x,y,z = coords
    if mirror:
        x=-x
    for _ in range(rotation//90):
        x,z = -z,x
    return x,y,z


def load_structure(path, rotation=0, include_air=False, mirror=False):
    import nbtlib
    path = Path(path)
    if rotation not in (0,90,180,270):
        raise ValueError('Choose rotation 0, 90, 180 or 270 degrees clockwise')
    if path.suffix.lower() not in ('.nbt','.schem') or path.stat().st_size > MAX_INPUT:
        raise ValueError('Use a Java .nbt or Sponge .schem no larger than 16 MiB')
    import gzip
    import io
    with path.open('rb') as source:
        compressed = source.read(2) == b'\x1f\x8b'
        source.seek(0)
        stream = gzip.GzipFile(fileobj=source) if compressed else source
        with stream:
            data = stream.read(MAX_INPUT+1)
    if len(data)>MAX_INPUT:
        raise ValueError('Decompressed structure exceeds 16 MiB')
    root = nbtlib.File.parse(io.BytesIO(data))
    source = sponge(root.get('Schematic',root)) if path.suffix.lower()=='.schem' else vanilla(root)
    output = {}
    seen = set()
    for (x,y,z), block in source:
        if not BLOCK.fullmatch(block):
            raise ValueError(f'Unsupported imported block state {block}')
        if (x,y,z) in seen:
            raise ValueError('Structure repeats a block position')
        seen.add((x,y,z))
        if block in AIR:
            if not include_air or block=='minecraft:structure_void':
                continue
            block='minecraft:air'
        output[rotate_offset((x,y,z),rotation,mirror)] = rotate_state(block,rotation//90,mirror)
    if not output:
        raise ValueError('Structure does not contain any importable blocks')
    return output
