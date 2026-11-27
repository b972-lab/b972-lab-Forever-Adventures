# Compatibility probe

This fixture is for disposable NeoForge 21.1.267 test worlds. It is excluded from the production JAR. Build Forever Adventures first. Compile `CompatProbe.java` with Java 21 using the project compile classpath and the built Forever Adventures classes. Package the result and the fixture's `META-INF/neoforge.mods.toml` in a separate JAR installed on both sides.

The probe registers its own two-slot player attachment through the public equipment API. `/fa_compat_probe seed` populates it outside restricted visits. `/fa_compat_probe block_return` toggles a NeoForge dimension travel cancellation. `/fa_compat_probe interrupt_restore` throws once after it writes the first restored slot. Restarting clears the injected failure. The JVM option `-Dfa.compat.unregistered=true` disables only its equipment integration registration for classification and attachment refusal tests.

Use a restricted-policy datapack override of an existing chapter, start the visit through its gate and exercise the interrupted return. Use `tools/qa_compat.py` to record and compare player fields before and after the test. Run the hard-stop case only against a disposable process with a verified PID and test world.
