# The Forgotten Kingdom reauthor playtest

**Build** `forever-adventures-1.0.1-kingdom-playtest.1.jar` for Minecraft Java 1.21.1, NeoForge 21.1.267 and Java 21.

The new story starts above a flooded valley. Players help the village reclaim its crossing, restore the watch signal, retake the castle yard and break the crown's hold on King Edrin. The adventure targets 45–60 minutes for three casual players. That target needs an unassisted timing run.

## What the two chapters use

| Feature | Engine-overhaul preview | Reauthored playtest |
| --- | --- | --- |
| World | Previous Thornmere layout and buildings | New sloped valley, river incision, lantern roads, damaged ferry, orchard and fortress. Seven original NBT buildings placed on authored grades using rotated thresholds and walkable connectors. |
| Route | Ten objectives on the earlier path | Sixteen objectives through the inn, market, river, orchard, watch route and Crownkeep. Three secrets. Landmark tests detect early access to the causeway's far bank, castle ward and audience hall. |
| Encounters | Existing village and courtyard combat | Market stalls and courtyard fountain provide cover. Three encounter locations use authored gear, patrols, a spellcaster and a commander squad. |
| Controls | Wardstones and a bridge winch at their earlier locations | Repositioned winches and labeled stones have dedicated sounds and particles. The timed watch signal shares a genuine party window, with an untimed route to scout first. |
| Boss | Two managed phases in the old throne room | Original rig and two visual transformations, three phases, a raised hall, eight attack patterns, floor warnings, and separate entrance, transition, defeat and restoration sequences. |
| Direction | Boss and ending scenes | Arrival, causeway, watch signal and hall reveals plus boss cinematics. Keyframes, lens shifts, cues, optional local skipping and lower-screen caption treatment use the reusable engine. |
| Portal and atmosphere | Default arcane portal and default dimension fog | Teal angular rift, authored approach direction and distance fog. Regional exploration, combat and boss cues use three original scores. |
| Voices | Earlier recordings | Thirty new measured Kokoro recordings across seven voices. Earlier recordings and textures remain for archived sessions. |

[Pre-change audit](KINGDOM_REAUTHOR_AUDIT.md) · [Authoring workflow](ADVENTURE_AUTHORING.md)

## Build and save compatibility

The new manifest uses the stable ID `forgotten_kingdom` and the same **Dawn Seal** trophy. The previous published manifest, layout and scenario are included byte-for-byte at revision `a9f3cd81d0c7fa1ce5199788088e33cdb7ae5ddff6a66af38eb6af29ab3eb3ba`. The earlier archive file contents and Skyglass's current files match the last published JAR. All old sound event names still resolve to the same assets.

The authoring run produced 20,560 placements and 237,317 planned block writes. Validation passed the new route, all six enemy roles, camera bounds, and the existing Skyglass and Tideglass chapters. The NeoForge loader caught a squad value outside its allowed haste range on the first boot. The final configuration uses 25% haste and the Python validator now checks the same bound.

The release JAR has SHA-256 `3001590b21fd9c4eda83b289b03a507a2fbff584b8a9a47fd10a19cdf3a7ce44`. The final build passed 12 Java engine checks and 9 Python authoring tests.

The first playable build, SHA-256 `8933b259cdafe313e4210100d1d804b46b7a43ed8d9f280b4182ccd62670cb70`, supplied the full demonstration below. At cleanup the ownership guard left 490 grass blocks that vanilla had converted to dirt. Region data confirmed all 490. The release recipe uses stable rooted dirt under cover and regenerates the walkway pass. The release change affected 527 cells in the layout. Story, bosses, voices, and Java code match the first playable build.

## First playable build demonstration

The candidate ran on a disposable local dedicated server with two Minecraft clients and offline authentication. The setup provisioned gear and used commands to reach selected stages and correct aiming. The players used real keyboard and mouse inputs for portal entry, movement, interactions, and combat. The aerial photographs used a spectator view.

| Test | Observed result |
| --- | --- |
| New versus archived revision | The Living Book created a new reservation with definition `771232096db708054217801ca081ad01287a7f42457fe309b91a551c3054086d`, the current chapter in the packaged JAR. Both clients entered by walking into the gateway. The second stayed in the Overworld until entering. Two profiles copied from the earlier test world still displayed their prior completion and the Dawn Seal. |
| Route and interiors | A player walked 30.6 blocks on the lantern route using ordinary movement. A right-click on Sir Aldren played the wide valley reveal. An actual right-click on Mara in the furnished inn advanced the objective. Overhead views and ground-level shots were inspected. |
| Controls and barriers | Three real clicks advanced the causeway objective, removed its grille and played the bridge reveal. A player walked the full crossing to the north pump house. Three real clicks completed the timed watch signal. Clicking the audience seal opened the throne route and played its own scene. |
| Cinematic and caption presentation | The first-person capture shows the ordinary HUD, shield and held item outside the cut. The valley, causeway and boss captures show clean letterboxed views and small bottom captions. Client chat was inspected for duplicated story dialogue and routine objective text. |
| Voice playback | Thirty new Vorbis lines are packaged. Two representative lines were also captured from real OpenAL output. Comparing the capture to the packaged sound matched the portal invitation at correlation 0.864 and the valley narration at 0.725. Separate Ogg extracts are included with the videos. |

The runtime checks used a local QA world. An unassisted first playthrough by three casual players, the 45–60 minute timing target, subjective voice review and the actual Forever World modpack remain unverified. The full restricted-inventory fault suite was not repeated for this content build. The inventory transaction and save-journal formats are unchanged.

## Exact release retest

The dedicated server and both Minecraft clients loaded JARs with the published checksum. A fresh Living Book reservation pinned release revision `0c95cd0088629641fb7304f443ee63957401fcafcb234c80161c6a5b3b95c457`. The two clients again joined separately by walking into the rift. The valley conversation and cinematic played from the new chapter.

In the rebuilt market the guard held a sword and shield and the bowman held a bow. The server traced actual vanilla arrow entities as the bowman fired. In the throne room one client skipped back to the normal HUD while the other client stayed in the cinematic. Three boss phases ran. Traces confirmed sweep, shockwave, leap, beam, volley, blast, charge and slam. Survival sword hits killed the boss. A real right-click on Edrin completed the finale. Both profiles kept the Dawn Seal and both players returned to the Overworld.

The session count returned to zero. After flushing the world, an independent region-file scan found **zero residual blocks** in the retired slot's chapter volume. The guard that protects foreign blocks stayed in place. The earlier test slot remains untouched. The retest observed 10.2 ms mean and 34.3 ms P95 over 100 local server ticks after completion.

The complete screen recordings are from the first playable build. The `release-candidate/` screenshots and the separate retest transcript are from the released bytes. Entry, progression and combat tests were staged as described above. A fresh three-person first playthrough is the next measure of navigation, encounter difficulty and the 45–60 minute target.
