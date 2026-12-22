# Third-party asset notice

mcbuild's renderer reads block textures from `textures/block/` and block state
definitions from `blockstates/` in this directory. Those files are part of the
Minecraft: Java Edition client resources, which belong to Mojang Studios /
Microsoft, so this repository does not include them. Both folders are
gitignored.

To create them locally or in CI, extract them from a Minecraft client jar:

    python tools/structures/extract_assets.py            # Loom cache or launcher jar
    python tools/structures/extract_assets.py --download # fetch the jar from Mojang

`minecraft_block_registry.json` is kept: it is a plain list of vanilla block
identifiers that mcbuild uses to validate block names, and it holds no
textures, models or other game assets.

Minecraft and all related trademarks are property of Mojang Studios /
Microsoft. mcbuild and this project are not affiliated with or endorsed by
Mojang or Microsoft. Usage guidelines: https://www.minecraft.net/en-us/usage-guidelines
