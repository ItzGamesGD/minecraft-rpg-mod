"""Makes source/rune_sword_ice.bbmodel, the great sword of ice, in the measures of the three that came as files: a blade that has
grown like a crystal, with splinters at its edges and wings of ice for a guard. Once a hand-made one takes its place, this can go.
Usage: python tools/items/ice_sword.py
"""
import base64
import io
import json
import math
import uuid
from pathlib import Path

import numpy as np
from PIL import Image

OUT = Path(__file__).resolve().parent / "source/rune_sword_ice.bbmodel"
SIZE = 256
DENSE = 4  # texels to a unit, as on the others
PATCH = 64
# Dark to light. Where on the picture each is: column and row of its patch.
STUFF = {"face": (0, 0, "3f8fd0 62b2e8 8ccff6 b4e4ff e4f7ff"), "heart": (1, 0, "0d2a52 143c70 1d5594 2f7fc0 64b8ec"), "edge": (2, 0, "86cdf4 bfe9ff d9f3ff eefaff ffffff"),
         "frost": (3, 0, "bcdcf0 d4ecfa e6f5ff f4fbff ffffff"), "steel": (0, 1, "3c4a62 56688a 7c90b4 a8bad6 d8e4f4"), "grip": (1, 1, "0b1426 14223c 1e3354 2c4870 46689a"),
         "dark": (2, 1, "0a1a34 10284c 173a6a 235290 3878c0"), "glow": (3, 1, "4fb4f4 86d4ff b4e8ff dcf6ff ffffff")}


def rgb(text):
    return np.array([int(text[i:i + 2], 16) for i in (0, 2, 4)], np.uint8)


