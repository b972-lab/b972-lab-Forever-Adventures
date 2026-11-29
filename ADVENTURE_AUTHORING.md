# Authoring a Forever Adventures chapter

Each chapter ships inside one NeoForge JAR. Its source lives in `chapters/<stable_id>/`. Chapter IDs identify permanent completion, access and trophy records. Assign a new ID once and retain it across revisions.

## From one prompt to a chapter

1. Read [chapters/catalog.json](chapters/catalog.json) and open the source and test fixtures for each existing chapter. Identify story beats, terrain, interactions and combat already used.
2. Write the new chapter’s premise, player motivation, ending and signature mechanics in the catalog. Target a first playthrough of 45–60 minutes with a party of three and another pass in solo mode. Treat actual timing as a playtest result.
3. Create `chapters/<id>/author.py` with `ID`, `SIZE`, `build(layout)`, `story(chapter)` and `artwork()`. Use `tools/author_chapter.py` and an existing chapter as API examples. Write terrain and authored structures as bounded inclusive cuboids. Create floors and headroom at every start, checkpoint and NPC spawn. Make exits and clue locations legible in the world.
4. Author objectives, NPCs, optional dialogue branches, encounter compositions, waypoints, clues, closing scene and trophy. Use short, voiced lines. Give each objective both a visible destination and a concrete hint. Check all paths in solo and multiplayer, including participants arriving after a stage advances.
5. Generate the authored data and assets from the project root.

   ```sh
   python3 tools/author_chapter.py <id>
   python3 tools/chapter_media.py <id>
   ```

   The build uses Python 3.10+, Pillow and NumPy. Importing NBT needs `nbtlib==2.0.4`. New narration uses Kokoro v1.0 with ONNX Runtime, Misaki English, the small spaCy English model, ffmpeg and ffprobe. Runtime installation still needs Java 21, Minecraft 1.21.1, NeoForge and the JAR. [Neural voice setup](#neural-voice-setup)
6. Create `tests.json` with `expectedObjectiveOrder`, `minimumSecrets` and `expectedTrophy`. Review the fixture independently against the authored route. Include a manual session checklist with specific multiplayer interactions and narrative failure cases.
7. Run `python3 tools/validate_chapters.py` and `./gradlew build`. The validator checks chapter references, bounded geometry, ground-level reachability, artwork, Vorbis signatures, fixture regressions and signature-mechanic overlap. Gradle assembles the chapters and runs the validator. Run `/fa admin validate` on a dedicated test server to additionally verify block states and registry references.
8. Test with a real client, a dedicated server and a mixed set of participant counts. Test pause/resume and shutdown between actions, then verify the Overworld and each player’s data against pre-test snapshots. Verify every voiced line, subtitle, score, objective transition, secret and trophy. Measure first-playthrough duration and performance. Regress all earlier chapters.
9. Package a candidate with `python3 tools/package_release.py`. Install the actual JAR in a clean dedicated server and on matching clients. Record the outcome in `DEVELOPMENT_STATUS.md` and update compatibility, installation and rollback notes. Release approval requires the runtime and data safety gates to pass.

## Resources and identity

| File | Purpose |
| --- | --- |
| `author.py` | Authoring source for structure placements, dialogue, illustration and gameplay |
| `structures/` | Optional original or licensed Java structure NBT and Sponge schematic source files |
| `manifest.json` | Stable ID, metadata, prerequisite, dimensions, party limit, start and portal definition |
| `layout.json` | Ordered inclusive cuboids with vanilla block states. Later edits replace earlier blocks. |
| `scenario.json` | Actor look and behavior, ordered objectives, secrets, trophy and score |
| `assets/textures/chapter/<id>.png` | 128 × 108 chapter illustration |
| `assets/sounds/<id>/*.ogg` | Voice and score clips |
| `assets/sounds.json` | Namespaced sound entries consumed by the assembly script |
| `tests.json` | Fixture for the stable objective order, secrets and trophy |

A chapter revision hashes the manifest, layout and scenario. Unfinished sessions pin that hash. Archive the released definition before editing it so unfinished sessions can continue using their exact resources. To preview server-side data changes, load the datapack with `/reload` and then run `/fa admin reload`. Client artwork, voices and music ship with the JAR and require matching client resources.

## Mechanics

| Mechanic ID | Objective |
| --- | --- |
| `talk` | Right-click a named story actor |
| `reach` | Bring a participant near the destination |
| `combat` | Defeat the configured encounter |
| `boss` | Fight a single enemy with a telegraphed, health-dependent shockwave |
| `attune` | Coordinate separate switches in any order |
| `sequence` | Activate an ordered series of switches |
| `sustain` | Keep at least one participant in a zone through a countdown |
| `relay` | Charge several stations inside a shared time window with solo and party timings |

An objective can define an entrance checkpoint, a hint, a marker, a voiced cue and outcome, and gate changes. Goal changes and permanent rewards commit through the session journal. Register genuinely new mechanics by adding an ID and implementation in `AdventureMechanics`, adding relevant shape validation to `Scenario` and the Python validator, and covering the new mechanic in fixture and runtime tests. See [README.md](README.md) for limitations and [DEVELOPMENT_STATUS.md](DEVELOPMENT_STATUS.md) for verified release gates.

## Inventory policies

Use `"inventory": "keep"` when the chapter permits ordinary equipment and consumables. Use `"inventory": "empty"` for a clean start or `"inventory": "temporary"` with an `equipment` array of `{ "slot": 0, "item": "minecraft:spyglass", "count": 1 }` objects. Temporary slots run from 0 to 40, with armor at 36–39 and offhand at 40. Use unique slots and ordinary vanilla stacks.

Check restricted policies on the base stack and the exact target modpack using the reviewed equipment integrations. Test the exact pre-adventure inventory, experience and game mode after extraction and reconnect. Include a case where the participant receives new chapter items while inside. The snapshot travels in the vanilla player data, so coordinated rollback must use the backup containing that player data.

## Revision archives

Before editing a shipped chapter, run `python3 tools/archive_revision.py <chapter_id>`. This snapshots the exact three definition files under `revisions/<definition_sha256>/`. The engine uses the archived copy for any session with that hash and the latest copy for new plays. Use a new voice or music ID when the content changes and retain the old asset. Validation compares audio references across revisions. Completion and trophies continue to use the chapter ID. Existing sessions pinned to unknown datapack revisions still require the matching files.

## Merchant, camera, boss and model data

- An actor may declare a `shop` with `firstObjective` (zero-based) and up to six `trades`. Each trade has a stable `id`, vanilla `cost` and `reward` item IDs, `price`, `count`, and per-player lifetime `stock`. Budget payments from ordinary gear players already carry. Trading uses ordinary component-matching stacks in the main inventory. Keep optional lore on sneak-interact.
- Set `cutscene` on a completed objective with an `audienceRadius` and ordered `frames`. Each frame contains `tick`, local `x`, `y`, `z`, `yaw`, and `pitch`. Start at tick zero and keep shots under 300 ticks. Use the objective’s outcome line for synchronized narration. Keep the body safe and place all keyframes and their paths inside the visible terrain. Players can skip with the remappable Backspace binding or disable the camera with `/fa cinematics`.
- A boss `goal` can specify descending `boss.phases` with `healthAtMost` and ordered `attacks`. Supported shapes are `burst`, `fan`, `mark`, and `lane`. Each attack specifies `cooldown`, `windup`, `range`, `width`, `damage`, and a player-facing movement `warning`. Fan width is a half-angle in degrees and lane width is a half-width in blocks. Manifest `scaling` accepts `easy`, `normal`, `hard`, and `perExtraPlayer`.
- Use a stable actor look ID and a 64 × 64 PNG in `assets/textures/entity/actor/`. Add an optional `_blink.png` variant. To attach visible original geometry, ship `assets/actor_models/<look>.json` with bounded cuboids attached to the head, body, arms, or legs. Each box specifies `joint`, `u`, `v`, signed local `x`, `y`, `z`, `width`, `height`, and `depth`. The game animates these attachments with their joints. An optional `actor_assets(assets)` function in the authoring source can generate both resources.
- A `linked_circuit` goal uses ordinary switch coordinates, a list of named indicators, one XOR effect mask per switch, and a desired mask. The Python and Java validators reject unsolvable targets. Indicator blocks and `decorate` edits must occupy the authored terrain footprint so cleanup stays within the session.

## Encounter enemies

Use `guard`, `archer`, `heavy`, `assassin`, `mage` or `commander` as an enemy's `type` in a normal `combat` objective. Keep `at`, `health` and `name`. Add an optional `look` to choose an actor skin and model, otherwise the role uses its built-in appearance. Legacy creature IDs and the existing `duelist` boss continue to load for archived chapters.

| `combat` field | Meaning |
| --- | --- |
| `area` | Required inclusive chapter-local `from` and `to` points. Use the natural walkable perimeter and enough vertical space for platforms and knockback. An encounter can cover up to 36 authored chunks. |
| `gear` | Optional `weapon`, `offhand`, `head`, `chest`, `legs`, `feet` item IDs. Omitted slots use role defaults. Set `none` to clear a slot. Armor must fit its slot and an arrow attack requires a bow. |
| `speed`, `damage`, `detection`, `pursuit` | Movement attribute, base damage, sight-based acquisition range and horizontal distance from `at`. Both the area and pursuit limit apply. |
| `patrol`, `posts` | Ordered optional waypoint lists. Patrols loop before engagement. A ranged enemy can choose a defensive post when its line of sight is blocked. Author walkable floor and headroom along each route. |
| `attacks` | Optional one to six cyclic attacks. Each has `kind`, `windup`, `cooldown`, `range`, and `multiplier`. Kinds are `slash`, `arrow`, `cleave`, `lunge`, `bolt`, and `rally`. Times are server ticks. Keep the archer's arrow, mage's bolt and commander's rally when overriding their patterns. |
| `squad` | Optional `id`, `range`, and `haste` from 0 to 0.45. A rally affects living allies sharing this ID in the current session. |
| `scaling` | Optional `health`, `damage`, `perExtraPlayer`. Spawn health uses the chapter difficulty and party multiplier. Damage uses difficulty and any local party override. Health is retained when an enemy reloads. |
| `sounds`, `dialogue`, `animation` | Optional registered `engage`, `windup` and `impact` sound IDs, one chapter-voiced line on first acquisition, and `role`, `subtle` or `bold` animation styling. The chosen attack still determines the action pose. |

Validate the chapter with `tools/validate_chapters.py` and `/fa admin validate`. Watch each enemy equip, pursue and attack in Survival. Walk beyond its boundary and confirm it returns to its post. Fight each enemy with normal inputs and check that its defeat advances the journal. For archers and mages, confirm physical projectiles and impacts. For commanders, confirm a rally reaches a matching ally before defeating the squad.

## Verified single-prompt example

[The Tideglass Lockhouse brief](chapters/tideglass_lockhouse/PROMPT.md) was the single brief used to author the proof chapter in this development pass. The agent translated it into story, a custom actor mesh and textures, built terrain, a new linked-channel mechanic, merchant stock, voiced dialogue, music and a cinematic. The following command regenerates those resources, runs validation and compilation, and writes a separate proof JAR with a checksum.

```sh
python3 tools/build_chapter.py tideglass_lockhouse
```

This command runs the deterministic build portion once the agent has supplied the authoring source. Natural-language interpretation happens in the authoring agent. The shipped engine and build script require no model service. For another chapter, give an agent a single brief and this workflow, then run the same command with the authored chapter ID.

The proof build produces a JAR and an install ZIP in `dist/`. Use the [Tideglass installation guide](INSTALL_TIDEGLASS.md) to install the proof JAR as the sole Forever Adventures JAR in a NeoForge instance.


## Importing structures

Export Java structure blocks as `.nbt` or use WorldEdit's Sponge `.schem` v2 or v3 output. Keep a copy of the original mesh or world export with creator, license, attribution and any changes. The importer reads a single block palette and positions. Entities, block entity NBT, biomes and game rules require explicit redesign for an instanced adventure. Replace storage, signs, banners and other block entities with eligible decorations or authored controls. The normal server validator still enforces Minecraft registry IDs, fluid and falling-block restrictions, world bounds, and the write budget.

```python
from pathlib import Path

def build(layout):
    path = Path(__file__).with_name('structures') / 'chapel.schem'
    layout.import_structure(path, origin=(48, 12, 30), rotation=90, include_air=False)
```

The origin is a local adventure coordinate. Rotation is clockwise as viewed from above and turns around the template origin. A turned structure can extend into negative offsets from that origin. The importer rebases Sponge positions to its local grid and applies no editor offset. Set `include_air=True` to carve explicit air from the source. Java structure-void cells always leave the existing cell alone. An optional `COMPACT_LAYOUT = True` merges same-state final volumes without changing overlap order or clearances. `forgotten_kingdom/structures/keep_arch.nbt` is original to this project and can be regenerated with `python tools/kingdom_assets.py`.

## Neural voice setup

Use an isolated authoring environment. The Overhaul used ONNX Runtime 1.22.1, Misaki 0.9.4, spaCy 3.7.5, `en_core_web_sm` 3.7.1, num2words 0.5.14 and NumPy. Install the Python packages and the small English model before rendering. Misaki uses its dictionary in this pipeline. Add explicit pronunciation markup in `tools/neural_voice.py` if a name lacks a phonetic spelling.

Set `FA_KOKORO_DIR` to a directory containing the three upstream files below. Rename the first two files to match the local name in the table.

| Local name | Upstream file |
| --- | --- |
| `kokoro.onnx` | `kokoro-v1.0.int8.onnx` in Kokoro ONNX `model-files-v1.0` |
| `voices.bin` | `voices-v1.0.bin` in the same release |
| `config.json` | `config.json` from hexgrad/Kokoro-82M |

Use `VOICES` in `author.py` to select a voice ID and speech speed for each speaker. Give a revised chapter a fresh `VOICE_PREFIX` when changing lines and timing. The tool keeps pinned recordings and soundtrack IDs needed by unfinished sessions. Use original or appropriately licensed WAV recordings when performers are available. Measure encoded duration and update the subtitle ticks. Store provenance with each chapter. [Kokoro ONNX model downloads](https://github.com/thewh1teagle/kokoro-onnx/releases/tag/model-files-v1.0) · [Kokoro model and license](https://huggingface.co/hexgrad/Kokoro-82M)

## In-game quality review

- Capture ground-level first impressions, an aerial view of route and terrain, an interior and an actual objective interaction. Look for consistent scales, visible destinations, believable floor plans, sightline blocks and deliberate landmarks.
- For each interaction, give the instruction before the object is required. Test an ordinary player click with an item in hand. Confirm that prompts, state changes, feedback and counters agree across players and after resume. Named controls use `forever_adventures:wardstone` or `forever_adventures:gate_winch` plus an attune objective with matching `labels`.
- Finish a session with ordinary random ticks enabled and inspect cleanup for changed terrain. Prefer stable states for authored ground. For example, vanilla grass and dirt can convert to each other over a playthrough, while moss blocks and coarse dirt retain their authored states. Keep the engine's block ownership checks intact.
- Review the encoded dialogue by listening. Check the opening and each voice for pronunciation, natural breaks, intelligibility under music and complete subtitles. Log whose clips were heard and what changed.
- Have a person unfamiliar with the route finish through the actual client without coordination, teleports, command assistance or hints from the author. Record the time, moments of confusion, deaths and feedback. Repeat with a casual cooperative group. Build candidates can ship separately from this evidence.

## Composing terrain, structures and routes

Use `tools/map_composer.py` from a chapter's existing `author.py` build step. Start with original or licensed Minecraft structures when architectural detail matters. Export Java structure NBT or Sponge v2/v3. Keep a record of the original asset, author, redistribution terms and any conversions. Build the surrounding land after deciding where players start, what they can see and where they need to go.

```python
from map_composer import Composer, Entrance, Terrain

composer = Composer((96, 40, 96), layout)
composer.terrain(Terrain(base=9, relief=6, seed=85, island=True), (2, 2), (93, 93))
placed = composer.place(
    source_dir / "structures" / "wayhouse.nbt",
    Entrance((3, 1, 0), "north"),  # Source threshold and direction pointing out
    Entrance((30, 10, 42), "east"),  # Preferred chapter-local threshold and direction
    max_foundation=4, radius=3, include_air=False,
)
composer.road((40, 10, 38), placed.approach, "packed_mud")  # Start must be walkable
```

The coordinates are chapter-local. Select a verified walkable starting point and design visible approaches. The composer tests rotations that face the required direction and can look for a nearby fit. It rejects map overflow, obstructed headroom, collisions and excessive foundations before applying edits. A zero search radius fixes the threshold precisely. Use `manual=True` for intentional overlap after checking your composition. Bounds and a walkable entrance still apply. Set `include_air=False` to preserve the surrounding terrain unless the source needs to clear a room. Export chests, entities, water and other special features separately through supported chapter systems. Unsupported data produces an error rather than a partially imported structure.

The terrain sampler supports seeded elevation, rough island shores and material palettes. The composer supports bounded passage carving and level cardinal bridges. Use a declared water volume wherever players will see, cross or swim in water. Author cliffs, beaches, winding rivers, forests, tall interiors and other detailed forms with original imports and deliberate local edits. A generated road follows existing walkable surfaces. Change the terrain or add a bridge or stairs first when the route has no walkable connection.

Add optional `navigation.json` next to the scenario. This example checks a connection after the objective with the stable ID `unbolt_castle_gate` is solved.

```json
{
  "landmarks": [
    {"id": "village", "at": {"x": 14, "y": 10, "z": 12}},
    {"id": "castle", "at": {"x": 31, "y": 13, "z": 42}, "after": "unbolt_castle_gate"}
  ],
  "links": [{"from": "village", "to": "castle", "after": "unbolt_castle_gate"}]
}
```

The validator applies the chapter's scripted gate edits as objectives complete. The graph checks server-style walking and steps against the resulting block layout. It cannot judge visual guidance or predict every vanilla and modded mob navigation decision. Check each route at eye level in the game. Walk it unassisted with a player who has never seen the map. Keep a ground-level entrance view, an interior view and a wide view.

Run `PYTHONPATH=tools python tools/fixtures/map_lab.py` after installing `nbtlib` as documented above. The demo exports an original medieval wayhouse as Java NBT and a small sci-fi airlock as Sponge v3. Both exercise the same placement and walkability checks. Results are under `build/map-lab`.

## Managed bosses and scene timing

Set `"managed": true` in a boss objective’s `boss` definition to opt in to telegraphed, bounded boss state management. Archived scenarios continue to use their pinned definitions. Start phases at `healthAtMost: 1`, then add decreasing thresholds such as `0.45`. Each phase has an `attacks` array and may have an `entrance`. A sample attack is below.

```json
{"kind": "charge", "cooldown": 100, "windup": 30, "range": 8,
 "width": 1.4, "damage": 4, "warning": "Step away from the marked lane."}
```

Supported managed patterns include `sweep`, `slam`, `shockwave`, `charge`, `leap`, `volley`, `beam`, `blast`, and the existing `burst`, `mark`, `fan` and `lane`. All timing is in ticks. Width is the half angle in degrees for sweeps and fans, the half width in blocks for directional lanes, and zero for radial attacks. Use `recovery` for the post-attack opening and `leash` for the boss's distance from its home. The fight aims attacks during windup and resolves them using the selected pattern. Train players to read each warning before combining moves. Use the current Kingdom `scenario.json` for a working two-phase configuration. Design additional boss patterns only when the built-in behaviors cannot express the attack. Add them to the runtime execution, outline, data validation and tests together.

An intro or phase moment can specify `ticks`, `look`, `pose`, `dialogue` and `camera`. The moment must last at least as long as its camera timeline. A scene supports these optional presentation fields and timed cues.

```json
{
  "audienceRadius": 16,
  "letterbox": 11,
  "fade": 6,
  "frames": [
    {"tick": 0, "x": 20, "y": 10, "z": 30, "yaw": 0, "pitch": 0, "fov": 72},
    {"tick": 60, "x": 22, "y": 10, "z": 35, "yaw": 15, "pitch": 4,
     "fov": 54, "track": "boss", "easing": "cut"}
  ],
  "cues": [{"tick": 20, "kind": "pose", "actor": "boss", "pose": "idle"}]
}
```

Valid cue kinds are `pose`, `move`, `turn`, `animate`, `voice`, `sound`, `music`, `particle` and `transform`. Actors use their scenario IDs, with `boss` in the boss context. Use `at` for a destination or positional effect, `asset` for a registered sound, particle or animation clip, and `line` for a voiced dialogue object. Available poses include `idle`, `signal`, `kneel`, `guard`, `cast`, `speak` and `seated`. Players can skip the local camera with Backspace. Scheduled cues still run for the encounter. Keep the camera local and several blocks clear of walls. Review occlusion, framing, held items, captions and HUD restoration from both clients with appropriate player consent.

## Portals, dialogue and atmosphere

Set optional `manifest.portal.style` fields `theme`, `color`, `scale` and `speed`. Themes are `arcane`, `tech`, `rift`, `cosmic`, `haunted` and `elemental`. Use a six-digit hex color including the leading `#`. The visual scale is 0.75–1.35 and the animation speed is 0.35–2.5. Gate placement searches loaded terrain with walkable ground, enough headroom, approach space and a safe adjacent NPC position.

Use short recorded lines and time captions against the final Ogg files. A clear sentence should tell players what to do before asking them to interact. Prefer short dialogue turns and reserve priority interruptions for the current action. Journal instructions remain available through `/fa journal`. Players can adjust `subtitleScale`, `subtitleOpacity`, `voiceGain` and `musicGain` in `config/forever_adventures-client.toml`. Enable `conversationHistory` for local F8 history. `portalDetail = 0` uses a minimal gateway fallback and `authoredFog = false` opts out of chapter fog.

Optional `manifest.atmosphere` supplies local fog. Optional scenario `music.combat` and `music.boss` choose chapter-specific audio in combat. Register actual audio assets and check their licensing. This build uses shared vanilla sky, weather and time within the adventure dimension.

## Reauthoring a published chapter

The new Forgotten Kingdom demonstrates a full replacement under an existing chapter ID. Archive the currently published definition before editing. Keep the archive's referenced textures, actor rigs, dialogue and all soundtrack IDs. Give the new dialogue and looks fresh resource IDs. Keep the trophy's identity and display name when its meaning stays the same.

Keep the premise and the first-turn player motivation in the authoring brief. Design the route, sightlines and required gates first. Design each landmark from player height. Use original NBT template assets for buildings, with explicit entry anchors and solid approaches. Give timed controls distinct labels and a rehearsal opportunity before the challenge. A `navigation.json` landmark can set `locked: true` with its `after` objective. The validator then checks the landmark is unreachable before that objective and reachable afterwards. Use this on genuinely closed routes.

Authors can export original Java NBT from a block plan with `write_java_structure` in `tools/structure_import.py`. Keep the exported geometry alongside the recipe. A chapter can supply `navigation()` and `tests(chapter)` to emit its data and assertions during authoring. A manifest may set `startYaw` between −180 and 180 degrees so first-time arrivals face the authored approach. A timed `relay` may use the same named controls as `attune`. A managed boss moment may change `scale` from 0.8 to 1.7 along with its look or pose. Test the model's clearance at each size.

Use `SCORES` in the authoring recipe for separate exploration, combat and boss score recipes. The audio tool resolves new and archived score IDs. To build the source tree, use the three commands below after configuring Kokoro and the authoring dependencies.

```bash
python3 tools/author_chapter.py forgotten_kingdom
python3 tools/chapter_media.py forgotten_kingdom
python3 tools/package_release.py
```

The package tool takes the artifact's version from `gradle.properties`. Check that a new reservation in a disposable test world uses the current definition hash. An existing saved adventure continues to use its pinned definition.

## River March construction and encounter schema

Set `connectBlocks` on a new manifest to resolve pane, bar, fence and stair connections against the assembled blueprint. Omit it on older revisions to preserve their existing block states. The authoring `Composer.place(..., mirror=True)` mirrors a structure and its entrance on local X before rotating. In `architecture.json`, name the structures and list their `windows`, `roofs` and `approaches` as pairs of `from` and `to` points. The checker reports incomplete frames, detached roof cells and inaccessible approaches. Author suspended features outside the roof volume when they are intentional.

`Occupancy.reserve(name, Volume(...))` reserves a footprint or set volume. `Occupancy.tree` accepts a complete trunk and canopy only over eligible soil with room for the whole tree. Set aside road, doorway and roof volumes before planting. The River March recipe demonstrates supported gables, a bridge without underwater piers, and an outer landscape. A horizontal size up to 448 fits the existing 512-block stride, and the write budget is 720,000. Chapter generation and cleanup still run through the configured per-tick scheduler. Use sparse backing for distant scenery and check server cost on a representative deployment.

Use `water_feature` with a sequence of `Volume` instances, stable solid lining, and source coordinates. Write the returned basin volumes into manifest `basins`. Each wet cell must be explicit water or air, and every side and bottom neighbor must be another wet cell or a stable full-collision dry block. Mark all possible receiving cells for flowing water. Keep scripted terrain edits outside the fluid volume and its lining. The engine builds lining first, confines spread from owned water, then plugs and clears during cleanup. This schema supports free water sources and flowing water. Lava, waterlogged blueprints and modded fluids fail validation.

For an animated portcullis, define one existing `open` box containing iron bars and add `"motion":{"ticks":60}` to the goal. Reserve an equally tall air shaft immediately above the closed frame using explicit `air` entries. Mount solid side posts and a lintel outside the shaft. A cutscene begins with the lift. The rows keep their real block collision as they rise. On restart, the journaled goal is reapplied to the open state. Other physical door and bridge types require a future motion implementation.

For a mandatory voiced talk goal, set `proximity` from 2 to 10 and give it an `outcome` recording. The NPC speaks once per session after a party member has both line of sight and the configured distance. The next goal advances after the recording duration. Leave `proximity` absent for right-click discussions and optional interactions. The current chapter reuses its original Kokoro recordings and the actor's nearby dialogue overlay.

Use `habitats` in the scenario for ambient vanilla animals. Each entry has `id`, `type`, `at`, `radius` and `activation`. Keep land creatures on walkable ground far from doors and encounter lanes. Put aquatic types in an owned basin. There are up to 24 authored spawns. Valid types include rabbit, sheep, cow, fox, cod and salmon. These entities cannot be bred, harvested, or allowed to grief authored blocks through vanilla behavior.

A managed boss may set `precision: true`. Give each look its clip definitions in `assets/actor_models/<look>.json` under `animations`. A clip has `tracks`, one per selected joint. A track has ordered `keys` with normalized `at` from 0 to 1 and rotation angles `pitch`, `yaw` and `roll` in degrees. The engine requests `<attack>_windup` and `<attack>_impact`; `animation` on an attack can supply a different prefix. `combo` executes two timed, alternating sword arcs. An introduction or phase moment may set `animation`, `lift` in blocks, and `transform` with the scene's permitted decorations. Declare and validate the open vertical space above the boss. Reapply the intended restored materials in the boss objective's `decorate` list.

## Settlements, residents and scene transformations

Use `tools/architecture_library.py` to export the original block plans. The chapter includes the resulting NBT templates and the corresponding metadata under `chapters/forgotten_kingdom/structures/workshops/`. The metadata records purpose, theme, dimensions, footprint, entrance, foundation depth, roof, walkable room volume, furniture and activity anchors, clearance, rotations, landscaping and provenance. Use `Settlement.plant` with the appropriate asset metadata to place and support a structure. Follow it with `settlement.validation()` so the final world checker can verify the occupied bounds and protected room volumes. The registry metadata also provides guidance for adjacent uses. The existing schematic importer accepts block-only Java NBT and Sponge files, with rotation and mirroring where the block properties permit it. `shoreline` samples bounded water bands of differing depths and uses the existing ownership-aware basin writer.

Give an actor a `routine` to activate the resident simulation. A stop is a walkable point, optional equipment, a pose or model clip, a heading and duration. A route with `loop: false` settles at its last available stop. To return home, include home as a stop. `after` and `before` take one-based objective indexes with an exclusive upper bound. `dayFrom` and `dayTo` use the adventure dimension's 0–23999 clock, and a range can cross midnight.

```json
{
  "speed": 0.78,
  "activation": 44,
  "loop": true,
  "indicator": "story",
  "indicatorHeight": 0.45,
  "stops": [
    {"at": {"x": 42, "y": 18, "z": 36}, "waitTicks": 70, "facing": 90, "clip": "work", "item": "minecraft:book"},
    {"at": {"x": 47, "y": 18, "z": 36}, "waitTicks": 50, "after": 2, "dayFrom": 22000, "dayTo": 2000}
  ]
}
```

Use up to 12 stops within 24 blocks of home. Ensure each path has clear floors, legible handoffs and ordinary collision. The automatic dialogue actor pauses or returns to its interaction point when relevant. State gets sampled into the existing session journal while active and flushed on graceful stop. The actor is reconstituted with a deterministic slot-local identity. An abrupt stop can resume from the last saved sample. Design deliberate arrivals with `firstObjective`. Interest modes are `story`, `optional`, `shop` and `none`. An optional cue reflects the session’s interaction history. Wandering merchants and residents share the same interaction system.

Cinematic actions share the camera timeline. `turn` takes `actor` and `facing`. `animate` takes `actor`, model clip `asset` and `duration`. A `move` cue starts vanilla navigation to `at`; use `duration` to reserve time from the resident's routine. A `transform` cue takes `at`, `duration` and owned `changes` using the existing decoration form. The boss moment form adds `spread` in ticks to its existing `transform`. The server applies bounded radial changes in groups, delays obstructed solid placement and plays matching sparks and material fragments. Author intended post-scene states in `decorate` for recovery and cleanup. For saved revisions, leave existing IDs, resource paths, assets and manifest bytes available.

A reach objective may specify `arrivalRadius` from 2 through 12. The final layout validator then requires the objective center to be a reachable standing cell. Verify the exact path and visible landmarks in Survival.
