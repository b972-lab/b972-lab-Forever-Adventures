# River March engine refinement playtest

This prerelease expands the Forgotten Kingdom to a **416 × 416** world. The playable route still follows the village and river into Crownkeep. The surrounding land forms the wider valley. The same `forgotten_kingdom` ID, Dawn Seal trophy and archived revisions remain available.

## Audit and corrections

| Observed issue | Cause and change |
| --- | --- |
| Unconnected bars, panes and fences | Bulk placement suppresses shape updates. New blueprints can compute bars, panes, fence connections and stair corners from the final assembled block map using vanilla predicates and the verified stair rule before placement. |
| Detached roof layers and bad windows | Earlier roofs placed independent sloping strips and some windows depended on later updates. The new recipe backs roof courses and ribs, uses full glass in chosen recessed openings, and validates declared roof connectivity and window frames. |
| Trees on buildings | Surface sampling allowed roofs to count as soil and checked mainly the trunk. Core vegetation now tests eligible soil plus the full tree volume against occupied blocks, designated buildings and roads. |
| Glass river and fountain | The previous catalog disallowed all fluids. The new opt-in basins contain actual vanilla water and air for spread. The guard confines vanilla spread from an owned basin to its declared footprint. Budgeted cleanup seals wet cells before removing lining and then removes the temporary plugs. |
| Gates vanished before their shots | Open commands cleared collision as soon as the objective advanced. Animated gates move connected physical bars into an owned shaft as the cut starts. A completed objective journals the intended open state before motion, so reloading reconciles the shaft to its final position. |
| Static-looking boss attacks | The previous boss loop updated on a ten-tick cadence and mostly swapped arm poses. Precise bosses now use per-tick attack scheduling, named joint keyframes and a timed sword arc or two-pass combo. Charge checks sweep the traveled segment and leap damage checks the actual landing. The intro raises the entity and changes authored arena lights. |
| Required NPC clicks and chat repeats | Voiced talk objectives can opt into proximity and sightline checks. The session journals the trigger, defers while other speech is playing and advances after the line. Routine inactive-control and checkpoint messages now use the action bar. |
| Flat portal edge | The front silhouette is preserved. The detailed renderer adds sloped side faces and fragments that move through depth. |
| Quiet world | Chapter habitats activate vanilla animals near players, cap their roaming and mark them as session-owned. |

The wider map exposed a catalog startup issue in Java’s immutable hash table. A watchdog trace showed it probing clustered block positions. The catalog now uses a chained snapshot for connectivity resolution. The packaged build includes that correction.

## Exact build and test setup

- JAR `forever-adventures-1.0.2-river-march-playtest.1.jar`
- JAR SHA-256 `6db011e215281c6cbae3a55486fc0e15adccfe8ba614d991973308457f6dda11`
- Fresh Kingdom revision `bca05a4828a535235267da3d30b24aac8ac8c7f6245fa01719b148ce2d2d529d`
- Dedicated NeoForge 21.1.267 server and two graphical Minecraft Java Edition 1.21.1 clients, all using the same JAR and Java 21. The server used offline authentication on loopback and a disposable world. Random tick speed remained at the default of 3. Natural mob spawning was disabled for the test. The session’s authored enemies, habitat animals and water used the normal server simulation.

