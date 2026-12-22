# Changelog

## Unreleased

- Phase 0 skeleton: Fabric 26.3 build, CI, GameTests, feature packages, design document and decisions 0001-0008.
- Decision 0009: system experiment plan (classes and skills, mobs, hunting grounds, arena, enhancement) and an on-demand play loop capture (`scripts/playloop/`).
- Structure tools: vendored mcbuild, blueprint renderer and the MoreMinecrafts Ancient City example blueprints (`tools/structures/`). Minecraft textures and block states are not committed; `tools/structures/extract_assets.py` extracts them from a client jar before rendering.
- AGENTS.md body put on hold until the game concept is settled.
- Decision 0011: monthly `docs/history/` for ideas and logs (reference only); adopted ideas are promoted through decision records into `AUTHORITY_INDEX.md`.
- Decision 0012: whole-game structure (region liberation + breakthrough hunting + build mastery), five regions (plains, volcano, winter and desert around a central forest), six classes, `RPG` world preset; first slice is the swordsman in the forest. Updates the order in decision 0009.
- Decision 0013: `RPG` world type (`rpgmod:rpg`) with a region layout set by one map radius, visible river and ridge borders, the zone registry of reserved places, region levels from JSON, `/rpgmod zone where|list`, world GameTests with a biome map, and an on-demand region screenshot capture (`region-capture.yml`).
- Decision 0014: region terrain. No sea inside the map; hills, plains with shallow rivers, a volcano with a lava lake, snow ranges with a frozen lake, dunes and a mesa, all from datapack JSON (generator type `rpgmod:regions`). Landmarks are placed by region-relative coordinates in the layout and checked for overlaps. Region biomes `volcanic_waste`, `volcano`, `dunes`, `snow_range`. Region capture photographs every landmark, writes biome and height maps, and its straight-down photos show the ground instead of the sky. Only new worlds get the new terrain.
