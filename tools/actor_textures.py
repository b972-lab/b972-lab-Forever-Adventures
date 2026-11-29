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

# Core combat looks are available in every chapter. Cuboids share the existing actor rig.
COMBAT = {
    'guard': (('#9a8074','#4a5060','#292c38','#d1745d'),
              (('body', -5, 0, 2, 10, 11, 1), ('head', -4, -8, -4, 8, 2, 8))),
    'archer': (('#8e776c','#596249','#34352b','#e0b767'),
               (('body', -3, 0, 2, 4, 13, 2), ('head', -5, -10, -5, 10, 3, 10))),
    'heavy': (('#93837e','#545e69','#32303b','#d19a66'),
              (('left_arm', 0, -2, -3, 6, 4, 6), ('right_arm', -4, -2, -3, 6, 4, 6))),
    'assassin': (('#8e787a','#403344','#252036','#e2a384'),
                 (('head', -4, -6, -5, 8, 2, 1), ('body', -4, 0, 2, 8, 12, 1))),
    'mage': (('#9a74ae','#432b65','#26284a','#6cf0d9'),
             (('head', -5, -10, -5, 10, 4, 10), ('head', -3, -12, -3, 6, 3, 6),
              ('body', -5, 2, 2, 10, 15, 1))),
    'commander': (('#947775','#6b3247','#303544','#f5c374'),
                  (('body', -5, -2, 2, 10, 14, 1), ('head', -2, -12, 1, 4, 5, 2))),
}

def combat_assets():
    from assemble_chapters import write
    models = OUT.parents[2] / 'actor_models'
    for role, (colors, geometry) in COMBAT.items():
        name = 'combat_' + role
        image = make_skin(colors, name)
        draw = ImageDraw.Draw(image)
        for y in range(32,47):
            for x in range(64):
                tone = (x*5+y*3) % 17
                draw.point((x,y), colors[3] if tone < 2 else colors[1] if tone < 8 else colors[2])
        for x in (9,14):
            draw.point((x,11), '#f2b5ea' if role in ('mage','assassin') else '#ffce87')
        image.save(OUT / f'{name}.png')
        write(models / f'{name}.json', {'boxes':[
            dict(joint=joint,u=0,v=32,x=x,y=y,z=z,width=w,height=h,depth=d)
            for joint,x,y,z,w,h,d in geometry
        ]})

if __name__ == '__main__':
    combat_assets()
