"""The rooms under the old temple in the forest (decision 0094).

The game puts them up in the world of the dungeons, one behind the other to the north, and sets the stones that
one wakes there itself: see data/rpgmod/dungeons/old_ruin.json. The measures at the top are the ones in
docs/자료/사냥터와-던전-방.md; change both together.
"""
from __future__ import annotations

import math

from furnish import BARE
from grounds import DOOR, WALL
from kit import *
from registry import room

# Half the free floor along x and z, and the height under the ceiling. All share the floor (y 0) and the doors.
ROOMS = {"entry": (8, 8, 9), "hall": (10, 10, 11), "stones": (10, 10, 10), "spikes": (5, 17, 8), "heart": (15, 15, 15)}
BARE.update(f"old_ruin_{name}" for name in ROOMS)  # nothing may stand on the floor

STONE = Mix(("stone_bricks", 5), ("mossy_stone_bricks", 4), ("cracked_stone_bricks", 2), ("mossy_cobblestone", 1), seed=201)
PAVING = Mix(("mossy_stone_bricks", 4), ("stone_bricks", 5), ("cracked_stone_bricks", 2), ("moss_block", 1), seed=202)
DARK = "polished_deepslate"
CUT = "chiseled_stone_bricks"
GLOW = "verdant_froglight[axis=y]"  # the light of the temple above
VIOLET = Mix(("amethyst_block", 5), ("budding_amethyst", 1), ("calcite", 1), seed=203)
ROOT = "dark_oak_wood[axis=y]"


def shell(name, doors=("north", "south")):
    """A closed box with smooth walls: posts in them, a green light between every two above anyone's head, and beams."""
    hx, hz, high = ROOMS[name]
    ox, oz = hx + WALL, hz + WALL
    c = Canvas(ox, high + 3, oz, down=2)
    c.box(-ox, -1, -oz, ox, high + 3, oz, STONE)
    c.box(-hx, 0, -hz, hx, 0, hz, PAVING)
    c.box(-hx, 1, -hz, hx, high, hz, "air")
    for f, (dx, dz) in DIRS.items():
        along, wall = (hx, hz) if dz else (hz, hx)
        n = max(1, round(along / 5))
        step = 2 * along / (2 * n)
        for k in range(-n, n + 1):  # posts, flush with the wall
            a = round(k * step)
            x, z = (a, dz * (wall + 1)) if dz else (dx * (wall + 1), a)
            c.box(x, 1, z, x, high, z, DARK)
            c.set(x, 4, z, CUT)
        for k in range(-n, n):  # and niches between them
            a = round((k + .5) * step)
            if dz and f in doors and abs(a) <= DOOR[0] + 1:
                continue
            for depth in (1, 2):
                for w in (-1, 0, 1):
                    x, z = (a + w, dz * (wall + depth)) if dz else (dx * (wall + depth), a + w)
                    c.box(x, 5, z, x, min(high - 2, 7), z, "air")
            x, z = (a, dz * (wall + 2)) if dz else (dx * (wall + 2), a)
            c.set(x, 5, z, GLOW)
            x, z = (a, dz * (wall + 1)) if dz else (dx * (wall + 1), a)
            c.set(x, 1, z, GLOW)  # and one at the foot, by which one sees who comes
    for z in range(-hz + 3, hz, 6):
        c.box(-hx, high, z, hx, high, z, DARK)
        for s in (-1, 1):
            c.box(s * hx, high - 1, z, s * hx, high - 1, z, DARK)
    for f in doors:
        s = DIRS[f][1]
        w, h = DOOR
        c.box(-w - 1, 1, s * (hz + 1), w + 1, h + 1, s * oz, DARK)
        c.box(-w, 1, s * (hz + 1), w, h, s * oz, "air")
        c.box(-w, 0, s * (hz + 1), w, 0, s * oz, PAVING)
        c.box(-1, h + 1, s * (hz + 1), 1, h + 1, s * (hz + 1), CUT)
    return c


