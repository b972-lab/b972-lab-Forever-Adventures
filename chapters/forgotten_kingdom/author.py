"""The Forgotten Kingdom, Ternwatch edition."""
from math import atan2, degrees, hypot

from PIL import Image, ImageDraw

from author_chapter import point, voice
from ternwatch_cast import actor_assets
from ternwatch_map import (
    ALDREN, ARENA, ARENA_ENTRY, BASINS, BEACONS, BRAZIERS, BRIDGE_GATE, CASTLE_ENTRY, COURT, EDRIN, FARM,
    INNER_GATE, INNER_SEALS, LANDING, NELLA, OUTER_GATE, ROOK, RUNE_RING, SABLE, SIGNAL,
    SIZE, SLUICE, SPIRES, SQUARE, START, TESSA, WEST_WINCH, architecture, build,
)

ID = 'forgotten_kingdom'
VOICE_PREFIX = 'ternwatch_'
TROPHY = 'The Dawn Seal'
COMPACT_LAYOUT = True
ALDREN_NAME, TESSA_NAME, ROOK_NAME = 'Sir Aldren', 'Tessa', 'Rook'
NELLA_NAME, SABLE_NAME, KING = 'Nella', 'Sable', 'King Edrin'
VOICES = {
    ALDREN_NAME: ('bm_george', .94), TESSA_NAME: ('af_heart', .96), ROOK_NAME: ('am_michael', .95),
    NELLA_NAME: ('bf_emma', .96), SABLE_NAME: ('af_bella', .95), KING: ('bm_lewis', .90),
}
SCORES = {
    'ternwatch_waterline': {'seed': 930, 'bell': .42, 'chords': ((43,50,58,62),(39,50,55,62),(46,53,57,65),(41,48,58,65))},
    'ternwatch_close_the_gates': {'seed': 41, 'bell': .14, 'chords': ((35,47,54,62),(38,48,57,62),(33,45,50,57),(40,47,54,59))},
    'ternwatch_open_water': {'seed': 395, 'bell': .68, 'chords': ((33,45,52,59),(36,48,56,64),(41,48,57,65),(43,50,59,67))},
}


def shot(tick, eye, aim, lens=64, easing='smooth', track=None):
    x,y,z=eye
    dx,dy,dz=(end-start for start,end in zip(eye,aim,strict=True))
    frame=dict(tick=tick,x=x,y=y,z=z,yaw=round(-degrees(atan2(dx,dz)),2),
               pitch=round(-degrees(atan2(dy,hypot(dx,dz))),2),fov=lens,easing=easing)
    if track:
        frame['track']=track
    return frame


def scene(*frames, cues=()):
    return dict(audienceRadius=24,letterbox=10,fade=7,frames=list(frames),cues=list(cues))


def effect(tick, kind, asset, at, **extras):
    return dict(tick=tick,kind=kind,asset='minecraft:'+asset,at=point(at),**extras)


def edit(positions, block):
    return [dict(at=p,block=block) for p in positions]


def owned_edits(positions, block):
    return [dict(at=point(p),block=block) for p in positions]


def opened(gate):
    return [dict(zip(('from','to'),gate,strict=True),block='air')]


def control(sound='block.amethyst_block.chime'):
    return dict(sound='minecraft:'+sound,particle='minecraft:end_rod',cooldown=10)


def enemy(role, at, area, name, hp, squad=None, patrol=()):
    gear = {
        'guard': ('iron_sword','chainmail_chestplate'), 'archer': ('bow','leather_chestplate'),
        'heavy': ('iron_axe','iron_chestplate'), 'assassin': ('iron_sword','leather_chestplate'),
        'mage': ('blaze_rod','leather_chestplate'), 'commander': ('golden_sword','golden_chestplate'),
    }
    weapon,armor=gear[role]
    profile=dict(area=dict(zip(('from','to'),map(point,area),strict=True)),
                 gear=dict(weapon='minecraft:'+weapon,chest='minecraft:'+armor))
    if role in {'guard','commander'}:
        profile['gear']['offhand']='minecraft:shield'
    if squad:
        profile['squad']=dict(id=squad,range=11,haste=.18)
    if patrol:
        profile['patrol']=[point(p) for p in patrol]
    return dict(type=role,at=at,name=name,health=hp,combat=profile,look='ternwatch_'+role)


def attack(kind, cooldown, windup, reach, width, damage, warning):
    return dict(kind=kind,cooldown=cooldown,windup=windup,range=reach,width=width,damage=damage,warning=warning)


