# Vendored mcbuild

Source: https://github.com/harrynull/mcbuild

This directory is an upstream snapshot so agents do not need to clone external source at task runtime.

Removed from the snapshot: src/mcbuild/assets/textures/, src/mcbuild/assets/blockstates/ (Minecraft client resources, extracted at render time by tools/structures/extract_assets.py) and docs/images/ (upstream screenshots of those textures).

Upstream commit: 34ce86372d4c23f4d83d4e24fc256cb399d6c3e3
