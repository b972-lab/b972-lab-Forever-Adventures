"""The Forgotten Kingdom: the Bellward campaign for the River March engine."""

from math import atan2, degrees, hypot
from PIL import Image, ImageDraw

from actor_textures import make_skin
from assemble_chapters import write
from author_chapter import point, voice
from bellward_map import (
    ARENA, ARENA_LIGHTS, ARENA_RUNES, ARENA_SPIRES, ARRIVAL, BASINS, BELL_LIGHTS, BELL_STONES, CASTLE_GATE,
    KEEP_GATE, KEEP_SEALS, MILL_WHEELS, OUTER_WINCH, QUARRY_DOOR,
    QUARRY_WHEELS, QUAY_LIGHTS, SIZE, START, architecture, box, build,
)

ID = "forgotten_kingdom"
VOICE_PREFIX = "bellward_"
TROPHY = "The Dawn Seal"
COMPACT_LAYOUT = True
KNIGHT, HEARTH, STONE, SHEPHERD, CLERK, KING, VOW = (
    "Sir Aldren", "Tessa", "Rook", "Nella", "Captain Sable", "King Edrin", "The Iron Vow"
)
VOICES = {
    KNIGHT: ("bm_george", .94), HEARTH: ("af_heart", 1.01), STONE: ("am_michael", .93),
    SHEPHERD: ("bf_emma", 1.02), CLERK: ("af_bella", .95), KING: ("bm_lewis", .91),
    VOW: ("am_fenrir", .87),
}
SCORES = {
    "bellward_rain_on_the_quay": {"seed":14403, "bell":.46, "chords":[[38,50,57,60],[41,53,57,60],[36,48,55,62],[34,46,53,57]]},
    "bellward_steel_in_the_heather": {"seed":20290, "bell":.20, "chords":[[42,49,54,57],[38,45,54,57],[35,47,50,54],[37,44,52,56]]},
    "bellward_no_more_oaths": {"seed":331, "bell":.66, "chords":[[31,43,47,54],[34,46,50,53],[37,49,52,58],[38,50,57,65]]},
}
ALDREN = (347,16,359)
TESSA = (309,14,330)
ROOK = (133,19,301)
NELLA = (76,21,245)
SABLE = (198,30,130)
RETURNED = (256,30,106)
QUARRY = (111,19,305)
ABBEY = (148,23,201)
CROFT = (92,21,256)
ORCHARD = (146,27,124)
FORECOURT = (175,30,103)
MUSTER = (207,30,103)
KEEP_ENTRY = (234,30,103)


def frame(tick, eye, aim, lens, easing="smooth", track=None):
    x,y,z = eye
    dx,dy,dz = (end-start for start,end in zip(eye,aim,strict=True))
    result = dict(tick=tick, x=x, y=y, z=z, yaw=round(-degrees(atan2(dx,dz)),2),
                  pitch=round(-degrees(atan2(dy,hypot(dx,dz))),2), fov=lens, easing=easing)
    if track:
        result["track"] = track
    return result


def cut(*frames, cues=(), radius=22):
    return dict(audienceRadius=radius, letterbox=10, fade=7, frames=list(frames), cues=list(cues))


def particle(tick, name, position, count):
    return dict(tick=tick, kind="particle", asset="minecraft:"+name, at=point(position), count=count)


def sound(tick, name, position):
    return dict(tick=tick, kind="sound", asset="minecraft:"+name, at=point(position))


def edit(positions, material):
    return [dict(at=p, block=material) for p in positions]


def decorate(positions, material):
    return [dict(at=point(p), block=material) for p in positions]


def controls(*kinds):
    return [dict(sound="minecraft:"+("block.copper.hit" if k=="winch" else "block.amethyst_block.chime"),
                 particle="minecraft:"+("wax_on" if k=="winch" else "end_rod"),cooldown=10) for k in kinds]


