"""Puts together the props of data/rpgmod/props (decision 0081). See README.md.

    python3 tools/props/build.py            # write the files
    python3 tools/props/build.py --check    # only see whether they match
"""
import argparse
import json
import math
import random
import sys
from pathlib import Path

import numpy as np

OUT = Path(__file__).resolve().parents[2] / "src/main/resources/data/rpgmod/props"
PROPS = {}


def prop(build):
    """A function that puts one together is a file of its name."""
    PROPS[build.__name__] = build
    return build


def axis(name, degrees):
    c, s = math.cos(math.radians(degrees)), math.sin(math.radians(degrees))
    return np.array({"x": [[1, 0, 0], [0, c, -s], [0, s, c]], "y": [[c, 0, s], [0, 1, 0], [-s, 0, c]], "z": [[c, -s, 0], [s, c, 0], [0, 0, 1]]}[name])


def matrix(turn):
    """Around (clockwise from above), then leaning ahead, then to the right side: as Prop.java turns a part."""
    return axis("y", -turn[0]) @ axis("x", turn[1]) @ axis("z", turn[2])


def angles(m):
    lean = math.asin(max(-1, min(1, -m[1][2])))
    if abs(math.cos(lean)) < 1e-6:
        return [-math.degrees(math.atan2(-m[2][0], m[0][0])), math.degrees(lean), 0]
    return [-math.degrees(math.atan2(m[0][2], m[2][2])), math.degrees(lean), math.degrees(math.atan2(m[1][0], m[1][1]))]


class Prop:
    """x is to the left of whoever looks ahead, y up and z ahead; every part is given by its middle."""

    def __init__(self):
        self.parts = []
        self.solid = []

    def block(self, state, size, at, turn=(0, 0, 0), bright=False):
        self.parts.append(["block", "minecraft:" + state, np.array(size, float), np.array(at, float), matrix(turn), bright])
        return self

    def item(self, item, size, at, turn=(0, 0, 0)):
        self.parts.append(["item", "minecraft:" + item, np.full(3, float(size)), np.array(at, float), matrix(turn), False])
        return self

    def put(self, other, at=(0, 0, 0), turn=(0, 0, 0), size=1.0):
        """All of another one, as a whole."""
        m = matrix(turn)
        for kind, what, scale, middle, part, bright in other.parts:
            self.parts.append([kind, what, scale * size, m @ (middle * size) + np.array(at, float), m @ part, bright])
        return self

    def wall(self, wide, high, at=(0, 0, 0)):
        """One cannot walk through it there: as wide as long, standing on that spot."""
        self.solid.append({"at": [round(float(v), 3) for v in at], "wide": wide, "high": high})
        return self

    def lowest(self):
        low = math.inf
        for _, _, scale, middle, turn, _ in self.parts:
            for corner in np.ndindex(2, 2, 2):
                low = min(low, (turn @ ((np.array(corner) - 0.5) * scale) + middle)[1])
        return low

    def settle(self, into=0.0):
        """Lowers or lifts all of it so that it lies on the ground, that much sunk in."""
        off = self.lowest() + into
        for part in self.parts:
            part[3] = part[3] - np.array([0, off, 0])
        return self

    def json(self):
        lines = []
        for kind, what, scale, middle, turn, bright in self.parts:
            part = {kind: what, "size": numbers(scale), "at": numbers(middle)}
            turned = numbers(angles(turn), 1)
            if any(turned):
                part["turn"] = turned
            if bright:
                part["bright"] = True
            lines.append("    " + json.dumps(part))
        text = '{\n  "parts": [\n' + ",\n".join(lines) + "\n  ]"
        if self.solid:
            text += ',\n  "solid": [\n' + ",\n".join("    " + json.dumps(box) for box in self.solid) + "\n  ]"
        return text + "\n}\n"


def numbers(values, digits=3):
    return [int(v) if v == int(v) else v for v in (round(float(v), digits) + 0.0 for v in values)]


# ---- carts

WHEEL = 0.46


def wheel():
    """Two squares, one turned by half a corner, look round enough. Its axle lies across."""
    side = WHEEL * math.sqrt(2)
    return (Prop().block("dark_oak_planks", (0.12, side, side), (0, 0, 0)).block("dark_oak_planks", (0.11, side, side), (0, 0, 0), (0, 45, 0))
            .block("iron_block", (0.16, 0.18, 0.18), (0, 0, 0)))


def frame(wheels=((1, -1), (1, 1), (-1, -1), (-1, 1)), shafts=2.3):
    p = Prop()
    for side in (-1, 1):
        p.block("spruce_planks", (0.1, 0.45, 2.6), (side * 0.75, 1.12, 0))
        p.block("stripped_spruce_log", (0.09, 0.09, shafts), (side * 0.42, 0.9, 1.2 + shafts / 2))
    for side, end in wheels:
        p.put(wheel(), (side * 0.93, WHEEL, end * 0.85))
    p.block("spruce_planks", (1.6, 0.14, 2.6), (0, 0.83, 0))
    p.block("spruce_planks", (1.6, 0.45, 0.1), (0, 1.12, 1.25))
    p.block("spruce_planks", (1.6, 0.25, 0.1), (0, 1.02, -1.25))
    for z in (-0.85, 0.85):
        p.block("stripped_spruce_log[axis=x]", (1.8, 0.12, 0.12), (0, WHEEL, z))
    return p


def bench(p):
    return p.block("spruce_planks", (1.5, 0.1, 0.45), (0, 1.4, 0.95)).block("lantern", (0.7, 0.7, 0.7), (0.72, 1.7, 1.25))


@prop
def cart():
    return bench(frame()).wall(1.7, 1.45, (0, 0, 0.6)).wall(1.7, 1.45, (0, 0, -0.6))


@prop
def cart_load():
    """Steel, a few barrels and sacks. What everyone is after comes to the very back."""
    return (Prop().block("barrel[facing=up]", (0.62, 0.7, 0.62), (-0.36, 1.25, 0.25)).block("barrel[facing=up]", (0.62, 0.7, 0.62), (0.36, 1.25, 0.2))
            .block("iron_block", (0.6, 0.24, 0.5), (-0.36, 1.02, -0.38)).block("iron_block", (0.5, 0.22, 0.42), (-0.38, 1.25, -0.38))
            .block("hay_block", (0.6, 0.5, 0.5), (0.38, 1.15, -0.4)))


@prop
def cart_cloth():
    p = Prop()
    for i, (color, x, y) in enumerate((("red_wool", -0.5, 1.05), ("white_wool", -0.17, 1.05), ("blue_wool", 0.17, 1.05), ("yellow_wool", 0.5, 1.05),
                                       ("green_wool", -0.33, 1.35), ("purple_wool", 0, 1.35), ("orange_wool", 0.33, 1.35))):
        p.block(color, (0.3, 0.3, 1.5), (x, y, -0.42 + 0.05 * (i % 3)), (0, 0, 8 * (i % 2)))
    return p.block("barrel[facing=up]", (0.6, 0.66, 0.6), (0.3, 1.23, 0.5))


