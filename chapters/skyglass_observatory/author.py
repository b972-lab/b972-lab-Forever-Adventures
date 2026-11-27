"""Authoring source for The Skyglass Observatory."""
from random import Random
from PIL import Image, ImageDraw

ID = 'skyglass_observatory'
SIZE = (126, 40, 128)


def island(w, bounds, foundation, top):
    x0, z0, x1, z1 = bounds
    w.box((x0 + 1, 0, z0 + 1), (x1 - 1, 0, z1 - 1), foundation)
    w.box((x0, 1, z0), (x1, 1, z1), top)
    for x in range(x0 + 2, x1 - 1, 5):
        w.block((x, 2, z0), 'smooth_quartz')
        w.block((x, 2, z1), 'smooth_quartz')


def bridge(w, first, last):
    w.box((60, 0, first), (66, 0, last), 'oxidized_copper')
    w.box((60, 1, first), (66, 1, last), 'smooth_quartz')
    for x in (60, 66):
        w.box((x, 2, first), (x, 2, last), 'cut_copper')
    for z in range(first + 1, last, 3):
        for x in (60, 66):
            w.block((x, 3, z), 'sea_lantern')


def shrine(w, x, z, color):
    w.box((x - 2, 1, z - 2), (x + 2, 1, z + 2), 'chiseled_quartz_block')
    w.pedestal((x, 2, z), 'smooth_quartz', color)
    for dx in (-2, 2):
        w.column(x + dx, 2, z + 2, 4, 'oxidized_cut_copper')
        w.block((x + dx, 5, z + 2), 'sea_lantern')


def chamber_gate(w, z):
    w.box((60, 2, z), (66, 5, z), 'blue_stained_glass')
    w.box((59, 6, z), (67, 7, z), 'quartz_block')
    for x in (59, 67):
        w.column(x, 2, z, 7, 'quartz_pillar')


