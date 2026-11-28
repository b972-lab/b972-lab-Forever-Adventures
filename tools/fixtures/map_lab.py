"""Generate two small reusable map fixtures from original Java NBT and Sponge assets."""
from pathlib import Path
import sys

import nbtlib as nbt
from assemble_chapters import ROOT, write
from author_chapter import Layout
from map_composer import Composer, Entrance, Terrain


def shell(theme):
    tech=theme=='airlock'
    floor='smooth_quartz' if tech else 'stone_bricks'
    wall='iron_block' if tech else 'stripped_spruce_log'
    panel='cyan_stained_glass' if tech else 'oak_planks'
    roof='blue_concrete' if tech else 'spruce_planks'
    cells={}
    for x in range(7):
        for z in range(7):
            cells[x,0,z]='minecraft:'+floor
            if x in (0,6) or z in (0,6):
                for y in (1,2,3):
                    entrance=z==0 and x in (3,4) and y<3
                    window=z in (2,4) and x in (0,6) and y==2
                    if not entrance:
                        cells[x,y,z]='minecraft:'+(panel if window else wall)
            cells[x,4 if tech else 4+min(x,6-x),z]='minecraft:'+roof
    for x in (2,5):
        cells[x,3,0]='minecraft:' + ('sea_lantern' if tech else 'ochre_froglight')
    for z in (2,4):
        cells[1,1,z]='minecraft:' + ('polished_andesite' if tech else 'dark_oak_planks')
    return cells


def export_java(path, cells):
    names=sorted(set(cells.values()))
    root=nbt.File({
        'DataVersion':nbt.Int(3955),'size':nbt.List[nbt.Int]([7,8,7]),
        'palette':nbt.List[nbt.Compound]([nbt.Compound({'Name':nbt.String(name)}) for name in names]),
        'blocks':nbt.List[nbt.Compound]([nbt.Compound({'pos':nbt.List[nbt.Int](pos),'state':nbt.Int(names.index(block))})
            for pos,block in sorted(cells.items())]),
        'entities':nbt.List[nbt.Compound]([]),
    })
    root.save(path,gzipped=True)


def export_sponge(path,cells):
    names=sorted(set(cells.values())|{'minecraft:air'})
    values=[names.index(cells.get((x,y,z),'minecraft:air')) for y in range(8) for z in range(7) for x in range(7)]
    root=nbt.File({'Schematic':nbt.Compound({
        'Version':nbt.Int(3),'DataVersion':nbt.Int(3955),
        'Width':nbt.Short(7),'Height':nbt.Short(8),'Length':nbt.Short(7),
        'Offset':nbt.IntArray([0,0,0]),
        'Blocks':nbt.Compound({'Palette':nbt.Compound({name:nbt.Int(i) for i,name in enumerate(names)}),
                               'Data':nbt.ByteArray(values)})})})
    root.save(path,gzipped=True)


def run(output):
    output.mkdir(parents=True,exist_ok=True)
    report={}
    for theme,extension,export,terrain,align,start_column,paint in (
        ('wayhouse','nbt',export_java,Terrain(4,2,85,island=True),Entrance((18,6,16),'north'),(18,9),'packed_mud'),
        ('airlock','schem',export_sponge,Terrain(4,0,103,'polished_andesite','stone','smooth_basalt'),
         Entrance((15,7,18),'west'),(7,18),'gray_concrete'),
    ):
        template=output/f'{theme}.{extension}'
        export(template,shell(theme))
        composer=Composer((36,25,36))
        composer.terrain(terrain,(1,1),(34,34))
        if theme=='airlock':
            landing=Layout()
            landing.block((14,5,18),'smooth_quartz')
            composer.commit(landing)
        placed=composer.place(template,Entrance((3,1,0),'north'),align,radius=3 if theme=='wayhouse' else 0,
                              max_foundation=4,include_air=False)
        x,z=start_column
        start=next((x,y,z) for y in range(20,0,-1) if composer.world.stand(x,y,z))
        path=composer.road(start,placed.approach,paint)
        assert placed.entrance.feet in composer.world.reachable(start)
        assert all(q in composer.world.neighbors(p) for p,q in zip(path,path[1:]))
        composer.layout.compact()
        write(output/f'{theme}-layout.json',composer.layout.boxes)
        report[theme]={'rotation':placed.rotation,'threshold':placed.entrance.feet,
                       'approach':placed.approach,'routeBlocks':len(path),'foundationBlocks':placed.foundation_blocks}
    write(output/'placement-results.json',report)
    print(report)


if __name__=='__main__':
    destination=(ROOT/'build'/'map-lab').resolve()
    if len(sys.argv)>1:
        raise SystemExit('This fixture writes to build/map-lab')
    run(destination)
