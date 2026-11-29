# Forever Adventures development status

Ternwatch `1.0.5-ternwatch-playtest.1` regenerates The Forgotten Kingdom with the existing Living Bellward engine. The content includes a new route, an animated bridge entrance driven by a linked circuit, scheduled residents, and a new managed boss stage. The stable chapter ID and Dawn Seal remain the same. [Ternwatch results and limits](TERNWATCH_PLAYTEST.md)

Living Bellward `1.0.4-living-bellward-playtest.1` adds reusable architectural plans and assembled-world checks, resident schedules and activity anchors, animated NPC markers, and progressive collision-aware environment changes. Chapter I has a walkable mill arrival target between permanent orange flags. [Living Bellward implementation, regression evidence and limits](LIVING_BELLWARD_PLAYTEST.md)

The sections below also record evidence from earlier development candidates. Use the Living Bellward report for checks run against the current JAR.

Chapter I now exercises six configurable enemy roles with bounded patrols, real projectiles, equipment rendering and coordinated attacks. [Encounter combat verification](ENEMY_COMBAT_TEST_REPORT.md)

The Chapter I overhaul preserves previously pinned sessions and permanent chapter records. [Current visual and gameplay verification](KINGDOM_OVERHAUL_REPORT.md)

The Forever World integration update adds versioned equipment support, per-slot crash recovery records and configurable layout budgets. See the [current compatibility test report](COMPATIBILITY_TEST_REPORT.md) for the exact tested builds, duplicate-recovery check and remaining staging gates.

This is an updated **development candidate** for Minecraft Java Edition 1.21.1, NeoForge 21.1.267 and Java 21. The default JAR contains The Forgotten Kingdom and The Skyglass Observatory. A separate verification variant includes The Tideglass Lockhouse.

## Engine and content

| Feature | Implemented behavior and verification |
| --- | --- |
| Merchants | Context-validated shop screen, component-aware cost matching, atomic inventory planning, finite player-specific stock and replay-resistant request tokens. Two paid trades succeeded in a real client, the exhausted offer rejected another purchase, and stock persisted after a forced stop. |
| Cinematics | Authored easing and keyframes, client-only camera, retained server position, per-profile opt-out, configurable skip key and cancellation on damage or departure. A live three-client sequence showed the camera and text. Backspace restored manual view on the final JAR while narration continued. |
| Boss combat | Health phases, boss bar, radial bursts, directional fans, targeted marks and lanes. Warnings combine speech-friendly text, sound and ground effects. All hit shapes passed automated checks. The live Kingdom encounter measured damage with vanilla mob AI disabled and exercised phase changes. |
| Voice and accessibility | One client cue starts relative speech and wrapped subtitles using the same clip duration. Story lines have priority over optional conversation, and cinematic narration starts the camera when it reaches the playback queue. OpenAL output was recorded and matched against the authored source clips. |
| Actor presentation | Reusable textures, rigged cuboid attachments and optional blink variants. The custom Tideglass actor rendered in-game. |
| Data compatibility | Original chapter files are archived by exact definition hash. New sessions select current definitions and pinned sessions resolve their archived definitions. A fixture derived from the earlier QA save rebuilt a pinned instance and retained its existing completion and trophies. |
| Session safety | Batched chunk prefetch, budgeted writes and fair scheduling across slots. Shared-party and distinct same-chapter sessions were tested with three clients. Tests compared exact restored player data after forced-stop, disconnect and interrupted-return cases, including repeat-login idempotence. The final JAR built and reset eight unoccupied instances without changing an Overworld sentinel. |
| Chapter audit | Both chapters retain their original objective count and receive more readable world landmarks, differentiated gameplay and visible finales. See [ADVENTURE_AUDIT.md](ADVENTURE_AUDIT.md). |
| Authoring | One archived brief led to Tideglass terrain, a genuinely new linked-channel mechanic, actor geometry and textures, voice assets, a score, and an automatic JAR build. Three clients completed its route. See [ADVENTURE_AUTHORING.md](ADVENTURE_AUTHORING.md). |

## Remaining production gates

- Measure normal first-playthrough length and accessibility in fresh solo and three-player groups. Runtime checks completed assisted routes with administrator positioning and combat commands. They verify the scripted state transitions and ending.
- Benchmark sustained server load with the configured session limit and representative hardware. Short localhost samples passed the average tick budget and still showed occasional long ticks around generation and reconnect.
- Extend the inventory matrix to shutdown at each transfer boundary, unsupported third-party inventory integrations, full-overworld multiplayer play and corrupted-save recovery. Restricted modes check versioned equipment adapters and audited passive mods. The two shipped chapters use ordinary existing equipment. [Forever World integration](FOREVER_WORLD_INTEGRATION.md)
- Run an authenticated remote multiplayer round and broader playback checks across audio drivers, client resource packs and latency conditions. The tests here used separate real Minecraft clients connected locally to a dedicated server in a disposable offline-mode test world.

The archive format preserves the world journal schema and stable chapter IDs. If an external data pack produced a pinned revision, retain that exact revision when updating. The validation and release procedure is in [RELEASE.md](RELEASE.md). See [TEST_RESULTS.md](TEST_RESULTS.md) for the exact test scope and measurements.

## Engine overhaul preview

The current build is prepared for Minecraft Java 1.21.1, NeoForge 21.1.267 and Java 21. The reusable changes cover anchored terrain and structure composition, progression-aware route validation, managed bosses, cinematic direction, compact captions, a visual portal entity and optional interactive-control cues. The Forgotten Kingdom uses the boss integration as its playable demonstration. Skyglass Observatory retains its data and ID. New selection hides Skyglass and the book still offers resumable Skyglass sessions to their existing participants.

The earlier production gates above remain relevant. Consult the [overhaul report](ENGINE_OVERHAUL_REPORT.md) for the current JAR's own verification, representative media and remaining feature gaps. The earlier test report remains historical evidence for those earlier binaries.

## Reauthored Forgotten Kingdom playtest

The original chapter ID and trophy are unchanged. This candidate replaces the published terrain, building layouts, route, story and boss encounter. It adds a themed gateway, seven anchored NBT structures, a timed watch signal, new narration and three scores. See the [audit](KINGDOM_REAUTHOR_AUDIT.md) and the [playtest report](KINGDOM_REAUTHOR_PLAYTEST.md) for the exact tested scope.

## River March engine refinement

The current candidate adds assembled block-state resolution, architectural and vegetation validation, bounded water, physical lifting gates, ambient habitats, proximity dialogue, precise boss timing and authored joint tracks. The Forgotten Kingdom chapter uses these systems and a 416 × 416 layout. See the [River March test report](RIVER_MARCH_PLAYTEST.md) for runtime coverage and remaining gaps.

## Bellward content-only regeneration

The Forgotten Kingdom has a fresh 432 × 432 design with twenty objectives, five optional discoveries and a distinct three-phase fight in a new lantern tower. Bellward uses the River March runtime and the existing authoring tools. Archived sessions retain their stored revision. See [the Bellward playtest report](BELLWARD_PLAYTEST.md) for deployment and verification.
