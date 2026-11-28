# Why the engine preview felt familiar

I inspected the released Forgotten Kingdom manifest, scenario and layout before authoring the replacement. The engine-overhaul preview did ship the new renderer, cinematics, boss logic and presentation code. Chapter I used a small subset of the new authoring features.

| Engine feature | Engine preview chapter |
| --- | --- |
| Terrain and imported placement | The current map was byte-identical to the combat-playtest archived layout. It used its old chapter generator. The new terrain composer and placement workflow appeared in separate map-lab examples. |
| Progression and navigation | The same ten objectives led through the same village, bridge and castle. Chapter I had no progression landmark graph. |
| Boss | King Edrin opted into the managed scheduler and six attacks. The same arena, humanoid look and recordings remained. |
| Cinematics | The scene director added an entrance, one phase transition and the old restoration sequence. The village, bridge and approach retained their old route and presentation. |
| Portal | Chapter I specified neither a style nor a color and used the default arcane gateway. |
| Dialogue and HUD | Global caption and HUD changes applied. The chapter kept the previous writing and recordings. |
| Interactive objects | Wardstones and a winch existed. Chapter I assigned labels and standard progress behavior. |
| Atmosphere and score | Chapter I had no authored fog or separate encounter and boss music. |

Before changing the chapter I archived the exact released definition as `a9f3cd81d0c7fa1ce5199788088e33cdb7ae5ddff6a66af38eb6af29ab3eb3ba`. Saved sessions keep their pinned definitions, and player completion still belongs to `forgotten_kingdom`. The original trophy name is **The Dawn Seal**.
