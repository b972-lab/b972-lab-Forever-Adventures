"""New costumes and rigs using the engine’s reusable joint animation format."""
from PIL import ImageDraw

from actor_textures import make_skin
from assemble_chapters import write


def track(joint, *keys):
    return dict(joint=joint,keys=[dict(zip(("at","pitch","yaw","roll"), k, strict=True)) for k in keys])


def pose(*tracks):
    return {"tracks":list(tracks)}


def clips():
    unfold=pose(track("head",(0,33,0,0),(.4,-27,9,-6),(1,0,0,0)),
        track("body",(0,35,0,0),(.36,-18,0,0),(.69,-23,26,4),(1,9,0,0)),
        track("right_arm",(0,-11,9,2),(.33,-142,-32,-36),(.69,-105,-34,-21),(1,-46,0,0)),
        track("left_arm",(0,-11,-9,-2),(.33,-144,33,37),(.69,-106,34,21),(1,-46,0,0)),
        track("right_leg",(0,-70,0,3),(.46,23,1,6),(1,0,0,0)),
        track("left_leg",(0,-70,0,-3),(.46,18,1,-6),(1,0,0,0)))
    fracture=pose(track("head",(0,-18,-17,4),(.28,19,20,-12),(.62,31,-15,7),(1,7,0,0)),
        track("body",(0,0,0,0),(.35,33,12,0),(.68,16,-13,0),(1,4,0,0)),
        track("left_arm",(0,-33,0,0),(.4,-101,20,17),(1,-38,0,0)))
    sword_wind=pose(track("body",(0,6,0,0),(.55,-7,35,6),(1,6,58,1)),
        track("right_arm",(0,-35,0,0),(.7,-112,35,-23),(1,-99,72,-16)),
        track("left_arm",(0,2,0,7),(.65,-50,-12,33),(1,-53,-11,27)))
    sword_strike=pose(track("body",(0,6,58,1),(.44,15,-41,-3),(1,18,-62,0)),
        track("right_arm",(0,-99,72,-16),(.44,-82,-31,14),(1,-76,-64,10)),
        track("left_arm",(0,-53,-11,27),(.44,-25,11,4),(1,-30,16,6)))
    double=pose(track("body",(0,6,58,1),(.47,14,-62,0),(1,7,58,1)),
        track("right_arm",(0,-99,72,-16),(.47,-76,-64,10),(1,-76,67,-10)),
        track("left_arm",(0,-54,-11,26),(.47,-45,24,12),(1,-54,-24,28)))
    above=pose(track("head",(0,1,0,0),(.75,-17,0,0),(1,-20,0,0)),
        track("body",(0,0,0,0),(.7,-21,0,0),(1,-16,0,0)),
        track("right_arm",(0,-25,0,0),(.7,-169,7,7),(1,-165,9,9)),
        track("left_arm",(0,-25,0,0),(.7,-160,-7,-7),(1,-152,-9,-9)))
    fall=pose(track("body",(0,-16,0,0),(.23,47,0,0),(1,22,0,0)),
        track("right_arm",(0,-165,9,9),(.29,-45,0,4),(1,-48,0,0)),
        track("left_arm",(0,-152,-9,-9),(.29,-50,0,4),(1,-42,0,0)))
    dash=pose(track("body",(0,21,0,0),(.46,48,0,0),(1,31,0,0)),
        track("right_arm",(0,-120,11,-24),(.59,-120,13,-21),(1,-49,1,-2)),
        track("right_leg",(0,35,0,0),(.46,-46,0,0),(1,35,0,0)),
        track("left_leg",(0,-42,0,0),(.46,42,0,0),(1,-36,0,0)))
    spell=pose(track("body",(0,3,0,0),(.67,-16,21,9),(1,-18,7,0)),
        track("right_arm",(0,-30,0,0),(.67,-111,22,-32),(1,-103,8,-23)),
        track("left_arm",(0,-32,0,0),(.7,-105,-26,33),(1,-102,-8,22)))
    release=pose(track("body",(0,-18,7,0),(.28,30,8,4),(1,8,0,0)),
        track("right_arm",(0,-103,8,-23),(.25,-97,3,-4),(1,-55,0,0)),
        track("left_arm",(0,-102,-8,22),(.25,-86,-3,8),(1,-43,0,0)))
    result=dict(unbinding=unfold,fracture=fracture,combo_windup=sword_wind,combo_impact=double,
                sweep_windup=sword_wind,sweep_impact=sword_strike)
    for keys,wind,impact in ((("charge","leap"),above,dash),(("slam","shockwave"),above,fall),
                             (("beam","volley","mark"),spell,release)):
        for key in keys:
            result[key+"_windup"]=wind
            result[key+"_impact"]=impact
    return result


