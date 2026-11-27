#!/usr/bin/env python3
"""Generate the four original humanoid skins at the vanilla player UV layout."""
from pathlib import Path
from PIL import Image, ImageDraw
import random

OUT = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/forever_adventures/textures/entity/actor'
PALETTES = {
    'knight': ('#c68d68', '#a5b0bd', '#405774', '#ceab64'),
    'survivor': ('#9f664a', '#b28760', '#59423a', '#ebc584'),
    'astronomer': ('#a8755a', '#58639d', '#241e4d', '#80d6e0'),
    'keeper': ('#d2a377', '#368e89', '#233b52', '#f0cb7d'),
}

def make_skin(colors, key):
    skin, coat, trousers, trim = colors
    image = Image.new('RGBA', (64, 64))
    draw = ImageDraw.Draw(image)
    draw.rectangle((0, 0, 31, 15), fill=skin)
    draw.rectangle((0, 0, 31, 9), fill=trousers)
    draw.rectangle((8, 8, 15, 9), fill=coat)
    draw.rectangle((8, 11, 15, 11), fill='#312138')
    for x in (9, 14):
        draw.point((x, 11), fill=trim)
    draw.line((10, 14, 13, 14), fill='#5c3341')
    for x, y, width in ((16, 16, 24), (40, 16, 16), (32, 48, 16)):
        draw.rectangle((x, y, x + width - 1, y + 15), fill=coat)
        draw.line((x, y + 5, x + width - 1, y + 5), fill=trim)
        draw.line((x, y + 12, x + width - 1, y + 12), fill=trousers)
    for x, y in ((0, 16), (16, 48)):
        draw.rectangle((x, y, x + 15, y + 15), fill=trousers)
        draw.line((x, y + 10, x + 15, y + 10), fill=trim)
        draw.rectangle((x, y + 13, x + 15, y + 15), fill='#202030')
    draw.polygon(((23, 21), (27, 25), (23, 29), (19, 25)), fill=trim)
    draw.point((23, 25), fill='#fff1cb')
    rng = random.Random(key)
    for _ in range(300):
        x, y = rng.randrange(64), rng.randrange(64)
        r, g, b, a = image.getpixel((x, y))
        if not a:
            continue
        n = rng.choice((-10, -4, 4, 9))
        image.putpixel((x, y), tuple(max(0, min(255, channel + n)) for channel in (r, g, b)) + (a,))
    return image

if __name__ == '__main__':
    OUT.mkdir(parents=True, exist_ok=True)
    for name, colors in PALETTES.items():
        make_skin(colors, name).save(OUT / f'{name}.png')
