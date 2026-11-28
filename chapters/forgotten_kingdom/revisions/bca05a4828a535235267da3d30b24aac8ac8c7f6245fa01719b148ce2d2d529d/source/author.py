"""Authoring recipe for The Forgotten Kingdom: a flooded valley and a crown under siege."""
from math import atan2, degrees, hypot
from random import Random

from PIL import Image, ImageDraw

from actor_textures import make_skin
from assemble_chapters import write
from author_chapter import point, voice
from construction import translated
from kingdom_map import BASINS, SHIFT, START, SIZE, bars, build

ID = "forgotten_kingdom"
COMPACT_LAYOUT = True
VOICE_PREFIX = "kingdom3_"
TROPHY = "The Dawn Seal"

ALDREN = "Sir Aldren"
MARA = "Mara"
FERRYMAN = "The Ferryman"
WATCH = "Captain Rowan"
STEWARD = "Lady Vale"
KING = "King Edrin"
CROWN = "The Crown"

VOICES = {ALDREN:("bm_george",.94), MARA:("af_heart",1.02), FERRYMAN:("am_michael",.88),
          WATCH:("af_bella",1.00), STEWARD:("bf_emma",.93), KING:("bm_lewis",.91), CROWN:("am_fenrir",.85)}
SCORES = {
    "kingdom3_beneath_the_water":{"seed":5179,"bell":.35,"chords":[[41,48,57,60],[38,45,53,57],[34,41,48,60],[36,43,50,55]]},
    "kingdom3_hold_the_bank":{"seed":5883,"bell":.12,"chords":[[38,45,50,56],[41,48,53,57],[33,40,48,55],[36,43,50,54]]},
    "kingdom3_crown_of_ashes":{"seed":641,"bell":.53,"chords":[[30,37,46,53],[32,39,42,49],[35,42,45,54],[29,36,45,51]]},
}
SIGNALS = [(63,12,64),(68,13,70),(81,14,63)]
BRIDGE = (49,10,94)
WATCH_POST = (71,12,65)
CASTLE_GATE = (104,15,52)
WARD = (104,15,46)
HALL = (108,19,35)
THRONE = (106,19,22)


def frame(tick, eye, target, fov, easing=None, track=None):
    x,y,z=eye
    dx,dy,dz=(b-a for a,b in zip(eye,target))
    data=dict(tick=tick,x=x,y=y,z=z,yaw=round(-degrees(atan2(dx,dz)),1),
              pitch=round(-degrees(atan2(dy,hypot(dx,dz))),1),fov=fov)
    if easing:
        data["easing"]=easing
    if track:
        data["track"]=track
    return data


def cut(*frames,cues=(),radius=22):
    return dict(audienceRadius=radius,letterbox=10,fade=9,frames=list(frames),cues=list(cues))


def effect(tick, name, at, count):
    return dict(tick=tick,kind="particle",asset="minecraft:"+name,at=point(at),count=count)


def sound(tick, name, at):
    return dict(tick=tick,kind="sound",asset="minecraft:"+name,at=point(at))


def strike(kind, cooldown, windup, range_, width, damage, warning):
    return dict(kind=kind,cooldown=cooldown,windup=windup,range=range_,width=width,damage=damage,warning=warning)


def fighter(role, at, area, title, hp=21, patrol=None, squad=None):
    weapon={"guard":"iron_sword","archer":"bow","heavy":"iron_axe","assassin":"iron_sword",
            "mage":"blaze_rod","commander":"iron_sword"}[role]
    armor={"guard":"chainmail_chestplate","archer":"leather_chestplate","heavy":"iron_chestplate",
           "assassin":"leather_chestplate","mage":"leather_chestplate","commander":"golden_chestplate"}[role]
    gear={"weapon":"minecraft:"+weapon,"chest":"minecraft:"+armor}
    if role in {"guard","commander"}:
        gear["offhand"]="minecraft:shield"
    result=dict(area={"from":point(area[0]),"to":point(area[1])},gear=gear)
    if patrol:
        result["patrol"]=[point(p) for p in patrol]
    if squad:
        result["squad"]={"id":squad,"range":10,"haste":.25}
    return dict(type=role,at=at,name=title,health=hp,combat=result)