@prop
def cart_sacks():
    p = Prop()
    for x, y, z, side in ((-0.42, 1.12, -0.85, 4), (0.1, 1.12, -0.9, -5), (0.52, 1.1, -0.7, 9), (-0.2, 1.14, -0.3, -4), (0.36, 1.13, -0.2, 6), (-0.05, 1.5, -0.6, 10)):
        p.block("brown_wool", (0.5, 0.44, 0.46), (x, y, z), (side * 3, 0, side))
        p.block("brown_terracotta", (0.16, 0.12, 0.16), (x, y + 0.27, z), (side * 3, 0, side))
    return p.block("pumpkin", (0.45, 0.42, 0.45), (-0.45, 1.12, 0.3)).block("hay_block", (0.6, 0.5, 0.5), (0.35, 1.15, 0.35))


def spear():
    """Upright, on its foot."""
    return Prop().block("stripped_dark_oak_log", (0.06, 1.85, 0.06), (0, 0.92, 0)).block("iron_block", (0.13, 0.13, 0.035), (0, 1.9, 0), (0, 0, 45)).block("iron_block", (0.07, 0.2, 0.03), (0, 1.99, 0))


def shovel():
    """Upright, on its blade."""
    return Prop().block("iron_block", (0.22, 0.3, 0.03), (0, 0.15, 0)).block("stripped_oak_log", (0.06, 0.85, 0.06), (0, 0.7, 0)).block("stripped_oak_log", (0.22, 0.06, 0.06), (0, 1.14, 0))


def arrow():
    """Stuck in something behind it."""
    return Prop().block("oak_planks", (0.035, 0.035, 0.6), (0, 0, 0.3)).block("white_wool", (0.11, 0.02, 0.14), (0, 0, 0.55)).block("white_wool", (0.02, 0.11, 0.14), (0, 0, 0.55))


def stones():
    return (Prop().block("amethyst_block", (0.74, 0.3, 0.36), (0, 0.09, 0)).block("amethyst_cluster[facing=up]", (0.6, 0.5, 0.5), (0.05, 0.47, 0), bright=True)
            .block("amethyst_cluster[facing=up]", (0.4, 0.36, 0.4), (-0.24, 0.42, 0.04), (30, 14, 0), bright=True))


@prop
def stone_crate():
    """At the very back of a cart."""
    return Prop().block("spruce_planks", (0.9, 0.3, 0.5), (0, 1.05, -0.93)).put(stones(), (0, 1.05, -0.93))


@prop
def wreck():
    """A cart that was overturned and emptied."""
    p = Prop().put(frame(wheels=((1, -1), (-1, -1), (-1, 1)), shafts=1.1), turn=(0, 4, -31)).settle(0.12)
    p.put(wheel(), (1.95, 0.08, 1.35), (20, 0, 84))
    p.block("barrel[facing=up]", (0.62, 0.7, 0.62), (2.2, 0.31, -0.5), (35, 90, 0))
    for x, z, turn in ((1.55, 0.35, 15), (2.7, 0.5, 70), (1.7, -1.4, 120), (-1.5, 1.7, 40)):
        p.block("spruce_planks", (0.22, 0.06, 0.95), (x, 0.04, z), (turn, 0, 0))
    p.block("hay_block", (0.6, 0.3, 0.5), (1.35, 0.15, -0.95), (25, 0, 0)).block("white_wool", (0.7, 0.05, 1.0), (2.55, 0.03, -1.3), (-30, 0, 0))
    for at, turn in (((0.1, 1.85, 0.55), (-60, -38, 0)), ((0.45, 1.5, -0.35), (-85, -25, 0)), ((0.95, 1.15, 0.35), (-70, -50, 0))):
        p.put(arrow(), at, turn)
    return p.wall(1.8, 1.4, (0, 0, 0.6)).wall(1.8, 1.4, (0, 0, -0.6))


@prop
def fallen_trunk():
    """Across a road."""
    p = Prop()
    for i in range(-3, 3):
        p.block("spruce_log[axis=x]", (1, 0.95, 0.95), (i + 0.5, 0.475, 0))
    return p


# ---- what is left by the goblins, and against them

@prop
def barricade():
    p = Prop().block("stripped_spruce_log[axis=x]", (3.1, 0.24, 0.24), (0, 0.72, 0))
    for i in range(6):
        x = -1.35 + i * 0.54
        p.block("spruce_log", (0.15, 1.95, 0.15), (x, 0.72, 0), (0, 42 if i % 2 else -42, 0))
    return p.wall(1.1, 1.3, (-0.98, 0, 0)).wall(1.1, 1.3, (0, 0, 0)).wall(1.1, 1.3, (0.98, 0, 0))


@prop
def barricade_broken():
    """What is left of one in the morning."""
    p = Prop().block("stripped_spruce_log[axis=x]", (1.5, 0.24, 0.24), (-0.75, 0.16, 0.25), (24, 0, 9)).block("stripped_spruce_log[axis=x]", (1.2, 0.24, 0.24), (0.85, 0.13, -0.2), (-38, 0, -4))
    for x, z, high, turn in ((-1.2, 0.2, 0.5, (10, 42, 0)), (-0.55, 0.1, 0.42, (40, -58, 6)), (0.1, 0.75, 0.1, (75, 88, 0)), (0.5, -0.75, 0.1, (20, 87, 0)), (1.25, -0.5, 0.4, (-30, -52, 0))):
        p.block("spruce_log", (0.15, 1.5, 0.15), (x, high, z), turn)
    for x, z, turn in ((-0.2, -0.5, 50), (1.6, 0.3, 110), (-1.7, 0.7, 10), (0.6, 0.35, 150)):
        p.block("stripped_spruce_log", (0.07, 0.05, 0.4), (x, 0.03, z), (turn, 0, 0))
    return p.put(arrow(), (-0.95, 0.5, 0.35), (35, -44, 0)).put(arrow(), (0.9, 0.24, -0.1), (-70, -62, 0))


@prop
def arrows():
    """Of the night before, stuck in the ground."""
    p = Prop()
    for x, z, turn, lean in ((0, 0, 30, -52), (0.7, 0.45, 48, -61), (-0.65, 0.55, 12, -46), (0.25, -0.75, 38, -70), (-0.95, -0.35, 55, -57)):
        p.put(arrow(), (x, 0, z), (turn, lean, 0), 1.15)
    return p


@prop
def scorched():
    """Something burned down here, and still glows."""
    p = Prop()
    for i, (wide, long, turn, block) in enumerate(((1.7, 1.2, 12, "gray_concrete_powder"), (1.15, 1.75, -20, "gray_concrete_powder"), (1.2, 0.9, 30, "black_concrete_powder"), (0.8, 1.25, 70, "black_concrete_powder"))):
        p.block(block, (wide, 0.02 + 0.006 * i, long), (0, 0.008, 0), (turn, 0, 0))
    p.block("coal_block", (0.2, 0.18, 1.05), (0.12, 0.1, 0.05), (35, 0, 0)).block("coal_block", (0.17, 0.16, 0.8), (-0.2, 0.1, 0.12), (-50, 0, 0)).block("coal_block", (0.16, 0.5, 0.16), (-0.3, 0.2, -0.35), (0, 24, 10))
    return p.block("fire", (0.55, 0.42, 0.55), (0.02, 0.27, 0.06), bright=True)


