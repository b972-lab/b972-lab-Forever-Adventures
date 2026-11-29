#!/usr/bin/env python3
"""Assemble the self-contained chapter folders into one resource/data pack."""
import argparse
import hashlib
import json
from pathlib import Path
import shutil

ROOT = Path(__file__).resolve().parents[1]
MOD = 'forever_adventures'


def read(path):
    with path.open(encoding='utf-8') as handle:
        return json.load(handle)


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2, ensure_ascii=False) + '\n', encoding='utf-8')


DEFINITION_FILES = ('manifest.json', 'layout.json', 'scenario.json')


def definition_digest(folder):
    return hashlib.sha256(b'\0'.join((folder / name).read_bytes() for name in DEFINITION_FILES)).hexdigest()


def copy_definition(folder, target):
    target.mkdir(parents=True, exist_ok=True)
    for name in DEFINITION_FILES:
        shutil.copyfile(folder / name, target / name)


def assemble(destination, include_proof=False):
    if destination.exists():
        shutil.rmtree(destination)
    assets = destination / 'assets' / MOD
    sounds = {}
    count = 0
    catalog = read(ROOT / 'chapters' / 'catalog.json')
    proof = {item['id'] for item in catalog if item.get('kind') == 'verification'}
    hidden = sorted(item['id'] for item in catalog if item.get('listed') is False and (include_proof or item['id'] not in proof))
    write(destination / 'data' / MOD / 'adventures' / 'visibility.json', hidden)
    for folder in sorted((ROOT / 'chapters').iterdir()):
        if not folder.is_dir() or folder.name in proof and not include_proof:
            continue
        chapter = read(folder / 'manifest.json')
        key = chapter['id']
        if key != folder.name:
            raise ValueError(f'Invalid stable chapter ID for {folder}')
        target = destination / 'data' / MOD / 'adventures' / key
        target.mkdir(parents=True)
        copy_definition(folder, target)
        if (folder / 'revisions').is_dir():
            for revision in sorted((folder / 'revisions').iterdir()):
                if not revision.is_dir():
                    continue
                digest = definition_digest(revision)
                if revision.name != digest or read(revision / 'manifest.json')['id'] != key:
                    raise ValueError(f'Invalid archived revision {revision}')
                copy_definition(revision, target / 'revisions' / digest)
        for source in (folder / 'assets').rglob('*'):
            if source.is_file() and source.name != 'sounds.json':
                path = assets / source.relative_to(folder / 'assets')
                if path.exists():
                    raise ValueError(f'Asset path collision at {path}')
                path.parent.mkdir(parents=True, exist_ok=True)
                shutil.copyfile(source, path)
        for sound, entry in read(folder / 'assets' / 'sounds.json').items():
            if not sound.startswith(key + '.') or sound in sounds:
                raise ValueError(f'Invalid sound name {sound}')
            sounds[sound] = entry
        count += 1
    write(assets / 'sounds.json', sounds)
    print(f'Assembled {count} chapters and {len(sounds)} sound events.')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('destination', type=Path)
    parser.add_argument('--include-proof', action='store_true')
    options = parser.parse_args()
    output_root = (ROOT / 'build').resolve()
    destination = options.destination.resolve()
    if output_root not in destination.parents:
        parser.error('destination must be a subdirectory of build/')
    assemble(destination, options.include_proof)