def hanging(c, name, chance, seed):
    """Roots and pale moss from the ceiling, never down to anyone's head."""
    hx, hz, high = ROOMS[name]
    for x in range(-hx + 1, hx):
        for z in range(-hz + 1, hz):
            if noise(x, 1, z, seed) >= chance or c.get(x, high, z) != "air":
                continue
            n = 1 + int(noise(x, 2, z, seed) * (high - 6))
            for i in range(n):
                c.set(x, high - i, z, "hanging_roots[waterlogged=false]" if n == 1 else f"pale_hanging_moss[tip={'true' if i == n - 1 else 'false'}]")


def lamps(c, spots):
    """Light let into the floor, for what has to be seen there."""
    for x, z in spots:
        c.set(x, 0, z, GLOW)


def vein(c, points, r):
    """Violet stone that has grown through a wall. Only where there is wall already, so that it never narrows the room."""
    solid = [m for m in ("stone_bricks", "mossy_stone_bricks", "cracked_stone_bricks", "mossy_cobblestone", DARK, CUT)]
    c.curve(points, r, r * .6, VIOLET, steps=12, only=solid)


@room("old_ruin_entry", "고대 유적 1: 들어서는 방")
def old_ruin_entry():
    """The way down from the temple, as the elves left it. Nothing violet yet."""
    c = shell("entry", ("north",))
    for i in range(3):  # what was the stair, walled up by the fall of the roof
        c.box(-3, 1 + i, 9 + i, 3, 5, 9 + i, "air")
        c.box(-3, 1 + i, 9 + i, 3, 1 + i, 9 + i, stair("mossy_stone_brick", "south"))
    c.scatter(-3, 11, 3, 11, 1, Mix(("mossy_cobblestone", 3), ("cobblestone", 2), ("gravel", 1), seed=5), 4, ("mossy_stone_brick_stairs",), 4)
    c.cyl(0, 0, 5, 0, 0, CUT, thick=1)
    c.cyl(0, 0, 1, 0, 0, DARK)
    c.set(0, 0, 0, GLOW)
    hanging(c, "entry", .16, 11)
    return c


@room("old_ruin_hall", "고대 유적 2: 지킴이의 방")
def old_ruin_hall():
    """Statues stand along its walls. Two of the niches are empty: those are the ones that walk."""
    c = shell("hall")
    c.walls(-8, 0, -8, 8, 0, 8, DARK)
    c.walls(-3, 0, -3, 3, 0, 3, CUT)
    lamps(c, [(x, z) for x in (-8, 0, 8) for z in (-8, 0, 8)] + [(x, z) for x in (-3, 3) for z in (-3, 3)])
    for s in (-1, 1):
        for z in (-6, 0, 6):
            x = s * 11
            c.box(min(x, x + s), 1, z - 1, max(x, x + s), 4, z + 1, "air")
            c.box(min(x, x + s), 0, z - 1, max(x, x + s), 0, z + 1, DARK)
            if z == 0:
                continue
            if (s, z) != (1, -6):  # one of them has been standing still ever since
                c.box(x + s, 1, z, x + s, 2, z, "polished_andesite")
                c.set(x + s, 3, z, CUT)
                c.set(x, 1, z, "moss_carpet")
    vein(c, [(11, 1, -10), (12, 5, -7), (11, 9, -3), (4, 12, -1)], 1.2)
    hanging(c, "hall", .1, 12)
    return c


@room("old_ruin_stones", "고대 유적 3: 별을 깨우는 방")
def old_ruin_stones():
    """Here the elves learned the stars by heart. The lines on the floor lead to the four stones."""
    c = shell("stones")
    for x, z in ((-8, -1), (-4, -6), (4, -6), (8, -1)):  # all before whoever comes in
        c.line((0, 0, 0), (x, 0, z), .3, .3, DARK)
        c.box(x - 1, 0, z - 1, x + 1, 0, z + 1, CUT)
    c.cyl(0, 0, 3, 0, 0, DARK, thick=1)
    lamps(c, [(0, 0), (-8, 7), (8, 7), (0, -9), (0, 8), (-9, -8), (9, -8)])
    # Their sky: small lights in the ceiling.
    for k in range(26):
        x, z = round(9 * (2 * noise(k, 1, 0, 21) - 1)), round(9 * (2 * noise(k, 2, 0, 21) - 1))
        c.set(x, 11, z, "ochre_froglight[axis=y]" if k % 5 == 0 else "pearlescent_froglight[axis=y]")
    c.box(-10, 11, -10, 10, 11, 10, "deepslate_tiles", only=["stone_bricks", "mossy_stone_bricks", "cracked_stone_bricks", "mossy_cobblestone"])
    vein(c, [(-11, 1, 9), (-12, 4, 5), (-11, 8, 2), (-7, 11, -2)], 1.4)
    vein(c, [(11, 2, -9), (12, 6, -4), (11, 9, 0)], 1.3)
    return c