def noise(cell, r):
    g = r.random((PATCH // cell + 2, PATCH // cell + 2))
    y, x = np.mgrid[0:PATCH, 0:PATCH] / cell
    i, k = y.astype(int), x.astype(int)
    fy, fx = y - i, x - k
    return (g[i, k] * (1 - fy) + g[i + 1, k] * fy) * (1 - fx) + (g[i, k + 1] * (1 - fy) + g[i + 1, k + 1] * fy) * fx


def picture():
    out = np.zeros((SIZE, SIZE, 4), np.uint8)
    y, x = np.mgrid[0:PATCH, 0:PATCH]
    for n, (name, (column, row, tones)) in enumerate(STUFF.items()):
        r = np.random.default_rng(50 + n)
        level = 1.4 + 1.1 * noise(16, r) + .35 * noise(5, r)
        if name in ("face", "heart", "edge", "glow"):
            # Facets: slanting planes that each have a tone of their own, and a bright seam where two meet.
            slant = (x * .8 + y * (.45 if name != "heart" else .25) + 5 * noise(16, r)) % 17
            level += np.where(slant < 1.2, 1.7, np.where(slant < 8, .35, -.35))
            other = (x * .9 - y * .6 + 40 + 4 * noise(16, r)) % 29
            level += np.where(other < 1, 1.3, 0)
        if name == "frost":
            level += np.where(r.random((PATCH, PATCH)) < .2, .9, 0)
        if name == "steel":
            level += np.where(y % 16 < 1, 1, 0) + .7 * np.sin(x / 5)
        if name == "grip":
            level += np.where((y + x // 4) % 8 < 2, 1.5, np.where((y + x // 4) % 8 > 6, -1, 0))
        ramp = np.array([rgb(t) for t in tones.split()])
        out[row * PATCH:(row + 1) * PATCH, column * PATCH:(column + 1) * PATCH, :3] = ramp[np.clip(level.astype(int), 0, 4)]
        out[row * PATCH:(row + 1) * PATCH, column * PATCH:(column + 1) * PATCH, 3] = 255
    return Image.fromarray(out)


class Sword:
    def __init__(self):
        self.r = np.random.default_rng(7)
        self.elements = []

    def box(self, name, low, high, stuff, turned=0.0, origin=None, light=0):
        """Upright, and turned about z around its origin."""
        low, high = [round(float(v), 3) for v in low], [round(float(v), 3) for v in high]
        wide = [h - l for l, h in zip(low, high)]
        column, row, _ = STUFF[stuff]
        faces = {}
        off = int(self.r.integers(0, 40))
        for side, (a, b) in {"north": (0, 1), "south": (0, 1), "east": (2, 1), "west": (2, 1), "up": (0, 2), "down": (0, 2)}.items():
            w, h = (min(PATCH - 2, max(1, wide[i] * DENSE)) for i in (a, b))
            # What is at the same height goes on from one piece to the next.
            u = min(off, PATCH - w - 1)
            v = min((PATCH - 1 - (high[1] * DENSE) % PATCH) % PATCH, PATCH - h - 1)
            faces[side] = {"uv": [round(column * PATCH + u, 2), round(row * PATCH + v, 2), round(column * PATCH + u + w, 2), round(row * PATCH + v + h, 2)], "texture": 0}
        e = {"name": name, "type": "cube", "uuid": str(uuid.UUID(int=int(self.r.integers(1, 2 ** 62)))), "from": low, "to": high, "origin": [round(float(v), 3) for v in (origin or (0, 0, 0))],
             "rotation": [0, 0, round(float(turned), 2)], "color": 3, "faces": faces}
        if light:
            e["light_emission"] = light
        self.elements.append(e)

    def splinter(self, name, x, y, angle, long, half, deep, stuff="face", tip="edge", light=0):
        """A crystal that points away from (x, y): `angle` from straight up, to the right. Its last part comes to a point."""
        parts = [(0, .5, 1), (.5, .68, .82), (.68, .82, .6), (.82, .93, .36), (.93, 1, .16)]
        for i, (a, b, w) in enumerate(parts):
            self.box(name, (x - half * w, y + long * a, -deep * (.4 + .6 * w)), (x + half * w, y + long * b, deep * (.4 + .6 * w)), stuff if i < 3 else tip, -angle, (x, y, 0), light if i > 2 else 0)
        self.box(name + "_seam", (x - half * .3, y + long * .06, -deep - .08), (x + half * .3, y + long * .74, deep + .08), tip, -angle, (x, y, 0), light)


def outline(y):
    """Half the width of the blade: it has grown in steps, each a little wider than the one below ends."""
    if y > 53:
        return max(.3, 4.7 * (64.5 - y) / 11.5)
    step = (y - 19) % 11.5 / 11.5
    return 3.9 + 1.1 * step ** 1.4


def sword():
    s = Sword()
    # Pommel, grip, collar.
    s.box("pommel", (-2, 1.6, -2), (2, 3.6, 2), "steel")
    s.splinter("pommel_ice", 0, 2.4, 180, 3, 1.5, 1.5, light=6)
    s.box("pommel_rim", (-2.4, 3.2, -2.4), (2.4, 4, 2.4), "steel")
    s.box("grip", (-1.7, 4, -1.7), (1.7, 15, 1.7), "grip")
    for i in range(6):
        s.box("wrap", (-1.95, 4.7 + i * 1.75, -1.95), (1.95, 5.5 + i * 1.75, 1.95), "dark" if i % 2 else "grip")
    s.box("collar", (-2.5, 14.4, -2.5), (2.5, 15.6, 2.5), "steel")
    # Guard: a block of steel with a stone in it, and wings of ice.
    s.box("guard", (-4.4, 15.4, -2.6), (4.4, 18.8, 2.6), "steel")
    s.box("guard_dark", (-3.6, 16, -2.9), (3.6, 18.2, 2.9), "dark")
    for side in (1, -1):
        s.box("guard_arm", (side * 5.6 - 2.4, 16.4, -1.7), (side * 5.6 + 2.4, 18.2, 1.7), "steel", side * 14, (side * 3.4, 17.3, 0))
        for x, y, angle, long, half, deep in ((4.2, 17.2, 78, 7.6, 1.25, 1.5), (4.4, 18, 52, 9.2, 1.45, 1.7), (3.6, 18.6, 26, 6.8, 1.15, 1.5), (4.6, 16.4, 108, 5, .95, 1.2)):
            s.splinter("wing", side * x, y, side * angle, long, half, deep, light=5)
    for z in (1, -1):
        for turned, size in ((45, 1.75), (45, 1.3)):
            stuff = "steel" if size > 1.5 else "glow"
            deep = 3.3 if size > 1.5 else 3.6
            s.box("stone_rim" if size > 1.5 else "stone", (-size, 17.1 - size, min(0, z * deep)), (size, 17.1 + size, max(0, z * deep)), stuff, turned, (0, 17.1, 0), 0 if size > 1.5 else 13)
    # The blade, row upon row: a dark heart, faces, thin bright edges.
    y = 18.6
    while y < 64.4:
        high = min(1.15 if y < 53 else .8, 64.5 - y)
        half = outline(y + high / 2)
        thick = 1 if y < 53 else max(.35, (64.5 - y) / 11.5)
        s.box("edge", (-half, y, -.45 * thick - .1), (half, y + high, .45 * thick + .1), "edge", light=7)
        s.box("slope", (-half * .84, y, -1.05 * thick), (half * .84, y + high, 1.05 * thick), "face")
        s.box("face", (-half * .62, y, -1.6 * thick), (half * .62, y + high, 1.6 * thick), "face")
        if y < 57:
            s.box("heart", (-half * .3, y, -1.8 * thick), (half * .3, y + high, 1.8 * thick), "heart")
        y += high
    # Letters of frost in its heart.
    for i, marks in enumerate((((0, 0, 0), (0, 0, 60), (0, 0, -60)), ((0, 0, 0), (.0, .55, 45), (0, -.55, -45)), ((0, 0, 0), (0, 0, 60), (0, 0, -60)), ((-.35, 0, 20), (.35, 0, -20)), ((0, 0, 0), (0, 0, 60), (0, 0, -60)))):
        middle = 24.5 + i * 6.4
        for x, off, angle in marks:
            s.box("letter", (x - .17, middle + off - 1.25, -1.92), (x + .17, middle + off + 1.25, 1.92), "glow", angle, (x, middle + off, 0), 14)
    # Splinters that have grown out of its edges.
    for x, y, angle, long, half in ((3.9, 26, 24, 6, .95), (4.2, 38.5, 20, 7, 1.05), (3.8, 49.5, 17, 7.4, 1), (3.6, 21.5, 38, 4.4, .8)):
        for side in (1, -1):
            s.splinter("splinter", side * x, y + (1.6 if side < 0 else 0), side * angle, long * (.86 if side < 0 else 1), half, .8, light=6)
    # Rime at the foot of the blade.
    for i in range(16):
        x, y, size = s.r.uniform(-3.6, 3.6), 18.4 + s.r.uniform(0, 1) ** 2 * 5, s.r.uniform(.35, .8)
        z = (1 if i % 2 else -1) * (1.5 - abs(x) * .22)
        s.box("rime", (x - size, y, z - .4), (x + size, y + size * 1.4, z + .4), "frost")
    return s.elements


def main():
    data = io.BytesIO()
    picture().save(data, "PNG", optimize=True)
    elements = sword()
    model = {"meta": {"format_version": "4.10", "model_format": "free", "box_uv": False}, "name": "서리의 룬 검", "resolution": {"width": SIZE, "height": SIZE}, "elements": elements,
             "outliner": [{"name": "root", "origin": [0, 0, 0], "uuid": str(uuid.UUID(int=1)), "children": [e["uuid"] for e in elements]}],
             "textures": [{"name": "texture.png", "id": "0", "width": SIZE, "height": SIZE, "uv_width": SIZE, "uv_height": SIZE, "uuid": str(uuid.UUID(int=2)),
                           "source": "data:image/png;base64," + base64.b64encode(data.getvalue()).decode()}]}
    OUT.write_text(json.dumps(model, ensure_ascii=False, separators=(",", ":")) + "\n", encoding="utf-8", newline="\n")
    print(OUT.name, len(elements), "cubes")


if __name__ == "__main__":
    main()
