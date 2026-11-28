# Forever Adventures engine overhaul preview

This is a development candidate for **Minecraft Java 1.21.1, NeoForge 21.1.267 and Java 21**. The JAR runs on clients and the dedicated server without an additional required mod. The update ships the reusable engine and the existing two chapters. The Forgotten Kingdom demonstrates the new boss system. Skyglass Observatory stays installed for saved sessions and permanent progress and is hidden from new selection. Tideglass remains an optional authoring verification fixture.

**Install** `forever-adventures-1.0.0.jar` from the engine-overhaul prerelease on the server and every client. In an existing deployment, stop the server, back up the full world and player data, then remove the old JAR from all `mods` folders. Test a copy of the world before upgrading the live server. [Installation and rollback](RELEASE.md) · [Integration](FOREVER_WORLD_INTEGRATION.md) · [Commands](ADMIN_COMMANDS.md)

JAR SHA-256

```text
e21fc35b9d13e07efb01a0fd21af3f5e81e4e23a30e3ca9bcfd1f5658e124eb4
```

## What changed

| System | Preview capabilities |
| --- | --- |
| Terrain and placement | Seeded relief and islands, palette control, bounded carving, translated and rotated Java NBT and Sponge imports, entrance anchors, graded site search, foundation fill, collision and side-clearance checks, manual alignment, walkable roads and level bridges. Existing block-entity, fluid and entity safety checks remain in force. |
| Route validation | Optional chapter-local landmark and link graph. Authored destinations become required when a named objective completes. The checker walks the resulting block graph after each scripted gate opens. |
| Bosses | Opt-in managed combat with a scripted intro, authoritative phase and attack state, health thresholds, selectable attack schedules, windups, recovery windows, tethering and actor poses. The engine supports ground waves, sweeps, charge, leap, real arrows, beams, blasts and archived attack patterns. |
| Cinematics | Local keyframes support FOV, easing, hard cuts, framing a tracked actor, fades and letterbox settings. Timed cues drive actor poses, movement, lines, particles and sounds. The client suppresses held items and routine HUD layers during a cut and supports independent skipping. |
| Dialogue and controls | Compact bottom captions, independent objective instructions, optional local history, music ducking and fades, voice priority and concise interaction prompts. Labeled controls can use custom wardstones, winches or levers and can specify item conditions, feedback and cooldowns. |
| Atmosphere and portal | Player-local configurable fog. A dedicated VFX entity renders a filled gateway with animated layers, configurable shapes and a fallback. The server searches for a clear approach and accepts each player only after they walk into the opening. |

The Python authoring tools and Java validators are part of the source archive. Reusable schemas and worked examples are described in the [authoring guide](ADVENTURE_AUTHORING.md). The map evidence includes the source Java NBT and Sponge v3 files, generated layouts, and placement results.

## Automated checks

- The NeoForge build passed 12 Java engine checks and 9 Python authoring tests. Chapter validation passed Forgotten Kingdom, Skyglass Observatory and the optional Tideglass fixture.
- The compiled JAR and the copies used by both clients and the dedicated server matched the hash above.
- The previous combat-playtest JAR's exact Forgotten Kingdom definition is present under archived revision `dc416a35bc33ec9c1c8954f937f80edb3eea3877f2c05af36963cf6937590fb4`. Its manifest, layout and scenario were compared byte-for-byte. The same comparison passed for all three current Skyglass files. Catalog visibility lives outside these definitions, so it leaves their digests intact.
- The medieval wayhouse and sci-fi airlock fixtures were generated and reimported. The wayhouse route uses 10 walked nodes. The airlock rotates 270 degrees, gets 49 foundation blocks and uses an 8-node route. The fixtures check that the approach connects to the threshold and that every route step is valid.

## Dedicated-server and real-client results

The test ran two real Minecraft clients on a local dedicated server with a disposable world and offline authentication. Test setup used administrator positioning and kit provisioning. Enemy damage and the final conversation used ordinary Minecraft inputs.

