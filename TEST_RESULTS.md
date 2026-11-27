# Verification results

This log records the earlier adventure release. The most recent build and live playthrough of Chapter I are documented in the [Kingdom overhaul test report](KINGDOM_OVERHAUL_REPORT.md). The integration matrix is in the [Forever World compatibility test report](COMPATIBILITY_TEST_REPORT.md).

## Build and content validation

- Java 21.0.13.1, Minecraft 1.21.1, NeoForge 21.1.267 and Gradle 9.2.1.
- Seven Java engine checks passed against the pinned Minecraft classpath. They cover boss geometry and schema, eased camera interpolation, circuit reachability, atomic trade planning and legacy journal profiles.
- Five Python authoring regression tests passed. Route validation covered current geometry and effects, checkpoint reachability, chapter references, archived definition digests, model and artwork packaging, and media inventory.
- All 50 Ogg Vorbis files decoded with ffmpeg. The default artifact contains 40 audio events. The optional verification chapter contributes ten more.

| Artifact | ZIP entries | SHA-256 |
| --- | ---: | --- |
| `forever-adventures-1.0.0.jar` | 208 | `5f3838f5e7621f4f9c60837f8a3d70fda53dcca95978ace55da3003463ca9e09` |
| `forever-adventures-1.0.0-proof.jar` | 228 | `944c49606938087c0d1e678d3b17ed24ef9b3b4dcecfe23ffd816d8a3fd18c92` |

Early gameplay tests ran the enabled proof variant. The final default SHA-256 was matched in an independent NeoForge installation and used for the temporary-loadout, held-switch, camera-skip and eight-slot tests.

The proof JAR was separately installed as the only mod on a clean dedicated server and a clean client with NeoForge 21.1.267. An offline test client joined the server, which validated all three chapters, and opened The Tideglass Lockhouse on the third Living Book page. The install ZIP contains the same verified JAR. [Living Book screenshot](verification/tideglass-install.png)

| Chapter | Objectives | Placement boxes | Authored block writes | Audio events |
| --- | ---: | ---: | ---: | ---: |
| The Forgotten Kingdom | 13 | 4,755 | 101,391 | 23 |
| The Skyglass Observatory | 10 | 292 | 15,817 | 17 |
| The Tideglass Lockhouse | 3 | 93 | 7,271 | 10 |

## Dedicated multiplayer and safety

The server used a production-layout NeoForge installation. Three real Minecraft clients ran under X11 with llvmpipe graphics. Tests used a local disposable offline-mode world copied from the earlier release’s QA save.

| Check | Observed result |
| --- | --- |
| Original profile and pinned revision | The prior Kingdom completion and Dawn Seal remained visible for the original profile. An unfinished-session fixture pinned to the original Kingdom definition resolved and built in the updated server and was reset after inspection. |
| Gate consent and three-client party | Walking into Tideglass moved only the entrant. The others stayed in the Overworld until entering the same gate themselves. All three joined, operated separate valves and received the trophy after the actual closing dialogue. |
| Simultaneous same-chapter isolation | Two Kingdom camps ran separately with a two-player party in one and a solo participant in the other. Advancing the first opened its entrance gate while the second still had its original solid gate and first objective. An Overworld emerald block was unchanged across generation, scripted room changes and cleanup. |
| Trade and stock | PilotA exchanged four copper ingots for six bread through the shop UI. A subsequent click produced no third trade. Two uses were saved in the same player data, and the stock record survived the forced server stop. Automated checks cover missing payment, full inventory, component-sensitive matching, and payment-slot reuse. |
| Keep-equipment revival | A lethal command during the Kingdom returned the player to a checkpoint and kept the Living Book, emerald and merchant-provided bread. |
| Empty-start crash recovery | A disposable Skyglass datapack selected the empty policy. Inventory and XP began empty and the mode was Adventure. The player acquired seven dirt and three levels, then the server was killed without a shutdown hook after a flushed save. The restarted session retained the kit-side state and committed objective. The finale restored the original inventory including armor and offhand, XP progress, level, total XP, mode and return position. The snapshot tag was removed. |
| Final build and held-input regression | An earlier real-client test found that a held Use key could send repeated activations and reset a sequence. The final JAR counted a 1.2-second hold once and advanced when the player used the next switch after reconnecting. |
| Final-build temporary loadout | The player entered with a spyglass, offhand bread, zero XP and Adventure mode. The server kicked and readmitted the real client during objective 2. The kit and committed switch status persisted. The finale returned the player to the portal crossing and restored the original inventory, armor, offhand, XP progress, levels, total XP and Survival mode exactly. The snapshot tag was removed. |
| Interrupted return boundary | An isolated fixture used live playerdata saved with a temporary kit and a journal whose return intent had already committed. On login the player recovered the original gear, XP, mode and anchor and the snapshot was removed. A second real login produced the same result. |
| Unsupported-mod rejection | A disposable server loaded an additional NeoForge marker mod. A real client stayed connected but received the restricted-inventory rejection when summoning Skyglass. The visit reserved no slot, moved no player, and left inventory and recovery data unchanged. This checks the fail-closed rule for an unknown mod. Real modded equipment adapters remain outside the test. |
| Existing-equipment reconnect | The solo Kingdom player rejoined their independent session after the same forced stop with their original book and sword. Permanent completion of the other session was retained. |
| Kingdom regression | Actual book entry and opening dialogue followed by an assisted run through all remaining objectives. The harness positioned a real client for dialogue and switches, observed the shrine timer and used commands to defeat encounter mobs. The finale awarded the trophy and cleaned up. |
| Skyglass regression | The first dialogue was exercised before the forced stop. The remaining route used a connected client for both timed relays, the new circuit, sequences and closing dialogue. The route exercised every objective and award. |
| Boss runtime | The updated King spawned at 76 health, displayed the boss bar and fired telegraphed damage. Disabling ordinary mob AI isolated the authored attack effect. The player’s health fell from 20 to about 15.8 on a live strike, and forcing the boss to 38 health entered the lower-health phase. Four hit geometries were checked in the Java suite. |
| Authored character and camera | The Tideglass clockwork actor mesh and textures rendered in a client. During the circuit’s outcome, screenshots showed a translated camera and wrapped subtitle while the server recorded unchanged body positions. A second client disabled cinematic playback through their profile. On the final JAR, Backspace restored the Skyglass first-person view while the same voiced line and subtitle continued. [Camera running](verification/skyglass-camera.png) · [Camera skipped](verification/skyglass-camera-skipped.png) · [Custom actor](verification/tideglass-actor.png) |

