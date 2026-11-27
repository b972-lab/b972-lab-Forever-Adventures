# Forever Adventures 1.0.0 compatibility test report

## Test target and build

- Minecraft Java Edition 1.21.1, NeoForge 21.1.267 and Java 21.0.13.1. Dedicated tests used NeoForge's production launch target and production client builds.
- Standard and proof JARs each passed eight Java engine checks, five Python regression tests, chapter validation and ZIP checks. Compared with the preceding builds, all packaged gameplay and asset entries matched byte for byte. The standard edition had 70 such entries and the proof edition had 87.
- The standard JAR SHA-256 is `cef8ec8f585e0abbed46e731dda420fb7c6146d4073225e375c58f5ba934c63f`.
- The proof JAR SHA-256 is `2f8244cc5dd1a4b8adb55afa39f3810ed9eaa00988569e3487ec2992394514ba`.
- The same stable IDs, chapter definition digests and journal schema are present. The legacy journal regression covers persisted completion and trophies. A profile recorded before the final JAR was installed was read on the updated server.

## Inventory and integrations

| Case | Evidence |
| --- | --- |
| Integration selection | The production server recognized Curios 9.5.1+1.21.1 and enabled its adapter. An isolated marker-mod server identified its unreviewed mod ID and exact version as a restricted-inventory blocker. |
| Real Curios transfer | A connected client walked into a portal with a temporary Skyglass loadout defined through a test datapack. Equipped Curios items disappeared from the live attachment while the snapshot recorded the exact item and count. Extraction restored the stack, named vanilla items, damaged helmet and shield, selected slot, XP, game mode and return position. |
| Temporary-item export | In a restricted late-stage test, dropping the temporary spyglass removed it from the hotbar and produced no nearby item entity. The engine also denied an external dimension teleport while the recovery marker was active. |
| Active-visit crash | After a flushed save and a hard process stop, two real clients returned to their own sessions. The first session retained objective 2 and its active restricted inventory. The other retained objective 1. |
| Third-party travel veto | A fixture canceled an authorized exit. Extraction failed with the player still in the adventure and their recovery snapshot intact. |
| Interrupted equipment restoration | The test found a duplication defect in an intermediate candidate. Curios' load path invoked the same equip-validation event as player actions. The corrected JAR guards the action directly and records per-slot transfer state. The test fixture then deliberately threw after restoring one of its two slots. The saved player file contained three applied receipts and one pending receipt. Following a hard stop, the corrected server restored the original named stacks, armor, offhand, inventory counts, Curios equipment and cosmetic slots, fixture attachment, XP, selected slot, game mode and return coordinates. The recovery marker cleared. A second disconnect and login produced another exact match and no recovery item replay. |
| Fatal damage | `kill` inside the restricted visit led to revival at full health. The original kit remained snapshotted. A game-mode change to Creative was refused while the kit was active. |
| Void generator override | A datapack added bedrock layers to the adventure dimension. Minecraft started. Forever Adventures reported the generator conflict and refused to start its session service. |
| Authenticated-mode smoke test | The corrected standard JAR booted with `online-mode=true` and secure profiles enabled and validated both bundled chapters. A temporary client without a valid sign-in did not enter. The environment's Java process received connection refusals from Mojang endpoints and no licensed test credentials were available. A successful authenticated join is unverified. |

## Sessions, commands and regressions

- Two production launcher clients joined two separate instances of The Skyglass Observatory. The second player stayed in the Overworld until crossing their own gate. A third reservation was refused. Commands changed objective 2 in session 2 while session 3 stayed on objective 1. Restart preserved both instances.
- An administrator reset one session while the other remained ready at the original progress. Cleanup reported one foreign block skipped. Saved region data still contained the injected adventure barrel and an unrelated Overworld barrel at their exact positions.
- All 13 admin commands were invoked on dedicated NeoForge. RCON covered `list`, `diagnose`, `validate`, `reload`, `progress`, `grant`, `revoke`, `unlock`, `lock`, `default-access`, `objective`, `extract` and `reset`. Negative cases included an unknown chapter, missing session, a return veto and extraction after full recovery. A non-operator client received Brigadier's command rejection. Player completion and trophies survived both content reload and restarts.
- An assisted multiplayer QA pass exercised all 10 Skyglass objectives on the compatibility branch. The earned trophy survived the final artifact upgrade. Current chapter resources passed the normal validator. Full Forgotten Kingdom and Tideglass routes were covered in the preceding release and were not repeated end to end on the corrected JAR. [Earlier runtime evidence](TEST_RESULTS.md)

## Local timing

The dedicated test fixture used 720 generation writes per tick, a 3 ms generation loop target, 600 cleanup writes and a 2 ms cleanup loop target, with two prefetched chunks. Diagnostics reported those settings. Three 100-tick samples averaged 9.0 ms before new reservations, 15.2 ms around concurrent generation and 32.4 ms around dual entry and administrative edits. The last sample reached a 1.69 s P99. Minecraft chunk loading and saves remain outside the layout budget. These brief localhost samples do not establish performance on a populated production server.

## Source and API checks

The NeoForge 21.1.267 sources and patched Minecraft 1.21.1 sources were used to check the `PlayerInvWrapper` provider, attachment registry and persistence, dimension travel events, container lifecycle, item pickup and toss hooks, and player NBT. Curios' published sources were checked for the slot, capability and equip event APIs and the player attachment implementation. Its binary SHA-256 was `a45df2125c26219974aba7507ffc9afe7b83acc941a386af3faacb1cc0056fde`. The fixture uses NeoForge IMC and a real serialized player attachment and is kept outside the production source set. The snapshot QA tool compares the client's server-side fields exactly. [Test fixture](tools/fixtures/compatibility/README.md) · [Snapshot comparison tool](tools/qa_compat.py) [Curios Maven artifact and sources](https://maven.theillusivec4.top/top/theillusivec4/curios/curios-neoforge/9.5.1+1.21.1/) · [NeoForge source release](https://github.com/neoforged/NeoForge/tree/21.1.x)

## Deployment gates

The exact Forever World server export, mod list, pack configurations, world-generation settings and licensed test identities were unavailable. Use a private stopped-world copy for the first pack-level test. Inventory backends that cannot persist with player NBT, unsupported adapters and unaccounted equipment remain blocked for restricted chapters. Test pack-specific mixins, slot modifiers, interdimensional travel, spawn and death interception, and sustained tick timing before live deployment. [Integration runbook](FOREVER_WORLD_INTEGRATION.md)
