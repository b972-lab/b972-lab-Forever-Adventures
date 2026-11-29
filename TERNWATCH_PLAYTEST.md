# The Forgotten Kingdom · Ternwatch playtest

Ternwatch is a new campaign for the same `forgotten_kingdom` chapter ID. King Edrin has trapped his people behind the valley gates. The players clear a market, follow the ferry keeper’s directions to open a marsh crossing, signal the waiting families, and confront the king in the glass hall. The older mill route remains available to sessions pinned to Living Bellward.

## What this chapter uses

| Existing system | Ternwatch content |
| --- | --- |
| Architecture and assembled-world validation | The new 432 × 432 map uses seven workshop library placements with separate entrances, foundations, furnished rooms and clearance checks. The marsh crossing, signal station and fort are newly built for this map. |
| Owned water and wildlife | A real shallow-to-deep marsh has bounded water, bridge approaches, fish and separate orchard habitats. |
| Persistent residents | Six authored inhabitants begin in their home districts. They use bounded waypoints, carried tools and activity clips. Gold marks and proximity dialogue identify the current story interaction. The restored king enters at the finale. |
| Objective mechanics | A reachable arrival radius marks the market and orchard. A three-channel linked circuit lights the lamps and lifts the crossing grate. Three ridge controls share a cooperative timer. The fort gates have physical moving bars. |
| Cinematics and boss presentation | The opening uses turn, gesture and movement tracks. The Iron Vow uses three health phases, lifted poses, existing combat patterns and a progressive change to real floor, lighting and spire blocks. |
| Dialogue and scoring | Twenty-two new Kokoro recordings use six voices and measured subtitle durations. The three original musical cues cover travel, combat and the boss. |

See `chapters/forgotten_kingdom/{author,ternwatch_map,ternwatch_cast}.py` for the data-driven authoring example. To regenerate from source, install the NBT and neural voice dependencies in `ADVENTURE_AUTHORING.md`, run `python tools/author_chapter.py forgotten_kingdom`, then `PYTHONPATH=tools python chapters/forgotten_kingdom/render_dialogue.py`. Run `python tools/package_release.py` with Java 21 to validate and package.

## Installation and rollback

Install `forever-adventures-1.0.5-ternwatch-playtest.1.jar` in the `mods/` directory on the server and each client with Minecraft Java 1.21.1, NeoForge 21.1.267 and Java 21. Stop the server and back up the whole world before updating. Start a new Forgotten Kingdom adventure in the Living Book to see Ternwatch. An unfinished chapter uses its stored definition hash. Completion and Dawn Seal trophies keep their original IDs.

For rollback, pair the matching pre-upgrade world backup with `v1.0.4-living-bellward-playtest.1` on clients and server. Keep a separate copy of the newer save. [Living Bellward rollback release](https://github.com/b972-lab/b972-lab-Forever-Adventures/releases/tag/v1.0.4-living-bellward-playtest.1)

## Verification

- Built with Java 21. All 14 engine checks and 13 authoring tests passed. The validator accepted Ternwatch, Skyglass and the separate Tideglass proof definition. Ternwatch has 16 objectives and 478,477 authored block writes.
- The packaged release contains 163 engine classes identical to Living Bellward. All 27 older archived definition files and 124 existing packaged speech or score files matched byte-for-byte. The three formerly active Living Bellward definition files match their new archive entries. The Skyglass files match the previous release.
- The actual JAR booted on a loopback NeoForge dedicated server with two real Minecraft clients. A newly summoned session loaded the current Ternwatch revision after 41.3 seconds. Both players joined through the portal independently, with existing Dawn Seal records. Ordinary walking started Aldren’s proximity conversation and cleared the market arrival objective. The harbor worker was present before any story objective called for that resident.
- The crossing was tested after administrator staging. Mouse right-clicks changed the intermediate circuit state, lit all three lamps and raised the physical grate. Ordinary walking crossed the open bridge and advanced the orchard arrival. Both clients operated the timed ridge relay, and a right-click on the copper wheel lifted the outer fort gate. The location screenshots cover the market, inn, marsh, orchard, ridge, fort and glass hall.
- Two real clients walked into the glass hall after checkpoint staging. The camera sequence played for both clients, and sampled blocks showed the floor changing before the spires reached full height. Ordinary sword combat crossed both thresholds and defeated Edrin. His finale returned the players to the Overworld with their Dawn Seal records. The saved-region scan found zero residual blocks in the retired 432 × 80 × 432 slot.
- A post-generation 100-tick sample reported 26.4 ms average, 72.7 ms at the 95th percentile and 75.3 ms at the 99th percentile. This measures the local QA environment with two clients.

A whole unassisted playthrough and the 45–60 minute target remain unverified. The runtime tests staged several checkpoints and skipped intermediate encounters. Authenticated multiplayer, modpack compatibility, and a fresh restricted-inventory fault matrix remain open for this JAR. The captures show gameplay visuals and subtitles. The accompanying Ogg samples provide the actual dialogue, which still needs a subjective listening review.
