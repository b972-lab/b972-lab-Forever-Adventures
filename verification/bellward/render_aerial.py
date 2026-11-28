"""Render a matching north-up comparison from the two packaged layouts."""
import argparse
import json
from pathlib import Path
from zipfile import ZipFile

import numpy as np
from PIL import Image, ImageDraw, ImageFont


CHAPTER = "data/forever_adventures/adventures/forgotten_kingdom/"
EXTENT = 432
MATERIALS = {
    "air": "#21292c", "grass": "#74914d", "moss": "#60793e", "rooted_dirt": "#937960",
    "oak_leaves": "#415f36", "spruce_leaves": "#2e5037", "water": "#4185a1",
    "stone_bricks": "#9c9b8f", "stone": "#85877d", "andesite": "#a0a49f",
    "packed_mud": "#af8d6c", "coarse_dirt": "#886746", "mud_brick": "#b19673",
    "tuff_brick": "#929985", "tuff": "#878c77", "calcite": "#d7d5c8",
    "polished_diorite": "#d3d4c5", "deepslate": "#454b50", "prismarine": "#527e7a",
    "bricks": "#ab6754", "brick_stair": "#ab6754", "spruce": "#836953", "dark_oak": "#654c38",
    "cyan_stained_glass": "#70c1c6", "blue_stained_glass": "#5275a6", "wool": "#ded9c7",
    "oxidized": "#54977c", "weathered": "#769b81", "exposed": "#ad795c", "copper": "#b07958",
}
MARKS = (
    (("Pass",211,257),("Causeway",164,202),("Watchtower",186,177),("Crownkeep",220,141)),
    (("Salt Steps",356,369),("Windmill",344,349),("Quarry",115,305),("Abbey",147,201),("Lantern Tower",253,103)),
)


def color(block):
    block=block.split("[",1)[0].split(":",1)[1]
    key=next((key for key in sorted(MATERIALS,key=len,reverse=True) if key in block),None)
    value=MATERIALS.get(key,"#989e91").lstrip("#")
    return [int(value[i:i+2],16) for i in (0,2,4)]


def map_view(jar, revision=None):
    root=CHAPTER if revision is None else CHAPTER+"revisions/"+revision+"/"
    manifest=json.loads(jar.read(root+"manifest.json"))
    bounds=manifest["size"]
    palette={"minecraft:air":0}
    body=np.zeros((bounds["y"],EXTENT,EXTENT),dtype=np.uint16)
    for box in json.loads(jar.read(root+"layout.json")):
        a,b=box["from"],box["to"]
        body[a["y"]:b["y"]+1,a["z"]:b["z"]+1,a["x"]:b["x"]+1]=palette.setdefault(box["block"],len(palette))
    height=body.shape[0]-1-np.argmax(body[::-1]>0,axis=0)
    top=np.take_along_axis(body,height[None],axis=0)[0]
    colors=np.array([color(name) for name in palette])
    dy,dx=np.gradient(height.astype(float))
    relief=np.clip(1 + (-dx+dy)*.055+(height-16)*.005,.55,1.5)
    image=Image.fromarray(np.clip(colors[top]*relief[...,None],0,255).astype("uint8"))
    return image.resize((EXTENT*2,EXTENT*2),Image.Resampling.NEAREST),bounds


def font(size):
    return ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",size)


def comparison(jar, old_revision, output):
    image=Image.new("RGB",(1816,1038),"#161d22")
    draw=ImageDraw.Draw(image)
    draw.text((32,18),"THE FORGOTTEN KINGDOM",font=font(22),fill="#e5cc9c")
    draw.text((32,46),"River March and Bellward at the same scale",font=font(36),fill="#eff3ed")
    for index,(name,revision) in enumerate((("River March",old_revision),("Bellward",None))):
        x,y=32+index*888,125
        view,bounds=map_view(jar,revision)
        draw.text((x,97),f"{name}  ·  {bounds['x']} × {bounds['z']} blocks",font=font(20),fill="#cbd5cc")
        image.paste(view,(x,y))
        for label,px,pz in MARKS[index]:
            xx,yy=x+px*2,y+pz*2
            width=draw.textbbox((0,0),label,font=font(16))[2]
            tx=xx+14 if px<315 else xx-width-14
            ty=yy-22
            draw.ellipse((xx-4,yy-4,xx+4,yy+4),fill="#f8d28d",outline="#172123")
            draw.rounded_rectangle((tx-5,ty-2,tx+width+5,ty+20),radius=4,fill="#1a2529")
            draw.text((tx,ty),label,font=font(16),fill="#faf1d6")
        draw.text((x+20,y+793),"50 blocks",font=font(14),fill="#f5f2db",stroke_width=2,stroke_fill="#263733")
        draw.line((x+20,y+813,x+120,y+813),fill="#f5f2db",width=3)
        draw.text((x+806,y+12),"↑ N",font=font(19),fill="#ffedcd",stroke_width=2,stroke_fill="#263733")
    draw.text((32,1003),"Orthographic renders of the exact packaged block data. One block equals two pixels.",
              font=font(16),fill="#acbab3")
    image.save(output)


if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jar",type=Path)
    parser.add_argument("previous_revision")
    parser.add_argument("output",type=Path)
    args=parser.parse_args()
    with ZipFile(args.jar) as jar:
        comparison(jar,args.previous_revision,args.output)