@prop
def spear_rack():
    p = Prop()
    for side in (-1, 1):
        p.block("stripped_spruce_log", (0.14, 1.2, 0.14), (side * 0.85, 0.6, 0)).block("spruce_planks", (0.14, 0.12, 0.7), (side * 0.85, 0.06, 0))
    p.block("stripped_spruce_log[axis=x]", (1.84, 0.12, 0.12), (0, 1.0, 0)).block("spruce_planks", (1.7, 0.1, 0.24), (0, 0.16, 0.16))
    for i in range(4):
        p.put(spear(), (-0.57 + i * 0.38, 0.18, 0.2), (0, -7, 0))
    return p.wall(0.9, 1.3, (0.45, 0, 0)).wall(0.9, 1.3, (-0.45, 0, 0))


def pit(seed):
    """Nothing can be dug out of the ground for one player only, so it is drawn: dark in the middle and earth thrown up around it."""
    r = random.Random(seed)
    p = Prop().block("black_concrete", (1.5, 0.03, 0.95), (0, 0.01, 0)).block("black_concrete", (0.95, 0.034, 1.5), (0, 0.01, 0))
    p.block("soul_soil", (1.8, 0.024, 1.25), (0, 0.006, 0), (8, 0, 0)).block("soul_soil", (1.25, 0.022, 1.8), (0, 0.006, 0), (-6, 0, 0))
    for i in range(11):
        a = 2 * math.pi * i / 11 + r.uniform(-0.12, 0.12)
        s = r.uniform(0.28, 0.5)
        p.block(r.choice(("dirt", "coarse_dirt", "rooted_dirt")), (s, r.uniform(0.14, 0.3), s * 0.8), (math.cos(a) * 0.98, 0.08, math.sin(a) * 0.98),
                (math.degrees(a), r.uniform(-12, 12), r.uniform(-12, 12)))
    p.block("dirt", (0.95, 0.4, 0.8), (1.45, 0.15, -0.3), (20, 0, 8)).block("coarse_dirt", (0.6, 0.35, 0.55), (1.35, 0.42, -0.25), (50, 6, 0))
    return p


@prop
def hole():
    return pit(3)


@prop
def hole_wide():
    return pit(8).put(shovel(), (1.42, 0.35, -0.3), (25, 8, 6))


@prop
def hole_stones():
    """What the goblins had been digging for."""
    p = pit(5)
    for x, z, size, turn in ((-0.1, 0.05, 0.75, (0, 6, 4)), (0.32, -0.22, 0.5, (40, -14, 0)), (-0.4, 0.28, 0.45, (80, 10, -12)), (0.2, 0.38, 0.38, (10, 18, 6))):
        p.block("amethyst_cluster[facing=up]", (size, size, size), (x, size / 2, z), turn, bright=True)
    return p


@prop
def mound():
    """Where one of them has been filled in again."""
    r = random.Random(9)
    p = Prop().block("coarse_dirt", (1.7, 0.05, 1.2), (0, 0.015, 0), (10, 0, 0)).block("dirt", (1.2, 0.07, 1.6), (0, 0.02, 0), (-14, 0, 0))
    for i in range(7):
        s, a = r.uniform(0.2, 0.36), r.uniform(0, 2 * math.pi)
        p.block(r.choice(("dirt", "coarse_dirt")), (s, r.uniform(0.08, 0.16), s), (math.cos(a) * r.uniform(0.2, 0.8), 0.06, math.sin(a) * r.uniform(0.2, 0.7)), (r.uniform(0, 90), r.uniform(-8, 8), 0))
    return p


@prop
def stone_box():
    """On the ground, full of them."""
    return Prop().block("spruce_planks", (1.0, 0.42, 0.62), (0, 0.21, 0)).put(stones(), (0, 0.32, 0), size=1.1).wall(0.9, 0.6)


@prop
def empty_box():
    p = Prop().block("spruce_planks", (1.0, 0.06, 0.62), (0, 0.03, 0))
    for side in (-1, 1):
        p.block("spruce_planks", (0.06, 0.42, 0.62), (side * 0.47, 0.21, 0)).block("spruce_planks", (1.0, 0.42, 0.06), (0, 0.21, side * 0.28))
    return p.block("amethyst_cluster[facing=up]", (0.4, 0.4, 0.4), (0.15, 0.24, 0.02), (20, 10, 0), bright=True).wall(0.9, 0.5)


# ---- camps

@prop
def tent():
    p = Prop()
    long, wide, high = 2.7, 1.3, 1.75
    slope, lean = math.hypot(wide, high), math.degrees(math.atan2(wide, high))
    for side in (-1, 1):
        p.block("white_wool", (0.07, slope + 0.1, long), (side * wide / 2, high / 2, 0), (0, 0, side * lean))
        p.block("stripped_oak_log", (0.09, 1.95, 0.09), (0, 0.95, side * (long / 2 + 0.05)))
    p.block("stripped_oak_log[axis=z]", (0.09, 0.09, long + 0.5), (0, high + 0.04, 0))
    for i in range(6):
        p.block("light_gray_wool", (2 * wide * (1 - (i + 0.5) / 6), high / 6 + 0.01, 0.05), (0, high * (i + 0.5) / 6, -long / 2 + 0.06))
    p.block("red_wool", (0.75, 0.1, 1.8), (-0.35, 0.05, 0)).block("white_wool", (0.6, 0.12, 0.35), (-0.35, 0.12, -0.75))
    return p.wall(1.5, 1.7, (0.55, 0, 0.5)).wall(1.5, 1.7, (-0.55, 0, 0.5)).wall(1.5, 1.7, (0.55, 0, -0.5)).wall(1.5, 1.7, (-0.55, 0, -0.5))


def fire(lit):
    p = Prop().block(f"campfire[lit={lit}]", (1, 1, 1), (0, 0.5, 0), bright=lit == "true")
    for i in range(9):
        a = 2 * math.pi * i / 9
        p.block("cobblestone", (0.26, 0.2, 0.24), (math.cos(a) * 0.78, 0.08, math.sin(a) * 0.78), (math.degrees(a) * 2, 0, 0))
    return p.wall(0.9, 0.5)


@prop
def camp_fire():
    return fire("true")


@prop
def camp_fire_out():
    return fire("false")


@prop
def log_seat():
    return Prop().block("stripped_oak_log[axis=x]", (1.5, 0.42, 0.42), (0, 0.21, 0))


@prop
def crates():
    return (Prop().block("barrel[facing=up]", (0.8, 0.9, 0.8), (-0.45, 0.45, 0)).block("spruce_planks", (0.85, 0.7, 0.8), (0.5, 0.35, 0.05), (8, 0, 0))
            .block("barrel[facing=up]", (0.7, 0.75, 0.7), (0.3, 0.38, -0.85), (30, 0, 0)).block("lantern", (0.9, 0.9, 0.9), (0.45, 1.15, 0.05), bright=True)
            .wall(0.9, 0.9, (-0.45, 0, 0)).wall(0.9, 0.75, (0.5, 0, 0)))