def royal_encounter():
    focus=(351,34,274)
    opening=scene(
        shot(0,(336,33,274),focus,73,track='boss'),
        shot(45,(340,37,271),focus,60,'ease_out','boss'),
        shot(88,(354,40,267),focus,52,'cut','boss'),
        shot(136,(345,35,278),focus,70,'ease_in','boss'),
        cues=(effect(13,'sound','block.bell.resonate',ARENA),
              effect(36,'particle','soul_fire_flame',focus,count=45),
              effect(93,'particle','electric_spark',focus,count=38)))
    second=scene(shot(0,(354,34,269),focus,62,track='boss'),shot(80,(348,37,268),focus,57,track='boss'),
                 cues=(effect(24,'sound','entity.warden.heartbeat',ARENA),))
    last=scene(shot(0,(346,33,277),focus,57,track='boss'),shot(64,(343,37,276),focus,66,track='boss'),
               cues=(effect(21,'particle','end_rod',focus,count=42),))
    return dict(managed=True,precision=True,leash=22,recovery=45,
        intro=dict(ticks=136,pose='seated',scale=1.23,lift=3.7,animation='unbinding',camera=opening,
                   dialogue=voice(VOICE_PREFIX+'king_entrance',KING,'I closed the gates to save them. I cannot let you open them.'),
                   spread=48,transform=owned_edits(RUNE_RING,'crying_obsidian')+owned_edits(SPIRES,'amethyst_block')
                   +owned_edits(BRAZIERS,'dark_prismarine')),
        phases=[
            dict(healthAtMost=1,attacks=[
                attack('combo',130,40,6,52,4,'Two swings. Step out of the marked arc.'),
                attack('shockwave',140,40,10,0,4,'A ring is spreading. Run or jump over it.'),
                attack('leap',120,40,8,2.1,5,'The king is jumping. Step out of the marked lane.')]),
            dict(healthAtMost=.64,entrance=dict(ticks=80,look='ternwatch_vow_glassteel',scale=1.38,pose='cast',
                 animation='unbinding',lift=1.8,camera=second,
                 dialogue=voice(VOICE_PREFIX+'king_second',KING,'The fires are still lit. My people are waiting.'),
                 spread=36,transform=owned_edits(RUNE_RING,'sea_lantern')+owned_edits(SPIRES,'crying_obsidian')
                 +owned_edits(BRAZIERS,'verdant_froglight')),
                 attacks=[attack('beam',130,40,15,1.4,5,'Step sideways out of the bright line.'),
                          attack('volley',120,40,16,0,3,'Use a pillar or a shield against the arrows.'),
                          attack('mark',110,40,4,0,5,'Leave the circle under your feet.')]),
            dict(healthAtMost=.27,entrance=dict(ticks=64,look='ternwatch_vow_broken',scale=1.19,pose='guard',
                 animation='fracture',camera=last,
                 dialogue=voice(VOICE_PREFIX+'king_last',KING,'I can let go. Give me a moment to put down the sword.'),
                 spread=29,transform=owned_edits(RUNE_RING,'polished_deepslate')+owned_edits(SPIRES,'air')
                 +owned_edits(BRAZIERS,'sea_lantern')),
                 attacks=[attack('charge',120,30,11,1.8,5,'The king is rushing forward. Step to the side.'),
                          attack('slam',130,40,7,0,5,'Back away when the king raises both hands.'),
                          attack('sweep',110,40,5,61,4,'Step behind the king before he swings.')])])


def resident(c, key, name, home, *stops, first=None):
    c.actor(key,name,'ternwatch_'+key,home,first_objective=first)
    c.scenario['actors'][-1]['routine']=dict(speed=.77,activation=46,loop=len(stops)>1,indicator='story',
        indicatorHeight=.47,stops=[dict(at=point(at),waitTicks=wait,clip=clip,item=item,facing=yaw)
                                  for at,wait,clip,item,yaw in stops])


