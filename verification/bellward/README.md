# Bellward evidence

`release-parity.txt` compares the published River March JAR and source with the candidate. `automated-results.txt` contains the build and validator output. `runtime-results.txt` records checks against a loopback NeoForge dedicated server and real Minecraft 1.21.1 clients.

`bellward-aerial-comparison.png` is a matching-scale, north-up render of both exact packaged block maps. It uses the archived River March layout on the left and the active Bellward layout on the right. The JPEGs are real Minecraft captures. Aerial pictures use spectator viewpoints. The test report identifies administrator staging separately from movement, clicking and combat performed through game input.

To reproduce the layout comparison from the installed candidate JAR, run:

```sh
python verification/bellward/render_aerial.py \
  forever-adventures-1.0.3-bellward-playtest.1.jar \
  bca05a4828a535235267da3d30b24aac8ac8c7f6245fa01719b148ce2d2d529d \
  bellward-aerial-comparison.png
```

## Captured scenes

- `00-in-game-castle-comparison.jpg` pairs real aerial views from the two playtests.
- `01-salt-steps-intro.mp4`, `02-quarry-lock-and-grate.mp4`, `03-the-abbey-bell.mp4` and `04-west-portcullis.mp4` show the first gameplay pass.
- `07-iron-vow-combat.mp4` and `08-restoring-bellward.mp4` show the first pass through all three forms and the ending.
- `09-final-jar-boss-cinematic-walk-in.mp4` and `10-final-jar-partner-view.mp4` show the revised opening shot on the release JAR.
- `dialogue/aldren-authored.ogg` is the bundled narration asset. `dialogue/aldren-live-minecraft.ogg` records the second client's playback.
