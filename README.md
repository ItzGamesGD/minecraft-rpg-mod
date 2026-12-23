# Minecraft RPG mod

An open-world action RPG mod for Minecraft (Fabric). Working title until the concept is settled.

- Mod id: `rpgmod`
- Loader: Fabric, same Minecraft and Fabric versions as MoreMinecrafts (see `gradle.properties`)
- Design: `docs/design/DESIGN.md`
- Decisions: `docs/decisions/`
- History (ideas and logs, reference only): `docs/history/`
- Materials (mockups and research notes, reference only): `docs/자료/`
- Agent rules: `AGENTS.md` (on hold until the game concept is settled), authority map: `docs/AUTHORITY_INDEX.md`
- Structure tools (mcbuild, blueprints): `tools/structures/README.md`

Status: phase 0 (project skeleton). No gameplay yet.

## Build

Requires Java 25.

```
./gradlew clean test build compileGametestJava runGameTest
```

## License

MIT. See `LICENSE`.
