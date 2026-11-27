"""Author the original wardstone and winch block geometry and its pixel textures."""
from random import Random
from PIL import Image, ImageDraw
from assemble_chapters import ROOT, MOD, write

CLIENT = ROOT / 'src/main/resources/assets' / MOD


def texture(name, base, dark, light):
    palette = [base,base,base,dark,light]
    rng = Random(name)
    image = Image.new('RGB',(16,16))
    for y in range(16):
        for x in range(16):
            image.putpixel((x,y),tuple(bytes.fromhex(rng.choice(palette))))
    draw=ImageDraw.Draw(image)
    draw.line((1,0,14,0),fill='#'+light)
    draw.line((0,15,15,15),fill='#'+dark)
    target=CLIENT/'textures/block'/f'{name}.png'
    target.parent.mkdir(parents=True,exist_ok=True)
    image.save(target)


def element(start,end,material):
    return {'from':start, 'to':end,
            'faces':{direction:{'texture':'#'+material,'uv':[0,0,16,16]}
                     for direction in ('north','south','east','west','up','down')}}


def ward(lit):
    return [
        element([1,0,1],[15,2,15],'frame'),
        element([3,2,3],[13,4,13],'dark'),
        element([2,4,4],[4,13,12],'frame'),
        element([12,4,4],[14,13,12],'frame'),
        element([4,13,4],[12,15,12],'frame'),
        element([5,4,5],[11,6,11],'trim'),
        element([5,6,6],[11,11,10],'core'),
        element([6,11,7],[10,13,9],'core'),
        element([7,7,4],[9,10,6],'trim' if lit else 'core'),
        element([7,7,10],[9,10,12],'trim' if lit else 'core'),
    ]


def winch(lit):
    parts=[
        element([1,0,1],[15,2,15],'dark'),
        element([2,2,5],[4,13,11],'frame'),
        element([12,2,5],[14,13,11],'frame'),
        element([4,6,6],[12,10,10],'trim'),
        element([3,11,5],[13,13,11],'frame'),
        element([6,5,5],[10,11,11],'core'),
        element([5,13,2],[11,15,4],'trim'),
        element([5,3,2],[11,5,4],'trim'),
        element([3,5,2],[5,13,4],'trim'),
        element([11,5,2],[13,13,4],'trim'),
        element([6,7,2],[10,11,5],'core'),
    ]
    if lit:
        parts.extend((element([7,3,2],[9,13,4],'dark'),element([6,12,1],[10,15,4],'core')))
    else:
        parts.extend((element([4,7,2],[13,9,4],'dark'),element([12,6,1],[15,10,4],'core')))
    return parts


def generate():
    for spec in (
        ('adventure_control_frame','887e7b','554d54','c1aca1'),
        ('adventure_control_dark','40333e','251c2b','665263'),
        ('adventure_control_trim','ba7d41','734429','f0c57c'),
        ('adventure_control_violet','a35cef','5432a2','ddaeff'),
        ('adventure_control_amber','f9ba56','ce7241','fff38e'),
    ):
        texture(*spec)
    for name,model in (('wardstone',ward),('gate_winch',winch)):
        variants={}
        for lit in (False,True):
            key=f'{name}'+('_active' if lit else '')
            write(CLIENT/'models/block'/f'{key}.json',{
                'ambientocclusion':False,
                'textures':{
                    'particle':f'{MOD}:block/adventure_control_frame',
                    'frame':f'{MOD}:block/adventure_control_frame',
                    'dark':f'{MOD}:block/adventure_control_dark',
                    'trim':f'{MOD}:block/adventure_control_trim',
                    'core':f'{MOD}:block/adventure_control_'+('amber' if lit else 'violet'),
                },
                'elements': model(lit),
            })
            variants[f'lit={str(lit).lower()}']={'model':f'{MOD}:block/{key}'}
        write(CLIENT/'blockstates'/f'{name}.json',{'variants':variants})

if __name__=='__main__':
    generate()
