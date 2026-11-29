# Living Bellward playtest

Living Bellward revises The Forgotten Kingdom's existing campaign. It addresses the mill arrival blocker, adds inhabitable settlements, and gives the Iron Vow a progressive transformation. The portal art, portal behavior, existing boss attack definitions and the Dawn Seal remain part of the campaign.

## Implementation

| Area | Change |
| --- | --- |
| Architecture | Nine original Java NBT templates and metadata records cover the tapered mill, three canvas stalls, an inn, a smithy, a store, farm cottages and the castle guardhouse. The settlement planner budgets spacing and foundations. Final validation checks footprints, rooms, entrances, roofs and declared supports. |
| Grounds | Irregular multi-depth reservoir bands use owned vanilla water. The croft yards and fence lines have retaining foundations. The surrounding terrain and vegetation add smaller-scale variation to the existing route. |
| Mill arrival | The new trigger sits on the dirt approach between two orange flags with permanent lanterns. It accepts an approach within five blocks of that walkable target. The old Bellward revision remains pinned for unfinished saves. |
| Residents | Seven authored routines use bounded vanilla navigation, pauses, equipment and local look/arm clips. Ordinary inhabitants are eligible from session arrival, including characters whose dialogue becomes relevant later. The restored king is an intentional story arrival. |
| Story cues | A golden bobbing mark identifies the current story actor in normal view. Optional and merchant presentation styles are configurable. Aldren turns, gestures and walks during the opening timeline. |
| Iron Vow | The opening and phase scenes progressively apply owned floor markings, rising crystal sections and light changes. Physical geometry and collision update together. The original levitation, damage mechanics and phase thresholds remain authored in the fight. |

The resident simulation materializes entities in nearby loaded chunks. A stable identity and a slot-local journal snapshot track position, route cursor and dwell timing. Routines support scheduled stops and conditional objectives. The current version has waypoint routes and the existing player-following companion behavior. NPC-to-NPC following, individual marker state for optional interactions, generalized furniture planning and smoothly interpolated moving display blocks remain follow-up work. The in-game captures and the playable route are the evidence for this candidate's art. A full relaxed three-person run still needs a human playtest.

## Verification

Tested with Minecraft 1.21.1, NeoForge 21.1.267 and Java 21. Two real clients connected to the same disposable dedicated server in offline mode over loopback. The first two sessions tested the restart and boss behavior. The final build corrects the overhead glyph and adds two quarry lintel supports. The comparison of the two JARs is in `release-parity.txt`. The media includes raw client captures and selected speech tracks from the JAR.

| Check | Result |
| --- | --- |
| Build and automated regression | Build succeeded. All 14 Java engine checks and 13 Python authoring tests passed. The validator accepted Forgotten Kingdom and Skyglass as well as the separate Tideglass proof definition. |
| Chapter admission | A fresh session loaded the current revision in 70.9 seconds. Both clients joined by walking through the gate independently. Their copied completion records and trophies were present on admission. |
| Mill courtyard | Ordinary Survival movement advanced the opening conversation, then cleared step 2 on the road at the orange flags. The script used position reads and could adjust the view angle. Player movement during the route used keyboard input. |
| Resident behavior and restart | The millhand was already present at objective 1. Position samples measured normal movement between activity stops. A graceful stop saved the route state. Both clients rejoined at objective 3 and the local population restored exactly one millhand with the same UUID. |
| Final JAR UI and route | The exact release JAR was installed on the server and both clients. A new session loaded the current definition with both trophy records present. The golden exclamation mark was visible from two angles and disappeared when the HUD was disabled. Ordinary approach triggered dialogue, and both clients' session advanced past the mill courtyard through Survival walking. |
| Boss combat | The test used administrator staging to reach the tower and ordinary Survival sword combat to cross both health thresholds and defeat Edrin. Server traces show combo, leap and shockwave, then beam, volley and mark, then charge, slam and sweep. Material probes confirmed changed floor and spire blocks. |
| Completion and cleanup | Edrin's finale reached completion. Both clients returned to the Overworld with their permanent completion and Dawn Seal trophy records. Anvil scans after both normal completion and the final JAR's administrator reset counted zero residual blocks in each retired slot's 432 × 80 × 432 authored bounds. |
| Earlier content and combat | Archive comparison found 21 earlier Forgotten Kingdom definition files unchanged. The three previous active definition files are byte-identical in the new archive. All 23 Skyglass definition files match the prior shipped JAR. The arena attack lists, health thresholds and regular combat, portal, inventory and equipment classes match the previous playtest. |
| Performance sample | The server reported 18.3 ms average, 51.6 ms at the 95th percentile and 85.9 ms at the 99th percentile in a 100-tick sample following readiness. This was a short localhost sample with two clients. |

The full 45–60 minute casual run, authenticated remote play, the Forever World modpack, a restart mid-transformation and a new forced-stop inventory duplication matrix remain unverified on this candidate. The bundled Forgotten Kingdom uses the existing-equipment policy. The test reused the previous voice masters and used no-output OpenAL during video capture. The evidence archive includes the packaged Ogg dialogue separately. The visual inspection covered the revised settlement, mill route, inn, smithy, farm, reservoir, quarry, gate and boss arena. This revision adds supports to the quarry entrance lintel and retains the quarry route, abbey and main tower. These images and recordings support a human review of the architecture and cinematics.

## Deployment

Install the same `forever-adventures-1.0.4-living-bellward-playtest.1.jar` in the server and client `mods/` folders with Minecraft Java 1.21.1, NeoForge 21.1.267 and Java 21. Stop the server and back up the whole world before upgrading. Start a fresh Living Book session for the revised route. The installed catalog resolves saved sessions against their pinned revisions.

In a fresh session, follow the dirt road past Aldren and walk between the two permanent orange flags beside the mill. The separate turn-wheel lamps light during a later objective. If an older pinned session is blocked on the original step 2, an operator can check `/fa admin list` and run `/fa admin objective <slot> 3` to advance that specific session. This updates the session objective without changing permanent progress.

For rollback, restore the pre-upgrade world backup with matching server and client JARs from `v1.0.3-bellward-playtest.1`. The backup pairing preserves a catalog revision for every active save. Keep any newer world backup separately.
