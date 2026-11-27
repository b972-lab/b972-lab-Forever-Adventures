"""The Tideglass Lockhouse, authored from PROMPT.md."""
from random import Random
from pathlib import Path
from PIL import Image, ImageDraw
from actor_textures import make_skin
from assemble_chapters import write

ID = 'tideglass_lockhouse'
SIZE = (51, 30, 48)
MUSIC = {
    'seed': 1029, 'bell': .46,
    'chords': [(36, 43, 55, 62), (39, 46, 58, 67), (41, 48, 53, 65), (34, 46, 58, 63)],
}


def build(w):
    w.box((5, 11, 3), (45, 11, 44), 'deepslate_tiles')
    for z in (7, 18, 28, 38):
        w.box((5, 10, z), (45, 10, z), 'polished_deepslate')
        for x in (10, 25, 40):
            w.block((x, 9, z), 'lantern[hanging=true]')
    w.box((3, 0, 2), (47, 0, 45), 'deepslate_tiles')
    w.box((3, 1, 2), (47, 1, 45), 'dark_oak_planks')
    for x in (3, 47):
        w.box((x, 2, 2), (x, 5, 45), 'deepslate_bricks')
        for z in range(4, 45, 6):
            w.column(x, 5, z, 7, 'polished_blackstone_bricks')
            w.block((x, 8, z), 'lantern')
    w.box((5, 1, 26), (45, 1, 31), 'blue_stained_glass')
    w.box((20, 1, 26), (30, 1, 31), 'waxed_cut_copper')
    w.box((5, 2, 28), (19, 5, 28), 'deepslate_bricks')
    w.box((31, 2, 28), (45, 5, 28), 'deepslate_bricks')
    w.box((20, 2, 28), (30, 5, 28), 'oxidized_copper')
    for x in (19, 31):
        w.column(x, 2, 28, 9, 'waxed_exposed_cut_copper')
        w.block((x, 10, 28), 'sea_lantern')
    w.box((19, 8, 28), (31, 8, 28), 'waxed_cut_copper')
    for x, z in ((12, 18), (24, 20), (38, 18)):
        w.pedestal((x, 2, z), 'polished_deepslate', 'waxed_cut_copper')
        w.block((x, 1, z - 1), 'chiseled_copper')
    for x in (20, 23, 26, 29):
        w.column(x, 2, 23, 3, 'dark_prismarine')
    w.box((7, 1, 6), (16, 1, 13), 'spruce_planks')
    for x in (7, 16):
        for z in (6, 13):
            w.column(x, 2, z, 5, 'spruce_log')
    w.box((6, 6, 5), (17, 6, 14), 'oxidized_cut_copper')
    w.box((5, 2, 7), (5, 5, 13), 'spruce_planks')
    w.box((9, 2, 8), (12, 2, 8), 'polished_deepslate')
    for x in (7, 43):
        w.box((x, 2, 33), (x + 2, 3, 41), 'stripped_spruce_log')
        mast = x + 1
        w.column(mast, 3, 37, 9, 'spruce_log')
        w.box((mast, 6, 34), (mast, 9, 40), 'light_gray_wool')
    w.pedestal((42, 2, 13), 'polished_deepslate', 'amethyst_block')
    w.box((22, 1, 36), (28, 1, 42), 'chiseled_quartz_block')
    for x in (22, 28):
        w.pedestal((x, 2, 41), 'waxed_cut_copper', 'dark_prismarine')


