# River March playtest evidence

Recorded from Minecraft Java Edition 1.21.1 with NeoForge 21.1.267 and the packaged River March JAR on a disposable dedicated server. The test report explains the server setup, automatic checks, assisted positioning and open validation work.

## Recordings

| File | Scene and input |
| --- | --- |
| `01-portal-front.mp4` and `02-portal-side-and-rear.mp4` | Actual Living Book portal from both clients and several viewing angles. Administrator positioning set the angles. |
| `03-arrival-and-automatic-conversation.mp4` | Player approaches Sir Aldren with the movement key and triggers the conversation and camera. |
| `04-causeway-gate-animation.mp4` | The owner clicks the last control. The other client captures the connected bars lifting during the camera cue. |
| `05-ordinary-bridge-crossing-and-water.mp4` | Ordinary Survival walking from the south side crosses the opened route. |
| `06-wider-valley.mp4` | Spectator camera captures the settlement, river and fortress from above. |
| `07-levitation-and-arena-transformation.mp4` and `08-partner-skips-introduction.mp4` | The same boss introduction on two clients. One player presses Backspace independently. Server data confirmed the physical lift and the arena material change. |
| `09-real-boss-combat.mp4` and `10-boss-defeat-and-restoration.mp4` | Real Survival combat after the test staged the boss objective. The second clip shows the last hits, defeat and restoration. |
| `11-crossing-recovered-gate.mp4` | Ordinary Survival crossing after reconnecting to the session and recovering the interrupted lift. |

The JPEGs are direct captures from the same Minecraft sessions. The terrain views use spectator positions. The excerpts in the short preview are cuts from these recordings. The main recordings have silent audio tracks omitted by the screen capture.

The `dialogue/` OGGs named `kingdom3_*.ogg` are samples of the previous Kokoro performances carried in the exact candidate JAR. The separate `river-march-portal-live.ogg` is actual Minecraft OpenAL output captured after restart. The invitation matched the bundled voice clip with 0.883 normalized correlation.

`automated-results.txt` contains the packaged build and validation output. `runtime-results.txt` records sampled results and server trace events. Both are scoped to this playtest candidate.
