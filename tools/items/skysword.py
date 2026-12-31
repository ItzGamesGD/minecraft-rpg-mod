"""Makes the great sword that falls out of the sky (decision 0101). Usage: python tools/items/skysword.py

It is written here, not drawn elsewhere: boxes in the space of an item's model, 48 high as the game allows at most, its tip
at the bottom. Writes assets/rpgmod/models/item/sky_sword.json, items/sky_sword.json and textures/item/sky_sword.png.
"""
import json
from pathlib import Path

import numpy as np
from PIL import Image

ASSETS = Path(__file__).resolve().parents[2] / "src/main/resources/assets/rpgmod"
MATERIALS = {"steel": "a9b6c9", "dark": "6b7890", "light": "e9f5ff", "gold": "d3a548", "gold_dark": "8f6726", "leather": "4a3427", "blue": "7fbcff", "edge": "f7fbff"}
CELL = 16


def picture():
    rng = np.random.default_rng(11)
    sheet = np.zeros((64, 64, 4), np.uint8)
    for i, (name, color) in enumerate(MATERIALS.items()):
        base = np.array([int(color[k:k + 2], 16) for k in (0, 2, 4)], float)
        grain = rng.normal(0, 0.4, (CELL, CELL))
        if name in ("steel", "dark"):
            # Long marks of the grindstone, along the blade.
            grain += np.repeat(rng.normal(0, 0.7, (1, CELL)), CELL, 0)
        if name == "leather":
            grain += np.where((np.arange(CELL)[:, None] % 4) < 1, -2.2, 0.6)
        x, y = i % 4 * CELL, i // 4 * CELL
        sheet[y:y + CELL, x:x + CELL, :3] = np.clip(base * (1 + 0.05 * grain[..., None]), 0, 255)
        sheet[y:y + CELL, x:x + CELL, 3] = 255
    return Image.fromarray(sheet)


def box(a, b, mat, turn=0, about=None, glows=False):
    """@param turn around the axis one looks along, about the middle of the box or this point"""
    i = list(MATERIALS).index(mat)
    x, y = i % 4 * CELL / 4, i // 4 * CELL / 4
    w, h, d = [min(CELL, max(1, q - p)) / 4 for p, q in zip(a, b)]
    made = {"from": list(a), "to": list(b), "faces": {side: {"uv": [round(v, 3) for v in (x, y, x + across, y + down)], "texture": "#0"}
            for side, across, down in (("north", w, h), ("south", w, h), ("east", d, h), ("west", d, h), ("up", w, d), ("down", w, d))}}
    if turn:
        about = about or [round((p + q) / 2, 3) for p, q in zip(a, b)]
        made["rotation"] = {"origin": list(about), "x": 0, "y": 0, "z": turn}
    if glows:
        made["light_emission"] = 15
    return made


def sword():
    made = [box((4.6, -9, 7.3), (11.4, 17, 8.7), "steel"), box((5.6, -8, 7.05), (10.4, 17, 8.95), "dark"),
            box((3.9, -8.6, 7.6), (4.8, 15.5, 8.4), "edge", glows=True), box((11.2, -8.6, 7.6), (12.1, 15.5, 8.4), "edge", glows=True),
            # The light in the middle of it, in pieces like letters.
            box((7.3, -7, 6.85), (8.7, 14.5, 9.15), "blue", glows=True)]
    made += [box((6.7, y, 6.8), (9.3, y + 0.9, 9.2), "light", glows=True) for y in (-5, -0.5, 4, 8.5, 13)]
    # Narrower and narrower down to the point.
    for y, wide in ((-10.4, 7.4), (-11.8, 6.0), (-13.1, 4.5), (-14.4, 3.0), (-15.4, 1.7), (-16, 0.8)):
        high = 1.5 if y > -15 else 1.05
        made += [box((8 - wide / 2, y, 7.4), (8 + wide / 2, min(-8.9, y + high), 8.6), "steel"), box((8 - wide / 2 - 0.35, y + 0.1, 7.65), (8 + wide / 2 + 0.35, min(-9, y + high), 8.35), "edge", glows=True)]
    # The guard: a bar that bends down at its ends, a stone in its middle.
    made += [box((2, 17, 6.4), (14, 19.6, 9.6), "gold"), box((3, 16.2, 6.8), (13, 17.2, 9.2), "gold_dark")]
    made += [box((-2.6, 15.8, 6.6), (3, 18.2, 9.4), "gold", 24), box((13, 15.8, 6.6), (18.6, 18.2, 9.4), "gold", -24),
             box((-3.8, 13.6, 6.9), (-1.6, 16.6, 9.1), "gold_dark", 38), box((17.6, 13.6, 6.9), (19.8, 16.6, 9.1), "gold_dark", -38),
             box((6.2, 16.5, 5.9), (9.8, 20.1, 10.1), "gold_dark", 45), box((6.9, 17.2, 5.6), (9.1, 19.4, 10.4), "blue", 45, glows=True)]
    made += [box((6.9, 19.6, 6.9), (9.1, 28, 9.1), "leather"), box((6.6, 23.3, 6.6), (9.4, 24.1, 9.4), "gold_dark"),
             box((6.4, 27.4, 6.4), (9.6, 30.6, 9.6), "gold", 45), box((7.2, 28.2, 6.1), (8.8, 29.8, 9.9), "blue", 45, glows=True)]
    return made


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, separators=(",", ":")) + "\n", encoding="utf-8", newline="\n")


def main():
    write(ASSETS / "models/item/sky_sword.json", {"textures": {"0": "rpgmod:item/sky_sword", "particle": "rpgmod:item/sky_sword"}, "elements": sword()})
    write(ASSETS / "items/sky_sword.json", {"model": {"type": "minecraft:model", "model": "rpgmod:item/sky_sword"}})
    picture().save(ASSETS / "textures/item/sky_sword.png", optimize=True)
    print(len(sword()), "boxes")


if __name__ == "__main__":
    main()