def story(c):
    c.manifest('The Tideglass Lockhouse',
        'Restore a storm-stranded canal lock. Trace linked valves, guide a cargo crew home, and meet the keeper who never left.',
        (24, 2, 5), 'Keeper Brindle', 'tideglass_brindle', 'bubble_pop', 'block.copper.step',
        'The lanterns went out during the storm. If you can help me open the lock, the night freight can get home.')
    c.actor('brindle', 'Keeper Brindle', 'tideglass_brindle', (24, 2, 9),
            greeting='Follow the copper plates to the three valves.',
            lore='Each valve pushes two parts of the lock. Watch what changes beside the bridge.')
    c.actor('nell', 'Nell', 'survivor', (12, 2, 11),
            greeting='Spare copper buys a warm roll. I also have torches if you brought an emerald.',
            lore='Brindle counts boats long after the shifts end. Let us give him one more boat to count.',
            shop={'firstObjective': 0, 'trades': [
                {'id': 'rolls', 'cost': 'minecraft:copper_ingot', 'price': 2, 'reward': 'minecraft:bread', 'count': 3, 'stock': 2},
                {'id': 'torches', 'cost': 'minecraft:emerald', 'price': 1, 'reward': 'minecraft:torch', 'count': 4, 'stock': 2},
            ]})
    c.actor('brindle_end', 'Keeper Brindle', 'tideglass_brindle', (25, 2, 40))
    c.goal('The Night Shift', 'talk', (24, 2, 9), (24, 2, 5), 'Speak to Brindle at the center of the quay.',
           actor='brindle', outcome=('Keeper Brindle', 'There are four channels, left to right. Each valve flips two of them. We need only Intake and Overflow open.'))
    c.goal('Balance the Lock', 'linked_circuit', (24, 2, 20), (24, 2, 12),
           'Leave only Intake and Overflow open. West flips the first pair, middle flips the inner pair, and east flips the last pair.',
           switches=[(12, 2, 18), (24, 2, 20), (38, 2, 18)],
           circuit={'desired': 9, 'effects': [3, 6, 12], 'indicators': [
               {'label': 'Intake', 'at': (20, 3, 23)}, {'label': 'Gate', 'at': (23, 3, 23)},
               {'label': 'Return', 'at': (26, 3, 23)}, {'label': 'Overflow', 'at': (29, 3, 23)},
           ]},
           open=[{'from': (20, 2, 28), 'to': (30, 5, 28), 'block': 'air'}],
           outcome=('Keeper Brindle', 'Intake open. Overflow open. The lock is balanced. Come down to the departure platform.'),
           cutscene={'audienceRadius': 24, 'frames': [
               {'tick': 0, 'x': 24.5, 'y': 7.2, 'z': 17.5, 'yaw': 0, 'pitch': 18},
               {'tick': 76, 'x': 26.5, 'y': 6.3, 'z': 24.5, 'yaw': 23, 'pitch': 19},
           ]})
    c.goal('Freight Home', 'talk', (25, 2, 40), (25, 2, 33), 'Cross the reopened bridge and talk to Brindle.',
           actor='brindle_end', outcome=('Keeper Brindle', 'The houses are lit along the bank. I can count another boat going home tonight. Thank you.'),
           decorate=[{'at': (22, 2, 41), 'block': 'ochre_froglight'}, {'at': (28, 2, 41), 'block': 'ochre_froglight'}])
    c.secret('chalk_tally', (42, 2, 13), 'One More Boat', 'Nell',
             'That is Brindle’s old tally. For years he has marked a line by the door for every crew that got home.')
    c.finish('The Brass Tally', 'lanterns_at_the_lock')


def artwork():
    image = Image.new('RGB', (128, 108))
    draw = ImageDraw.Draw(image)
    for y in range(108):
        draw.line((0, y, 127, y), fill=(20 + y // 4, 30 + y // 4, 48 + y // 5))
    draw.polygon([(1, 106), (32, 54), (91, 49), (126, 107)], fill='#13556a')
    for x in (31, 91):
        draw.rectangle((x - 5, 24, x + 5, 75), fill='#535955')
        draw.rectangle((x - 4, 24, x + 4, 30), fill='#ffe3a1')
    draw.rectangle((31, 38, 91, 46), fill='#815a4d')
    draw.line((31, 38, 91, 38), fill='#f0ad71', width=2)
    rng = Random(8012)
    for _ in range(80):
        x, y = rng.randint(42, 84), rng.randint(61, 102)
        draw.line((x, y, x + rng.randint(1, 8), y), fill=rng.choice(('#2a6882', '#32808a', '#6e877f')))
    draw.polygon([(35, 88), (87, 88), (77, 97), (48, 97)], fill='#3c2639')
    draw.polygon([(64, 51), (64, 84), (79, 84)], fill='#d4c3a5')
    draw.rectangle((2, 2, 125, 105), outline='#af8668')
    return image


def actor_assets(assets):
    texture = assets / 'textures' / 'entity' / 'actor'
    texture.mkdir(parents=True, exist_ok=True)
    skin = make_skin(('#a18a6e', '#506763', '#302d3e', '#d49a58'), 'tideglass_brindle')
    draw = ImageDraw.Draw(skin)
    draw.rectangle((0, 32, 23, 38), fill='#c99155')
    draw.rectangle((6, 34, 17, 36), fill='#344d52')
    draw.point((11, 34), fill='#c5faec')
    draw.rectangle((24, 33, 43, 45), fill='#8f604c')
    draw.line((26, 36, 35, 36), fill='#f5c78b', width=2)
    skin.save(texture / 'tideglass_brindle.png')
    draw.line((9, 11, 14, 11), fill='#32252e')
    skin.save(texture / 'tideglass_brindle_blink.png')
    write(assets / 'actor_models' / 'tideglass_brindle.json', {'boxes': [
        {'joint': 'head', 'u': 0, 'v': 32, 'x': -5, 'y': -7, 'z': -6, 'width': 10, 'height': 3, 'depth': 2},
        {'joint': 'body', 'u': 24, 'v': 33, 'x': -4, 'y': 2, 'z': 2, 'width': 8, 'height': 9, 'depth': 2},
    ]})