def controls(*materials):
    return [{"sound":"minecraft:"+("block.copper.hit" if material=="winch" else "block.amethyst_block.chime"),
             "particle":"minecraft:"+("wax_on" if material=="winch" else "end_rod"),"cooldown":10}
            for material in materials]


def story(c):
    c.manifest("The Forgotten Kingdom",
      "Cross a flooded valley, light the watchfires, and rescue King Edrin from the crown that has taken him. Bring a sword, shield, and food.",
      START,ALDREN,"river_march_aldren","enchant","block.respawn_anchor.charge",
      "The river gates are shut, and the crown has turned our king against us. Come with me. The village is still alive.",
      scaling={"easy":.66,"normal":.95,"hard":1.32,"perExtraPlayer":.24})
    c.metadata["portal"]["style"]={"theme":"rift","color":"#41efd1","scale":1.24,"speed":1.28}
    c.metadata["atmosphere"]={"fog":"#a9bcc5","near":43,"far":134}
    c.metadata["startYaw"]=150
    c.actor("aldren",ALDREN,"river_march_aldren",(93,11,142), "Follow the lanterns downhill. Mara is waiting at the inn.")
    c.actor("mara",MARA,"river_march_mara",(56,10,120),"It's warm inside if you need a moment.")
    c.actor("ferryman",FERRYMAN,"river_march_boater",(44,9,102),"Easy with those bridge gears. They're older than I am.",first_objective=4)
    c.actor("rowan",WATCH,"river_march_rowan",WATCH_POST,"Light a stone, then have your friends light the others.",first_objective=8)
    c.actor("steward",STEWARD,"river_march_vale",(128,15,32),"His Majesty refused to abandon anyone.",first_objective=12)
    c.actor("returned_king",KING,"river_march_edrin",(107,19,23),"I can hear the river again.",first_objective=16)
    c.goal("Meet the knight at the pass","talk",(93,11,142),START,
           "Right-click Sir Aldren by the lantern. He'll show you where the villagers took shelter.", actor="aldren",
           cutscene=cut(frame(0,(91,13,146),(69,11,121),68),
                        frame(49,(87,14,141),(65,11,117),57,"ease_out"),
                        frame(100,(84,15,137),(55,10,113),69)),
           outcome=(ALDREN,"Mara has the villagers in the inn. Take the lantern road down. I'll make sure no one follows you."))
    c.goal("Find Mara at the green-roof inn","talk",(56,10,120),(60,9,120),
           "Follow the road to the green roof with orange windows. Walk inside and right-click Mara.", actor="mara",
           outcome=(MARA,"The soldiers are cutting off the boats. Get them out of the market, then follow the water to the ferryman."))
    market=((61,7,110),(81,15,127))
    c.goal("Drive the soldiers out of the market","combat",(68,10,117),(66,10,122),
           "Clear the square. Use the stalls as cover from the bow. A shield helps against the axe.",
           enemies=[fighter("guard",(68,10,119),market,"Crown guard",19,[(69,10,119),(68,10,117)]),
                    fighter("guard",(70,10,115),market,"Crown guard",18),
                    fighter("archer",(73,9,114),market,"Market bowman",16),
                    fighter("heavy",(70,10,121),market,"Shieldbreaker",24)],
           outcome=(MARA,"The square is clear. Head down the mud road to the water. Look for a house with copper by the door."))
    c.goal("Speak to the ferryman","talk",(44,9,102),(47,10,102),
           "Right-click the ferryman by the boathouse. The building has copper fittings and a green roof.", actor="ferryman",
           outcome=(FERRYMAN,"Right-click both purple bridge stones. Then turn the brass winch. We can do all three in any order."))
    c.goal("Open the causeway","attune",BRIDGE,(49,10,98),
           "Right-click both purple stones and the brass winch. Lit controls stay lit. Walk through the grille when it drops.",
           switches=[(44,10,96),(53,10,95),(46,10,100)], labels=["West bridge stone","East bridge stone","Causeway winch"],
           controls=controls("stone","stone","winch"),open=bars(48,50,10,12,92),
           cutscene=cut(frame(0,(44,18,98),(49,10,89),62),frame(48,(47,18,94),(49,10,80),64,"ease_in"),
                        frame(110,(50,18,87),(46,11,76),60),cues=[sound(20,"block.iron_door.open",(49,11,92)),
                                                                effect(26,"wax_on",(49,11,92),32)]),
           outcome=(FERRYMAN,"She's open. Follow the planks to the pump house on the other bank."))
    c.goal("Cross to the red-roof pump house","reach",(49,10,78),BRIDGE,
           "Cross the wooden causeway. Stop by the red-roof pump house at the north landing.",
           outcome=(FERRYMAN,"Turn the pump winch and light the stone outside to send water back through the garden."))
    c.goal("Restart the pumps","attune",(49,11,74),(49,10,78),
           "Right-click the winch inside the pump house and the purple stone outside by the channel.",
           switches=[(47,11,73),(52,11,78)],labels=["Pump winch","Channel stone"],controls=controls("winch","stone"),
           decorate=[{"at":(54,11,68),"block":"sea_lantern"}],
           outcome=(FERRYMAN,"That's it. Take the uphill road to the watch post. Captain Rowan is trying to get a message through."))
    garden=((53,8,56),(73,18,72))
    c.goal("Break the ambush at the orchard","combat",(61,12,64),(56,11,68),
           "Follow the lanterns uphill. Clear the orchard path. Use the bank and trees to break a caster's line of sight.",
           enemies=[fighter("assassin",(59,12,63),garden,"Briar scout",17),
                    fighter("archer",(65,13,63),garden,"Orchard bowman",17),
                    fighter("mage",(61,12,66),garden,"Crown spellcaster",22),
                    fighter("guard",(65,13,68),garden,"Crown guard",19)],
           outcome=(WATCH,"Over here, at the watch shelter. I can get the gate crew to recognize us."))
    c.goal("Talk to Captain Rowan","talk",WATCH_POST,(68,13,65),
           "Right-click Captain Rowan at the open watch shelter beside the upper road.",actor="rowan",
           outcome=(WATCH,"Light all three watch stones before the first goes out. Find them first. Split up if you brought friends."))
    c.goal("Light the watch signal","relay",WATCH_POST,(68,13,65),
           "Find the stones by the lower turn, above the road, and beyond the shelter. Right-click all three while the signal is lit.",
           switches=SIGNALS,labels=["Lower watch stone","Upper watch stone","Far watch stone"],
           controls=controls("stone","stone","stone"),seconds=52,cooperativeSeconds=43,
           cutscene=cut(frame(0,(70,24,63),(92,19,55),68),frame(54,(76,25,62),(104,20,51),56,"ease_out"),
                        frame(109,(86,24,58),(106,22,43),64),
                        cues=[sound(24,"block.amethyst_block.chime",(81,14,63)),
                              effect(32,"end_rod",(81,17,63),35)]),
           outcome=(WATCH,"They saw us. Follow the uphill lanterns and turn the brass winch outside the main gate."))
    c.goal("Raise the fortress gate","attune",CASTLE_GATE,(100,15,56),
           "Approach the towers. Right-click the brass winch to the left of the gate.",
           switches=[(96,14,56)],labels=["Fortress winch"],controls=controls("winch"),open=bars(100,108,15,18,51),
           outcome=(WATCH,"The gate is up. The captain inside is calling in soldiers. Keep moving and use the fountain for cover."))
    ward=((86,13,36),(134,22,50))
    c.goal("Defeat the crown's garrison","combat",WARD,(104,15,48),
           "Clear the courtyard. Take out the officer to stop his rallies. A fallen player returns near the gate.",
           enemies=[fighter("guard",(91,14,43),ward,"Ward guard",20,squad="royal_ward"),
                    fighter("guard",(115,14,42),ward,"Ward guard",20,squad="royal_ward"),
                    fighter("heavy",(116,14,47),ward,"Black iron knight",26,squad="royal_ward"),
                    fighter("archer",(119,14,48),ward,"Courtyard bowman",17),
                    fighter("commander",(123,14,40),ward,"Crown captain",31,squad="royal_ward"),
                    fighter("mage",(130,14,41),ward,"Court mage",20)],
           outcome=(STEWARD,"I'm in the house across the courtyard. I know how to get through to the king."))
    c.goal("Find Lady Vale in the steward's house","talk",(128,15,32),(125,14,33),
           "Find the green-roof house on the right side of the courtyard and right-click Lady Vale inside.",actor="steward",
           outcome=(STEWARD,"He is still fighting the crown. Light the seal by my door, then climb the broad stairs. Break his hold, and leave the man alive."))
    c.goal("Open the audience hall","attune",(125,14,36),(125,14,33),
           "Light the purple seal outside the steward's door. Then take the wide stone stairs to the dark hall.",
           switches=[(125,14,36)],labels=["Audience seal"],controls=controls("stone"),open=bars(105,111,19,22,37),
           cutscene=cut(frame(0,(121,18,38),(106,19,38),62),
                        frame(54,(113,22,41),(106,23,35),63,"ease_out"),
                        frame(100,(109,22,38),(106,24,19),60),
                        cues=[sound(24,"block.iron_door.open",(108,20,37)),
                              effect(46,"soul_fire_flame",(107,22,37),24)]),
           outcome=(STEWARD,"Watch the floor when he raises his weapon. Move out of the bright shape, then strike while he rests."))
    intro=cut(frame(0,(104,24,33),(106,21,22),75,track="boss"),
              frame(50,(100,22,27),(106,21,22),53,"ease_out","boss"),
              frame(100,(108,23,26),(106,21,22),56,"cut","boss"),
              frame(146,(112,22,29),(106,21,22),65,track="boss"),
              cues=[effect(44,"soul_fire_flame",(106,20,22),38),
                    sound(76,"entity.warden.heartbeat",(106,20,22)),
                    dict(tick=96,kind="pose",actor="boss",pose="cast"),
                    effect(111,"dragon_breath",(106,20,22),36)])
    phase=cut(frame(0,(111,22,32),(106,21,22),62,track="boss"),
              frame(58,(114,23,26),(106,21,22),53,"ease_out","boss"),
              frame(86,(115,22,24),(106,21,22),58,track="boss"),
              cues=[sound(15,"block.beacon.activate",(106,20,22)),
                    effect(21,"dragon_breath",(106,21,22),48)])
    last=cut(frame(0,(99,22,30),(106,21,22),62,track="boss"),
             frame(58,(102,24,26),(106,21,22),58,track="boss"),
             cues=[sound(12,"entity.warden.heartbeat",(106,22,22)),
                   effect(19,"end_rod",(106,20,22),48)])
    boss={
        "managed":True,"leash":20,"recovery":35,
        "intro":{"ticks":146,"pose":"seated","scale":1.18,"dialogue":voice(VOICE_PREFIX+"throne_intro",KING,
                 "Stop. I can still hold it back. When it moves, watch the floor."),"camera":intro},
        "phases":[
            {"healthAtMost":1,"attacks":[
                strike("combo",120,40,5.5,55,4,"Two sword swings. Step out of the wide fan."),
                strike("shockwave",140,40,9,0,5,"Jump as the ring reaches your feet."),
                strike("leap",130,40,8,2,6,"Move off the marked landing lane.")]},
            {"healthAtMost":.62,"entrance":{"ticks":86,"pose":"cast","scale":1.52,"look":"river_march_crown_awake",
                "dialogue":voice(VOICE_PREFIX+"throne_second",CROWN,"He belongs to the crown."),"camera":phase},"attacks":[
                strike("beam",120,30,13,1.35,5,"Step sideways out of the bright line."),
                strike("volley",110,40,15,0,3,"Raise a shield or move behind a pillar."),
                strike("blast",150,40,4.5,0,6,"Move off the marked circle.")]},
            {"healthAtMost":.26,"entrance":{"ticks":61,"pose":"guard","scale":1.28,"look":"river_march_crown_shattered",
                "dialogue":voice(VOICE_PREFIX+"throne_third",KING,"It's cracking. Strike again."),"camera":last},"attacks":[
                strike("charge",110,30,10,1.7,6,"Step out of the charge lane."),
                strike("slam",100,30,8,0,5,"Jump over the ring or move back.")]},
        ],
    }
    c.goal("Break the crown's hold on Edrin","boss",THRONE,(108,19,37),
           "Enter the audience hall. Follow each attack warning, then strike when the king stops to recover.",
           enemies=[{"type":"duelist","at":THRONE,"health":135,"name":"King Edrin · Crownbound","look":"river_march_crown"}],
           boss=boss,cutscene=cut(
               frame(0,(109,22,29),(106,21,22),69),frame(48,(102,22,24),(106,21,22),49,"ease_out"),
               frame(96,(104,22,25),(107,20,23),59),
               cues=[sound(12,"block.amethyst_block.break",(106,20,22)),effect(25,"dragon_breath",(106,20,22),40),
                     effect(54,"end_rod",(107,20,23),48)]),
           outcome=(KING,"The crown is quiet. Did the village make it?"))
    c.goal("Tell Edrin the village is safe","talk",(107,19,23),(108,19,32),
           "Right-click Edrin on the throne floor. You can return together when the gate opens.",actor="returned_king",
           decorate=[{"at":(x,20,z),"block":"ochre_froglight"} for x,z in ((91,33),(121,33),(91,21),(121,21))],
           cutscene=cut(frame(0,(110,22,27),(107,21,23),54,track="returned_king"),
                        frame(57,(114,23,29),(107,21,23),61,track="returned_king"),
                        frame(111,(111,24,33),(107,21,23),70,track="returned_king"),
                        cues=[dict(tick=25,kind="pose",actor="returned_king",pose="signal"),
                              effect(48,"wax_on",(106,21,22),36)]),
           outcome=(KING,"You brought my people home. Take the Dawn Seal. We will rebuild together."))
    c.secret("crownroad_hearth_tile",(55,10,115),"A mark beside the hearth",MARA,
             "That scratch is a height mark. My daughter wants to be tall enough to reach the latch.")
    c.secret("crownroad_pump_marks",(54,11,68),"The old waterline",FERRYMAN,
             "That's how far the river rose. We marked it so the next crew would know.")
    c.secret("crownroad_letters",(129,14,31),"A letter in the wall",STEWARD,
             "It's the king's evacuation order. He signed it before he ever put on the crown.")
    for goal in c.scenario["goals"]:
        if goal["kind"]=="talk":
            goal["proximity"]=4 if goal["actor"]!="returned_king" else 5
            goal["hint"]=(goal["hint"].replace("Right-click Sir Aldren","Approach Sir Aldren")
                           .replace("right-click Mara","approach Mara")
                           .replace("Right-click the ferryman","Approach the ferryman")
                           .replace("Right-click Captain Rowan","Approach Captain Rowan")
                           .replace("right-click Lady Vale","approach Lady Vale")
                           .replace("Right-click Edrin","Approach Edrin"))
        if goal["id"] in {"open_the_causeway","raise_the_fortress_gate","open_the_audience_hall"}:
            goal["motion"]={"ticks":60}
    boss["precision"]=True
    boss["intro"]["lift"]=3.4
    boss["intro"]["animation"]="awakening"
    boss["intro"]["dialogue"],boss["phases"][1]["entrance"]["dialogue"]=(
        boss["phases"][1]["entrance"]["dialogue"],boss["intro"]["dialogue"])
    boss["intro"]["transform"]=[{"at":point((x,20,z)),"block":"dark_prismarine"}
                                for x,z in ((91,33),(121,33),(91,21),(121,21))]
    boss["phases"][1]["entrance"]["animation"]="awakening"
    boss["phases"][1]["entrance"]["lift"]=1.6
    boss["phases"][1]["entrance"]["transform"]=[{"at":point((x,20,z)),"block":"sea_lantern"}
                                for x,z in ((91,33),(121,33),(91,21),(121,21))]
    c.scenario["habitats"]=[
        dict(id="bank_sheep",type="sheep",at=point((71,10,122)),radius=4,activation=28),
        dict(id="orchard_rabbit",type="rabbit",at=point((58,11,68)),radius=5,activation=30),
        dict(id="causeway_salmon",type="salmon",at=point((52,6,87)),radius=5,activation=30),
    ]
    c.metadata["connectBlocks"]=True
    c.metadata["basins"]=translated(BASINS,SHIFT)
    c.metadata["start"]=translated(c.metadata["start"],SHIFT)
    c.metadata["portal"]["seconds"]=180
    c.metadata["atmosphere"]["near"]=53
    c.finish(TROPHY,"kingdom3_beneath_the_water")
    c.scenario["music"]={"combat":"kingdom3_hold_the_bank","boss":"kingdom3_crown_of_ashes"}
    c.scenario=translated(c.scenario,SHIFT)


