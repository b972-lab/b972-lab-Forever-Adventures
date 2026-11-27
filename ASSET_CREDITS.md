# Asset provenance

The chapter text, illustrations, Living Book textures and model, and story character textures were created for this project. The placed book uses Minecraft’s installed book model layer at runtime. Story characters use the installed humanoid animation, original painted skins and optional original rigged geometry. The Tideglass lockkeeper has authored goggles, a chest plate and a blink texture. Structure data refer to installed vanilla block states. The JAR contains no copied Minecraft textures, sounds, models or game assets.

Chapter I's revised character lines are synthetic performances of original scripts using the Apache 2.0 licensed Kokoro-82M v1.0 weights. The four voices are `bm_george`, `af_heart`, `am_michael`, and `bm_lewis`. The JAR includes the speech output. The model weights and voice profiles are authoring dependencies and stay outside the JAR and source archive. Pinned Chapter I revisions and unchanged chapters retain their earlier eSpeak NG recordings for continuity. [Kokoro model, voice provenance and license](https://huggingface.co/hexgrad/Kokoro-82M) · [Kokoro ONNX conversion](https://github.com/thewh1teagle/kokoro-onnx)

**Thornmere at Dawn**, **Thornmere Lament**, **A Signal Home**, and the proof chapter’s **Lanterns at the Lock** are original synthesized pieces generated from note, envelope and instrument definitions in [tools/chapter_media.py](tools/chapter_media.py). Ogg encoding uses ffmpeg and libvorbis. Portal and encounter effects that reference vanilla events are played from the user's installed game assets.

The Chapter I cliff terrain, cottages, stone arch template, castle, interactive block models, textures, and five character looks were authored for this project.
