# The Forgotten Kingdom overhaul

## What changed

Chapter I follows a lantern road from a timber village to a wooded ravine and a towered castle. Cottages have furnished rooms, distinct roof lines and weathered ruins. The inn's gold windows and porch, the mill wheel, the stone well and the chapel spire give the player landmarks. The keep uses an imported stone arch, a raised and buttressed facade, stained glass and a ribbed throne hall. The ravine uses glass and masonry to represent water so it follows the engine's fluid safety limits. Moss and coarse dirt keep the authored terrain stable under random ticks.

Sir Aldren explains why Edrin stayed in the castle. Mara explains the danger to the village and shows how to light the three wardstones. Oren explains the bridge wheel before players reach it. Edrin's fight and the final conversation resolve the same story. The route has ten objectives, two optional discoveries, and retains The Dawn Seal.

Wardstones and the winch have original block models. Aiming at them displays the mapped Use input. Successful clicks change appearance, play a chime, emit particles and update shared progress. The throne hall's combat actor has a sword, model and paint job distinct from the restored Edrin. The finale relights the room and plays a camera sequence with the restored king's dialogue.

The chapter still uses players' own equipment. The new revision retains the stable chapter ID `forgotten_kingdom`, existing discovery IDs and permanent progress records. The exact pre-overhaul Chapter I definition is still packaged at revision `e6c79b57461801022c88cbf6267d9b500b04885fde11f41cc279301b74f56606` with its original sound events. Other chapters were carried forward.

## Verification

| Area | Evidence |
| --- | --- |
| Build and data | Java 21, Minecraft 1.21.1, NeoForge 21.1.267. Both builds passed eight Java engine checks, seven Python authoring tests and authored-data validation for Chapter I, Skyglass and Tideglass. The standard JAR served to both players matched the downloadable JAR byte for byte. Compared with the previous package, the archived Chapter I definition, its 23 original sound events and referenced recordings, and Skyglass's chapter files match byte for byte. |
| Portal and co-op | Two real clients joined a disposable dedicated server. The first player's entry left the second in the Overworld until the second also crossed the portal. Both saw shared wardstone progress, and the second player activated one wardstone with their mouse. |
| Story and controls | Mouse clicks advanced NPC conversations, all three wardstones and the winch. The assisted route completed all ten objectives. Administrator teleports and command-assisted enemy defeats accelerated the run. Both players earned The Dawn Seal in the first two-player run, and both records persisted across the server restart into the terrain-stability build. |
| Boss and finale | A first-person iron sword click changed the custom king's server-recorded health from 85.4 to 79.4 in the final two-player run. The boss bar, custom model and equipment were visible. In the finale the restored actor and its subtitle were visible from the scripted camera. |
| Terrain cleanup | The first run left 190 changed grass or dirt blocks in its retired slot. With the revised terrain and normal random ticks enabled, both players returned to the Overworld and the session count returned to zero. A saved-chunk scan found zero residual blocks in the retired test slot. The engine's ownership rules were unchanged. |
| Visual review | Ground-level, aerial, interior, control and throne-hall screenshots were inspected. The first review led to revised timber framing, a taller chapel landmark, a mill wheel, castle facade detailing, better entry stairs and caption placement above the crosshair. |
| Voice playback | Kokoro v1.0 generated 20 distinct narrated lines across four voice profiles. All twenty decode as Vorbis with measured subtitle durations. In an actual Minecraft audio capture, Aldren's 9.34-second line matched the encoded waveform at normalized correlation 0.996. The terrain update retained the identical sound assets. A screenshot also records the displayed subtitle. |
| Authoring | The real Java NBT arch imported into the castle. Separate gzip fixtures verified Sponge v2/v3 block data and 90-degree stair rotation. Generated layouts retain a bounded block-write budget. |

The 38.5-second voice reel contains Sir Aldren, Mara, Oren and King Edrin in that order. The second audio file is an excerpt captured from the running client. [Dialogue reel](verification/kingdom-overhaul/dialogue-samples.mp3) · [Live client clip](verification/kingdom-overhaul/aldren-in-game.ogg)

The actual Minecraft screenshots show the route from ground level and from spectator viewpoints. [Village aerial](verification/kingdom-overhaul/03-aerial-village-and-ravine.jpg) · [Castle aerial](verification/kingdom-overhaul/04-aerial-castle.jpg) · [Village square](verification/kingdom-overhaul/05-village-square.jpg) · [Wardstone prompt](verification/kingdom-overhaul/07-wardstone-prompt.jpg) · [Castle approach](verification/kingdom-overhaul/11-castle-gate.jpg) · [King Edrin](verification/kingdom-overhaul/12-king-edrin.jpg) · [Finale](verification/kingdom-overhaul/14-restoration.jpg)

The standard runtime JAR has SHA-256 `db3ad89a430e4c48a2ce2e6605dacb440cf6275a0cf8122d90ffe8c61eed5239`. The optional Tideglass verification variant was rebuilt and validated as a package. The Chapter I runtime evidence applies to the standard JAR.

## Release gates

The runtime route was assisted. It supplies evidence of functional progression and input feedback. A fresh human playthrough without help, a casual group timing run, and listening approval for voice naturalness and intelligibility remain open. The audio interface in this environment could verify the recorded playback but could not provide listening review. The new storyline's first-play duration is still unmeasured. The actual Forever World modpack and licensed authentication were outside this run.

[Authoring and quality review checklist](ADVENTURE_AUTHORING.md) · [Asset and voice credits](ASSET_CREDITS.md)