def story(c):
    c.manifest('The Forgotten Kingdom',
        'Lead the families of Ternwatch to safety. Open the marsh crossing, light the hill signal, and free King Edrin. Bring armor, food, and a weapon.',
        START,ALDREN_NAME,'bellward_aldren','wax_on','block.bell.resonate',
        'The king has locked the valley down. Families are waiting across the marsh. Follow me and help us bring them home.',
        scaling=dict(easy=.67,normal=.91,hard=1.24,perExtraPlayer=.23))
    c.metadata.update(startYaw=-52,connectBlocks=True,basins=BASINS)
    c.metadata['portal'].update(seconds=180,style=dict(theme='rift',color='#e8b37a',scale=1.28,speed=1.20))
    resident(c,'aldren',ALDREN_NAME,ALDREN,(ALDREN,46,'inspect',None,-52),((71,17,119),53,'greet',None,-65))
    resident(c,'tessa',TESSA_NAME,TESSA,(TESSA,60,'work','minecraft:bowl',0),((104,17,135),58,'work','minecraft:bread',0))
    resident(c,'rook',ROOK_NAME,ROOK,(ROOK,51,'inspect','minecraft:paper',0),((123,18,177),56,'work','minecraft:book',90))
    resident(c,'nella',NELLA_NAME,NELLA,(NELLA,56,'work','minecraft:wheat',0),((230,19,161),62,'inspect','minecraft:apple',90))
    resident(c,'sable',SABLE_NAME,SABLE,(SABLE,54,'inspect','minecraft:book',0),((276,24,229),46,'greet',None,180))
    resident(c,'harborhand','Harbor worker',(87,17,139),((87,17,139),57,'work','minecraft:salmon',0),
             ((92,17,143),61,'inspect','minecraft:salmon',-90))
    resident(c,'edrin',KING,EDRIN,(EDRIN,70,'greet',None,90),first=16)
    c.goal('Meet Aldren by the road lantern','talk',ALDREN,START,
           'Follow the dirt road to the knight marked with a gold exclamation mark.',actor='aldren',proximity=4,
           outcome=(ALDREN_NAME,'The guards have blocked the crossing. First make sure the market is safe, then talk to Tessa at the inn.'),
           cutscene=scene(shot(0,(57,23,104),(80,20,123),73),shot(49,(63,22,110),(85,17,128),63),
               shot(105,(77,24,105),(96,18,132),71),
               cues=(dict(tick=4,kind='turn',actor='aldren',facing=-51,duration=14),
                     dict(tick=19,kind='animate',actor='aldren',asset='greet',duration=28),
                     dict(tick=55,kind='move',actor='aldren',at=point((71,17,119)),duration=40))))
    c.goal('Reach the white flags at the market','reach',SQUARE,(70,17,119),
           'Stay on the dirt road. Walk into the market between the two white flags.',arrivalRadius=5)
    market=((80,15,125),(121,24,150))
    c.goal('Clear the market for the waiting families','combat',SQUARE,(91,17,132),
           'Stay near the stalls for cover. The bowman stands behind the far stall.',
           enemies=[enemy('guard',(92,17,134),market,'Market guard',20,patrol=((92,17,134),(94,17,132))),
                    enemy('archer',(85,17,141),market,'Fish lane bowman',17),
                    enemy('heavy',(96,17,138),market,'Gate soldier',28)],
           outcome=(ALDREN_NAME,'The road is clear. Cross the square and look for the inn with the brick roof.'))
    c.goal('Find Tessa in the brick-roofed inn','talk',TESSA,(106,17,149),
           'Enter the inn through the south-facing doorway. Approach Tessa in the middle of the room.',
           actor='tessa',proximity=4,outcome=(TESSA_NAME,'The ferry keeper knows the crossing. Follow the lanterns to his shelter by the marsh.'))
    c.goal('Meet Rook at the crossing shelter','talk',ROOK,LANDING,
           'Follow the road southeast. Enter the stone and timber shelter from beside the bridge.',actor='rook',proximity=4,
           outcome=(ROOK_NAME,'The outside handles open the crossing. Flip the dark and white handles. Leave the copper one alone.'))
    lamps=[dict(at=(x,y+2,z-2),label=label)
           for (x,y,z),label in zip(SLUICE,('West channel','Middle channel','East channel'),strict=True)]
    wheel=scene(shot(0,(136,22,175),(133,19,169),62),shot(44,(145,23,178),(158,18,182),64),
                shot(95,(166,24,185),(202,19,182),70,'cut'),
                cues=(effect(24,'sound','block.iron_trapdoor.open',SLUICE[1]),))
    c.goal('Set the two outside crossing handles','linked_circuit',SLUICE[1],LANDING,
           'Right-click the dark and white handles to light all three lamps. A second click undoes that handle’s change.',
           switches=SLUICE,circuit=dict(effects=[1,3,6],desired=7,indicators=lamps),cutscene=wheel,
           open=opened(BRIDGE_GATE),motion=dict(ticks=57),
           outcome=(ROOK_NAME,'All lights are on. Cross the bridge and follow the road uphill to the orchard.'))
    c.goal('Cross the marsh to the orchard','reach',FARM,(201,18,182),
           'Walk across the lantern bridge. At the far end, follow the uphill path to the fenced garden.',arrivalRadius=5)
    orchard=((205,17,155),(243,29,191))
    c.goal('Drive the soldiers out of the orchard','combat',FARM,(217,19,175),
           'Keep the open path behind you. Use the trees to close on the caster.',
           enemies=[enemy('assassin',(222,19,168),orchard,'Orchard scout',17),
                    enemy('mage',(237,19,176),orchard,'Marsh mage',22),
                    enemy('guard',(229,19,178),orchard,'Hedge guard',21)],
           outcome=(NELLA_NAME,'Come to the farmhouse. I still have the signal keeper’s chart.'))
    c.goal('Collect the signal chart from Nella','talk',NELLA,(232,19,169),
           'Approach Nella in the farmhouse on the orchard’s north side.',actor='nella',proximity=4,
           outcome=(NELLA_NAME,'Up the ridge you will find three purple stones. Light them together so the families can see the signal.'))
    c.goal('Light all three ridge beacons','relay',SIGNAL,(256,24,230),
           'Right-click the three purple stones on the ridge platform before they go dark. You can split up or do all three yourself.',
           switches=BEACONS, labels=['West beacon','South beacon','East beacon'],controls=[control()]*3,
           seconds=49,cooperativeSeconds=42,decorate=edit([(x,y+2,z-2) for x,y,z in BEACONS],'ochre_froglight'),
           cutscene=scene(shot(0,(250,31,235),(258,25,226),65),shot(49,(260,32,236),(273,25,234),63),
                          shot(105,(278,39,244),(308,36,273),72,'cut'),
                          cues=(effect(28,'particle','wax_on',(258,29,224),count=44),)),
           outcome=(NELLA_NAME,'They can see the lights. Find Sable in the green-roofed guardhouse next to the platform.'))
    c.goal('Get the gate plan from Sable','talk',SABLE,(276,24,233),
           'Approach Sable at the ridge guardhouse. Use the door on the south side.',actor='sable',proximity=4,
           outcome=(SABLE_NAME,'Use the copper wheel at the fort. Stay behind the stone shelters inside. The captain’s banner gives his guards courage.'))
    c.goal('Lift the outer gate','attune',WEST_WINCH,CASTLE_ENTRY,
           'Follow the road uphill and right-click the copper wheel beside the gate.',switches=[WEST_WINCH],
           labels=['Outer gate wheel'],controls=[control('block.copper.hit')],open=opened(OUTER_GATE),motion=dict(ticks=70),
           cutscene=scene(shot(0,(292,35,273),(300,34,274),69),shot(82,(295,35,276),(300,34,274),65)),
           outcome=(SABLE_NAME,'The gate is up. Get to the yard and stop the captain.'))
    court=((302,28,259),(328,40,288))
    c.goal('Break the captain’s last stand','combat',COURT,(303,30,274),
           'Use the stone shelters to approach. Defeat the captain in gold armor before the guards he rallies.',
           enemies=[enemy('commander',(316,30,274),court,'Fort captain',34,'fort'),
                    enemy('guard',(306,30,272),court,'Banner guard',21,'fort'),
                    enemy('heavy',(323,30,277),court,'Fort axeman',27,'fort'),
                    enemy('archer',(324,30,286),court,'Courtyard bowman',19)],
           outcome=(SABLE_NAME,'There is one seal on each side of the yard. Light both to reach the king.'))
    c.goal('Open the glass hall','attune',COURT,(316,30,273),
           'Right-click the two purple seals, one on each side of the yard. Then walk through the inner gate.',
           switches=INNER_SEALS,labels=['North hall seal','South hall seal'],controls=[control()]*2,
           open=opened(INNER_GATE),motion=dict(ticks=74),
           cutscene=scene(shot(0,(319,33,273),(330,33,274),65),shot(82,(325,35,275),(330,35,274),63)),
           outcome=(ALDREN_NAME,'Look for the marks on the floor. Move when the king winds up, then hit him when he pauses.'))
    c.goal('Break the king’s curse','boss',ARENA,ARENA_ENTRY,
           'Enter the glass hall. Leave brightly marked floor areas and get behind pillars when arrows fly.',
           enemies=[dict(type='duelist',at=ARENA,health=141,name='King Edrin · The Iron Vow',look='ternwatch_vow')],
           boss=royal_encounter(),decorate=edit(BRAZIERS,'ochre_froglight')+edit(RUNE_RING,'polished_deepslate')+edit(SPIRES,'air'),
           cutscene=scene(shot(0,(346,33,277),(351,32,274),58),
                          shot(82,(355,37,269),(351,32,274),69,'cut'),
                          cues=(effect(20,'sound','block.amethyst_block.break',ARENA),)),
           outcome=(KING,'I hear the families outside. I can open the gates now.'))
    c.goal('Free Ternwatch with King Edrin','talk',EDRIN,(348,30,274),
           'Approach the unarmed king under the skylight and hear him open the gates.',actor='edrin',proximity=5,
           cutscene=scene(shot(0,(348,34,274),(355,32,274),59,track='edrin'),
                          shot(56,(353,35,279),(355,32,274),58,track='edrin'),
                          shot(115,(357,41,272),(355,32,274),67,'cut','edrin'),
                          cues=(dict(tick=18,kind='animate',actor='edrin',asset='greet',duration=37),
                                effect(38,'particle','wax_on',(355,33,274),count=36))),
           outcome=(KING,'The roads are open. Tell the families they can come home. Take the Dawn Seal, and thank you for bringing me back.'))
    c.secret('ternwatch_fish_token',(85,17,151),'The ferry token',TESSA_NAME,
             'Rook stopped charging when the first families arrived. Leave the coin here for the next crossing.')
    c.secret('ternwatch_mud_boot',(122,18,179),'A borrowed pair of boots',ROOK_NAME,
             'One is too big and the other is too small. They still got me across.')
    c.secret('ternwatch_orchard_note',(232,19,169),'The apple tally',NELLA_NAME,
             'Six baskets went down to the bridge. I kept the smallest ones for when our friends come back.')
    c.secret('ternwatch_watch_chart',(277,24,234),'A map of the last lights',SABLE_NAME,
             'Those little marks are windows. We counted how many people would need to see the signal.')
    c.scenario['habitats']=[dict(id=k,type=t,at=point(p),radius=r,activation=34) for k,t,p,r in (
        ('marsh_salmon','salmon',(177,12,199),7),('marsh_cod','cod',(168,12,205),6),
        ('orchard_hare','rabbit',(218,19,169),5),('orchard_sheep','sheep',(229,19,189),5))]
    c.finish(TROPHY,'ternwatch_waterline')
    c.scenario['music']=dict(combat='ternwatch_close_the_gates',boss='ternwatch_open_water')