def build(w):
    island(w, (46, 4, 80, 23), 'andesite', 'quartz_bricks')
    island(w, (19, 33, 106, 57), 'oxidized_cut_copper', 'polished_andesite')
    island(w, (33, 67, 94, 84), 'prismarine_bricks', 'quartz_bricks')
    island(w, (25, 94, 101, 121), 'deepslate_tiles', 'smooth_quartz')
    bridge(w, 24, 32)
    bridge(w, 58, 66)
    bridge(w, 85, 93)
    for z in (27, 62, 89):
        chamber_gate(w, z)
    for x, z, color in ((50, 16, 'lapis_block'), (76, 17, 'amethyst_block'), (30, 42, 'copper_block'),
                         (63, 53, 'gold_block'), (94, 42, 'emerald_block'),
                         (52, 75, 'amethyst_block'), (74, 75, 'sea_lantern'),
                         (39, 101, 'amethyst_block'), (86, 101, 'lapis_block'),
                         (63, 109, 'emerald_block'), (63, 116, 'sea_lantern')):
        shrine(w, x, z, color)
    # Floor traces lead to the relay stations without obscuring the route or labels.
    w.box((32, 1, 42), (60, 1, 42), 'waxed_cut_copper')
    w.box((65, 1, 42), (92, 1, 42), 'prismarine_bricks')
    w.box((63, 1, 44), (63, 1, 51), 'cut_sandstone')
    for x in (44, 80):
        w.column(x, 2, 33, 9, 'quartz_pillar')
        w.column(x, 2, 57, 9, 'quartz_pillar')
        w.box((x, 8, 33), (x, 8, 57), 'quartz_block')
    for z in (33, 57):
        w.box((44, 9, z), (80, 9, z), 'quartz_block')
    for x in (56, 70):
        w.column(x, 2, 71, 6, 'prismarine_bricks')
        w.block((x, 7, 71), 'sea_lantern')
    for x in (50, 77):
        for z in (98, 118):
            w.column(x, 2, z, 13, 'smooth_quartz')
            w.column(x, 11, z, 15, 'oxidized_cut_copper')
            w.block((x, 15, z), 'sea_lantern')
        w.box((x, 9, 98), (x, 10, 118), 'cyan_stained_glass')
    for y, inset in ((11, 0), (12, 2), (13, 4), (14, 6), (15, 8), (16, 10)):
        w.box((50 + inset, y, 98 + inset // 2), (77 - inset, y, 118 - inset // 2), 'cyan_stained_glass')
    w.column(63, 17, 108, 22, 'oxidized_cut_copper')
    w.block((63, 23, 108), 'sea_lantern')
    w.box((56, 1, 97), (70, 1, 120), 'warped_planks')
    for p, material in (((63, 2, 109), 'emerald_block'), ((63, 2, 116), 'sea_lantern')):
        w.pedestal(p, 'chiseled_quartz_block', material)
    for x1, x2 in ((25, 59), (67, 101)):
        w.box((x1, 2, 106), (x2, 5, 106), 'cyan_stained_glass')
        w.box((x1, 6, 106), (x2, 6, 106), 'quartz_block')
    chamber_gate(w, 106)
    w.pedestal((63, 2, 99), 'smooth_quartz', 'quartz_block')
    for x in (60, 63, 66):
        w.column(x, 2, 104, 3, 'dark_prismarine')
    for x in (52, 75):
        w.pedestal((x, 2, 115), 'chiseled_quartz_block', 'dark_prismarine')
    for location in ((23, 2, 51), (92, 2, 81)):
        w.pedestal(location, 'prismarine_bricks', 'amethyst_block')


def clear(z):
    return {'from': [60, 2, z], 'to': [66, 5, z], 'block': 'air'}


def story(c):
    c.manifest('The Skyglass Observatory',
        'A missing dawn has stranded a sky observatory. Route light across floating platforms and send a signal home.',
        (63, 2, 7), 'Iona', 'astronomer', 'end_rod', 'block.beacon.activate',
        'Our sky has forgotten the dawn. Come through the glass and help me relight the observatory.',
        requires='forgotten_kingdom')
    c.actor('iona', 'Iona', 'astronomer', (63, 2, 13), greeting='We are at the arrival deck. The far bridge is sealed by blue glass.',
            lore='The little islands are fragments of a lens the size of a mountain. Treat every edge as a real drop.')
    c.actor('sable', 'Keeper Sable', 'keeper', (64, 2, 38), greeting='Each relay has its own color. Take a look before you charge the first.',
            lore='I stayed here because the villages can find their way by our light. Somebody must answer them.')
    c.actor('lens', 'The Lens', 'astronomer', (65, 2, 116), greeting='Signal received. The valley can see us again.')
    c.goal('The Missing Dawn', 'talk', (63, 2, 13), (63, 2, 7), 'Right-click Iona on the arrival deck.',
           actor='iona', outcome=('Iona', 'Lapis records the night. Amethyst stores the first light. Touch them in that order and we can lower the glass.'))
    c.goal('Night into Light', 'sequence', (63, 2, 17), (63, 2, 14), 'Touch the lapis at the west of the deck, then the amethyst to the east.',
           switches=[(50, 2, 16), (76, 2, 17)], open=[clear(27)])
    c.goal('The Keeper’s Message', 'talk', (64, 2, 38), (63, 2, 34), 'Cross the quartz bridge and speak to Keeper Sable.',
           actor='sable', outcome=('Keeper Sable', 'The three relays must share one charge. Find copper, gold, and emerald. If there are several of you, take one station each.'))
    c.goal('Carry the Signal', 'relay', (63, 2, 49), (63, 2, 40), 'Activate copper west, gold south and emerald east before the charge runs out. Plan your route before the first click.',
           switches=[(30, 2, 42), (63, 2, 53), (94, 2, 42)], seconds=42, cooperativeSeconds=42, open=[clear(62)],
           outcome=('Keeper Sable', 'The bridge is safe. The next platform lets the lens cool down before you merge the two colors.'))
    c.goal('The Drift Deck', 'reach', (63, 2, 71), (63, 2, 55), 'Cross the lit bridge to the smaller prismarine deck.')
    c.goal('Stabilize the Lens', 'sustain', (63, 2, 75), (63, 2, 70), 'Keep one player in the center of the deck for eighteen seconds.',
           seconds=18, outcome=('Iona', 'Amethyst will start the cooling loop. The white lamp finishes it. There is time to reach both, even alone.'))
    c.goal('Hold the Prism Channel', 'relay', (63, 2, 75), (63, 2, 71), 'Charge the amethyst and the white lamp in one pulse.',
           switches=[(52, 2, 75), (74, 2, 75)], seconds=20, cooperativeSeconds=20, open=[clear(89)])
    c.goal('Color at the Dome', 'linked_circuit', (63, 2, 101), (63, 2, 95),
           'Open only Dawn and Valley. West toggles Dawn and Night. East toggles Night and Valley. The center clears or opens all three.',
           switches=[(39, 2, 101), (86, 2, 101), (63, 2, 99)],
           circuit={'desired': 5, 'effects': [3, 6, 7], 'indicators': [
               {'label': 'Dawn', 'at': (60, 3, 104)}, {'label': 'Night', 'at': (63, 3, 104)},
               {'label': 'Valley', 'at': (66, 3, 104)},
           ]},
           open=[clear(106)],
           cue=('Iona', 'The dome has three channels, Dawn, Night, and Valley. Keep Dawn and Valley lit. Each switch flips the channels it controls.'),
           outcome=('Iona', 'The valley is watching. Find emerald beside the lens and white at the far end of the dome.'))
    c.goal('Send the Dawn Home', 'sequence', (63, 2, 111), (63, 2, 107), 'Right-click the emerald, then the white lamp at the back of the dome.',
           switches=[(63, 2, 109), (63, 2, 116)], outcome=('The Lens', 'Carrier wave locked. Lights are coming on in the valley. I can see them one by one.'))
    c.goal('An Answer from Below', 'talk', (65, 2, 116), (63, 2, 113), 'Speak with the embodied Lens next to the white lamp.',
           actor='lens', cutscene={'audienceRadius': 18, 'frames': [
               {'tick': 0, 'x': 61.4, 'y': 5.2, 'z': 112.5, 'yaw': -34, 'pitch': 16},
               {'tick': 115, 'x': 68.5, 'y': 7.6, 'z': 115.8, 'yaw': 85, 'pitch': 22},
           ]}, decorate=[
               {'at': (52, 2, 115), 'block': 'verdant_froglight'},
               {'at': (75, 2, 115), 'block': 'pearlescent_froglight'},
           ], outcome=('The Lens', 'They answered. The villages rang their bells as the first light reached them. I will keep this watch as long as they need me.'))
    c.secret('first_signal', (23, 2, 51), 'The First Signal', 'Keeper Sable',
             'Our first signal was a question. Is anyone down there? Every valley answered before dawn.')
    c.secret('drift_seed', (92, 2, 81), 'A Seed from Below', 'Iona',
             'I carried this seed from home. The little flowers in its shell grow toward the valley instead of the sun.')
    c.finish('The Skyglass Prism', 'a_signal_home')


def artwork():
    im = Image.new('RGB', (128, 108))
    d = ImageDraw.Draw(im)
    for y in range(108):
        t = y / 108
        d.line((0, y, 127, y), fill=(int(17 + t * 49), int(25 + t * 82), int(57 + t * 80)))
    rng = Random(9283)
    for _ in range(105):
        x, y = rng.randrange(3, 125), rng.randrange(5, 96)
        d.point((x, y), fill=rng.choice(('#8db1c7', '#d4d4bf', '#496584')))
    for thickness, offset, color in ((10, 2, '#426787'), (6, 5, '#4f9395'), (2, 7, '#82cfc2')):
        d.line([(3, 65 + offset), (24, 42 + offset), (59, 52 + offset), (98, 20 + offset), (126, 22 + offset)],
               fill=color, width=thickness)
    for x, y, span in ((10, 86, 25), (38, 78, 20), (68, 71, 48)):
        d.polygon([(x, y), (x + span, y), (x + span - 7, y + 12), (x + span // 2, y + 20), (x + 7, y + 13)],
                  fill='#231f40', outline='#707599')
        d.line((x, y, x + span, y), width=2, fill='#c2d0cb')
    d.pieslice((77, 42, 112, 76), start=180, end=360, fill='#a0cdce', outline='#e0e1cc', width=2)
    d.rectangle((77, 59, 112, 70), fill='#536d91', outline='#abbcaf')
    for x in (82, 89, 96, 103, 110):
        d.line((x, 59, x, 69), fill='#d7d3af')
    d.line((94, 40, 94, 33), fill='#e8d598')
    d.ellipse((92, 31, 96, 35), fill='#fff2be')
    d.rectangle((0, 0, 127, 107), outline='#303344')
    d.rectangle((2, 2, 125, 105), outline='#87b9b1')
    return im
