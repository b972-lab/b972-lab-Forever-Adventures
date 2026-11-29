# Forever Adventures release and rollback notes

## Ternwatch playtest

Install `forever-adventures-1.0.5-ternwatch-playtest.1.jar` on all clients and the server with Minecraft Java 1.21.1, NeoForge 21.1.267 and Java 21. Use a new Forgotten Kingdom session to load the Ternwatch map. Existing sessions retain their pinned revision. Back up the world before updating, and use the matching backup with the Living Bellward JAR to roll back. [Ternwatch playtest report](TERNWATCH_PLAYTEST.md)

## Living Bellward playtest

Install `forever-adventures-1.0.4-living-bellward-playtest.1.jar` on all clients and the server with Minecraft Java 1.21.1, NeoForge 21.1.267 and Java 21. Use a fresh chapter session to see the new mill approach. Unfinished sessions continue with their stored revision. The permanent Forgotten Kingdom chapter ID and Dawn Seal identity carry forward.

Stop the server and back up the entire world before updating. Pair the previous `v1.0.3-bellward-playtest.1` JAR with that pre-upgrade backup if you need to roll back. Save a separate backup of the current world first. [Living Bellward test report](LIVING_BELLWARD_PLAYTEST.md)

## Earlier development candidate

This candidate updates The Forgotten Kingdom with a rebuilt route, custom controls and actors, and new neural narration. Existing Chapter I sessions retain their pinned revision and completed records retain their chapter ID. [Chapter I test report and media](KINGDOM_OVERHAUL_REPORT.md)

The compatibility build adds versioned equipment integrations, phased restricted inventory recovery, a two-session default and configurable layout budgets. Chapter assets and stable IDs are preserved. [Forever World integration](FOREVER_WORLD_INTEGRATION.md) · [Current test report](COMPATIBILITY_TEST_REPORT.md)

Use `forever-adventures-1.0.0.jar` on clients and the dedicated server. The optional `forever-adventures-1.0.0-proof.jar` includes a short verification adventure and uses the same mod ID. Install exactly one variant on each instance and match the variant across the server and clients.

For the Tideglass build, extract `forever-adventures-1.0.0-proof-install.zip` and follow the included guide. [Tideglass installation guide](INSTALL_TIDEGLASS.md)

Build with Java 21, Python 3.10+ and `python3 tools/package_release.py`. Use its `--proof` flag for the verification variant. The authoring command and its audio and image dependencies are documented in [ADVENTURE_AUTHORING.md](ADVENTURE_AUTHORING.md).

## Release procedure

1. Run the Java and Python checks and verify the artifact hashes. Boot the packaged JAR on a clean server and validate the catalog.
2. Complete fresh solo and three-player playthroughs and measure their normal duration. Verify the shipped mechanics, audio and accessibility on representative hardware.
3. Exercise concurrent sessions across the configured limit, fault injection around both inventory transfer boundaries, authenticated players, and representative supported or rejected equipment configurations.
4. Keep the source, artifacts, checksums and test report together. See [development status](DEVELOPMENT_STATUS.md) for the remaining production gates.

## Rollback

1. Pause new admissions. Use the matching JAR to finish or extract active sessions. Retrieve any personal items deliberately dropped in an adventure.
2. Shut down the server cleanly. Back up the whole world, including its journal, playerdata, and adventure dimension.
3. Install the earlier matching JAR on servers and clients. Restore the whole corresponding backup when rolling back the world, so its player snapshots, session terrain and journal agree.
4. Boot a copy first, then validate the catalog and inspect representative player profiles, inventory and return locations. Retain the pre-rollback backup through verification.

## Engine overhaul preview

Use GitHub prerelease `v1.0.0-engine-overhaul-preview.1` for the engine overhaul. The default JAR is `forever-adventures-1.0.0.jar`. Install Java 21, Minecraft Java 1.21.1 and NeoForge 21.1.267. Place the same JAR in each client's and the dedicated server's `mods` directory. Remove any older Forever Adventures JAR from that folder first. Retain the backup and old JAR outside `mods`. Start on a copy of any existing server world. To leave an adventure and keep its session available for resumption, use `/fa leave`.

The earlier rollback target is the GitHub `v1.0.0-combat-playtest` tag. A world snapshot taken before migration is the safest rollback point. Finish or extract active visits on the current candidate first if you need to keep their later player data.

See the [overhaul report](ENGINE_OVERHAUL_REPORT.md) for test scope, compatibility, and limits. The preview has no additional required mod. The authoring-only map demonstration uses `nbtlib`.

## Reauthored Forgotten Kingdom playtest

Install `forever-adventures-1.0.1-kingdom-playtest.1.jar` with Minecraft Java 1.21.1, NeoForge 21.1.267 and Java 21. Stop the server and back up the world before updating. Remove the previous Forever Adventures JAR from the server and all clients, then install the same new JAR on each.

A fresh Forgotten Kingdom session loads the new valley. Existing unfinished sessions still load their saved chapter revision. Permanent completion and the Dawn Seal retain the same identity. Use the older engine-overhaul prerelease and the matching pre-update world backup for rollback. [Playtest results](KINGDOM_REAUTHOR_PLAYTEST.md)

## River March playtest

Use `forever-adventures-1.0.2-river-march-playtest.1.jar` with Minecraft Java 1.21.1, NeoForge 21.1.267 and Java 21. Back up the server world and player data before replacing the existing JAR. Use the same JAR on clients and the server. Fresh reservations use the River March map. Pinned sessions keep their original chapter revision.

For rollback, stop the server and restore the complete pre-upgrade world backup alongside the previous matching client and server JAR. Use the earlier `v1.0.1-kingdom-playtest.1` release with that backup. An old JAR cannot unseal or recover a newer, in-progress water-based reservation on its own. Test rollback on a separate copy. [Runtime and limitations](RIVER_MARCH_PLAYTEST.md)

## Bellward content playtest

Use `forever-adventures-1.0.3-bellward-playtest.1.jar` with Minecraft Java 1.21.1, NeoForge 21.1.267 and Java 21. Replace the previous JAR on the server and clients after backing up the world. Fresh sessions use Bellward. Saved sessions and the Dawn Seal remain keyed to their existing identities. Follow the backup-based rollback procedure in the [Bellward playtest report](BELLWARD_PLAYTEST.md).
