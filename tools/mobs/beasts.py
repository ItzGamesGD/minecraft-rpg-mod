"""Makes the beasts of the dark wood (decision 0088): shapes, pictures and what of them glows. Usage: python tools/mobs/beasts.py

There is no Blockbench file behind them. Everything is in here, in the game's own entity space: x to its left, y down with
the ground at 24, z backwards. How they move is in BeastModel.java, which knows these bones:
root > body > head > jaw, body > tail, root > {left,right}_{front,hind} > ..._low
"""
import json
from pathlib import Path

import numpy as np
from PIL import Image

from build import STONE, stone

ASSETS = Path(__file__).resolve().parents[2] / "src/main/resources/assets/rpgmod"
SIZE = 128
# Dark to light.
FUR = {"wolf": [(0x1E, 0x20, 0x2A), (0x2C, 0x2F, 0x3B), (0x3D, 0x41, 0x4F), (0x53, 0x58, 0x67), (0x70, 0x76, 0x85)],
       "belly": [(0x4A, 0x4C, 0x55), (0x5E, 0x61, 0x6B), (0x74, 0x78, 0x82), (0x8B, 0x8F, 0x99), (0xA2, 0xA6, 0xAF)],
       "old": [(0x15, 0x12, 0x18), (0x22, 0x1D, 0x27), (0x33, 0x2C, 0x39), (0x48, 0x40, 0x4F), (0x66, 0x5D, 0x6C)],
       "boar": [(0x2B, 0x1E, 0x19), (0x3E, 0x2C, 0x23), (0x53, 0x3C, 0x2F), (0x6B, 0x4F, 0x3D), (0x86, 0x67, 0x50)],
       "bristle": [(0x1A, 0x13, 0x12), (0x27, 0x1C, 0x19), (0x35, 0x27, 0x21), (0x45, 0x33, 0x2A), (0x58, 0x43, 0x36)],
       "skin": [(0x3A, 0x24, 0x26), (0x52, 0x35, 0x36), (0x6B, 0x48, 0x47), (0x83, 0x5B, 0x58), (0x9B, 0x70, 0x6B)],
       "horn": [(0x8C, 0x80, 0x69), (0xA6, 0x9A, 0x80), (0xC2, 0xB7, 0x9B), (0xDA, 0xD0, 0xB6), (0xF0, 0xE8, 0xD2)],
       "dark": [(0x0E, 0x0E, 0x12), (0x14, 0x14, 0x1A), (0x1B, 0x1B, 0x22), (0x24, 0x24, 0x2D), (0x30, 0x30, 0x3A)]}


def legs(x, front, hind, top, wide, fur):
    """Two bones to each leg, so that they bend."""
    out = {}
    knee = (top + 24) / 2
    for side, s in (("left", 1), ("right", -1)):
        for which, z in (("front", front), ("hind", hind)):
            out[f"{side}_{which}"] = ("root", (s * x, top, z), [(((s * x), (top + knee) / 2 - .5, z), (wide / 2 + .3, (knee - top) / 2 + 1, wide / 2 + (.9 if which == "hind" else .4)), (0, 0, 0), fur)])
            out[f"{side}_{which}_low"] = (f"{side}_{which}", (s * x, knee, z), [
                ((s * x, (knee + 23) / 2 - .5, z + (.4 if which == "hind" else 0)), (wide / 2 - .2, (23 - knee) / 2 + .8, wide / 2 - .1), (0, 0, 0), fur),
                ((s * x, 23.3, z - .7), (wide / 2 + .1, .7, wide / 2 + .7), (0, 0, 0), "dark")])
    return out


