# The Forgotten Kingdom — Bellward

Bellward is a replacement campaign built with the published River March engine. It starts at the southeast Salt Steps and runs west around a reservoir before turning north through the abbey and castle. The previous River March route, building designs, terrain generator, placements and objective positions are archived. Bellward has an independent terrain recipe, structural plans and coordinate system.

## Map and encounters

| Location | Design and play |
| --- | --- |
| Salt Steps and mill market | White windmill sails mark the starting destination. A three-building market includes a red-roof inn, a stone smithy and a covered store. Players clear the market, light its route and meet a witness inside the inn. |
| Reservoir road and quarry | The road skirts a real water basin. The quarry uses cut terraces, contrasting stone layers, cranework, archery cover and a closed records gallery. The party reads the three colored bases to open its grate in the correct order and meet the foreman. |
| Crofts and abbey | Two crofts, fenced fields and grazing wildlife sit on the uphill road. The abbey uses continuous roofs and a colonnaded court around its suspended bell. Locating three wardstones before the relay and gathering beneath the bell give the area two linked goals. |
| Orchard and west barbican | The orchard provides low cover against a caster. The road leads to a real rising grille between the west gate's stone arms. |
| Castle and lantern tower | A chamfered curtain, eight copper-roof towers, covered walks and the guardhouse enclose the muster yard. The lantern tower uses an octagonal two-height nave, a stepped copper roof, colored glazing and consoles that light during the fight. The Iron Vow rises, changes the arena and fights through three authored forms. |

Bellward has twenty objectives, five optional discoveries and a route that spans several distinct playable districts. The larger map also sets aside terrain as background and boundaries where it supports the route. Travel connects scenes, with encounters, clues and puzzles at playable destinations. A first unassisted run with a casual party still needs to establish whether the 45–60 minute target holds.

There are new Kokoro dialogue recordings, original synthesized scores and new skin, model and joint-track assets. The inherited engine supplies proximity dialogue, time-limited relays, sequence controls, gate motion, owned water, camera direction, ambient wildlife and managed boss attacks. Persistent player data still uses `forgotten_kingdom` and the Dawn Seal trophy.

## Build and layout verification

- Compared the JARs and source archives. All 156 Java class entries and all 105 files under `src/`, `tools/` and `gradle/` match River March byte-for-byte.
- Verified all 24 older archived and Skyglass definition files. River March's active map, manifest and scenario are carried byte-for-byte under archived revision `bca05a4828a535235267da3d30b24aac8ac8c7f6245fa01719b148ce2d2d529d`.
- Compared unique targets, checkpoints and switches. The 44 new coordinates share zero exact positions with the 36 from River March. The same-scale comparison is rendered from both packaged blueprints and labels the two separate routes.
- The build ran all 12 engine checks and 12 authoring tests. The content checks covered 45,466 Bellward placements, 585,609 owned writes, the twenty objectives, water containment, navigation gates, camera clearance and audio references.
- The exact candidate uses chapter revision `1c7dde0d03058d59e01e8f169260c3e07b855b063c52bd7447e52c9134ba9746` and JAR SHA-256 `ff17ea9f0a21bb5969155725ff3376bc664e04ec1de12dc448f8a8989c7583e3`.

To regenerate the chapter, run `python tools/author_chapter.py forgotten_kingdom`. Render the voiced lines with `PYTHONPATH=tools python chapters/forgotten_kingdom/render_dialogue.py` after configuring the existing Kokoro environment. Then run `python tools/package_release.py`. [River March authoring workflow](ADVENTURE_AUTHORING.md)

## Dedicated-server playtest

The first gameplay pass ran with two graphical Minecraft 1.21.1 clients, NeoForge 21.1.267 and Java 21. The loopback server used offline authentication in a disposable world. The test carried forward two copied permanent progress records.

A fresh Living Book reservation went from summoning to ready in 73.6 seconds and carried that gameplay candidate’s new Bellward revision in the journal. Both players walked into the portal independently. The second remained in the Overworld until crossing. A short 100-tick sample at readiness averaged 28.8 ms per tick with a 55.3 ms P95.

The first player walked toward Aldren and advanced the chapter without a right-click. The second client's captured OpenAL stream matched the new Aldren recording with 0.998 normalized correlation. The evidence archive contains the rendered line, actual game playback and the arrival cinematic.

The quarry and abbey checks used administrator positioning and selected objectives to isolate the new mechanics. Ordinary mouse clicks entered the three-lever order, then the connected quarry grille rose into its shaft. Walking through it triggered a second automatic conversation with Rook. Both clients helped tune the abbey's three timed stones. Standing beneath the bell completed its presence objective and lit the cloister. The outer portcullis retained collision until it lifted, then the player walked through.

The two-player session reached all three boss forms through ordinary sword strikes by the host. The server recorded combo, leap and shockwave, then beam, volley and mark, then charge, slam and sweep. Approaching Edrin resolved the finale. Both players returned to the Overworld and still held their Dawn Seal records.

The first pass also found two chapter issues. The opening camera's audience radius was one block shorter than the boss's wake distance. The release authoring data gives the camera a 24-block radius for a 23-block wake distance. The first saved cleanup left 437 dirt blocks under built cover. The release uses 692 stable moss cells wherever authored cover would have buried grass. All 437 detected positions are addressed, and the geometry, objective coordinates, dialogue and combat data are unchanged from the first gameplay pass.

Both clients and the server loaded the JAR matching the release SHA-256 above. A second Living Book reservation became ready in 76.0 seconds and used the release revision. Both clients physically entered the fresh map again.

The staged walk-in on the release JAR started the cinematic from an ordinary entry at floor level, showed the letterboxed camera and raised the boss from world Y 78 to 82.10 while changing the sampled arena light. Both camera viewpoints were recorded. The test reset returned the party and the saved region contained zero remaining non-air blocks in the retired slot’s 432 × 80 × 432 authored bounds.

The complete 45–60 minute casual playthrough, authenticated multiplayer and the actual Forever World modpack still require playtesting.

## Installation and rollback

Install `forever-adventures-1.0.3-bellward-playtest.1.jar` on the server and every client with Minecraft Java 1.21.1, NeoForge 21.1.267 and Java 21. Stop and back up the world before replacing the previous JAR. Remove older Forever Adventures JARs from each `mods/` folder so there is only one installed version. Start a new session to see Bellward. An existing session keeps its pin.

To roll back to River March, restore the complete pre-upgrade world backup and install the matching `v1.0.2-river-march-playtest.1` JAR on the server and clients. Use the matching backup so the earlier engine can resolve every session’s saved revision. Keep a separate backup of any later progress before rolling back.
