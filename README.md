# Forever Adventures

The Living Bellward playtest gives The Forgotten Kingdom an easier-to-find mill courtyard, rebuilt village architecture, residents who walk between activity stops, and a progressive transformation in the Iron Vow fight. [Playtest evidence and limitations](LIVING_BELLWARD_PLAYTEST.md)

Forever Adventures is a Minecraft Java Edition 1.21.1 adventure mod for NeoForge 21.1.267 and Java 21. The same JAR goes on the server and every client. This build is a development candidate. See [development status](DEVELOPMENT_STATUS.md) for the checks that have run and the release gates that are still open.

## Installation

1. Install Java 21 and create a Minecraft **1.21.1** profile with **NeoForge 21.1.267**. For dedicated play, use the same NeoForge installer to create a server and follow Minecraft’s server setup instructions. Use Easy, Normal or Hard as the server difficulty so chapter enemies can spawn.
2. Put `forever-adventures-1.0.4-living-bellward-playtest.1.jar` in the `mods/` directory on each client and the server. Remove any previous Forever Adventures JAR before startup.
3. Back up an existing world before installing. Run a clean test world before using a production save.
4. Craft a Living Book from a book, an amethyst shard and lapis lazuli in any arrangement. Right-click the air to read a held book. Right-click a block to place it, then use an empty hand to read the floating book. Breaking it returns the item.
5. Choose a chapter and difficulty on open, level ground. When the summoning finishes, walk into the visible gate. Other players can join by walking through the gate themselves. The selected difficulty applies to the session. Approach the indicated character to trigger a Bellward story conversation. Right-click marked controls, or sneak and right-click characters for optional lore where available.
   Bring armor, a weapon and food for The Forgotten Kingdom under the bundled existing-equipment policy.

For The Tideglass Lockhouse, use the [proof edition installation guide](INSTALL_TIDEGLASS.md). It includes all three chapters and replaces the standard JAR in the profile’s `mods/` directory.

| Chapter | Gameplay |
| --- | --- |
| The Forgotten Kingdom | Rescue the mill families, ring the abbey bell and free King Edrin from the Iron Vow. |
| The Skyglass Observatory | Preserved for existing saved sessions. Hidden from new selection. |

Use `/fa journal` to read the current hint, `/fa markers` to toggle objective markers, and `/fa trophies` to see permanent collectibles. `/fa leave` returns you to your entry point where safe. Reopen the book and use **Resume** to summon another gate to your session. Finishing a chapter records completion and the trophy for participants present for the final objective.
Merchant prices and stock are shown in the exchange screen. Use Backspace to skip a cinematic camera, or run `/fa cinematics` to disable it for your profile.

## Server administration

See [administrator commands](ADMIN_COMMANDS.md) for permissions, syntax, configuration and session recovery. Adventure sessions run in a dedicated void dimension. Commands and terrain generation operate on fixed, separated areas inside that dimension. Do not use the adventure dimension for permanent builds.

This JAR has no required third-party runtime mod dependency. The bundled chapters use existing equipment. Temporary and empty policies support vanilla slots, the pinned Curios bridge and reviewed equipment adapters. Unknown storage blocks restricted entry. In existing-equipment mode, ordinary gameplay can consume or damage equipment, and intentionally dropped items stay where dropped. [Forever World integration and deployment](FOREVER_WORLD_INTEGRATION.md)

## Source and release

- [Authoring workflow](ADVENTURE_AUTHORING.md) covers generating chapter definitions, structures, original illustrations, synthesized dialogue, music and a packaged JAR.
- [Adventure quality audit](ADVENTURE_AUDIT.md) covers visual design, story, accessibility and gameplay changes.
- [Development and verification](DEVELOPMENT_STATUS.md) reports build, play and safety test coverage.
- [Release and rollback](RELEASE.md) gives the candidate release procedure and safe world rollback sequence.
- [Asset provenance](ASSET_CREDITS.md) describes the visual and audio sources.