def wolf(fur, belly, shards=()):
    """A lean wolf with a mane: middle, half sizes, turned by, what of."""
    return {
        "root": (None, (0, 24, 0), []),
        "body": ("root", (0, 12.5, 0), [
            ((0, 12.2, -3.6), (3.6, 4.0, 3.9), (0, 0, 0), fur), ((0, 12.6, 3.4), (2.7, 3.0, 4.4), (0, 0, 0), fur),
            ((0, 15.6, -3.0), (2.5, 1.0, 3.2), (0, 0, 0), belly), ((0, 9.0, -4.6), (3.0, 1.9, 3.0), (-16, 0, 0), fur),
            ((0, 8.8, -.6), (1.6, 1.0, 3.6), (8, 0, 0), fur)] + list(shards)),
        "head": ("body", (0, 10.0, -7.4), [
            ((0, 8.9, -9.0), (2.9, 2.6, 2.3), (0, 0, 0), fur), ((0, 9.6, -12.9), (1.4, 1.0, 2.1), (0, 0, 0), fur), ((0, 9.1, -14.9), (.7, .6, .5), (0, 0, 0), "dark"),
            ((2.2, 5.6, -8.0), (.9, 1.9, .6), (0, 0, 14), fur), ((-2.2, 5.6, -8.0), (.9, 1.9, .6), (0, 0, -14), fur),
            ((2.9, 10.2, -8.0), (.8, 2.0, 1.4), (0, 0, 10), belly), ((-2.9, 10.2, -8.0), (.8, 2.0, 1.4), (0, 0, -10), belly)]),
        "jaw": ("head", (0, 10.9, -10.6), [
            ((0, 11.2, -12.6), (1.2, .5, 2.0), (0, 0, 0), belly), ((.95, 10.7, -14.1), (.25, .7, .25), (0, 0, 0), "horn"), ((-.95, 10.7, -14.1), (.25, .7, .25), (0, 0, 0), "horn")]),
        "tail": ("body", (0, 10.8, 7.4), [((0, 13.0, 9.0), (1.4, 3.6, 1.4), (28, 0, 0), fur), ((0, 16.6, 10.8), (1.0, 1.4, 1.0), (28, 0, 0), belly)]),
        **legs(2.2, -5.0, 5.6, 14.6, 2.5, fur)}


def boar():
    """Broad in front, bristles along its back, and violet stone grown out of it."""
    return {
        "root": (None, (0, 24, 0), []),
        "body": ("root", (0, 13, 0), [
            ((0, 11.8, -3.6), (5.4, 5.6, 4.8), (0, 0, 0), "boar"), ((0, 12.6, 4.6), (4.6, 4.6, 4.6), (0, 0, 0), "boar"), ((0, 17.0, 0), (3.8, 1.2, 6.4), (0, 0, 0), "skin"),
            ((0, 5.6, -3.4), (1.0, 1.6, 4.4), (0, 0, 0), "bristle"), ((0, 7.4, 4.0), (.8, 1.2, 4.0), (-6, 0, 0), "bristle"),
            ((2.6, 5.4, -4.6), (1.1, 2.8, 1.1), (14, 20, 26), "stone"), ((-2.8, 5.8, -2.6), (1.0, 2.4, 1.0), (-8, 0, -30), "stone"), ((1.2, 5.0, -1.2), (.8, 2.6, .8), (-24, 0, 8), "stone"),
            ((-1.4, 6.4, 2.2), (.9, 2.2, .9), (-30, 0, -14), "stone"), ((2.8, 7.4, 2.8), (.8, 1.9, .8), (-20, 0, 34), "stone"), ((4.6, 8.4, -5.0), (.7, 1.7, .7), (0, 0, 52), "stone")]),
        "head": ("body", (0, 12.4, -7.8), [
            ((0, 12.8, -10.2), (3.7, 3.7, 3.0), (10, 0, 0), "boar"), ((0, 14.4, -14.2), (2.2, 2.0, 2.4), (10, 0, 0), "boar"), ((0, 14.9, -16.7), (2.0, 1.6, .5), (10, 0, 0), "skin"),
            ((3.4, 9.0, -8.8), (.6, 1.8, 1.3), (0, 0, 32), "bristle"), ((-3.4, 9.0, -8.8), (.6, 1.8, 1.3), (0, 0, -32), "bristle"), ((0, 8.8, -9.4), (.8, 1.0, 2.0), (12, 0, 0), "bristle")]),
        "jaw": ("head", (0, 15.8, -11.6), [
            ((0, 16.6, -13.6), (1.8, .7, 2.4), (6, 0, 0), "skin"), ((2.6, 14.8, -14.4), (.5, 2.0, .5), (18, 0, 16), "horn"), ((-2.6, 14.8, -14.4), (.5, 2.0, .5), (18, 0, -16), "horn")]),
        "tail": ("body", (0, 10.4, 9.2), [((0, 12.0, 9.8), (.4, 2.0, .4), (14, 0, 0), "skin"), ((0, 14.2, 10.3), (.7, .8, .7), (14, 0, 0), "bristle")]),
        **legs(3.4, -5.4, 6.2, 16.6, 3.0, "bristle")}


SHARDS = [((2.4, 7.4, -5.2), (.8, 2.4, .8), (10, 0, 30), "stone"), ((-1.2, 6.8, -3.4), (.7, 2.2, .7), (-18, 0, -12), "stone"),
          ((1.0, 7.6, -.8), (.7, 1.9, .7), (-32, 0, 14), "stone"), ((3.6, 10.0, -4.4), (.6, 1.5, .6), (0, 0, 58), "stone")]
