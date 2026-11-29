"""Run the Kokoro v1.0 ONNX voice model with Misaki English phonemes."""
import json
import os
from pathlib import Path
import re
import wave

import numpy as np

PRONUNCIATION = {
    'Aldren': '[Aldren](/ˈɔldɹən/)',
    'Edrin': '[Edrin](/ˈɛdɹɪn/)',
    'Mara': '[Mara](/ˈmɑɹə/)',
    'Oren': '[Oren](/ˈɔɹən/)',
    'Thornmere': '[Thornmere](/ˈθɔɹnmɪɹ/)',
    'Crownkeep': '[Crownkeep](/kɹˈaʊnkiːp/)',
    'ferryman': '[ferryman](/ˈfɛɹimən/)',
    'wardstones': '[wardstones](/ˈwɔɹdstOnz/)',
    'wardstone': '[wardstone](/ˈwɔɹdstOn/)',
}


class NeuralVoice:
    def __init__(self):
        from misaki import en
        import onnxruntime
        reference = os.environ.get('FA_KOKORO_DIR')
        if not reference:
            raise ValueError('Set FA_KOKORO_DIR to the reviewed model directory. See ADVENTURE_AUTHORING.md.')
        asset = Path(reference)
        options = onnxruntime.SessionOptions()
        options.intra_op_num_threads = 3
        self.session = onnxruntime.InferenceSession(str(asset / 'kokoro.onnx'), options, providers=['CPUExecutionProvider'])
        names = {entry.name for entry in self.session.get_inputs()}
        if names != {'tokens','style','speed'}:
            raise ValueError(f'Unexpected Kokoro model inputs: {names}')
        self.voices = np.load(asset / 'voices.bin')
        self.vocab = json.loads((asset / 'config.json').read_text())['vocab']
        self.g2p = {british:en.G2P(trf=False, british=british, fallback=None) for british in (False,True)}

    def write(self, path, text, voice, speed):
        marked = re.sub(r'\b[A-Za-z]+\b', lambda word: PRONUNCIATION.get(word[0],word[0]), text)
        phonemes,_ = self.g2p[voice.startswith('b')](marked)
        if '❓' in phonemes:
            raise ValueError(f'Provide a phonetic spelling for an unrecognized word in {text!r}')
        tokens = [self.vocab[phone] for phone in phonemes if phone in self.vocab]
        if not tokens or len(tokens)>508:
            raise ValueError(f'Voice line exceeds the Kokoro token budget: {text!r}')
        result = self.session.run(None,{
            'tokens':np.array([[0,*tokens,0]],dtype=np.int64),
            'style':np.asarray(self.voices[voice][len(tokens)],dtype=np.float32),
            'speed':np.array([speed],dtype=np.float32),
        })[0].reshape(-1)
        if not result.size or not np.all(np.isfinite(result)):
            raise ValueError('Kokoro returned invalid samples')
        begin,end = np.flatnonzero(np.abs(result) > .004)[[0,-1]]
        result = result[max(0,begin-1200):end+3360]
        signal=np.pad(result, (1680, 2880))
        with wave.open(str(path),'wb') as stream:
            stream.setnchannels(1)
            stream.setsampwidth(2)
            stream.setframerate(24000)
            stream.writeframes((np.clip(signal,-1,1)*32767).astype('<i2').tobytes())
