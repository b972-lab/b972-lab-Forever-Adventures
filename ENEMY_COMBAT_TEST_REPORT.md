# Encounter combat verification

This update covers section 12 of Engine Overhaul V2. Chapter I uses the six reusable combat roles in its existing village and courtyard objectives. It retains the same chapter ID, objective IDs, completion and trophy records. The previous Chapter I definition was archived byte for byte as revision `79991e57f32e59d6c178b9202a6d41df6158c7e19bb66994218b30b05b5abbde`. The packaged Skyglass definitions and previous archived revisions are byte-identical to the preceding JAR.

## Implementation

| Role | Default behavior |
| --- | --- |
| Guard | Patrols configured points with a sword and shield, pursues within the arena, uses a guard stance and returns to the post after losing its target. |
| Archer | Draws a visible bow, fires Minecraft arrows, backs away at close range and can reposition to defensive posts. |
| Heavy | Wears iron armor and moves more slowly. Raises its axe before performing a directional cleave that can hit several nearby players. |
| Assassin | Uses faster movement and lateral paths, then alternates an ambush lunge and a quick slash. |
| Mage | Winds up with a casting animation and launches a visible, particle-trailing magic projectile. |
| Commander | Signals a rally that recruits or speeds nearby matching allies, then alternates into a cleave. |

The roles have original skins, rigged attachments and attack poses. An author can choose a different actor look, equipment and animation style, or supply the attack sequence and timing. The optional dialogue field uses the existing voiced line pipeline. Guidance is in [ADVENTURE_AUTHORING.md](ADVENTURE_AUTHORING.md#encounter-enemies).

The server restricts custom enemies to their authored area and post radius, checks every path node and repositions an actor that falls outside its area. Projectile hits check the attacker's active session and the victim's membership. Shots use disabled pickup and expire on reload. Archived vanilla skeleton encounters receive bows while loading their original definitions.

## Automated and package checks

- Compiled with Java 21 against Minecraft 1.21.1 and NeoForge 21.1.267.
- Nine Java checks and seven Python authoring tests passed. All three chapter definitions passed validation, including the expected enemy role fixture and bounded walkable waypoints.
- The final server, client, and downloadable JAR matched byte for byte. SHA-256 `1b757d2f56ad11844dddcbe0a0917af0428205a083b561e45c4f1a65b686b526`. A separate package comparison found all 112 prior assets and unrelated or archived chapter entries unchanged.

## Live client test protocol

A Java Edition client joined a disposable offline-mode dedicated server. The scenario and player starting gear were staged with administrator commands. During each fight, a keyboard and mouse driver performed the Survival movement and attacks. RCON sampled entity equipment, health and objective progress. Combat tracing was enabled with `-Dforever_adventures.traceCombat=true` to identify role actions in the server log.

## Recorded combat

| Role | Live evidence |
| --- | --- |
| Guard | Two spawned with iron swords, shields and chainmail. The first pursued, landed a slash and returned to its post after the player walked out of the arena. Both were defeated by the client. |
| Heavy | Spawned with an axe and full iron armor. Used the raised-axe cleave and landed a hit with 6 base damage. The client defeated it. |
| Assassin | Spawned with a stone sword and leather gear. Landed both a lunge and a slash. The client defeated it. |
| Archer | Both carried bows and leather helmets. The server recorded actual `minecraft:arrow` entities launched by them. The client defeated both, including the one on the raised platform. |
| Mage | Spawned with a wand. The server recorded `forever_adventures:combat_bolt` launches, and the client captured the spell's visible trail. The client defeated it. |
| Commander | Spawned with a sword, shield, gold helmet and chainmail. Executed cleave and rallied three matching allies. The client defeated it. |

The final JAR cleared both encounters in a second live run. The village advanced from objective 3 to 4 after all four defeats. The courtyard advanced from objective 7 to 8 after all four defeats. Every defeat came from ordinary sword and bow input. The player used the normal checkpoint revival when defeated. Commands positioned the player and selected each encounter before combat.

On the rebuilt JAR the player held the shield while aiming at an enemy. The guard swung three times, recorded zero landed hits and dealt no observed damage while the shield was held. The assassin visibly flanked and then landed a lunge. [Guard and shield](verification/enemy-combat/final-shield-raised.jpg) · [Assassin flank](verification/enemy-combat/final-assassin-flank.jpg)

[Heavy attack pose](verification/enemy-combat/3-heavy-in-combat.jpg) · [Assassin encounter](verification/enemy-combat/3-assassin-in-combat.jpg) · [Courtyard combat and projectile trail](verification/enemy-combat/7-engagement-2.jpg) · [Commander and archer equipment](verification/enemy-combat/7-engagement-5.jpg)

This is a development test for enemy mechanics. Optional enemy voice lines use the existing dialogue engine and were outside this live run. Human balance, the exact Forever World modpack, authenticated multiplayer and third-party combat extensions remain open.