# id: bones, the color of its eyes, and at which x they are. Whoever has one eye has a scar where the other was.
BEASTS = {"shade_wolf": (wolf("wolf", "belly"), (0xF2, 0xC4, 0x4A), (1, -1)),
          "one_eyed_wolf": (wolf("old", "wolf", SHARDS), (0xD9, 0x8A, 0xFF), (1,)),
          "stoneback_boar": (boar(), (0xE0, 0x5A, 0x3C), (1, -1))}


class Sheet:
    """One picture for all faces of a beast, filled from the top left, row by row."""

    def __init__(self, seed, size=SIZE):
        self.size = size
        self.image = np.zeros((size, size, 4), np.uint8)
        self.glow = np.zeros((size, size, 4), np.uint8)
        self.random = np.random.default_rng(seed)
        self.x = self.y = self.row = 0

    def face(self, wide, high, what, side):
        w, h = max(1, round(wide)), max(1, round(high))
        if self.x + w > self.size:
            self.x, self.y, self.row = 0, self.y + self.row, 0
        x, y = self.x, self.y
        assert y + h <= self.size, "the picture is full"
        self.x, self.row = x + w, max(self.row, h)
        if what == "stone":
            pixels = np.resize(stone(), (16, 16, 3))[:h, :w] if h <= 16 and w <= 16 else stone()[:h, :w]
            self.glow[y:y + h, x:x + w, :3], self.glow[y:y + h, x:x + w, 3] = pixels // 2, 255
        else:
            # Hairs run down its sides: a column keeps its shade for a few pixels. Lit from above.
            hair = self.random.integers(-1, 2, (h // 3 + 2, w)).repeat(3, axis=0)[self.random.integers(0, 3):][:h]
            light = {"up": 1, "down": -1}.get(side, 0) + (np.linspace(.8, -.9, h)[:, None] if side not in ("up", "down") else 0)
            shade = np.clip(np.round(2 + light + hair * .8), 0, 4).astype(int)
            pixels = np.array(FUR[what], np.uint8)[np.broadcast_to(shade, (h, w))]
        self.image[y:y + h, x:x + w, :3], self.image[y:y + h, x:x + w, 3] = pixels, 255
        return [x, y, x + w, y + h]


def r(v):
    return round(float(v), 3)


def make(name, bones, eye, sides):
    sheet = Sheet(sum(map(ord, name)))
    out = {}
    skull = None
    for bone, (parent, pivot, cubes) in bones.items():
        made = []
        for middle, half, turned, what in cubes:
            x, y, z = (2 * h for h in half)
            faces = {side: sheet.face(w, h, what, side) for side, w, h in
                     (("north", x, y), ("south", x, y), ("east", z, y), ("west", z, y), ("up", x, z), ("down", x, z))}
            if bone == "head" and skull is None:
                skull = faces["north"]
            made.append({"from": [r(m - h) for m, h in zip(middle, half)], "to": [r(m + h) for m, h in zip(middle, half)], "faces": faces}
                        | ({"pivot": list(middle), "rotation": list(turned)} if any(turned) else {}))
        out[bone] = {"parent": parent, "pivot": list(pivot), "cubes": made}
    x0, y0, x1, y1 = skull
    for s in (1, -1):
        x, y = (x1 - 2 if s > 0 else x0 + 1), y0 + (y1 - y0) // 3
        if s in sides:
            for image in (sheet.image, sheet.glow):
                image[y, x] = (*eye, 255)
                image[y, x - s] = (*(v // 2 for v in eye), 255)
        else:
            sheet.image[y - 1:y + 3, x] = (0xA0, 0x7C, 0x7C, 255)
    (ASSETS / "mobs" / f"{name}.json").write_text(json.dumps({"texture": [SIZE, SIZE], "bones": out, "animations": {}}, separators=(",", ":")) + "\n", encoding="utf-8")
    for file, image in ((name, sheet.image), (f"{name}_glow", sheet.glow)):
        Image.fromarray(image).save(ASSETS / "textures/entity" / f"{file}.png", optimize=True)
    print(name, sum(len(b["cubes"]) for b in out.values()), "cubes", len(out), "bones, picture filled down to", sheet.y + sheet.row)


if __name__ == "__main__":
    for beast, of in BEASTS.items():
        make(beast, *of)
