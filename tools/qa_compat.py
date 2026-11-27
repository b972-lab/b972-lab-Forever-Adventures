#!/usr/bin/env python3
"""Record or compare durable player fields on a disposable localhost test server."""
import argparse
import json
import os
from pathlib import Path
import re

from qa_campaign import Console

FIELDS = (
    'Dimension', 'Inventory', 'SelectedItemSlot', 'XpP', 'XpLevel', 'XpTotal', 'playerGameType',
    '"neoforge:attachments"', 'NeoForgeData.ForeverAdventuresInventory',
)
DATA_MARKER = ' has the following entity data: '


def read_state(console, player):
    result = {}
    for field in FIELDS:
        output = console.command(f'data get entity {player} {field}').strip()
        if DATA_MARKER in output:
            result[field] = output.split(DATA_MARKER, 1)[1]
        elif output.startswith('Found no elements matching '):
            result[field] = None
        else:
            raise ValueError(f'Could not read {field} for {player}: {output}')
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('action', choices=['record', 'compare'])
    parser.add_argument('player')
    parser.add_argument('snapshot', type=Path)
    parser.add_argument('--port', type=int, required=True)
    args = parser.parse_args()
    if not re.fullmatch(r'[a-zA-Z0-9_]{1,16}', args.player):
        parser.error('Expected an exact test profile name')
    console = Console(args.port, os.environ['FA_QA_RCON_PASSWORD'])
    try:
        state = read_state(console, args.player)
    finally:
        console.close()
    if args.action == 'record':
        args.snapshot.write_text(json.dumps(state, indent=2) + '\n')
        return
    previous = json.loads(args.snapshot.read_text())
    differences = [field for field in FIELDS if state[field] != previous[field]]
    if differences:
        raise SystemExit('Player data changed: ' + ', '.join(differences))
    print('PASS exact match for all recorded player fields')


if __name__ == '__main__':
    main()