## Voice playback and timing

A client initialized OpenAL on its Wave File Writer device. The recording was matched against the actual authored Vorbis files using [tools/check_voice_capture.py](tools/check_voice_capture.py). Client chat timestamps, which have one-second precision, align with the recording onsets. The same client rendered the corresponding wrapped subtitles. A separate capture on the final JAR verified the Skyglass finale.

| Sample | OpenAL onset | Waveform correlation |
| --- | ---: | ---: |
| Keeper Brindle’s portal invitation | 260.181 seconds | 0.906 |
| Nell’s merchant greeting | 353.681 seconds | 0.993 |
| Keeper Brindle’s circuit outcome | 510.261 seconds | 0.878 |
| The Lens’s Skyglass finale, final JAR capture | 124.221 seconds | 0.760 |

This verifies those samples through the game’s playback path. All other packaged files passed decoding. Subjective listening and devices other than the capture backend remain open.

## Performance sample

Minecraft `/tick query` readings on the co-located server and virtual clients, with 100 ticks per sample.

| Condition | Average | P95 | P99 |
| --- | ---: | ---: | ---: |
| One connected client after load | 1.5 ms | 2.0 ms | 14.4 ms |
| Parallel Kingdom construction and an old-slot cleanup | 17.3 ms | 53.2 ms | 152.4 ms |
| Parallel Kingdom construction, next sample | 19.6 ms | 50.2 ms | 108.8 ms |
| Two live Kingdom instances, three clients | 17.6 ms | 58.1 ms | 121.9 ms |
| After forced stop and reconnect | 15.2 ms | 23.7 ms | 992.0 ms |
| Settled boss encounter | 3.4 ms | 8.0 ms | 88.8 ms |

A separate join during client startup and a concurrent build produced a 2,104.3 ms P99 outlier. These short checks show functional concurrency and identify latency spikes. They leave sustained load certification open.


## Eight-slot provisioning and cleanup

A separate disposable dedicated server booted the final JAR with eight seeded sessions and the default session limit of eight. The fixture used four Kingdom and four Skyglass instances. No players were connected. All eight became ready 28.3 seconds after the first RCON sample. All eight resets finished 21.1 seconds after issuing them. An Overworld sentinel block remained intact.

| Phase | Samples | Worst sampled average | Worst sampled P95 | Worst sampled P99 |
| --- | ---: | ---: | ---: | ---: |
| Provisioning | 10 | 28.7 ms | 86.4 ms | 119.3 ms |
| Ready, no players | 12 | 1.1 ms | 6.2 ms | 38.1 ms |
| Cleanup | 8 | 3.1 ms | 25.9 ms | 35.8 ms |

This exercises capacity and a short steady state. Load from eight active parties remains unmeasured.
