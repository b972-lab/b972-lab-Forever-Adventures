# Install The Tideglass Lockhouse

Use Minecraft **Java Edition 1.21.1**, **NeoForge 21.1.267**, and **Java 21**. The proof build includes The Forgotten Kingdom, The Skyglass Observatory, and The Tideglass Lockhouse.

1. Close Minecraft or stop the dedicated server. Back up any world you plan to open.
2. Open the `mods` folder for the NeoForge profile you will launch. Move any existing Forever Adventures JAR out of that folder. Both editions use the mod ID `forever_adventures`, so the profile needs a single copy to load the intended edition.
3. Copy the `forever-adventures-…-proof.jar` for your release into that `mods` folder. If you downloaded the install ZIP, extract it first and copy the JAR from its `mods` folder. Install the same proof JAR on the dedicated server and every client for multiplayer.
4. Launch the NeoForge profile. Check the **Mods** screen for **Forever Adventures**. In a world, open the Living Book and go to **The Tideglass Lockhouse**, the proof chapter. Craft the book from a book, an amethyst shard, and lapis lazuli in any arrangement.

If loading stops, check the launcher’s error or the first error in `logs/latest.log` for the affected instance. If Tideglass is missing, check the active profile’s `mods` folder for a standard copy of Forever Adventures. A dependency error will list the Minecraft or NeoForge version the loader found. The included SHA-256 file can verify the extracted JAR.
