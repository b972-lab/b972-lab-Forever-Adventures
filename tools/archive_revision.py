#!/usr/bin/env python3
"""Archive the exact chapter definition used by existing sessions before editing it."""
import argparse
from assemble_chapters import ROOT, copy_definition, definition_digest, read


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('chapter')
    options = parser.parse_args()
    keys = {chapter['id'] for chapter in read(ROOT / 'chapters' / 'catalog.json')}
    if options.chapter not in keys:
        parser.error('chapter must exist in the catalog')
    folder = ROOT / 'chapters' / options.chapter
    revision = definition_digest(folder)
    destination = folder / 'revisions' / revision
    copy_definition(folder, destination)
    print(f'Archived {folder.name} at {revision}.')


if __name__ == '__main__':
    main()