def navigation():
    nodes=(('entry',START,None),('market',SQUARE,None),('landing',LANDING,None),('orchard',FARM,None),
           ('signal',SIGNAL,None),('gate',CASTLE_ENTRY,None),('court',COURT,'lift_the_outer_gate'),
           ('hall',ARENA_ENTRY,'open_the_glass_hall'))
    return dict(landmarks=[dict(id=k,at=point(p),after=gate,locked=True) if gate else dict(id=k,at=point(p))
                           for k,p,gate in nodes],
                links=[dict({'from':a,'to':b},after=stage) for a,b,stage in (
                    ('entry','market',None),('market','landing',None),('landing','orchard',None),('orchard','signal',None),
                    ('signal','gate',None),('gate','court','lift_the_outer_gate'),('court','hall','open_the_glass_hall'))])


def tests(chapter):
    return dict(expectedObjectiveOrder=[g['id'] for g in chapter.scenario['goals']],expectedTrophy=TROPHY,
                minimumSecrets=4,expectedEnemyRoles=['guard','archer','heavy','assassin','mage','commander'])


def artwork():
    image=Image.new('RGB',(128,108),'#161d37')
    draw=ImageDraw.Draw(image)
    for y in range(74):
        draw.line((0,y,127,y),fill=(35+y,45+y,73+y//2))
    draw.ellipse((25,13,50,38),fill='#ffddab')
    draw.polygon([(0,65),(25,53),(40,62),(64,42),(96,56),(127,35),(127,108),(0,108)],fill='#435258')
    draw.polygon([(0,85),(45,72),(79,73),(96,87),(128,76),(128,108),(0,108)],fill='#315c64')
    draw.line([(0,92),(28,82),(71,84),(89,90),(126,82)],fill='#a2a593',width=4)
    draw.line([(62,93),(71,87),(93,83),(116,83)],fill='#dec286',width=3)
    for x,y,w in ((75,65,8),(88,60,11),(105,50,10)):
        draw.rectangle((x,y,x+w,78),fill='#252d39')
        draw.polygon([(x-1,y),(x+w//2,y-6),(x+w+1,y)],fill='#579798')
        draw.rectangle((x+w//2,y+3,x+w//2+1,y+7),fill='#ffcb82')
    return image