def unit(role, at, area, name, hp, squad=None):
    weapons = dict(guard="iron_sword", archer="bow", heavy="iron_axe", assassin="iron_sword",
                   mage="blaze_rod", commander="golden_sword")
    armor = dict(guard="chainmail_chestplate", archer="leather_chestplate", heavy="iron_chestplate",
                 assassin="leather_chestplate", mage="leather_chestplate", commander="golden_chestplate")
    gear = dict(weapon="minecraft:"+weapons[role], chest="minecraft:"+armor[role])
    if role in {"guard","commander"}:
        gear["offhand"]="minecraft:shield"
    combat = dict(area={"from":point(area[0]),"to":point(area[1])}, gear=gear)
    if squad:
        combat["squad"] = dict(id=squad, range=12, haste=.23)
    return dict(type=role, at=at, name=name, health=hp, combat=combat, look="bellward_"+role)


def pattern(kind, cooldown, windup, reach, width, damage, warning):
    return dict(kind=kind, cooldown=cooldown, windup=windup, range=reach, width=width, damage=damage, warning=warning)


def royal_encounter():
    # Every shot is placed inside the new lantern tower, clear of its pillars.
    focus=(253,33,103)
    intro=cut(
        frame(0,(235,34,104),focus,71,track="boss"),
        frame(44,(241,40,95),focus,63,"ease_out","boss"),
        frame(84,(257,38,97),focus,49,"cut","boss"),
        frame(144,(246,34,110),focus,68,"ease_in","boss"),
        cues=(sound(18,"block.bell.resonate",(253,34,103)),particle(36,"soul_fire_flame",(253,32,103),46),
              particle(98,"dragon_breath",(253,34,103),48)),radius=24)
    middle=cut(
        frame(0,(259,32,94),focus,60,track="boss"),
        frame(40,(257,37,100),focus,50,"ease_out","boss"),
        frame(84,(248,34,96),focus,68,"cut","boss"),
        cues=(sound(24,"entity.warden.heartbeat",ARENA),particle(35,"electric_spark",(253,34,103),48)))
    last=cut(
        frame(0,(247,32,108),focus,61,track="boss"),
        frame(58,(248,36,98),focus,69,track="boss"),
        cues=(sound(14,"block.amethyst_block.break",ARENA),particle(29,"ash",(253,33,103),48)))
    return dict(managed=True, precision=True, leash=23, recovery=42,
        intro=dict(ticks=144,pose="seated",scale=1.2,lift=4.1,animation="unbinding",camera=intro,
                   dialogue=voice(VOICE_PREFIX+"vow_rises",VOW,"They rang a bell. I hear a challenge."),
                   spread=48,transform=(decorate(ARENA_LIGHTS,"dark_prismarine")
                      + decorate(ARENA_RUNES,"crying_obsidian") + decorate(ARENA_SPIRES,"amethyst_block"))),
        phases=[
            dict(healthAtMost=1,attacks=[
                pattern("combo",120,40,6,49,4,"Two wide cuts. Move clear of the lit fan."),
                pattern("leap",110,40,9,2.1,5,"The king is leaping. Leave the marked lane."),
                pattern("shockwave",130,40,10,0,4,"Jump as the ring reaches you, or walk away.")]),
            dict(healthAtMost=.66,entrance=dict(ticks=84,look="bellward_vow_glassteel",scale=1.45,pose="cast",
                  lift=2.1,animation="unbinding",camera=middle,
                  dialogue=voice(VOICE_PREFIX+"vow_reckons",KING,"That bell. I remember telling them to run."),
                  spread=32,transform=(decorate(ARENA_LIGHTS,"pearlescent_froglight")
                     + decorate(ARENA_RUNES,"sea_lantern") + decorate(ARENA_SPIRES,"crying_obsidian"))),
                 attacks=[pattern("beam",130,40,15,1.45,5,"Leave the narrow strip of light."),
                          pattern("volley",110,40,15,0,3,"Get behind a pillar or raise your shield."),
                          pattern("mark",110,40,4,0,5,"Leave the marked circle at your feet.")]),
            dict(healthAtMost=.29,entrance=dict(ticks=62,look="bellward_vow_broken",scale=1.25,pose="guard",
                  animation="fracture",camera=last,
                  dialogue=voice(VOICE_PREFIX+"vow_cracks",KING,"I can put it down. Give me one more opening."),
                  spread=24,transform=(decorate(ARENA_LIGHTS,"sea_lantern")
                     + decorate(ARENA_RUNES,"polished_deepslate") + decorate(ARENA_SPIRES,"air"))),
                 attacks=[pattern("charge",110,30,12,1.7,5,"The king is charging. Step to either side."),
                          pattern("slam",120,40,7,0,5,"Back away from the king's raised sword."),
                          pattern("sweep",100,40,5,61,4,"Step behind the king before he swings.")])
        ])


