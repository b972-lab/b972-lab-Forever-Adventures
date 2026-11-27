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