| Check | Result and method |
| --- | --- |
| Build and content | Gradle built the JAR and ran all 12 engine checks and 12 authoring tests. The validator checked Kingdom, Skyglass and the separate Tideglass proof chapter. River March has 16 objectives, 53,909 compiled placements, 619,181 writes and 77 audio events. |
| Stable chapter data | Compared the two release JARs. All 18 previously archived definition files and all three active Skyglass definitions were byte-identical. The preceding active Kingdom layout, manifest and scenario were byte-identical in the new archive under `0c95cd0088629641fb7304f443ee63957401fcafcb234c80161c6a5b3b95c457`. The two copied QA profiles already had the chapter trophy before starting. |
| Fresh chapter and voluntary entry | Summoned from the real Living Book menu. Both players walked into the gate independently. The second stayed in the Overworld while the first entered. The new session journal matched the fresh chapter revision above. Captured the portal front, diagonal, edge and rear. |
| Proximity dialogue | Walked 3.19 blocks from the session arrival toward Aldren. The subtitle and cinematic fired and the objective advanced with no NPC click. |
| Dialogue playback | Captured the real client’s OpenAL output while selecting Resume. The invitation matched the bundled Kokoro clip with 0.883 normalized correlation. |
| Physical gate | Staged the causeway objective, then clicked all three controls with an ordinary mouse. Connected bars still occupied the lower opening when the cue began. They rose within about three seconds and remained connected in the shaft. Ordinary movement across the bridge advanced the next objective. |
| Water and wildlife | Sampled the river’s actual water, observed the castle fountain’s falling water and located a live session-owned salmon. Temporarily removed one fountain lining block and confirmed the water stayed inside its declared volume with fluid ticks enabled. Restored the block afterward. |
| Crown introduction | Used goal staging and Survival player positioning to start the encounter with two clients. The boss’s measured Y rose from 67.07 to 70.15, and a sampled arena light changed to dark prismarine during the cut. The other client skipped independently. |
| Physical attacks | Server traces during ordinary Survival combat recorded phase 1 combo, shockwave and leap, phase 2 beam, volley and blast, and phase 3 charge and slam. Player health samples fell across the charge and slam windows. Sword strikes in the real client drove the boss through the phase thresholds. |
| Finale and cleanup | A real client killed the Crown encounter with sword attacks. Approaching the restored king advanced the ending without a click. Both clients returned to the Overworld and kept their Dawn Seal records. The slot cleared from the journal and a scan of the saved region found zero remaining blocks in its 416 × 64 × 416 bounds. |
| Restart during gate motion | Opened a second session. Stopped the server while the gate still occupied the lower opening and the next objective was journaled. The saved chunk confirmed connected bars below and air above. After restarting and reconnecting, the lower opening was air and the bars were in the shaft. The player walked through to advance and then used `/fa leave`. Their return position, keep-mode inventory and trophy record matched the session checks. A forced process kill during the animation remains untested. |
| Budget snapshot | One 619,181-write instance became ready about 49 seconds after summoning under the default generation budget of 1,600 writes or 4 ms and four chunk prefetches. One 100-tick generation sample averaged 25.5 ms with P95 at 70.2 ms. A sample at readiness averaged 19.3 ms with P95 at 69.5 ms. A late-session sample averaged 4.2 ms with P95 at 22.4 ms. These are brief localhost samples. |

## Scope

The portcullis is a discrete physical lift. Its shaft, timing, sound and collision use the same authored definition. Other moving structure types are future extensions. Supported fluids in this version are free vanilla water in explicit bounded volumes. Modded liquids and waterlogged layout states are still rejected. Direct third-party block writes are outside the spread hook. Layout width and depth have a 448-block cap to retain safe slot spacing.

The reusable construction validator handles declared gables, backed roofs, windows, access points and occupancy. Other roof types and directional states require explicit authoring or imported structure states. The animation format uses joint tracks on the existing Minecraft-style skeletal rig. The chapter supplies authored clips and geometry. Gameplay switching still uses the existing attack framework with precise scheduling. Arbitrary attack graphs, automatic boss-arena closure, general summoners and custom nonhumanoid rigs remain open. The ending, voice performances and core sequence build on the previous edition. Subjective human voice, art and balance approval remain open.

The wider map adds terrain around a retained central route. The village, bridge, watch and castle form a connected sequence, and several extra areas serve as scenery. The evidence includes camera positions made with spectator mode and test positions set with administrator commands. The complete unassisted route, setup on the authenticated Forever World modpack and the 45–60 minute first-play target with three casual players still need verification.

## Installation and rollback

Install Java 21, Minecraft Java Edition 1.21.1 and NeoForge 21.1.267. Stop the server and back up its whole world folder before replacing the old Forever Adventures JAR. Put the same candidate JAR in the server and each client’s `mods/` folder and remove any duplicate versions. Run in Easy, Normal or Hard so encounters can spawn. Start a fresh session from the Living Book to see River March. An unfinished session keeps its pinned map.

To roll back, stop the server and restore the complete pre-upgrade world backup with the matching `v1.0.1-kingdom-playtest.1` JAR on the server and clients. Keep a separate copy of the newer world before restoring. The older engine cannot recover a newer water-based reservation on its own. [Release and rollback](RELEASE.md)