| Test | Observed result |
| --- | --- |
| Catalog and portals | The Living Book displayed one new chapter. Two clients joined the same session by physically walking into the arcane gate one at a time. The second player remained in the Overworld until entering. A temporary QA data pack rendered a visibly distinct tech gate from the same JAR. |
| Cinematic and subtitles | Both clients saw the Chapter I intro without player arms and ordinary HUD layers. The voiced caption used the lower screen area. Backspace returned the second client to its preceding third-person view and restored the HUD while the first client stayed in the scene. |
| Boss fight and ending | The party was staged at objective 9. Server traces confirmed both phases and six executed attacks: slam, sweep, charge, volley, beam and blast. Normal mouse attacks brought the boss down. The client then clicked the restored king. Both players earned completion and trophies, returned to the Overworld and the session count returned to zero. |
| Same-chapter isolation | Two simultaneous Forgotten Kingdom sessions spawned their members exactly 512 blocks apart. A real right-click on Sir Aldren advanced one session from objective 1 to 2. The other stayed at objective 1. |
| Ordinary early exit | A player typed `/fa leave` and was returned to the Overworld. The exact vanilla NBT of the player's KEEP inventory, including armor, offhand and item durability, was unchanged. The other session stayed active. |
| Disconnect and clean restart | A player disconnected while two sessions were unfinished. The server restarted with both sessions at their original objectives. On reconnect the player reappeared in their assigned session with their test equipment. Both completion and trophy records survived. |
| Forced stop with temporary equipment | A QA-only data pack set the chapter to temporary equipment. A client entered through the portal and received only the configured spyglass. After a world flush the dedicated server process was killed. The client rejoined the same active visit. Running the player leave command through RCON restored exact inventory NBT, named item components, XP level and progress, and Survival mode. A second ordinary client login yielded the same data without duplication. |
| Administrator commands and cleanup | Exercised list, validate, reload, diagnose, objective, progress, grant, revoke, unlock, lock, default-access, extract and reset in the disposable world. Both reset slots cleared while their player records and a test block in the Overworld remained intact. |
| Map fixtures in game | Both imported structures were rendered in the disposable test world. Ground-level approaches, entrances and interiors and overhead views were visually reviewed. These examples show the import and placement technique at a small scale. |

Short two-client `tick query` samples of 100 ticks measured **4.7 ms average** and **26.9 ms at P95** around the intro. After the finale, a sample measured **2.0 ms average** and **4.1 ms at P95**. During the QA fixture scene change and session generation, a sample measured **29.0 ms average** and **77.9 ms at P95**. Minecraft targeted 50 ms per tick. These snapshots on one host leave sustained performance and heavily modded load unverified.

The evidence archive includes captures of the arcane gate, different tech gate, both clients during the boss intro, independent skip, boss combat and restoration, a short NPC exchange and both map fixtures. The screen captures are silent. Separate Ogg files are original in-JAR dialogue samples.

## Open acceptance items

- The current proof covers anchored imports, rough terrain, bounded carving and routes. It still needs authored examples of larger terrain forms and richer scenery, direct sightline and navigation tooling, and a fresh unassisted review of a complete chapter. Authoring-only validation cannot judge architectural quality.
- A second distinct boss concept, richer rigs and animation curves, advanced boss hazards, and cinematic prop and environment choreography remain follow-up engine work. The managed attacks shipped here were exercised through one encounter.
- The new subtitle scaling, sound-mix levels, caption synchronization and voice intelligibility still need a recorded audio and accessibility review across clients. The visual run confirms caption presentation. It does not supply human listening approval.
- Authenticated remote multiplayer, the actual Forever World modpack, graphics/shader interoperability, sustained multi-session load, administrator permission-denial and completion-suggestion UI checks, and a full restricted-inventory fault-injection matrix are unverified on this candidate. Prior regressions on earlier JARs remain documented in [TEST_RESULTS.md](TEST_RESULTS.md) and [COMPATIBILITY_TEST_REPORT.md](COMPATIBILITY_TEST_REPORT.md).
- The workflow still requires original or licensed assets and review by a level designer or player. A fresh full adventure generated from a one-prompt brief remains outside this preview's validation scope.