def navigation():
    seen=[
        ("pass",START,None),("market",(67,10,117),None),("south_landing",(49,10,95),None),
        ("north_landing",(49,10,78),"open_the_causeway"),("watch",WATCH_POST,"break_the_ambush_at_the_orchard"),
        ("foregate",CASTLE_GATE,"light_the_watch_signal"),("courtyard",WARD,"raise_the_fortress_gate"),
        ("throne",THRONE,"open_the_audience_hall"),
    ]
    return translated({"landmarks":[dict(id=name,at=point(p),**({"after":stage} if stage else {}),
                              **({"locked":True} if name in {"north_landing","courtyard","throne"} else {})) for name,p,stage in seen],
            "links":[dict({"from":left[0],"to":right[0]},**({"after":right[2]} if right[2] else {}))
                     for left,right in zip(seen,seen[1:])]},SHIFT)


def architecture():
    return translated([
        {"id":"crownkeep","windows":[{"from":point((103,24,16)),"to":point((109,29,16))}],
         "roofs":[{"from":point((89,32,16)),"to":point((123,39,37))}]},
        {"id":"inn-approach","approaches":[{"from":point((60,9,120)),"to":point((56,10,120))}]}
    ],SHIFT)


def tests(chapter):
    return dict(expectedObjectiveOrder=[goal["id"] for goal in chapter.scenario["goals"]], minimumSecrets=3,
                expectedTrophy=TROPHY, expectedEnemyRoles=["guard","archer","assassin","heavy","mage","commander"])


