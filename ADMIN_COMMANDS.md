# Forever Adventures administrator commands

The `/fa admin` subtree requires permission level 2. Brigadier suggests available chapter and session IDs and Minecraft handles player lookup. Commands that modify permanent records use game profiles, so known cached profiles can also be targeted when offline. Session resets and objective edits operate on temporary state.

| Command | Result |
| --- | --- |
| `/fa admin list` | List slot IDs, chapter, readiness, difficulty and current objective. |
| `/fa admin diagnose` | Report dimension, catalog, slot counter, budgets, equipment compatibility and recovery errors. |
| `/fa admin validate` | Validate the active server data pack’s chapter resources against Minecraft registries. |
| `/fa admin reload` | Load the chapter catalog after `/reload` if every existing session can still use its pinned revision. |
| `/fa admin progress <player>` | Show completion, trophies and access overrides. |
| `/fa admin grant <player> <chapter>` | Record chapter completion. Normal play grants the trophy. |
| `/fa admin revoke <player> <chapter>` | Remove chapter completion. Earned trophies are retained. |
| `/fa admin unlock <player> <chapter>` | Override the prerequisite and grant access. |
| `/fa admin lock <player> <chapter>` | Deny further entry. Use extraction for a player already inside. |
| `/fa admin default-access <player> <chapter>` | Clear that player’s explicit access override. |
| `/fa admin objective <session> <index>` | Set the current objective by one-based index, beginning with the current objective. Rebuild earlier gate changes on the next active update. |
| `/fa admin extract <player>` | End an online player’s visit and return them to a safe position. |
| `/fa admin reset <session>` | Queue party extraction and clear authored blocks in that session. Ownership, progress and permanent records remain independent. |

## Configuration and recovery

Set these keys in `<world>/forever_adventures/server.properties` and restart the server.

| Key | Default | Range |
| --- | ---: | ---: |
| `session-limit` | 2 | 1–32 |
| `generation-writes-per-tick` | 1600 | 1–8192 |
| `generation-millis-per-tick` | 4 | 1–25 |
| `cleanup-writes-per-tick` | 1600 | 1–8192 |
| `cleanup-millis-per-tick` | 4 | 1–25 |
| `layout-prefetch-chunks` | 4 | 1–16 |

Existing explicit session limits and active sessions survive the update. Lowering the limit blocks new sessions until the count drops. Each chapter sets its party limit and layout bounds. The server keeps unjoined reservations for roughly three minutes and retains unfinished joined sessions until they finish or an administrator resets them. If a portal expires before generation finishes, summon it again from the Living Book.

The layout time targets exclude asynchronous chunk processing and final world saves. Start with the defaults and inspect tick timing on the actual server. [Compatibility and deployment](FOREVER_WORLD_INTEGRATION.md)

Players can toggle the cinematic camera with `/fa cinematics`. The preference saves with their profile. Backspace skips the current camera sequence.

The world-local journal at `<world>/forever_adventures/adventures.json` contains session reservations, durable visit anchors, profiles and chapter revision pins. Keep the journal, world dimensions and playerdata in the same backup. Bundled definition archives keep existing sessions pinned across chapter updates. If an external definition is missing, restore the matching data pack or JAR and extract or finish the session before upgrading. An absent or obstructed entry point falls back to a safe world spawn when possible. When no safe position is available, create clear ground at spawn or move the player manually and diagnose the visit before retrying. Corrupt journal data requires restoration from a consistent backup. Keep the damaged copy for diagnosis.

The engine never deletes a dimension or region file. Cleanup is incremental within the original authored footprint. Session slots are allocated monotonically and never reused in this release. The server can allocate 65,535 slots per world before requiring a future storage migration.

## Engine overhaul preview

`/fa leave` safely returns the caller from an active visit and keeps unfinished session state. The Living Book hides Skyglass Observatory from new selection. Existing progress and administrator lookups still use `skyglass_observatory`. The book can offer an existing participant their pinned Skyglass session for resumption.
