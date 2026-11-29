# Ternwatch playtest evidence

The chapter captures come from Minecraft Java 1.21.1 clients connected over loopback to a disposable dedicated NeoForge 21.1.267 server. The test world inherited two earlier QA completion profiles so preserved Dawn Seal records could be checked. The server used the same JAR checksum as the download.

Video captures use the no-output OpenAL driver and record gameplay visuals and subtitles. The `dialogue/` folder contains playable original Ogg samples from the release JAR and the exploration score. `dialogue-timing.txt` checks the shipped subtitle durations against the encoded speech. The PNG map comparison is an orthographic render of the exact two packaged layouts. The location screenshots were taken in actual Minecraft.

`automated-results.txt` covers the build, chapter validator and regression suites. `release-parity.txt` records the byte comparison against Living Bellward. Refer to `runtime-results.txt` and the release report for the runtime test scope, administrator staging and open coverage.