@prop
def lamp():
    """Stands by itself."""
    return (Prop().block("stripped_oak_log", (0.12, 1.9, 0.12), (0, 0.95, 0)).block("stripped_oak_log[axis=x]", (0.55, 0.09, 0.09), (0.22, 1.8, 0))
            .block("lantern[hanging=true]", (0.95, 0.95, 0.95), (0.4, 1.33, 0), bright=True))


# ---- the hurt

@prop
def bedding():
    return (Prop().block("hay_block", (1.0, 0.16, 2.1), (0, 0.08, 0)).block("white_wool", (0.92, 0.05, 2.0), (0, 0.18, 0))
            .block("light_gray_wool", (0.7, 0.12, 0.38), (0, 0.25, -0.78)))


@prop
def split_shield():
    p = Prop()
    for side, x, turn in ((1, 0.34, 24), (-1, -0.36, -14)):
        half = (Prop().block("dark_oak_planks", (0.36, 0.07, 0.95), (0, 0, 0)).block("iron_block", (0.06, 0.09, 0.95), (side * 0.17, 0, 0))
                .block("iron_block", (0.36, 0.09, 0.06), (0, 0, 0.46)).block("iron_block", (0.36, 0.09, 0.06), (0, 0, -0.46)).block("iron_block", (0.12, 0.12, 0.24), (-side * 0.13, 0.03, 0)))
        p.put(half, (x, 0.05, 0.05 * side), (turn, 0, 0))
    return p


@prop
def basin():
    """Water and cloths, for whoever looks after them."""
    return (Prop().block("cauldron", (0.55, 0.5, 0.55), (0, 0.25, 0)).block("light_blue_wool", (0.42, 0.03, 0.42), (0, 0.4, 0))
            .block("white_wool", (0.4, 0.07, 0.3), (0.55, 0.035, 0.1), (20, 0, 0)).block("white_wool", (0.34, 0.07, 0.28), (0.57, 0.1, 0.08), (5, 0, 0))
            .block("red_wool", (0.24, 0.05, 0.36), (-0.52, 0.025, 0.2), (35, 0, 0)))


# ---- towns

