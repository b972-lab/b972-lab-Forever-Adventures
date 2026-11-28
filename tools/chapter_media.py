#!/usr/bin/env python3
"""Render original chapter dialogue and scores. Requires Kokoro for new narration, ffmpeg, ffprobe and NumPy."""
import argparse
import os
import subprocess
import tempfile
import wave

import numpy as np
from assemble_chapters import ROOT, MOD, read, write
from author_chapter import load_author

SAMPLE_RATE = 22050


def run(*args):
    subprocess.run(args, check=True, stdout=subprocess.DEVNULL)


def dialogue_lines(node):
    if isinstance(node, dict):
        if {'speaker', 'text', 'voice', 'ticks'} <= node.keys():
            yield node
        else:
            for child in node.values():
                yield from dialogue_lines(child)
    elif isinstance(node, list):
        for child in node:
            yield from dialogue_lines(child)


def ambient(path, chapter, recipe):
    # Six eight-second phrases. Spare, overlapping tones leave room for dialogue.
    rng = np.random.default_rng(431 if chapter == 'forgotten_kingdom' else 863)
    tones = [(38, 45, 50, 57), (34, 41, 46, 53), (36, 43, 48, 55), (33, 45, 52, 57)] if chapter == 'forgotten_kingdom' else [
        (45, 52, 57, 64), (41, 48, 55, 60), (48, 55, 60, 67), (43, 50, 57, 62)
    ]
    if recipe is not None:
        tones = recipe['chords']
        rng = np.random.default_rng(recipe['seed'])
    texture = recipe.get('bell', .22) if recipe is not None else .22
    signal = np.zeros(SAMPLE_RATE * 48)
    for phrase, index in enumerate((0, 1, 2, 3, 1, 0)):
        start = phrase * 8
        for layer, pitch in enumerate(tones[index]):
            offset = start + layer * .45
            seconds = min(7.7, 48 - offset)
            t = np.arange(int(seconds * SAMPLE_RATE)) / SAMPLE_RATE
            f = 440 * 2 ** ((pitch - 69) / 12)
            a = np.minimum(t / 1.4, 1) * np.minimum((seconds - t) / 1.8, 1)
            phase = rng.random() * 6.283
            tone = np.sin(2 * np.pi * f * t + phase) + .28 * np.sin(4 * np.pi * f * 1.002 * t)
            tone += .08 * np.sin(6 * np.pi * f * t)
            tremolo = .91 + .09 * np.sin(t * (1.3 + layer * .38))
            begin = int(offset * SAMPLE_RATE)
            signal[begin:begin + len(tone)] += .055 * a * tremolo * tone / (1 + .28 * layer)
        for beat in (1, 3.5, 6):
            t = np.arange(int(1.5 * SAMPLE_RATE)) / SAMPLE_RATE
            f = 440 * 2 ** ((tones[index][3] + int(rng.choice((12, 12, 19))) - 69) / 12)
            pluck = (np.sin(2 * np.pi * f * t) + texture * np.sin(2 * np.pi * f * 2.98 * t)) * np.exp(-5 * t)
            pluck *= np.minimum(1, 140 * t)
            begin = int((start + beat) * SAMPLE_RATE)
            signal[begin:begin + len(t)] += .043 * pluck
    with wave.open(str(path), 'wb') as wav:
        wav.setnchannels(1)
        wav.setsampwidth(2)
        wav.setframerate(SAMPLE_RATE)
        wav.writeframes((np.clip(signal, -1, 1) * 32767).astype('<i2').tobytes())


def generate(chapter):
    folder = ROOT / 'chapters' / chapter
    manifest = read(folder / 'manifest.json')
    story = read(folder / 'scenario.json')
    target = folder / 'assets' / 'sounds' / chapter
    target.mkdir(parents=True, exist_ok=True)
    bank = folder / 'assets' / 'sounds.json'
    existing = read(bank) if bank.exists() else {}
    assets = {}
    pinned = {}
    author = load_author(folder)
    voices = author.get('VOICES', {})
    neural = None
    archive = folder / 'revisions'
    if archive.is_dir():
        for revision in (path for path in archive.iterdir() if path.is_dir()):
            archived = read(revision / 'scenario.json')
            for line in dialogue_lines([read(revision / 'manifest.json'), archived]):
                pinned[line['voice']] = line
            required = {line['voice'] for line in dialogue_lines([read(revision / 'manifest.json'), archived])}
            required.add(archived['score'])
            required.update((archived.get('music') or {}).values())
            required.discard(None)
            for voice in required:
                event = f'{chapter}.{voice}'
                if event in existing:
                    assets[event] = existing[event]
    seen = {}
    with tempfile.TemporaryDirectory() as directory:
        wav = os.path.join(directory, 'sound.wav')
        for line in dialogue_lines([manifest, story]):
            key = line['voice']
            earlier = seen.get(key)
            if earlier:
                if (earlier['speaker'], earlier['text']) != (line['speaker'], line['text']):
                    raise ValueError(f'Voice ID reused for two different lines: {key}')
                line['ticks'] = earlier['ticks']
                continue
            seen[key] = line
            event = f'{chapter}.{key}'
            path = target / (key + '.ogg')
            if key in pinned:
                if (line['speaker'], line['text']) != (pinned[key]['speaker'], pinned[key]['text']) or event not in assets or not path.is_file():
                    raise ValueError(f'Pinned dialogue must keep its existing recording: {key}')
                line['ticks'] = pinned[key]['ticks']
                continue
            if neural is None:
                from neural_voice import NeuralVoice
                neural = NeuralVoice()
            voice, speed = voices.get(line['speaker'], ('af_heart', .97))
            neural.write(wav, line['text'], voice, speed)
            run('ffmpeg', '-nostdin', '-loglevel', 'error', '-y', '-i', wav, '-ar', '24000', '-ac', '1',
                '-af', 'loudnorm=I=-18:TP=-2:LRA=6', '-c:a', 'libvorbis', '-q:a', '5', str(path))
            duration = float(subprocess.check_output([
                'ffprobe', '-v', 'error', '-show_entries', 'format=duration', '-of', 'csv=p=0', str(path)
            ]))
            line['ticks'] = max(20, int(duration * 20) + 3)
            assets[f'{chapter}.{key}'] = {'sounds': [f'{MOD}:{chapter}/{key}']}
        scores = {story.get('score'), *(story.get('music') or {}).values()} - {None}
        for key in sorted(scores):
            if f'{chapter}.{key}' in assets:
                continue
            ambient(wav, chapter, author.get('SCORES', {}).get(key, author.get('MUSIC')))
            run('ffmpeg', '-nostdin', '-loglevel', 'error', '-y', '-i', wav,
                '-c:a', 'libvorbis', '-q:a', '4', str(target / (key + '.ogg')))
            story['scoreTicks'] = 960
            assets[f'{chapter}.{key}'] = {'sounds': [{'name': f'{MOD}:{chapter}/{key}', 'stream': True}]}
    write(folder / 'manifest.json', manifest)
    write(folder / 'scenario.json', story)
    write(bank, assets)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('chapter')
    generate(parser.parse_args().chapter)