def actor_assets(target):
    people={
        "aldren":("#a87452","#315470","#293930","#d1a464"),
        "tessa":("#ba856b","#70539e","#423031","#ffcb98"),
        "rook":("#8a6049","#4c5d71","#292d40","#ab9d8c"),
        "nella":("#ce9878","#637853","#36362c","#e2d7ad"),
        "sable":("#976956","#516b74","#373143","#9dcacc"),
        "edrin":("#aa8875","#8f695b","#523e40","#edc49d"),
        "harborhand":("#a97551","#9e9562","#593d31","#ead4a6"),
        "guard":("#594f57","#4f5959","#292d3f","#c19b66"),
        "archer":("#624f44","#52654e","#30392d","#ab9874"),
        "heavy":("#655248","#655f58","#363734","#d0a769"),
        "assassin":("#5e4f54","#5d475b","#282734","#bf8271"),
        "mage":("#71515c","#776681","#3a2c41","#cdbec5"),
        "commander":("#67505a","#886a4b","#3d3035","#e2b558"),
        "vow":("#3c303d","#191e37","#232335","#e4ca7c"),
        "vow_glassteel":("#414b68","#3b6d81","#272238","#87e2de"),
        "vow_broken":("#816361","#785065","#332431","#f9a29c"),
    }
    textures=target/"textures/entity/actor"
    textures.mkdir(exist_ok=True,parents=True)
    shoulder=[("left_arm",-1,-1,-3,6,3,6),("right_arm",-5,-1,-3,6,3,6)]
    rings=[("head",-5,-9,-5,10,3,10),("head",-5,-13,-5,2,5,2),
           ("head",3,-13,-5,2,5,2),("head",-2,-15,-5,4,7,2),
           ("body",-6,2,3,12,16,2),("body",-5,2,-4,10,10,2),
           ("right_arm",-7,-3,-4,8,5,8),("left_arm",-1,-3,-4,8,5,8)]
    for name,colors in people.items():
        civilian=name in {"aldren","tessa","rook","nella","sable","edrin","harborhand"}
        look="ternwatch_"+name
        image=make_skin(colors,look)
        draw=ImageDraw.Draw(image)
        if name.startswith("vow"):
            draw.rectangle((9,11,14,12),fill=colors[3])
            draw.polygon(((22,18),(27,18),(26,27),(24,29),(23,24)),fill=colors[3])
            rig=rings.copy()
            if name=="vow_glassteel":
                rig += [("head",-7,-12,0,2,7,2),("head",5,-12,0,2,7,2),
                        ("body",-8,3,4,16,8,2)]
            elif name=="vow_broken":
                rig=rig[1:]+[("body",-7,6,4,14,13,2)]
        elif name in {"aldren","guard","heavy","commander","sable"}:
            rig=[*shoulder,("body",-4,1,2,8,11,2)]
        else:
            rig=[("body",-4,2,-3,8,9,1)]
            if name in {"nella","mage","assassin","rook"}:
                rig.append(("head",-5,-9,-5,10,3,10))
        image.save(textures/(look+".png"))
        if not name.startswith("vow"):
            draw.line((9,11,14,11),fill=colors[0])
            image.save(textures/(look+"_blink.png"))
        model=dict(boxes=[dict(joint=j,u=0,v=32,x=x,y=y,z=z,width=w,height=h,depth=d)
                          for j,x,y,z,w,h,d in rig])
        if name.startswith("vow"):
            model["animations"]=clips()
        if civilian:
            if name in {"tessa","harborhand"}:
                model["boxes"].extend([dict(joint="body",u=0,v=32,x=-4,y=2,z=-4,width=8,height=11,depth=1),
                    dict(joint="head",u=0,v=32,x=-5,y=-9,z=-5,width=10,height=2,depth=10)])
            model["animations"]={
                "greet":pose(track("right_arm",(0,0,0,0),(.35,-115,0,-34),(.65,-105,0,-66),(1,0,0,0))),
                "work":pose(track("right_arm",(0,-28,0,0),(.4,-67,-12,-12),(.64,-32,0,-4),(1,-28,0,0)),
                            track("head",(0,3,0,0),(.48,24,0,0),(1,3,0,0))),
                "inspect":pose(track("head",(0,0,-16,0),(.45,18,16,0),(1,0,-16,0)),
                               track("body",(0,0,-4,0),(.5,6,6,0),(1,0,-4,0))),
            }
        write(target/"actor_models"/(look+".json"),model)