def story(c):
    c.manifest("The Forgotten Kingdom",
        "Free the people of Bellward. Follow the quarry road, ring the abbey bell, and break the oath that has taken King Edrin. Bring armor, a sword, and food.",
        START,KNIGHT,"bellward_aldren","wax_on","block.bell.resonate",
        "An oath has turned our king's guard against his own people. Come with me. There are families trapped at the mill.",
        scaling=dict(easy=.67,normal=.91,hard=1.24,perExtraPlayer=.23))
    c.metadata.update(startYaw=145,connectBlocks=True,basins=BASINS)
    c.metadata["portal"].update(seconds=180,style=dict(theme="rift",color="#e8b37a",scale=1.28,speed=1.20))
    # The sky view stays clear for navigation and gives the lanterns distinct silhouettes.
    def resident(key, name, at, stops, look=None, first=None):
        c.actor(key,name,look or "living_bellward_"+key,at,first_objective=first)
        c.scenario["actors"][-1]["routine"]=dict(speed=.78,activation=44,loop=True,indicator="story",
            stops=[dict(at=point(p), waitTicks=t, clip=clip, item=item, facing=yaw) for p,t,clip,item,yaw in stops])
    resident("aldren",KNIGHT,ALDREN,[(ALDREN,45,"inspect",None,135),((350,16,360),50,"greet",None,147)])
    resident("tessa",HEARTH,TESSA,[(TESSA,60,"work","minecraft:bowl",180),((309,14,323),55,"work","minecraft:bread",180)])
    resident("rook",STONE,ROOK,[(ROOK,68,"inspect","minecraft:book",180),((129,19,301),55,"work","minecraft:paper",90)])
    resident("nella",SHEPHERD,NELLA,[(NELLA,60,"work","minecraft:wheat",0),((80,21,245),55,"inspect",None,180)])
    resident("sable",CLERK,SABLE,[(SABLE,65,"inspect","minecraft:book",90),((198,30,135),45,"greet",None,180)])
    resident("millhand","Millhand",(333,14,345),[((333,14,345),55,"work","minecraft:wheat",90),
              ((332,14,350),60,"inspect","minecraft:wheat",0)])
    resident("edrin",KING,RETURNED,[(RETURNED,40,"greet",None,90)],first=20)

    c.goal("Meet Aldren at the salt steps","talk",ALDREN,START,
           "Follow the short road downhill. Approach Sir Aldren under the lantern.",
           actor="aldren",proximity=5,outcome=(KNIGHT,"See the white sails? The mill is still standing. Clear its yard so the families can come out."),
           cutscene=cut(frame(0,(356,26,369),(344,23,349),68),frame(44,(356,34,355),(336,24,344),59,"ease_out"),
                        frame(100,(340,35,363),(313,19,342),71),
                        cues=(dict(tick=4,kind="turn",actor="aldren",facing=140,duration=16),
                              dict(tick=15,kind="animate",actor="aldren",asset="greet",duration=27),
                              dict(tick=47,kind="move",actor="aldren",at=point((350,16,360)),duration=45))))
    c.goal("Reach the mill courtyard","reach",ARRIVAL,(348,16,359),
           "Follow the dirt lane to the windmill. Walk between the two orange flags on the market side.",
           arrivalRadius=5)
    village_area=((296,12,335),(344,25,359))
    c.goal("Clear a way for the mill families","combat",(328,14,347),(335,14,349),
           "Fight in the open market. Use the awnings to block the archers' shots.",
           enemies=[unit("guard",(332,14,344),village_area,"Mill gate guard",21),
                    unit("archer",(320,14,341),village_area,"Rooftop marksman",18),
                    unit("guard",(310,14,350),village_area,"Oathbound infantry",20),
                    unit("heavy",(314,14,344),village_area,"Iron mill guard",26)],
           outcome=(KNIGHT,"The yard is clear. Turn both copper wheels next to the mill. That will light the road to the inn."))
    c.goal("Light the inn road","attune",MILL_WHEELS[0],(338,14,348),
           "Right-click both copper wheels near the sails. Each wheel lights one of the stone posts.",
           switches=MILL_WHEELS,labels=["Market wheel","South wheel"],controls=controls("winch","winch"),
           decorate=edit(QUAY_LIGHTS,"ochre_froglight"),outcome=(HEARTH,"The road is lit. Come inside the red-roofed inn and I'll show you where to go."))
    c.goal("Find Tessa in the red-roofed inn","talk",TESSA,(309,14,338),
           "Find the long red roof on the north side of the market. Enter from the market and approach Tessa.",
           actor="tessa",proximity=4,outcome=(HEARTH,"The miners dug a safe route for us. The king's guard sealed it. Follow the road west around the reservoir. Look for the stone shelves."))
    c.goal("Follow the reservoir road to the quarry","reach",QUARRY,(309,14,340),
           "Keep the water on your right. Follow the road west to the stepped stone quarry and timber cranes.",
           cutscene=cut(frame(0,(158,31,324),(115,21,305),64),frame(49,(146,35,318),(111,21,304),58,"ease_out"),
                        frame(94,(132,28,318),(121,21,303),64)))
    quarry_area=((88,16,292),(123,28,323))
    c.goal("Disarm the quarry escort","combat",(110,19,305),(117,19,319),
           "Stay on the lower quarry floor. The pillars break sightlines. Watch for a runner coming around your side.",
           enemies=[unit("assassin",(102,19,306),quarry_area,"Quarry runner",17),
                    unit("guard",(117,19,302),quarry_area,"Quarry guard",20),
                    unit("mage",(119,19,315),quarry_area,"Stone caster",21),
                    unit("archer",(106,19,300),quarry_area,"Hoist bowman",17)],
           outcome=(KNIGHT,"The crews marked three release levers. Slate first, then copper, then white. Use the color of the block beneath each lever."))
    c.goal("Release the quarry grate","sequence",QUARRY,(110,19,305),
           "Right-click the levers on dark slate, then orange copper, then white chalk. They are all on the quarry floor.",
           switches=QUARRY_WHEELS,open=[box(*QUARRY_DOOR)],motion=dict(ticks=64),
           cutscene=cut(frame(0,(121,23,307),(124,20,300),66),frame(45,(120,23,301),(125,21,300),57,"ease_out"),
                        frame(92,(121,22,297),(125,21,300),68),
                        cues=(particle(30,"wax_on",(124,22,300),24),)),
           outcome=(STONE,"I'm through here, behind the grate. I heard the bell keeper asking for help."))
    c.goal("Hear Rook's warning","talk",ROOK,(119,19,300),
           "Go through the opened quarry grate. Approach Rook inside the record room.",
           actor="rook",proximity=4,outcome=(STONE,"The king swore to protect this valley. His oath started treating anyone who left as an enemy. The abbey bell can remind him why he swore it. Ask Nella at the crofts."))
    farm_area=((85,19,239),(112,29,274))
    c.goal("Drive the hunters off Nella's land","combat",CROFT,(92,21,267),
           "Take the north road to the crofts. Fight along the tracks between the fields. The sheep need no escort.",
           enemies=[unit("assassin",(94,21,250),farm_area,"Field runner",17),
                    unit("guard",(91,21,263),farm_area,"Oathbound hunter",20),
                    unit("archer",(100,21,256),farm_area,"Field bowman",18)],
           outcome=(SHEPHERD,"I'm safe on the west track, near the fenced sheep. Come here."))
    c.goal("Ask Nella about the bell","talk",NELLA,(81,21,245),
           "Approach Nella outside the west croft, north of the sheep pen.",
           actor="nella",proximity=5,outcome=(SHEPHERD,"The abbey is uphill. Find the big bell under the copper roof. Set its three stones together. You can split up, or do all three yourself."))
    c.goal("Tune the abbey bell","relay",ABBEY,(148,23,211),
           "Find the three purple bell stones around the open cloister. Right-click them all before the first goes dark.",
           switches=BELL_STONES,labels=["West bell stone","East bell stone","South bell stone"],
           controls=controls("stone","stone","stone"),seconds=47,cooperativeSeconds=39,
           decorate=edit(BELL_LIGHTS,"sea_lantern"),outcome=(SHEPHERD,"The stones are lit. Gather under the bell and stand there while its last note rings."))
    c.goal("Ring the bell for the valley","sustain",ABBEY,(148,23,211),
           "Stand on the pale floor beneath the bell. One party member must stay there for eight seconds.",
           seconds=8,cutscene=cut(frame(0,(149,31,208),(147,33,201),62),
                   frame(39,(150,32,196),(147,33,200),55,"cut"),frame(98,(144,39,199),(147,32,201),67,"cut"),
                   cues=(sound(13,"block.bell.use",(147,34,201)),particle(45,"end_rod",(147,35,201),36))),
           outcome=(SHEPHERD,"That should reach the king. Take the north road past the orchard to the gate with two square arms."))
    orchard_area=((126,24,116),(166,33,149))
    c.goal("Clear the orchard road","combat",ORCHARD,(133,27,123),
           "Clear the orchard road before the castle. Use the low trees to close on the caster.",
           enemies=[unit("mage",(147,27,122),orchard_area,"Oath caster",22),
                    unit("guard",(148,27,137),orchard_area,"Orchard guard",21),
                    unit("heavy",(157,27,132),orchard_area,"Orchard axeman",25)],
           outcome=(KNIGHT,"The road is open. Look for the copper wheel beside the west gate."))
    c.goal("Raise the west portcullis","attune",FORECOURT,(172,30,105),
           "Right-click the copper wheel to the right of the west gate, then wait for the connected bars to lift.",
           switches=[OUTER_WINCH],labels=["West gate wheel"],controls=controls("winch"),open=[box(*CASTLE_GATE)],motion=dict(ticks=80),
           cutscene=cut(frame(0,(174,35,104),(181,33,103),68),frame(40,(175,35,102),(181,34,103),54,"ease_in"),
                        frame(104,(187,34,104),(207,32,103),67,"cut"),
                        cues=(particle(19,"wax_on",(181,32,103),24),)),
           outcome=(CLERK,"Over here, behind the guard! Break the captain's formation and the others lose his support."))
    yard=((190,28,88),(226,44,119))
    c.goal("Break the marshal's formation","combat",MUSTER,(186,30,103),
           "Use the low stone shelters for cover. Defeat the marshal in gold armor before the soldiers he rallies.",
           enemies=[unit("commander",(212,30,103),yard,"The oath marshal",34,"marshal"),
                    unit("guard",(198,30,98),yard,"West banner guard",22,"marshal"),
                    unit("heavy",(219,30,109),yard,"Heavy banner guard",26,"marshal"),
                    unit("archer",(201,30,91),yard,"North gallery bowman",18),
                    unit("archer",(214,30,117),yard,"South gallery bowman",18)],
           outcome=(CLERK,"I'm in the small guardhouse south of the yard. Follow the covered walk."))
    c.goal("Meet Sable in the guardhouse","talk",SABLE,(198,30,138),
           "Approach Sable at the south guardhouse. The roof is pale green copper.",
           actor="sable",proximity=4,outcome=(CLERK,"He asked us to ring the bell if he forgot himself. It worked, for a moment. Light both purple seals and face him together."))
    c.goal("Unseal the lantern tower","attune",MUSTER,(207,30,103),
           "Right-click the purple seal on each side of the yard. The lantern tower grille will lift.",
           switches=KEEP_SEALS,labels=["North tower seal","South tower seal"],controls=controls("stone","stone"),
           open=[box(*KEEP_GATE)],motion=dict(ticks=74),
           cutscene=cut(frame(0,(222,34,106),(229,33,103),59),frame(48,(224,35,100),(230,34,103),65,"ease_out"),
                        frame(96,(235,34,103),(253,36,103),67,"cut")),
           outcome=(CLERK,"Watch the lit floor. Get behind a pillar when he shoots, and move in when he drops his sword."))
    c.goal("Break the Iron Vow","boss",ARENA,KEEP_ENTRY,
           "Enter the lantern tower. Move out of the bright attack shapes and strike during the pauses. Pillars can shield you from arrows.",
           enemies=[dict(type="duelist",at=ARENA,health=144,name="King Edrin · The Iron Vow",look="bellward_vow")],
           boss=royal_encounter(),decorate=(edit(ARENA_LIGHTS,"ochre_froglight")
               + edit(ARENA_RUNES,"polished_deepslate") + edit(ARENA_SPIRES,"air")),
           cutscene=cut(frame(0,(250,34,108),(253,32,103),60),frame(39,(252,35,97),(253,32,103),53,"cut"),
                        frame(95,(246,36,96),(253,32,103),73),
                        cues=(sound(16,"block.amethyst_block.break",ARENA),particle(28,"end_rod",(253,33,103),45))),
           outcome=(KING,"I remember the bell. I remember what it was for."))
    c.goal("Return the king to his people","talk",RETURNED,(248,30,103),
           "Approach King Edrin beneath the warm lights. His protection of the valley is yours to witness.",
           actor="edrin",proximity=5,
           cutscene=cut(frame(0,(246,34,105),(256,32,106),61,track="edrin"),
                        frame(61,(253,35,112),(256,32,106),53,"ease_in","edrin"),
                        frame(126,(261,38,109),(256,32,106),70,track="edrin"),
                        cues=(sound(18,"block.bell.use",RETURNED),particle(45,"wax_on",(256,32,106),36))),
           outcome=(KING,"Open the gates and tell the families they can come home. Take the Dawn Seal. You kept my oath when I could not."))

    c.secret("bellward_quay_token",(304,14,322),"A ferryman's tally",HEARTH,
             "Every scratched line is a family who got away down the water. I kept counting after the soldiers arrived.")
    c.secret("bellward_quarry_list",(136,19,304),"The last shift",STONE,
             "They signed out together and left the tools where they stood. Everyone made it out before the grate fell.")
    c.secret("bellward_sheeps_bell",(76,21,256),"A small brass bell",SHEPHERD,
             "That one belongs to the oldest sheep. She gets lost in three steps if I take it off.")
    c.secret("bellward_abbey_bench",(160,23,208),"The bell keeper's bench",SHEPHERD,
             "You can see the copper tower through the arches. The abbey was built so the bells could answer each other.")
    c.secret("bellward_captains_oath",(195,30,127),"A worn court oath",CLERK,
             "That was the first oath. It says protect the people. It never said keep them inside.")
    breeds=[("flock_a","sheep",(74,21,267),4),("flock_b","sheep",(76,21,271),4),
            ("croft_cow","cow",(88,21,252),4),("hedge_hare","rabbit",(136,27,131),4),
            ("south_fox","fox",(205,17,349),5),("reservoir_a","salmon",(271,10,307),8),
            ("reservoir_b","salmon",(267,10,307),7),("field_hare","rabbit",(91,21,272),5)]
    c.scenario["habitats"]=[dict(id=k,type=t,at=point(p),radius=r,activation=33) for k,t,p,r in breeds]
    c.finish(TROPHY,"bellward_rain_on_the_quay")
    c.scenario["music"]=dict(combat="bellward_steel_in_the_heather",boss="bellward_no_more_oaths")


