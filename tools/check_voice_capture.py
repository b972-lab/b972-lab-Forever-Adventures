#!/usr/bin/env python3
"""Match an authored voice clip against a recording made by the game's OpenAL output."""
import argparse
import subprocess
import numpy as np

RATE = 11025


def decode(path, start=None, duration=None, recording=False):
    command = ['ffmpeg', '-nostdin', '-v', 'error']
    if recording:
        command.extend(['-ignore_length', '1'])
    if start is not None:
        command.extend(['-ss', str(start)])
    command.extend(['-i', path])
    if duration is not None:
        command.extend(['-t', str(duration)])
    command.extend(['-f', 'f32le', '-ac', '1', '-ar', str(RATE), 'pipe:1'])
    return np.frombuffer(subprocess.check_output(command), dtype='<f4').astype(np.float64)


def match(capture, clip):
    capture = np.diff(capture)
    clip = np.diff(clip)
    length = 1 << (len(capture) + len(clip) - 2).bit_length()
    cross = np.fft.irfft(np.fft.rfft(capture, length) * np.fft.rfft(clip[::-1], length), length)
    cross = cross[len(clip) - 1:len(capture)]
    energy = np.insert(np.cumsum(capture * capture), 0, 0.0)
    norm = np.sqrt(np.maximum((energy[len(clip):] - energy[:-len(clip)]) * np.dot(clip, clip), 1e-14))
    correlation = cross / norm
    offset = int(np.argmax(correlation))
    return offset / RATE, float(correlation[offset])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('recording')
    parser.add_argument('voice_clip')
    parser.add_argument('--from-seconds', type=float, default=0)
    parser.add_argument('--window', type=float, default=45)
    args = parser.parse_args()
    audio = decode(args.recording, args.from_seconds, args.window, recording=True)
    clip = decode(args.voice_clip, duration=2)
    if len(audio) < len(clip) or len(clip) < RATE:
        parser.error('Need a larger capture window and at least one second of reference speech')
    offset, correlation = match(audio, clip)
    print(f'Voice onset {args.from_seconds + offset:.3f} s into capture, correlation {correlation:.3f}')
    if correlation < .55:
        raise SystemExit('Voice match did not meet the verification threshold')


if __name__ == '__main__':
    main()