def artwork():
    image=Image.new("RGB",(128,108))
    draw=ImageDraw.Draw(image)
    rng=Random(230)
    for y in range(108):
        draw.line((0,y,128,y),fill=(29+y//3,44+y//2,65+y//2))
    draw.ellipse((82,13,106,37),fill="#e6c98e")
    draw.polygon([(0,59),(15,42),(27,56),(45,32),(58,57),(70,38),(92,53),(109,31),(128,51),(128,108),(0,108)],fill="#485e65")
    draw.polygon([(0,66),(18,57),(29,67),(50,55),(64,69),(96,56),(128,63),(128,108),(0,108)],fill="#243f45")
    draw.polygon([(124,69),(68,72),(60,80),(85,89),(72,96),(34,108),(65,108),(101,96),(104,87),(79,78),(102,74)],fill="#589fa2")
    draw.polygon([(52,72),(66,69),(81,69),(69,74)],fill="#9f885e")
    for x,top in ((77,48),(89,40),(103,46)):
        draw.rectangle((x,top,x+7,65),fill="#17262b")
        for dx in (0,3,6):
            draw.rectangle((x+dx,top-3,x+dx+1,top),fill="#17262b")
        draw.line((x+3,top+6,x+3,top+9),fill="#fbd284")
    draw.rectangle((75,56,111,65),fill="#182e33")
    draw.arc((85,53,99,71),180,360,fill="#59e2bf",width=1)
    for x,y in ((0,71),(16,76),(37,84),(47,93),(115,89),(6,89),(105,95)):
        draw.polygon([(x,y-9),(x-7,y+6),(x+6,y+6)],fill="#1a3236")
    for _ in range(155):
        x,y=rng.randrange(128),rng.randrange(108)
        r,g,b=image.getpixel((x,y))
        n=rng.randrange(-7,8)
        draw.point((x,y),fill=(r+n,g+n,b+n))
    return image


MODELS={
    "aldren":(("#b98963","#4e746f","#34323a","#d9b278"),[("left_arm",-2,-2,-3,6,3,6),("body",-4,1,2,8,13,1)]),
    "mara":(("#a77155","#7b3737","#483c42","#e8b06a"),[("body",-4,3,-3,8,10,1)]),
    "boater":(("#8e6651","#36525a","#423731","#68a7a3"),[("head",-5,-9,-5,10,2,10),("body",-3,0,2,6,11,2)]),
    "rowan":(("#a77864","#6b5b4c","#303740","#e2a94f"),[("right_arm",-4,-2,-3,6,4,6),("head",-4,-9,-4,8,2,8)]),
    "vale":(("#d0a583","#4d3f62","#29263d","#dac291"),[("head",-4,-9,-4,8,3,8),("body",-4,1,2,8,12,1)]),
    "edrin":(("#af8475","#536771","#2d353b","#d4ac6f"),[("body",-4,1,2,8,12,1),("head",-4,-9,-4,8,2,8)]),
    "crown":(("#644a50","#344759","#151e31","#eeae45"),[
        ("head",-5,-9,-5,10,3,10),("head",-5,-14,-4,2,5,2),("head",3,-14,-4,2,5,2),
        ("head",-1,-17,1,2,8,2),("left_arm",-2,-3,-4,8,5,8),("right_arm",-6,-3,-4,8,5,8),
        ("body",-7,2,3,14,17,2),("body",-5,3,-4,10,9,2)]),
}
MODELS["crown_awake"]=(("#395466","#356c76","#14172e","#58ffd6"),MODELS["crown"][1]+[
    ("head",-7,-13,-2,2,7,2),("head",5,-13,-2,2,7,2)])
MODELS["crown_shattered"]=(("#78898c","#543653","#231528","#ff83a9"),MODELS["crown"][1][1:]+[
    ("body",-8,7,3,16,11,1)])


def actor_clips():
    def track(joint,*frames):
        return {"joint":joint,"keys":[dict(zip(("at","pitch","yaw","roll"),frame,strict=True)) for frame in frames]}
    def clip(*tracks):
        return {"tracks":list(tracks)}
    rise=clip(
        track("body",(0,24,0,0),(.29,-12,2,-7),(.68,-17,-5,4),(1,15,0,0)),
        track("right_arm",(0,-20,0,-16),(.3,-65,-32,-65),(.65,-114,-45,-49),(1,-23,0,0)),
        track("left_arm",(0,-20,0,16),(.3,-65,32,65),(.65,-110,45,47),(1,-23,0,0)),
        track("head",(0,28,0,0),(.4,-18,7,0),(.71,-9,-8,0),(1,8,0,0)),
        track("right_leg",(0,-80,0,4),(.34,10,0,13),(.7,19,0,4),(1,4,0,0)),
        track("left_leg",(0,-80,0,-4),(.34,18,0,-12),(.7,10,0,-4),(1,-4,0,0)))
    wind=clip(
        track("body",(0,3,0,0),(.48,-10,-30,5),(1,3,-62,7)),
        track("right_arm",(0,-35,0,0),(.5,-65,-34,-25),(1,-95,-83,-32)),
        track("left_arm",(0,0,0,0),(.5,-25,18,22),(1,-32,15,17)))
    slash=clip(
        track("body",(0,5,-62,7),(.51,12,2,-12),(1,19,61,-4)),
        track("right_arm",(0,-95,-83,-32),(.52,-103,-4,-5),(1,-62,70,13)),
        track("left_arm",(0,-32,15,17),(.55,-43,-5,22),(1,-44,-29,20)))
    high=clip(
        track("body",(0,3,0,0),(.68,-17,0,0),(1,-20,0,0)),
        track("right_arm",(0,-27,0,-6),(.63,-157,-18,-19),(1,-177,-8,-12)),
        track("left_arm",(0,-18,0,9),(.63,-144,14,19),(1,-162,10,16)),
        track("head",(0,0,0,0),(.7,-19,0,0),(1,-15,0,0)))
    impact=clip(
        track("body",(0,-16,0,0),(.17,46,0,4),(.5,55,0,0),(1,14,0,0)),
        track("right_arm",(0,-164,-8,-12),(.18,-68,0,-5),(.45,-46,0,-6),(1,-30,0,-10)),
        track("left_arm",(0,-152,13,14),(.18,-62,0,5),(.45,-42,0,6),(1,-28,0,10)))
    step=clip(track("body",(0,0,0,0),(.9,35,3,0),(1,36,0,0)),
              track("right_arm",(0,-20,0,0),(.9,-115,8,-30),(1,-128,6,-38)),
              track("left_leg",(0,4,0,0),(.9,36,0,0),(1,32,0,0)))
    run=clip(track("body",(0,36,0,0),(.34,44,0,0),(1,36,0,0)),
             track("right_arm",(0,-128,6,-38),(.4,-127,16,-25),(1,-63,5,0)),
             track("right_leg",(0,-44,0,0),(.35,-8,0,0),(.68,34,0,0),(1,-12,0,0)),
             track("left_leg",(0,32,0,0),(.35,-4,0,0),(.68,-44,0,0),(1,6,0,0)))
    magic=clip(
        track("body",(0,8,0,0),(.5,-12,-16,0),(1,-7,9,6)),
        track("right_arm",(0,-35,0,0),(.63,-109,-42,-44),(1,-98,-32,-25)),
        track("left_arm",(0,-35,0,0),(.63,-112,44,41),(1,-97,29,22)))
    cast=clip(
        track("body",(0,-7,9,6),(.26,18,0,0),(1,3,0,0)),
        track("right_arm",(0,-98,-32,-25),(.23,-102,2,-10),(1,-47,-5,-4)),
        track("left_arm",(0,-97,29,22),(.23,-100,-2,9),(1,-42,5,4)))
    dual=clip(track("body",(0,5,-62,7),(.49,15,61,-4),(1,19,-52,4)),
              track("right_arm",(0,-95,-83,-32),(.49,-87,70,13),(1,-64,-69,-10)),
              track("left_arm",(0,-32,15,17),(.49,-44,-29,20),(1,-30,15,9)))
    return {"awakening":rise,"sweep_windup":wind,"sweep_impact":slash,"combo_windup":wind,"combo_impact":dual,
            **{k+suffix:anim for k in ("slam","shockwave") for suffix,anim in (("_windup",high),("_impact",impact))},
            **{k+suffix:anim for k in ("charge","leap") for suffix,anim in (("_windup",step),("_impact",run))},
            **{k+suffix:anim for k in ("volley","beam","blast") for suffix,anim in (("_windup",magic),("_impact",cast))}}


def actor_assets(assets):
    textures=assets/"textures/entity/actor"
    textures.mkdir(parents=True,exist_ok=True)
    for ident,(colors,rig) in MODELS.items():
        name="river_march_"+ident
        rig=list(rig)
        if ident.startswith("crown"):
            rig += [("left_arm",1,-2,-3,7,5,4),("right_arm",-8,-2,-3,7,5,4),
                    ("body",-9,0,3,18,6,2),("body",-7,7,3,14,14,2),
                    ("head",-7,-12,-4,3,6,2),("head",4,-12,-4,3,6,2)]
        elif ident in {"aldren","rowan","edrin"}:
            rig += [("right_arm",-5,-1,-3,6,3,6),("left_arm",-1,-1,-3,6,3,6)]
        image=make_skin(colors,name)
        draw=ImageDraw.Draw(image)
        for y in range(32,48):
            for x in range(64):
                grain=(x*11+y*19+(x^y)*3)%29
                draw.point((x,y),colors[3] if grain<3 else colors[1] if grain<18 else colors[2])
        if ident.startswith("crown"):
            draw.rectangle((9,12,11,12),fill=colors[3])
            draw.rectangle((13,12,15,12),fill=colors[3])
            draw.line((22,19,25,26),fill=colors[3],width=2)
            draw.line((26,19,23,26),fill=colors[3],width=1)
        image.save(textures/(name+".png"))
        if not ident.startswith("crown"):
            draw.line((9,11,14,11),fill=colors[0])
            image.save(textures/(name+"_blink.png"))
        write(assets/"actor_models"/(name+".json"),{"boxes":[
            dict(joint=joint,u=0,v=32,x=x,y=y,z=z,width=w,height=h,depth=d)
            for joint,x,y,z,w,h,d in rig
        ],**({"animations":actor_clips()} if ident.startswith("crown") else {})})