def navigation():
    stages=[
        ("salt_steps",START,None,False),("market",(313,14,343),None,False),
        ("quarry",QUARRY,None,False),("records",ROOK,"release_the_quarry_grate",True),
        ("crofts",CROFT,"hear_rook_s_warning",False),("bell_court",ABBEY,"ask_nella_about_the_bell",False),
        ("orchard",ORCHARD,"ring_the_bell_for_the_valley",False),
        ("barbican",FORECOURT,"clear_the_orchard_road",False),
        ("muster",MUSTER,"raise_the_west_portcullis",True),
        ("lantern_tower",ARENA,"unseal_the_lantern_tower",True)]
    landmarks=[dict(id=name,at=point(p),**({"after":after} if after else {}),
                    **({"locked":True} if locked else {})) for name,p,after,locked in stages]
    links=[{"from":a[0],"to":b[0],**({"after":b[2]} if b[2] else {})} for a,b in zip(stages,stages[1:])]
    return dict(landmarks=landmarks,links=links)


def tests(chapter):
    return dict(expectedObjectiveOrder=[goal["id"] for goal in chapter.scenario["goals"]],
                minimumSecrets=5,expectedTrophy=TROPHY,
                expectedEnemyRoles=["guard","archer","heavy","assassin","mage","commander"])


