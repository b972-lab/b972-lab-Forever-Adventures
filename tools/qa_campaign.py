#!/usr/bin/env python3
"""Exercise every authored objective using a connected test client and a disposable localhost dedicated server."""
import argparse
import math
import os
from pathlib import Path
import re
import socket
import struct
import subprocess
import time

from assemble_chapters import ROOT, read
from validate_chapters import World, point


class Console:
    def __init__(self, port, password):
        self.socket = socket.create_connection(('127.0.0.1', port), timeout=20)
        self.stream = self.socket.makefile('rb')
        self.send(1, 3, password)
        if self.receive()[0] != 1:
            raise RuntimeError('Local test RCON rejected credentials')

    def send(self, request, kind, text):
        body = struct.pack('<ii', request, kind) + text.encode() + b'\0\0'
        self.socket.sendall(struct.pack('<i', len(body)) + body)

    def receive(self):
        size, = struct.unpack('<i', self.stream.read(4))
        payload = self.stream.read(size)
        return struct.unpack_from('<i', payload)[0], payload[8:-2].decode()

    def command(self, text):
        self.send(2, 2, text)
        result = self.receive()[1]
        print(f'{text} → {result.strip()}', flush=True)
        return result

    def close(self):
        self.stream.close()
        self.socket.close()


class Campaign:
    DIMENSION = 'forever_adventures:adventures'

    def __init__(self, session, player, chapter, display, console):
        self.session = session
        self.player = player
        self.chapter = chapter
        self.display = display
        self.console = console
        self.offset_x = (session & 255) * 512
        self.offset_z = (session >> 8) * 512

    def world_command(self, action):
        return self.console.command(f'execute in {self.DIMENSION} run {action}')

    def teleport(self, position, yaw=0, pitch=0):
        x, y, z = position
        result = self.world_command(f'tp {self.player} {self.offset_x + x + .5} {48 + y} {self.offset_z + z + .5} {yaw} {pitch}')
        if 'Teleported' not in result:
            raise RuntimeError(f'Could not position {self.player}')

    def interact(self, world, position, block):
        x, y, z = position
        for dx, dz, yaw in ((0, -2, 0), (0, 2, 180), (-2, 0, -90), (2, 0, 90),
                            (0, -3, 0), (0, 3, 180), (-3, 0, -90), (3, 0, 90)):
            stand = (x + dx, y, z + dz)
            midpoint = (x + (dx // 2 if dx > 0 else -((-dx) // 2)), y, z + (dz // 2 if dz > 0 else -((-dz) // 2)))
            if world.stand(*stand) and world.passable(*midpoint):
                self.teleport(stand, yaw, math.degrees(math.atan2(1.12, math.hypot(dx, dz))) if block else 0)
                time.sleep(.9)
                env = dict(os.environ, DISPLAY=self.display)
                subprocess.run([os.environ.get('FA_XDOTOOL', 'xdotool'), 'mousedown', '3'], env=env, check=True)
                time.sleep(.07)
                subprocess.run([os.environ.get('FA_XDOTOOL', 'xdotool'), 'mouseup', '3'], env=env, check=True)
                time.sleep(.35)
                return
        raise RuntimeError(f'No clear test viewpoint near {position}')

    def objective(self):
        result = self.console.command('fa admin list')
        found = re.search(rf'^#{self.session} {re.escape(self.chapter)} READY .* objective (\d+)\b', result, re.M)
        if not found:
            raise RuntimeError('Test session is missing or not ready')
        return int(found[1])

    def expect(self, expected):
        for _ in range(6):
            actual = self.objective()
            if actual >= expected:
                return
            time.sleep(.5)
        raise RuntimeError(f'Expected objective {expected}, reached {actual}')

    def run(self):
        folder = ROOT / 'chapters' / self.chapter
        story = read(folder / 'scenario.json')
        world = World(point(read(folder / 'manifest.json')['size']))
        for box in read(folder / 'layout.json'):
            world.apply(box)
        actors = {actor['id']: point(actor['at']) for actor in story['actors']}
        start = self.objective()
        for index, goal in enumerate(story['goals'], start=1):
            if index >= start:
                kind = goal['kind']
                x, y, z = point(goal['target'])
                if kind == 'talk':
                    self.interact(world, actors[goal['actor']], False)
                elif kind in {'combat', 'boss'}:
                    self.teleport(point(goal['checkpoint']))
                    time.sleep(2)
                    for enemy_index in range(len(goal['enemies'])):
                        tag = f'fa_enemy:{index - 1}:{enemy_index}'
                        self.world_command(f'kill @e[tag=fa_slot:{self.session},tag={tag}]')
                elif kind in {'reach', 'sustain'}:
                    self.teleport((x, y, z))
                    time.sleep(goal.get('seconds', 1) + 2)
                elif kind in {'sequence', 'attune', 'relay', 'linked_circuit'}:
                    switches = goal['switches']
                    if kind == 'linked_circuit':
                        circuit = goal['circuit']
                        candidates = {0: []}
                        for switch_index, effect in enumerate(circuit['effects']):
                            candidates.update({mask ^ effect: path + [switch_index] for mask, path in list(candidates.items())
                                               if mask ^ effect not in candidates})
                        switches = [switches[i] for i in candidates[circuit['desired']]]
                    for switch in switches:
                        self.interact(world, point(switch), True)
                else:
                    raise RuntimeError(f'Unsupported QA interaction {kind}')
                self.expect(index + 1)
                print(f'PASS {goal["id"]}', flush=True)
            for edit in goal.get('open', []):
                world.apply(edit)
        print(f'PASS complete assisted route for {self.chapter}', flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('chapter')
    parser.add_argument('session', type=int)
    parser.add_argument('player')
    parser.add_argument('display')
    parser.add_argument('--port', type=int, default=25585)
    args = parser.parse_args()
    if not re.fullmatch(r'[a-z0-9_]{1,64}', args.chapter) or not re.fullmatch(r'[A-Za-z0-9_]{1,16}', args.player):
        parser.error('Expected a stable chapter ID and a Minecraft test profile name')
    if not 1 <= args.session <= 65_535 or not args.display.startswith(':'):
        parser.error('Expected a valid session slot and local X11 display')
    console = Console(args.port, os.environ['FA_QA_RCON_PASSWORD'])
    try:
        Campaign(args.session, args.player, args.chapter, args.display, console).run()
    finally:
        console.close()


if __name__ == '__main__':
    main()
