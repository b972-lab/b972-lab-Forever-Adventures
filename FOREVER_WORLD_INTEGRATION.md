# Forever World integration

Target Minecraft Java Edition **1.21.1**, NeoForge **21.1.267**, and **Java 21**. Deploy the same Forever Adventures JAR on the server and each client. Use one Forever Adventures edition per instance. The standard edition includes The Forgotten Kingdom and The Skyglass Observatory. The optional proof edition also contains The Tideglass Lockhouse and can read the same player records. Keep the proof edition if your world has unfinished Tideglass sessions.

## Inventory compatibility

The shipped chapters use the existing-equipment policy. It leaves vanilla and third-party equipment, inventories and attachments in their normal storage. Items that are consumed, damaged or dropped during normal gameplay behave accordingly. The previous release rejected every server mod for chapters configured with temporary or empty starts. This build checks loaded versions, supported integrations, effective player item capabilities and actual player attachments before a restricted transfer.

| Integration | Restricted policies |
| --- | --- |
| Vanilla inventory, armor, offhand, selected slot, experience and game mode | Saved and restored from the same player file. Registered item stacks and their components must be readable with the active registries. |
| Curios 9.5.1+1.21.1 | Optional bridge for equipped and cosmetic stacks in fixed slots. Curios keeps its own render, active-state and other metadata. Active or pending slot-count modifiers block entry. Do not change slots, relevant datapacks, Curios versions or mixins during an unfinished restricted visit. |
| Other equipment systems, including Accessories and separately saved backpack or belt inventories | Require a reviewed, tested adapter. A generic writable capability alone gives no guarantee that setters, storage lifetime or access controls are safe. |
| Audited passive mods | Add each exact version to the world configuration after verifying that it has no extra usable player storage, equipment, inventory automation, kit export or interfering inventory hooks. An unrecognized attached field still blocks affected players unless explicitly reviewed. |
| A custom integration using the public equipment API | Register a version-specific adapter through NeoForge IMC. The provider must account for its storage fully and uphold the documented slot and persistence contract. |

An example for a hypothetical server-only mod with a non-inventory preferences attachment:

```properties
passive-mod.example=1.2.3
passive-attachments=example:preferences
```

Use the mod ID and version from the server's NeoForge mod list. Confirm each listed attachment has no usable item storage before declaring it passive. Existing unrelated attachment data stays in its owning mod. Each protected slot has a recovery record in the same player file. If a slot moves unexpectedly or its saved item fails the current slot validator, recovery holds the snapshot for administrator review. Unsupported effective automation capabilities block restricted entry even for an audited passive mod. A world setting does not enable an unsupported Curios version. Use `/fa admin diagnose` to inspect which providers are enabled and which loaded mods block restricted chapters.

The integration API is `dev.foreveradventures.api.EquipmentIntegration`. In the sending mod's `InterModEnqueueEvent`, call NeoForge `InterModComms.sendTo("forever_adventures", "equipment-integration", () -> adapter)`. Register one adapter per mod ID and report the exact version, attachment IDs, stable format and all stable slot partitions. Implement an access guard using `EquipmentIntegration.isRestricted(player)`. All protected slots must persist in the same vanilla player NBT as the snapshot. Slot validity checks must report the underlying storage rules without applying the gameplay access guard. Say whether a stored item still fits the slot even while the protected slot is closed to gameplay. Backends with separate commits, asynchronous mutations, unstable capacities or external storage require a different transaction design.

## Dimension, entity and world-generation compatibility

The engine checks that its dimension uses the standard empty Minecraft flat generator, void biome, no structure sets, and no decoration or lakes. Its own portal and return path authorize crossings. External teleports, interdimensional entity transfer, and portals targeting the adventure dimension can be refused. Other dimensions retain their normal travel behavior. On staging, exercise claims, portals, spawn controllers, entity AI, death and inventory mods. Pay particular attention to global mixins and datapacks overriding the private dimension, attaching custom inventories to players, or rewriting entities after spawn.

Keep permanent builds and third-party world generation out of `forever_adventures:adventures`. Layout writes detect unexpected existing blocks and pause generation. Cleanup skips unexpected blocks and block entities. An indistinguishable vanilla block matching the authored state at the same cell can be cleaned as authored content. Cleanup discards only entities with Forever Adventures ownership and the matching slot tag. No region files or other dimensions are deleted.

## Configuration and rollout

The settings live in `<world>/forever_adventures/server.properties`. Reloading content does not reload these settings. Restart to apply changes. Both budgets are shared across session layout work, with one pending session selected per tick. They cap the loop's writes and target its elapsed time. A block operation, a world save, and Minecraft's asynchronous chunk work can overrun the target.

1. Take a consistent stopped-server backup of the full world, player data, mod and config lists, datapacks, and Forever Adventures journal and dimension. Keep it off the staging instance.
2. Start a private copy using the exact production modpack and `online-mode=true`. Keep secure profiles enabled. Install the matching JAR on staging clients. Run `/fa admin diagnose` and `/fa admin validate`.
3. With licensed test profiles, verify a real login, the Living Book, mixed join and leave, concurrent sessions, reconnect, and completion. For any custom restricted chapter, verify each intended equipment system and protected attachment with real items and offline restart recovery. Rehearse a sustained generation and cleanup run on representative hardware.
4. Extract participants before changing the mod list, equipment adapters or slot data. If restoration is refused, retain the original player file and both backups, reinstall the exact compatible equipment adapter/slots, and retry. Never delete the snapshot tag or clear a player's inventories to force a login.
5. Roll back the JAR after safely extracting restricted visits when possible. The pre-integration JAR cannot read the new equipment snapshot format. For an interrupted deployment, restore the full coordinated stopped backup or recover from the new JAR first. Keep copies of the post-deployment data for diagnosis.

The actual Forever World modpack and licensed sign-in were not available for this test run. Treat both as staging gates before deploying to the live server.

[Administrator settings and commands](ADMIN_COMMANDS.md)