def artwork():
    image=Image.new("RGB",(128,108),"#1c222a")
    draw=ImageDraw.Draw(image)
    for y in range(86):
        draw.line((0,y,127,y),fill=(39+y,42+y//2,65+y//2))
    draw.ellipse((79,13,103,37),fill="#eedcb2")
    draw.polygon(((0,62),(23,43),(44,60),(67,44),(88,62),(111,43),(128,49),(128,108),(0,108)),fill="#42454c")
    draw.polygon(((0,76),(24,69),(44,70),(65,64),(95,76),(128,67),(128,108),(0,108)),fill="#2f3c39")
    draw.polygon(((0,102),(49,84),(58,85),(39,91),(61,96),(91,89),(122,90),(124,97),(81,104),(45,108)),fill="#4b8c8b")
    for x,top,w in ((49,58,7),(58,52,8),(72,56,11),(87,49,8),(97,59,9)):
        draw.rectangle((x,top,x+w,73),fill="#222d34")
        draw.polygon(((x-1,top),(x+w//2,top-5),(x+w+1,top)),fill="#527370")
        draw.line((x+w//2,top+3,x+w//2,top+8),fill="#ffd688")
    draw.polygon(((67,55),(77,43),(88,55),(88,73),(68,73)),fill="#182628")
    draw.polygon(((66,56),(77,43),(88,56),(77,51)),fill="#69958b")
    draw.rectangle((76,55,79,64),fill="#efbd77")
    draw.rectangle((24,76,29,96),fill="#916a4f")
    draw.line((17,80,37,92),fill="#f3ddbd",width=3)
    draw.line((20,95,34,77),fill="#f3ddbd",width=3)
    return image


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
        "aldren":("#a87452","#536157","#293930","#d1a464"),
        "tessa":("#ba856b","#8b4c45","#423031","#ffcb98"),
        "rook":("#8a6049","#4c5d71","#292d40","#ab9d8c"),
        "nella":("#ce9878","#74634f","#36362c","#e2d7ad"),
        "sable":("#976956","#516b74","#373143","#9dcacc"),
        "edrin":("#aa8875","#8f695b","#523e40","#edc49d"),
        "millhand":("#a97551","#9e9562","#593d31","#ead4a6"),
        "guard":("#594f57","#4f5959","#292d3f","#c19b66"),
        "archer":("#624f44","#52654e","#30392d","#ab9874"),
        "heavy":("#655248","#655f58","#363734","#d0a769"),
        "assassin":("#5e4f54","#5d475b","#282734","#bf8271"),
        "mage":("#71515c","#776681","#3a2c41","#cdbec5"),
        "commander":("#67505a","#886a4b","#3d3035","#e2b558"),
        "vow":("#3c303d","#493a4c","#232335","#e1ab62"),
        "vow_glassteel":("#414b68","#486871","#272238","#87e2de"),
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
        civilian=name in {"aldren","tessa","rook","nella","sable","edrin","millhand"}
        look=("living_bellward_" if civilian else "bellward_")+name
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
            if name in {"tessa","millhand"}:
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