@room("old_ruin_spikes", "고대 유적 4: 돌이 솟는 길")
def old_ruin_spikes():
    """A long way with cracks in its floor, out of which the stone shoots."""
    c = shell("spikes")
    for z in range(-11, 13, 3):  # where one stretch ends and the next begins
        c.box(-5, 0, z + 1, 5, 0, z + 1, "deepslate_tiles")
    c.box(-5, 0, -17, 5, 0, -13, DARK)
    c.box(-5, 0, 13, 5, 0, 17, DARK)
    c.shape(-5, 0, -12, 5, 0, 12, lambda X, Y, Z: noise(X, Y, Z, 31) < .14, VIOLET)
    for s in (-1, 1):
        vein(c, [(s * 6, 0, 12), (s * 7, 3, 6), (s * 6, 6, 1), (s * 7, 2, -5), (s * 6, 0, -11)], 1.5)
    hanging(c, "spikes", .08, 14)
    return c


@room("old_ruin_heart", "고대 유적 5: 유적의 심장")
def old_ruin_heart():
    """Round ground for the fight. Behind it, in the north wall, a root of the World Tree that the violet stone has grown around."""
    c = shell("heart", ("south",))
    c.cyl(0, 0, 15, 0, 0, DARK, thick=1)
    c.cyl(0, 0, 9, 0, 0, CUT, thick=1)
    c.cyl(0, 0, 3, 0, 0, DARK, thick=1)
    lamps(c, [(0, 0)] + [(round(r * math.cos(math.pi * (k + h) / n)), round(r * math.sin(math.pi * (k + h) / n))) for r, n, h in ((9, 4, 0), (14, 6, .5)) for k in range(2 * n)])
    for x in (-14, 14):
        for z in (-14, 14):
            c.box(x - 1, 1, z - 1, x + 1, 15, z + 1, STONE)
            c.box(x - 1, 5, z - 1, x + 1, 5, z + 1, CUT)
    # The hollow in the north wall, and what is in it.
    c.box(-5, 1, -17, 5, 12, -16, "air")
    c.box(-5, 0, -17, 5, 0, -16, "moss_block")
    c.box(-6, 1, -18, 6, 14, -18, STONE)
    for k, (x, r) in enumerate(((-3, 1.1), (0, 1.5), (3, 1.0))):
        c.curve([(x * 2.2, 17, -17), (x * 1.3, 11, -17 + k % 2), (x * .5, 6, -17), (x * 1.8, 1, -17)], r, r * .8, ROOT, steps=14)
    for x, y in ((-2, 3), (2, 5), (0, 7), (-1, 5), (1, 2)):
        c.set(x, y, -16, "amethyst_cluster[facing=south,waterlogged=false]")
        c.set(x, y, -17, "amethyst_block")
    c.scatter(-5, -17, 5, -16, .5, Mix(("moss_carpet", 3), ("fern", 2)), 9, ("moss_block",))
    for s in (-1, 1):
        vein(c, [(s * 5, 1, -16), (s * 11, 4, -17), (s * 16, 7, -13), (s * 17, 11, -6), (s * 13, 16, 0)], 1.8)
        vein(c, [(s * 16, 1, 12), (s * 17, 4, 8), (s * 16, 9, 5)], 1.3)
    # Roots under the ceiling, from there all over the room.
    for k in range(7):
        a = math.pi * (k + .5) / 7
        c.curve([(0, 16, -16), (12 * math.cos(a), 15, -16 + 14 * math.sin(a)), (15 * math.cos(a), 16, -15 + 27 * math.sin(a))], 1.1, .5, ROOT, steps=14)
    hanging(c, "heart", .05, 15)
    return c