@prop
def steel_stack():
    p = Prop()
    for layer in range(4):
        for i in range(4 - layer // 2):
            off = (i - (3 - layer // 2) / 2) * 0.32
            size, at = ((0.28, 0.16, 1.2), (off, 0.08 + 0.17 * layer, 0)) if layer % 2 else ((1.2, 0.16, 0.28), (0, 0.08 + 0.17 * layer, off))
            p.block("iron_block", size, at)
    return p.wall(1.1, 0.7)


@prop
def straw_dummy():
    return (Prop().block("spruce_planks", (0.7, 0.1, 0.7), (0, 0.05, 0)).block("stripped_oak_log", (0.15, 1.6, 0.15), (0, 0.8, 0))
            .block("stripped_oak_log[axis=x]", (1.35, 0.14, 0.14), (0, 1.25, 0)).block("hay_block", (0.62, 0.7, 0.38), (0, 1.0, 0)).block("hay_block", (0.42, 0.42, 0.4), (0, 1.65, 0))
            .block("red_wool", (0.64, 0.1, 0.4), (0, 0.78, 0)).wall(0.6, 1.8))


@prop
def notice():
    """A sheet with nothing on it yet; its words are a thing of their own."""
    p = Prop()
    for side in (-1, 1):
        p.block("spruce_log", (0.16, 2.4, 0.16), (side * 1.04, 1.2, 0))
        p.block("iron_block", (0.05, 0.05, 0.03), (side * 0.78, 2.05, 0.09))
    p.block("spruce_planks", (2.0, 1.5, 0.08), (0, 1.5, 0.02)).block("spruce_planks", (2.5, 0.12, 0.34), (0, 2.42, 0), (0, 8, 0)).block("white_terracotta", (1.72, 1.24, 0.02), (0, 1.5, 0.065), (0, 0, 0.6))
    return p.wall(0.8, 2.3, (0.7, 0, 0)).wall(0.8, 2.3, (0, 0, 0)).wall(0.8, 2.3, (-0.7, 0, 0))


@prop
def stall():
    p = Prop().block("spruce_planks", (2.4, 0.1, 0.95), (0, 0.92, 0)).block("spruce_planks", (2.3, 0.6, 0.06), (0, 0.6, 0.42))
    for x in (-1.1, 1.1):
        p.block("stripped_spruce_log", (0.12, 2.35, 0.12), (x, 1.17, -0.4)).block("stripped_spruce_log", (0.12, 2.0, 0.12), (x, 1.0, 0.44))
    for i in range(6):
        p.block("purple_wool" if i % 2 else "white_wool", (0.43, 0.06, 1.5), (-1.075 + i * 0.43, 2.2, 0.1), (0, 13, 0))
    for x, what in ((-0.9, "orange_wool"), (-0.62, "light_blue_wool"), (-0.34, "magenta_wool")):
        p.block(what, (0.24, 0.24, 0.7), (x, 1.09, 0))
    p.block("flower_pot", (0.8, 0.8, 0.8), (0.1, 1.37, 0.1)).block("melon", (0.34, 0.32, 0.34), (0.5, 1.13, 0.15)).block("pumpkin", (0.36, 0.33, 0.36), (0.9, 1.13, -0.05), (20, 0, 0))
    return p.wall(0.95, 1.0, (-0.75, 0, 0)).wall(0.95, 1.0, (0, 0, 0)).wall(0.95, 1.0, (0.75, 0, 0))


@prop
def gifts():
    """What a whole village has put together."""
    p = Prop().block("barrel[facing=up]", (0.8, 0.85, 0.8), (0, 0.43, 0)).block("gold_block", (0.55, 0.06, 0.55), (0, 0.87, 0))
    r = random.Random(4)
    for _ in range(9):
        p.block("gold_block", (0.13, 0.05, 0.13), (r.uniform(-0.26, 0.26), 0.92, r.uniform(-0.26, 0.26)), (r.uniform(0, 90), r.uniform(-15, 15), 0))
    p.item("bread", 0.5, (0.62, 0.05, 0.2), (30, 90, 0)).item("bread", 0.5, (0.72, 0.09, 0.0), (80, 90, 0)).item("apple", 0.4, (-0.6, 0.05, 0.25), (10, 90, 0)).item("carrot", 0.45, (-0.68, 0.05, -0.1), (50, 90, 0))
    return p.block("cornflower", (0.7, 0.7, 0.7), (-0.2, 1.2, -0.2)).block("poppy", (0.7, 0.7, 0.7), (0.15, 1.2, -0.25)).wall(0.85, 0.9)


@prop
def feast():
    """A long table for everyone."""
    p = Prop().block("spruce_planks", (3.2, 0.1, 1.05), (0, 0.95, 0))
    for x in (-1.4, 1.4):
        for z in (-0.4, 0.4):
            p.block("stripped_spruce_log", (0.12, 0.9, 0.12), (x, 0.45, z))
    p.block("white_wool", (3.0, 0.02, 0.7), (0, 1.01, 0)).block("cake", (0.7, 0.7, 0.7), (0, 1.37, 0)).block("melon", (0.42, 0.4, 0.42), (-1.2, 1.22, 0.1)).block("pumpkin", (0.42, 0.4, 0.42), (1.22, 1.22, -0.1), (20, 0, 0))
    for x, z, what in ((-0.75, 0.22, "bread"), (-0.6, -0.2, "bread"), (0.7, 0.25, "apple"), (0.62, -0.22, "pumpkin_pie"), (0.95, 0.3, "cooked_cod"), (-1.0, -0.3, "cookie")):
        p.item(what, 0.42, (x, 1.04, z), (x * 60, 90, 0))
    for x in (-0.42, 0.42):
        p.block("candle[candles=3,lit=true]", (0.8, 0.8, 0.8), (x, 1.42, 0.05), bright=True)
    return p.wall(1.0, 1.0, (-1.1, 0, 0)).wall(1.0, 1.0, (0, 0, 0)).wall(1.0, 1.0, (1.1, 0, 0))


@prop
def lumber():
    """Planks for whatever has to be mended."""
    p = Prop()
    for layer in range(3):
        for i in range(4 - layer):
            p.block("oak_planks", (0.24, 0.1, 2.0), ((i - (3 - layer) / 2) * 0.28, 0.05 + 0.11 * layer, 0.05 * (i % 2)), ((i * 3 - 4) * (layer == 2), 0, 0))
    return p.block("oak_fence", (0.8, 0.8, 0.8), (0.95, 0.4, -0.2), (10, 0, 0)).block("oak_fence", (0.8, 0.8, 0.8), (1.05, 0.3, 0.5), (40, 88, 0)).wall(1.0, 0.4)


@prop
def trophy():
    """In memory of the night in which a goblin captain fell."""
    return (Prop().block("stone_bricks", (1.1, 0.3, 1.1), (0, 0.15, 0)).block("stone_bricks", (0.8, 0.45, 0.8), (0, 0.52, 0)).block("oak_planks", (0.7, 0.4, 0.06), (0, 0.55, 0.42))
            .item("iron_axe", 1.25, (0, 1.2, 0), (0, 0, 225)).block("poppy", (0.7, 0.7, 0.7), (0.4, 0.62, 0.42)).block("cornflower", (0.7, 0.7, 0.7), (-0.42, 0.62, 0.4))
            .block("oxeye_daisy", (0.7, 0.7, 0.7), (0.42, 0.62, -0.35)).wall(1.0, 0.75))


def flags(half, high, n):
    """Little flags and lanterns between two poles."""
    p = Prop()
    for side in (-1, 1):
        p.block("stripped_spruce_log", (0.16, high, 0.16), (side * half, high / 2, 0)).block("gold_block", (0.24, 0.14, 0.24), (side * half, high + 0.05, 0))
    colors = ("red_wool", "yellow_wool", "blue_wool", "white_wool", "green_wool", "orange_wool", "purple_wool")
    line = [(half * (2 * i / n - 1), high - 1.1 + (2 * i / n - 1) ** 2) for i in range(n + 1)]
    for i, (a, b) in enumerate(zip(line, line[1:])):
        x, y, tilt = (a[0] + b[0]) / 2, (a[1] + b[1]) / 2, math.degrees(math.atan2(b[1] - a[1], b[0] - a[0]))
        p.block("brown_wool", (math.dist(a, b) + 0.01, 0.035, 0.035), (x, y, 0), (0, 0, tilt))
        if i % 8 == 4:
            p.block("lantern[hanging=true]", (0.8, 0.8, 0.8), (x, y - 0.4, 0), bright=True)
        else:
            p.block(colors[i % 7], (0.3, 0.38, 0.025), (x, y - 0.2, 0), (0, 0, tilt))
    return p


@prop
def garland():
    """Over a path, eight blocks wide."""
    return flags(4, 4.3, 17)


@prop
def garland_wide():
    """Over a street, from one side to the other."""
    return flags(6.4, 5.2, 29)


# ---- what favors are about (decision 0085)

def withered(p, seed, count, reach, inner=0.0):
    """White flowers that have dried up and hang their heads, and what they have dropped."""
    r = random.Random(seed)
    for turn, size in ((0, 1.25), (90, 0.95)):
        p.block("leaf_litter[segment_amount=4]", (size, size, size), (0.1 if turn else -0.05, size / 2 - 0.01, 0.05), (turn, 0, 0))
    for i in range(count):
        a, far = 2 * math.pi * (i + r.uniform(-0.25, 0.25)) / count, r.uniform(max(inner, reach * 0.35), reach)
        size, lean = r.uniform(0.62, 0.9), r.uniform(18, 48)
        kind = ("closed_eyeblossom", "dead_bush", "closed_eyeblossom", "short_dry_grass", "closed_eyeblossom")[i % 5]
        # Off its foot by as much as its head hangs down.
        p.block(kind, (size, size, size), (math.cos(a) * far, size * 0.46, math.sin(a) * far), (-math.degrees(a) - 90, lean, 0))
    return p


@prop
def flowers_withered():
    return withered(Prop(), 11, 10, 0.95)


@prop
def flowers_dried():
    """The next patch is no better."""
    return withered(Prop().block("dead_bush", (0.95, 0.95, 0.95), (0.1, 0.46, 0)), 23, 9, 1.1, 0.5)


@prop
def flower_alive():
    """One of them is left, on earth that somebody has watered."""
    p = withered(Prop(), 5, 8, 1.4, 1.05)
    p.block("mud", (0.95, 0.05, 0.75), (0, 0.01, 0), (12, 0, 0)).block("mud", (0.7, 0.06, 0.95), (0, 0.01, 0), (-20, 0, 0)).block("light_blue_stained_glass", (0.34, 0.02, 0.24), (0.24, 0.04, 0.2), (30, 0, 0))
    return p.block("lily_of_the_valley", (1.3, 1.3, 1.3), (0, 0.67, 0), bright=True)


def stool(plant):
    p = Prop().block("spruce_planks", (0.62, 0.07, 0.46), (0, 0.42, 0))
    for x in (-0.25, 0.25):
        for z in (-0.17, 0.17):
            p.block("stripped_spruce_log", (0.07, 0.4, 0.07), (x, 0.2, z))
    return p.put(plant, (0, 0.45, 0)).wall(0.6, 0.8)


@prop
def pot_flower():
    """The flower from the wood, where an old woman looks after it."""
    return stool(Prop().block("potted_lily_of_the_valley", (1, 1, 1), (0, 0.5, 0), bright=True))


@prop
def pot_sprout():
    """Grown from a seed of the one that was left where it stood."""
    return stool(Prop().block("flower_pot", (1, 1, 1), (0, 0.5, 0)).block("torchflower_crop[age=0]", (0.62, 0.62, 0.62), (0, 0.62, 0), (20, 0, 0)))


@prop
def old_stele():
    """What was agreed on is still to be read; whatever the others had to keep has been cut away."""
    p = Prop().block("stone", (1.2, 2.0, 0.34), (0, 1.05, 0)).block("stone", (0.9, 0.22, 0.3), (0, 2.12, 0)).block("mossy_cobblestone", (1.55, 0.32, 0.75), (0, 0.1, 0))
    p.block("moss_block", (0.5, 0.1, 0.38), (-0.38, 2.04, 0)).block("moss_block", (0.16, 0.7, 0.37), (0.55, 0.6, 0)).block("moss_block", (0.6, 0.06, 0.3), (0.45, 0.27, 0.32), (12, 0, 0))
    r = random.Random(3)
    p.block("deepslate_tiles", (0.96, 0.03, 0.02), (0, 1.94, 0.172)).block("deepslate_tiles", (0.96, 0.03, 0.02), (0, 1.0, 0.172))
    for row, (y, letters) in enumerate(((1.76, 6), (1.52, 6), (1.28, 5), (0.82, 2))):
        for i in range(letters):
            x = 0.4 - i * 0.16
            p.block("deepslate_tiles", (0.03, 0.14, 0.02), (x + r.uniform(-0.02, 0.02), y, 0.172), (0, 0, r.choice((0, 0, 24, -24))))
            p.block("deepslate_tiles", (0.1, 0.03, 0.02), (x - 0.01, y + r.choice((-0.055, 0, 0.055)), 0.174))
    # The rest of the lower part: bright where the chisel went in.
    p.block("calcite", (0.6, 0.2, 0.02), (-0.22, 0.82, 0.168), (0, 0, 3)).block("calcite", (0.94, 0.3, 0.02), (0.02, 0.56, 0.168), (0, 0, -2))
    for _ in range(9):
        p.block("light_gray_concrete_powder", (r.uniform(0.07, 0.16), r.uniform(0.04, 0.08), 0.03), (r.uniform(-0.42, 0.4), r.uniform(0.44, 0.7), 0.172), (0, 0, r.uniform(-60, 60)))
    return p.wall(0.7, 2.1, (0.28, 0, 0)).wall(0.7, 2.1, (-0.28, 0, 0))


@prop
def old_chisel():
    """Left behind by whoever did it, long ago."""
    p = Prop().block("mossy_cobblestone", (0.95, 0.28, 0.75), (0, 0.12, 0), (14, 0, 0)).block("stone", (0.8, 0.06, 0.6), (0, 0.28, 0), (14, 0, 0))
    p.block("stripped_dark_oak_log[axis=z]", (0.1, 0.1, 0.26), (-0.22, 0.37, -0.12), (62, 0, 0)).block("exposed_cut_copper", (0.055, 0.055, 0.46), (0.09, 0.35, 0.05), (62, 0, 0)).block("raw_iron_block", (0.1, 0.03, 0.09), (0.28, 0.345, 0.15), (62, 0, 0))
    p.block("dark_oak_log[axis=x]", (0.34, 0.2, 0.2), (0.12, 0.41, -0.24), (-24, 0, 0)).block("stripped_dark_oak_log[axis=z]", (0.06, 0.06, 0.5), (0.0, 0.4, 0.02 - 0.5), (-24, 6, 0))
    r = random.Random(8)
    for _ in range(9):
        a, far = r.uniform(0, 2 * math.pi), r.uniform(0.55, 1.0)
        p.block(r.choice(("calcite", "stone")), (r.uniform(0.07, 0.18), 0.05, r.uniform(0.06, 0.13)), (math.cos(a) * far, 0.03, math.sin(a) * far), (r.uniform(0, 90), r.uniform(-14, 14), 0))
    return p


def quiver(torn):
    """Upright, on its foot; a torn one has lost its side."""
    p = Prop().block("brown_terracotta", (0.24, 0.05, 0.2), (0, 0.03, 0))
    for x, z, wide, long in ((0.11, 0, 0.03, 0.2), (-0.11, 0, 0.03, 0.2), (0, 0.09, 0.24, 0.03), (0, -0.09, 0.24, 0.03)):
        short = torn and (x > 0 or z > 0)
        p.block("brown_terracotta", (wide, 0.3 if short else 0.66, long), (x, 0.15 if short else 0.33, z), (0, 0, -9 if short else 0))
    return p.block("orange_terracotta", (0.27, 0.05, 0.23), (0, 0.12, 0)) if torn else p.block("orange_terracotta", (0.27, 0.05, 0.23), (0, 0.6, 0))


@prop
def bow_lost():
    """Thrown away while running: a bow, a torn quiver, and what it had been hiding."""
    p = Prop().item("bow", 1.25, (-0.45, 0.06, 0.1), (35, 90, 0)).put(quiver(True), (0.3, 0.13, -0.1), (-50, 84, 0))
    for x, z, turn in ((0.95, 0.35, 20), (0.75, 0.75, 75), (0.15, 0.85, -30), (1.15, -0.2, 130)):
        p.block("oak_planks", (0.035, 0.035, 0.6), (x, 0.03, z), (turn, 0, 0)).block("white_wool", (0.12, 0.03, 0.13), (x + 0.25 * math.sin(math.radians(-turn)), 0.035, z + 0.25 * math.cos(math.radians(turn))), (turn, 0, 0))
    for x, z, size, turn in ((0.72, 0.18, 0.3, 10), (0.55, 0.42, 0.2, 50), (0.9, 0.05, 0.16, 80)):
        p.block("purple_concrete_powder", (size, 0.02, size * 0.7), (x, 0.015, z), (turn, 0, 0), bright=True)
    return p.block("amethyst_cluster[facing=up]", (0.22, 0.22, 0.22), (0.68, 0.1, 0.24), (30, 52, 0), bright=True)


@prop
def bow_kept():
    """The same bow with a new string, where its owner can see it."""
    p = Prop().block("barrel[facing=up]", (0.55, 0.6, 0.55), (0, 0.3, 0)).item("bow", 1.15, (0.02, 0.72, 0.36), (0, -14, 45)).put(quiver(False), (0.52, 0, 0.2), (0, 6, 0))
    for x, z, lean in ((0.47, 0.17, 4), (0.55, 0.23, -3), (0.57, 0.14, 7)):
        p.block("oak_planks", (0.03, 0.5, 0.03), (x, 0.6, z), (0, lean, lean)).block("white_wool", (0.1, 0.12, 0.02), (x, 0.8, z + 0.02), (20, lean, lean))
    return p.wall(0.7, 0.8)


# ---- the wood, and who takes from it

@prop
def stumps():
    """Cut not long ago."""
    p = Prop()
    for x, z, wide, high, turn in ((0, 0, 0.9, 0.5, 10), (1.75, 0.8, 0.75, 0.36, 35), (-1.5, 1.1, 0.82, 0.42, -20), (0.7, -1.7, 0.7, 0.55, 50)):
        p.block("oak_log", (wide, high, wide), (x, high / 2, z), (turn, 0, 0)).block("oak_log", (wide * 1.25, 0.14, wide * 0.5), (x, 0.06, z), (turn + 20, 0, 0)).wall(wide, high, (x, 0, z))
    p.item("iron_axe", 0.95, (0.12, 0.82, 0.04), (30, 0, 205))
    r = random.Random(12)
    for _ in range(12):
        a, far = r.uniform(0, 2 * math.pi), r.uniform(0.7, 1.5)
        p.block("stripped_oak_log[axis=x]", (r.uniform(0.12, 0.28), 0.03, r.uniform(0.06, 0.12)), (math.cos(a) * far, 0.025, math.sin(a) * far), (r.uniform(0, 180), r.uniform(-8, 8), 0))
    return p


@prop
def log_pile():
    """Ready to be fetched for the kingdom's hearths."""
    p = Prop()
    for row, count in enumerate((4, 3, 2)):
        for i in range(count):
            p.block("oak_log[axis=x]", (3.0 + 0.16 * ((i + row) % 2), 0.46, 0.46), (0.08 * ((i * 2 + row) % 3 - 1), 0.23 + 0.4 * row, (i - (count - 1) / 2) * 0.47), (0, 0, 0))
    for x in (-1.1, 1.1):
        for z in (-1.0, 1.0):
            p.block("stripped_spruce_log", (0.12, 0.95, 0.12), (x, 0.45, z), (0, 8 if z > 0 else -8, 0))
    return p.wall(1.7, 1.3, (0.8, 0, 0)).wall(1.7, 1.3, (-0.8, 0, 0))


@prop
def cart_logs():
    """For a cart, see cart."""
    p = Prop()
    for row, count in enumerate((3, 2)):
        for i in range(count):
            p.block("oak_log[axis=z]", (0.42, 0.42, 2.3 + 0.12 * ((i + row) % 2)), ((i - (count - 1) / 2) * 0.44, 1.11 + 0.38 * row, -0.15 + 0.06 * ((i * 2 + row) % 3)), (0, 0, 0))
    return p


@prop
def grave_flowers():
    """Somebody leaves them there every year. They are the ones that hardly grow in the forest any more, see flower_alive."""
    p = Prop()
    for x, yaw, size in ((-0.09, -14, 0.78), (0.0, 4, 0.86), (0.1, 19, 0.74)):
        p.block("lily_of_the_valley", (size, size, size), (x, 0.13, 0.05 * yaw / 14), (yaw, 84, 0), bright=True)
    return p.block("lime_wool", (0.2, 0.09, 0.07), (0, 0.1, 0.17), (3, 0, 0))


@prop
def leaves_floating():
    """On a pond, whose surface is a little lower than the ground around it."""
    p = Prop()
    r = random.Random(8)
    for x, z, many in ((-0.9, -0.7, 2), (0.3, -1.0, 1), (0.9, 0.1, 3), (-0.3, 0.4, 1), (-1.1, 0.9, 2), (0.6, 1.1, 1)):
        p.block(f"leaf_litter[segment_amount={many}]", (1, 1, 1), (x, 0.405, z), (r.uniform(0, 360), 0, 0))
    return p


@prop
def hood_drawn():
    """For the notice of the guild, see notice: all that anybody has seen of them."""
    p = Prop().block("white_terracotta", (0.5, 0.56, 0.02), (0, 0.28, 0), (0, 0, -3))
    p.block("black_wool", (0.26, 0.2, 0.02), (0, 0.32, 0.012)).block("black_wool", (0.19, 0.19, 0.02), (0, 0.42, 0.012), (0, 0, 45)).block("black_wool", (0.36, 0.13, 0.02), (0, 0.16, 0.012))
    return p.block("gray_wool", (0.15, 0.17, 0.02), (0, 0.31, 0.016)).block("iron_block", (0.05, 0.05, 0.03), (0, 0.53, 0.01))


@prop
def stone_splinters():
    """What is left where many of them have been broken up."""
    r = random.Random(31)
    p = Prop()
    for _ in range(14):
        a, far, size = r.uniform(0, 2 * math.pi), r.uniform(0.1, 1.0), r.uniform(0.1, 0.26)
        p.block("purple_concrete_powder", (size, 0.02, size * 0.8), (math.cos(a) * far, 0.01, math.sin(a) * far), (r.uniform(0, 90), 0, 0))
    for _ in range(15):
        a, far, size = r.uniform(0, 2 * math.pi), r.uniform(0.1, 0.95), r.uniform(0.2, 0.45)
        p.block("amethyst_cluster[facing=up]", (size, size, size), (math.cos(a) * far, size * 0.3, math.sin(a) * far), (r.uniform(0, 360), r.uniform(50, 85), 0), bright=True)
    return p.block("amethyst_block", (0.3, 0.16, 0.22), (-0.2, 0.08, 0.15), (30, 6, 0), bright=True).block("amethyst_block", (0.2, 0.13, 0.16), (0.4, 0.06, -0.25), (70, -8, 0), bright=True)


# ---- stones that grow

def growth(seed, count, reach, cluster, chunk, bright):
    r = random.Random(seed)
    p = Prop()
    for i in range(count):
        a, far = r.uniform(0, 2 * math.pi), reach * math.sqrt(i / count)
        size = r.uniform(0.6, 1.0) * (1.5 - far / reach * 0.7)
        x, z, lean = math.cos(a) * far, math.sin(a) * far, 26 * far / reach
        if cluster:
            p.block(cluster, (size, size * 1.15, size), (x, size * 0.52, z), (-math.degrees(a) - 90, lean, 0), bright=bright)
        if i % 2 == 0:
            s = r.uniform(0.35, 0.65)
            p.block(r.choice(chunk), (s, s * (0.75 if cluster else 1.0), s), (x * 0.8 + 0.1, s * 0.2, z * 0.8), (r.uniform(0, 90), r.uniform(-20, 20), r.uniform(-20, 20)), bright=bright)
    return p


@prop
def crystals():
    return growth(2, 9, 1.35, "amethyst_cluster[facing=up]", ("amethyst_block", "budding_amethyst"), True).wall(1.0, 1.0)


@prop
def crystals_small():
    return growth(6, 5, 0.7, "amethyst_cluster[facing=up]", ("amethyst_block",), True)


@prop
def crystals_dead():
    """The same once what fed them is broken: gray stumps."""
    p = growth(2, 9, 1.35, None, ("smooth_basalt", "tuff", "calcite"), False)
    return p.block("smooth_basalt", (0.4, 0.8, 0.4), (0, 0.36, 0), (20, 8, 6)).block("tuff", (0.3, 0.5, 0.3), (0.5, 0.2, 0.3), (50, 22, 0))


# ---- the sapphire mine (decision 0091)

@prop
def mine_box():
    """What the orcs fill with magestone: a crate of dark wood with a peak and an arrow daubed on it."""
    p = Prop().block("dark_oak_planks", (1.2, 0.62, 0.8), (0, 0.31, 0)).block("amethyst_block", (1.02, 0.3, 0.64), (0, 0.6, 0))
    for x in (-0.6, 0.6):
        p.block("stripped_dark_oak_log", (0.1, 0.68, 0.86), (x, 0.34, 0))
    for z in (-0.39, 0.39):
        p.block("stripped_dark_oak_log[axis=x]", (1.26, 0.09, 0.07), (0, 0.62, z))
    p.block("amethyst_cluster[facing=up]", (0.66, 0.6, 0.6), (0.16, 1.02, 0.04), bright=True)
    p.block("amethyst_cluster[facing=up]", (0.5, 0.44, 0.5), (-0.28, 0.95, -0.05), (30, 12, 0), True)
    for x, y, long, roll in ((0.2, 0.33, 0.34, 52), (0.38, 0.33, 0.34, -52), (-0.22, 0.31, 0.4, 0), (-0.1, 0.37, 0.18, -40), (-0.1, 0.25, 0.18, 40)):
        p.block("white_concrete", (long, 0.045, 0.02), (x, y, 0.405), (0, 0, roll))
    return p.wall(1.1, 0.8)


@prop
def cart_sapphires():
    """The first load of the mine, on a cart."""
    p = Prop().block("oak_planks", (1.1, 0.36, 0.7), (0, 1.06, -0.75))
    rng = random.Random(91)
    for i in range(9):
        p.block("lapis_block" if i % 3 else "blue_stained_glass", (0.26, 0.22, 0.24), (rng.uniform(-0.38, 0.38), 1.27 + 0.1 * (i > 5), -0.75 + rng.uniform(-0.2, 0.2)), (rng.uniform(0, 90), 14, 8))
    return p


@prop
def seed_jar():
    """Dug out from under a floor: a jar, and a pouch with a leaf on it that the fire has not touched."""
    p = Prop().block("soul_soil", (1.3, 0.16, 1.1), (0, 0.04, 0)).block("coarse_dirt", (0.5, 0.24, 0.4), (0.62, 0.12, 0.24), (30, 0, 10))
    p.block("brown_terracotta", (0.56, 0.5, 0.56), (0, 0.3, 0), (10, 0, 0)).block("terracotta", (0.44, 0.12, 0.44), (0, 0.6, 0), (10, 0, 0)).block("hay_block", (0.34, 0.04, 0.34), (0, 0.65, 0), (10, 0, 0))
    pouch = Prop().block("green_wool", (0.24, 0.24, 0.2), (0, 0.12, 0)).block("green_wool", (0.14, 0.08, 0.12), (0, 0.27, 0)).block("lime_wool", (0.1, 0.1, 0.02), (0, 0.12, 0.1), (0, 0, 45))
    return p.put(pouch, (0.34, 0.12, 0.42), (-20, 0, 0))


@prop
def garden():
    """A few steps of dug ground with the first wheat."""
    p = Prop().block("farmland[moisture=7]", (2.4, 0.18, 1.7), (0, 0.07, 0))
    for i in range(8):
        p.block(f"wheat[age={1 + i % 3}]", (0.62, 0.62, 0.62), (-0.9 + 0.6 * (i % 4), 0.45, -0.45 + 0.9 * (i // 4)))
    return p


@prop
def garden_flower():
    """What came of the elves' seeds in the middle of it."""
    p = Prop().block("moss_block", (0.9, 0.06, 0.8), (0, 0.17, 0), (15, 0, 0)).block("lily_of_the_valley", (1.2, 1.2, 1.2), (0, 0.76, 0), bright=True)
    return p.block("short_grass", (0.6, 0.5, 0.6), (0.4, 0.42, 0.2)).block("short_grass", (0.6, 0.5, 0.6), (-0.42, 0.42, -0.16), (40, 0, 0))


@prop
def orc_drawing():
    """Scratched into a wall by a child: two big orcs, a small one between them, and only the eyes of one big one are violet."""
    p = Prop().block("deepslate_tiles", (2.3, 1.7, 0.08), (0, 1.25, 0))

    def line(x, y, wide, high, roll=0, what="calcite"):
        p.block(what, (wide, high, 0.03), (x, y, 0.05), (0, 0, roll))

    for x, y, k, eyes in ((-0.68, 0.62, 1.15, "calcite"), (0, 0.56, 0.72, "calcite"), (0.68, 0.62, 1.25, "purple_concrete_powder")):
        for up in (0.68, 0.92):
            line(x, y + up * k, 0.3 * k, 0.04)
        line(x, y + 0.5 * k, 0.05, 0.36 * k)
        for s in (-1, 1):
            line(x + 0.15 * s * k, y + 0.8 * k, 0.04, 0.26 * k)
            line(x + 0.07 * s * k, y + 0.82 * k, 0.07, 0.07, 0, eyes)
            line(x + 0.1 * s * k, y + 0.16 * k, 0.05, 0.36 * k, 28 * s)
            line(x + 0.16 * s * k, y + 0.5 * k, 0.34 * k, 0.04, -35 * s)
    line(0, 1.98, 1.6, 0.04)  # the tent over them
    for s in (-1, 1):
        line(0.95 * s, 1.86, 0.4, 0.04, -40 * s)
    return p


@prop
def bread_left():
    """For whoever comes by in the night."""
    return (Prop().block("cobblestone", (0.6, 0.3, 0.5), (0, 0.15, 0), (12, 0, 0)).block("white_wool", (0.5, 0.03, 0.42), (0, 0.315, 0), (12, 0, 0)).item("bread", 0.6, (0, 0.36, 0), (12, 90, 0)))


@prop
def elf_banner():
    """An elf standard with the eye-and-rays crest, set beside goblins they command (decision 0105, WORLD.md)."""
    p = (Prop().block("stripped_birch_log", (0.12, 2.3, 0.12), (0, 1.15, 0))
         .block("stripped_birch_log[axis=x]", (0.76, 0.08, 0.08), (0, 2.08, 0.08))
         .block("amethyst_cluster[facing=up]", (0.28, 0.34, 0.28), (0, 2.42, 0), bright=True)
         .block("moss_carpet", (0.68, 1.15, 0.03), (0, 1.48, 0.11))
         .block("purple_wool", (0.52, 0.85, 0.035), (0, 1.5, 0.12))
         .block("gold_block", (0.16, 0.16, 0.04), (0, 1.56, 0.13), (0, 0, 45))
         .block("amethyst_block", (0.09, 0.09, 0.045), (0, 1.56, 0.135), bright=True))
    for deg in (0, 45, 90, 135):
        p.block("gold_block", (0.34, 0.03, 0.038), (0, 1.56, 0.132), (0, 0, deg))
    return p.wall(0.35, 1.2)


@prop
def elf_crate():
    """A pale birch supply crate sealed with elf cloth and a magestone shard, left for goblins (decision 0105)."""
    return (Prop().block("birch_planks", (0.95, 0.56, 0.72), (0, 0.28, 0))
            .block("stripped_birch_log", (0.09, 0.6, 0.76), (-0.45, 0.3, 0))
            .block("stripped_birch_log", (0.09, 0.6, 0.76), (0.45, 0.3, 0))
            .block("purple_wool", (0.32, 0.58, 0.75), (0, 0.3, 0))
            .block("gold_block", (0.14, 0.14, 0.03), (0, 0.32, 0.38), (0, 0, 45))
            .block("amethyst_cluster[facing=up]", (0.38, 0.42, 0.38), (0.16, 0.72, -0.05), (12, 18, 0), bright=True)
            .wall(0.95, 0.6))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="write nothing, only compare")
    check = parser.parse_args().check
    files = {name + ".json": build().json() for name, build in PROPS.items()}
    OUT.mkdir(parents=True, exist_ok=True)
    there = {f.name: f.read_text() for f in OUT.glob("*.json")}
    wrong = sorted(set(there) ^ set(files) | {name for name in files if there.get(name) != files[name]})
    if check:
        print("props do not match: " + ", ".join(wrong) if wrong else f"{len(files)} props match the builder")
        sys.exit(1 if wrong else 0)
    for name in set(there) - set(files):
        (OUT / name).unlink()
    for name, text in files.items():
        (OUT / name).write_text(text)
    print(f"wrote {len(files)} props")


if __name__ == "__main__":
    main()
