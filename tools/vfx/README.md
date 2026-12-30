# Growth VFX and Smithing UI Asset Generator

Draws temporary growth particles (`assets/rpgmod/particles/`, `textures/particle/`), 3D effect models (`assets/rpgmod/vfx/`, `textures/vfx/`), and GUI sprites (`textures/gui/sprites/vfx/`, `textures/gui/sprites/smithing/`) using Python stdlib + Pillow.

```bash
python3 -B tools/vfx/build.py          # write all assets
python3 -B tools/vfx/build.py --check  # verify files on disk match generator output
```
