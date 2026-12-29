"""The mage tower at the far end of the forest, and the old resting place halfway there (decision 0088)."""
from __future__ import annotations

import math

import numpy as np

from furnish import BARE, THEMES, WIZARD
from kit import *
from parts import FIRE, OLD_STONE, crystal, ring
from places import wizard_house
from registry import place

THEMES["mage_tower"] = WIZARD
BARE.add("forest_rest")

# The tower: how wide it is inside, how high a storey is, how many there are below the great chamber, and the stair along
# its wall: one turn in two storeys, half a block to each step, so that nobody has to jump.
ROOM, STOREY, STOREYS = 7.6, 9, 6
STAIR = 5.5
TOP = STOREY * STOREYS
WALL = Mix(("deepslate_bricks", 7), ("polished_deepslate", 2), ("deepslate_tiles", 2), ("cracked_deepslate_bricks", 1), seed=201)
FOOT = Mix(("cobbled_deepslate", 4), ("deepslate_bricks", 3), ("polished_deepslate", 1), ("mossy_cobblestone", 1), seed=202)
PALE, ROOF, GLASS = "polished_diorite", "blue_concrete", "light_blue_stained_glass"
FLOOR = Mix(("dark_oak_planks", 5), ("spruce_planks", 1), seed=203)
PAVING = Mix(("polished_andesite", 3), ("stone_bricks", 3), ("andesite", 2), ("moss_block", 1), seed=204)
SOUTH, NORTH = math.pi / 2, 3 * math.pi / 2


def turn(X, Z):
    """The angle of a column, 0 at east and growing over south, in [0, 2 pi)."""
    return np.mod(np.arctan2(Z, X), 2 * math.pi)


def stairs(c: Canvas):
    """Up along the wall, and a hole in each floor where it comes through."""
    for x in range(-8, 9):
        for z in range(-8, 9):
            r = math.hypot(x, z)
            if not STAIR <= r <= ROOM + .4:
                continue
            for k in range(STOREYS // 2):
                # In half blocks above the lowest floor.
                high = int((float(turn(x, z)) / (2 * math.pi) + k) * 4 * STOREY) + 1
                y = (high + 1) // 2
                c.box(x, y + 1, z, x, y + 3, z, "air")
                c.set(x, y, z, slab("polished_andesite") if high % 2 else "polished_andesite")
                if high % 2 and (y - 1) % STOREY:
                    c.set(x, y - 1, z, slab("polished_andesite", "top"))
    # Something to hold on to where the floor is open.
    for n in range(1, STOREYS + 1):
        end = 0 if n % 2 == 0 else math.pi
        for k in range(26):
            a = end - .16 - k * .05
            if k * .05 > 1.02:
                break
            x, z = round(math.cos(a) * 5), round(math.sin(a) * 5)
            if math.hypot(x, z) < STAIR:
                c.set(x, n * STOREY + 1, z, "dark_oak_fence")


def windows(c: Canvas, r, y, high, angles, wide=1.0):
    """Tall ones that shine at night: a light under the glass of each."""
    for a in angles:
        c.shape(-r - 2, y - 1, -r - 2, r + 2, y - 1, r + 2,
                lambda X, Y, Z, a=a: (np.abs(-X * math.sin(a) + Z * math.cos(a)) <= wide) & (X * math.cos(a) + Z * math.sin(a) > 0) & (np.hypot(X, Z) > ROOM + .3),
                "sea_lantern", only=WALLS)
        c.shape(-r - 2, y, -r - 2, r + 2, y + high - 1, r + 2,
                lambda X, Y, Z, a=a: (np.abs(-X * math.sin(a) + Z * math.cos(a)) <= wide - .45 * (Y >= y + high - 1)) & (X * math.cos(a) + Z * math.sin(a) > 0) & (np.hypot(X, Z) > ROOM + .3),
                GLASS, only=WALLS)


WALLS = ["deepslate_bricks", "polished_deepslate", "deepslate_tiles", "cracked_deepslate_bricks", "cobbled_deepslate", "mossy_cobblestone", PALE]


def bay(c: Canvas, a, y, r, high):
    """A round room hung on the tower's side, with the way into it."""
    d = 9.4 + r - 1
    cx, cz = round(math.cos(a) * d), round(math.sin(a) * d)
    for k in range(6):  # what carries it
        s = 1 - k / 6
        c.cyl(cx * (.62 + .38 * s), cz * (.62 + .38 * s), r * s + .6, y - 1 - k, y - 1 - k, WALL if k else PALE)
    c.cyl(cx, cz, r + .4, y, y + high, WALL, thick=1.2)
    c.cyl(cx, cz, r - .8, y, y, FLOOR)
    c.cyl(cx, cz, r - .8, y + 1, y + high, "air")
    c.cyl(cx, cz, r + 1, y + high + 1, y + high + 1, PALE)
    c.spire(cx, cz, r + 1.4, y + high + 2, round(r * 2.6), ROOF, ["gold_block", "end_rod[facing=up]"], .8)
    for b in (a, a + 1.25, a - 1.25):
        x, z = cx + round(math.cos(b) * r), cz + round(math.sin(b) * r)
        c.set(x, y + 1, z, "sea_lantern")
        c.box(x, y + 2, z, x, y + high - 2, z, GLASS)
    dx, dz = round(math.cos(a)), round(math.sin(a))
    for s in range(7, 7 + 5):
        c.box(dx * s - abs(dz), y + 1, dz * s - abs(dx), dx * s + abs(dz), y + 3, dz * s + abs(dx), "air")
        c.box(dx * s - abs(dz), y, dz * s - abs(dx), dx * s + abs(dz), y, dz * s + abs(dx), FLOOR)
    c.hang(cx, y + high, cz, 1, SOUL_HANG)
    return cx, cz


def shelves(c: Canvas, y, start, end, high=4, gaps=()):
    """Books along the wall, from one angle to another."""
    for x in range(-8, 9):
        for z in range(-8, 9):
            r, a = math.hypot(x, z), float(turn(x, z))
            if 6.7 <= r <= ROOM + .4 and start <= a <= end and not any(abs(a - g) < .28 for g in gaps) and c.get(x, y + 1, z) in (None, "air"):
                c.box(x, y + 1, z, x, y + high, z, Mix(("bookshelf", 6), ("chiseled_bookshelf[facing=north,slot_0_occupied=true,slot_1_occupied=true,slot_2_occupied=false,slot_3_occupied=true,slot_4_occupied=false,slot_5_occupied=true]", 1), seed=205))


def greenhouse():
    g = Canvas(9, 14, 11, 2)
    g.box(-6, -1, -9, 6, 0, 9, "polished_deepslate")
    g.box(-5, 0, -8, 5, 0, 8, "podzol")
    g.box(-1, 0, -8, 1, 0, 9, "polished_andesite")
    g.walls(-6, 1, -9, 6, 4, 9, GLASS)
    for x in (-6, 6):
        for z in (-9, -3, 3, 9):
            g.box(x, 1, z, x, 4, z, log("stripped_dark_oak_log"))
    g.box(-5, 1, -8, 5, 4, 8, "air")
    g.gable(-6, -9, 6, 9, 5, "waxed_oxidized_cut_copper", 0, "z", GLASS)
    for z in range(-7, 8, 2):
        for x in (-4, -3, 3, 4):
            g.set(x, 1, z, ("flowering_azalea", "fern", "azalea", "blue_orchid", "allium", "lily_of_the_valley", "brown_mushroom")[(x * 3 + z) % 7])
    g.box(0, 1, 9, 0, 2, 9, "air")
    g.door(0, 1, 9, "south", "dark_oak")
    g.hang(0, 7, 0, 1, SOUL_HANG)
    return g


@place("mage_tower", "마탑", "mage_tower", "stone", region="forest")
def mage_tower():
    c = Canvas(43, 104, down=6)
    c.ground(41, Mix(("grass_block", 8), ("moss_block", 2), ("podzol", .5), seed=206), clear=5, rough=1, depth=3)
    # A circle that holds the wood off, and the way in from the north.
    c.path([(0, -41), (0, -9)], 5, PAVING)
    c.cyl(0, 0, 15, 0, 0, PAVING)
    c.cyl(0, 0, 13.6, 0, 0, "polished_deepslate", thick=1)
    star = ring(13, 8, math.pi / 8)
    for k in range(8):
        c.path([star[k], star[(k + 3) % 8]], 1.1, PALE)
    c.cyl(0, 0, 28, 0, 0, PAVING, thick=2.4)
    for k, (x, z) in enumerate(ring(31.5, 12, math.pi / 12)):  # stones with a light in each
        x, z, h = round(x), round(z), (7, 5, 8)[k % 3]
        c.box(x - 1, 0, z - 1, x + 1, 1, z + 1, "polished_deepslate")
        c.box(x, 1, z, x, h, z, "chiseled_deepslate")
        c.box(x, 2, z, x, 2, z, "sea_lantern")
        c.set(x, h + 1, z, "light_blue_stained_glass")
        c.set(x, h + 2, z, "end_rod[facing=up]")
    for s in (-1, 1):  # the gate: two horns of stone that do not quite meet
        c.curve([(s * 5, 0, -37), (s * 6.5, 6, -37), (s * 5, 11, -37), (s * 2, 13.5, -37)], 1.7, .7, Mix(("polished_deepslate", 3), ("deepslate_bricks", 2), seed=207))
        c.box(s * 5, 0, -37, s * 5, 0, -37, "polished_deepslate")
        for z in (-31, -24, -18):
            c.lamp(s * 4, 1, z, "polished_deepslate_wall", 2, "soul_lantern[hanging=false]")
    c.ellipsoid(0, 13, -37, 1, 1.8, 1, "sea_lantern")
    # The body of the tower: wide at its foot, eight ribs, a pale band at every floor.
    for y in range(-3, TOP + 1):
        r = 9.4 + max(0, 5 - y) * .45 + max(0, y - TOP + 5) * .5
        c.cyl(0, 0, r, y, y, FOOT if y < 7 else WALL)
        if y < TOP - 4:
            for x, z in ring(r + .4, 8, math.pi / 8):
                c.cyl(x, z, 1.1 if y < 24 else .8, y, y, FOOT if y < 7 else "polished_deepslate")
    c.cyl(0, 0, ROOM + .4, 1, TOP, "air")
    for n in range(STOREYS + 1):
        c.cyl(0, 0, ROOM + .4, n * STOREY, n * STOREY, Mix(("polished_andesite", 3), (PALE, 2), seed=208) if n == 0 else FLOOR)
        if 0 < n < STOREYS:
            c.cyl(0, 0, 10.2, n * STOREY, n * STOREY, PALE, thick=1.6)
            for x, z in ring(9.9, 8):  # a light between any two ribs: at night the tower is what one finds the way by
                c.set(round(x), n * STOREY, round(z), "sea_lantern")
    # The great chamber on top of it, wider than the tower.
    c.cyl(0, 0, 13.4, TOP, TOP, WALL)
    c.cyl(0, 0, 12, TOP, TOP, FLOOR)
    c.cyl(0, 0, 14.2, TOP, TOP, PALE, thick=1)
    for x, z in ring(13.8, 12, math.pi / 12):
        c.set(round(x), TOP, round(z), "sea_lantern")
    c.cyl(0, 0, 13, TOP + 1, TOP + 10, WALL, thick=1.6)
    c.cyl(0, 0, 11.4, TOP + 1, TOP + 12, "air")
    for a in ring(1, 12, 0):
        b = math.atan2(a[1], a[0])
        c.shape(-14, TOP + 1, -14, 14, TOP + 1, 14, lambda X, Y, Z, b=b: (np.abs(-X * math.sin(b) + Z * math.cos(b)) <= 1.6) & (X * math.cos(b) + Z * math.sin(b) > 0) & (np.hypot(X, Z) > 11.3), "sea_lantern", only=WALLS)
        c.shape(-14, TOP + 2, -14, 14, TOP + 8, 14, lambda X, Y, Z, b=b: (np.abs(-X * math.sin(b) + Z * math.cos(b)) <= 1.6 - .8 * (Y >= TOP + 8)) & (X * math.cos(b) + Z * math.sin(b) > 0) & (np.hypot(X, Z) > 11.3), GLASS, only=WALLS)
    c.cyl(0, 0, 14.4, TOP + 11, TOP + 11, PALE, thick=2.6)
    c.spire(0, 0, 14.6, TOP + 12, 30, ROOF, ["gold_block", "gold_block"], .85)
    c.cyl(0, 0, 11, TOP + 12, TOP + 12, "dark_oak_planks")
    for x, z in ring(12.4, 4, math.pi / 4):  # four small roofs around the great one
        c.cyl(x, z, 2.6, TOP + 6, TOP + 15, WALL)
        c.cyl(x, z, 3.2, TOP + 16, TOP + 16, PALE)
        c.spire(x, z, 3.6, TOP + 17, 10, ROOF, ["end_rod[facing=up]"], .8)
    c.cyl(0, 0, 11.4, TOP + 1, TOP + 11, "air")
    # In: a tall door to the north.
    c.box(-2, 1, -14, 2, 6, -8, "air")
    c.box(-3, 1, -12, -3, 7, -10, PALE)
    c.box(3, 1, -12, 3, 7, -10, PALE)
    c.box(-3, 7, -12, 3, 7, -10, PALE)
    c.box(-2, 1, -10, 2, 6, -10, WALL)
    c.box(-1, 1, -10, 1, 4, -10, "air")
    c.door(-1, 1, -10, "north", "dark_oak")
    c.door(1, 1, -10, "north", "dark_oak", "right")
    c.box(0, 1, -10, 0, 3, -10, "air")
    c.box(-1, 3, -10, 1, 4, -10, GLASS)
    c.box(0, 3, -10, 0, 3, -10, "air")
    c.set(0, 3, -10, GLASS)
    for n in range(STOREYS):
        free = NORTH if n % 2 == 0 else SOUTH
        # Windows on the side without stairs, small ones that follow the stairs on the other.
        windows(c, 11, n * STOREY + 3, 4, (free - .75, free + .75) if n in (0, 3, 4) else (free - .9, free, free + .9))
        windows(c, 11, n * STOREY + 5, 2, (free + math.pi - .5, free + math.pi + .6), .5)
    bay(c, SOUTH, 3 * STOREY, 4.4, 6)
    bay(c, NORTH, 4 * STOREY, 4, 6)
    stairs(c)
    # 1: the hall, a map of the stars in its floor.
    c.cyl(0, 0, 4.6, 0, 0, "lapis_block", thick=1)
    for x, z in ring(3, 5, -math.pi / 2):
        c.set(round(x), 0, round(z), "sea_lantern")
    # 2: books.
    y = STOREY
    shelves(c, y, .25, math.pi - .25, 5, (SOUTH - .9, SOUTH, SOUTH + .9))
    c.box(-1, y + 1, -1, 1, y + 1, 1, slab("dark_oak", "top"))
    c.set(0, y + 2, 0, "candle[candles=3,lit=true,waterlogged=false]")
    c.set(-2, y + 1, 0, stair("dark_oak", "west"))
    c.set(2, y + 1, 0, stair("dark_oak", "east"))
    c.set(0, y + 1, 4, "lectern[facing=north,has_book=false,powered=false]")
    # 3: where stone is worked into blades: a circle, the table in its middle, books around it.
    y = 2 * STOREY
    c.cyl(0, 0, 4.2, y, y, "polished_deepslate")
    c.cyl(0, 0, 3.4, y, y, "lapis_block", thick=1)
    c.set(0, y, 0, "sea_lantern")
    c.set(0, y + 1, 0, "enchanting_table")
    shelves(c, y, math.pi + .3, 2 * math.pi - .3, 4, (NORTH - .9, NORTH, NORTH + .9))
    for x, z in ring(3.4, 4, math.pi / 4):
        c.set(round(x), y + 1, round(z), "candle[candles=2,lit=true,waterlogged=false]")
    # 4: the sun and what goes around it, hung from the ceiling.
    y = 3 * STOREY
    c.box(0, y + 6, 0, 0, y + 8, 0, "iron_chain[axis=y]")
    c.set(0, y + 5, 0, "ochre_froglight[axis=y]")
    for k, (block, r) in enumerate((("waxed_copper_block", 2), ("lapis_block", 3), ("red_terracotta", 4), ("calcite", 4.6))):
        x, z = round(math.cos(1 + 2.4 * k) * r), round(math.sin(1 + 2.4 * k) * r)
        c.box(x, y + 6 - k % 2, z, x, y + 8, z, "iron_chain[axis=y]")
        c.set(x, y + 5 - k % 2, z, block)
    # 6: where they boil what they do not talk about.
    y = 5 * STOREY
    c.box(-2, y + 1, 0, 2, y + 1, 0, slab("dark_oak", "top"))
    for x, block in ((-2, "brewing_stand[has_bottle_0=true,has_bottle_1=true,has_bottle_2=false]"), (0, "candle[candles=4,lit=true,waterlogged=false]"), (2, "brewing_stand[has_bottle_0=true,has_bottle_1=false,has_bottle_2=true]")):
        c.set(x, y + 2, 0, block)
    for x in (-2, 2):
        c.set(x, y + 1, 3, "water_cauldron[level=3]")
        c.hang(x, y + 8, -3, 2, SOUL_HANG)
    # 5: what they have gathered of the violet stone, behind glass.
    y = 4 * STOREY
    for x, z in ((-3, 1), (3, 1), (0, 3)):
        c.set(x, y + 1, z, "polished_deepslate")
        c.set(x, y + 2, z, "amethyst_cluster[facing=up]")
    c.set(0, y + 1, 0, "chiseled_deepslate")
    c.set(0, y + 2, 0, "amethyst_block")
    c.set(0, y + 3, 0, "amethyst_cluster[facing=up]")
    # The great chamber: the sky to look at, and what it says to write down.
    y = TOP
    c.cyl(0, 0, 8.5, y, y, "polished_deepslate", thick=1)
    for x, z in ring(8.5, 12, 0):
        c.set(round(x), y, round(z), "sea_lantern")
    c.box(-2, y + 1, -3, 2, y + 1, -3, "polished_deepslate")
    c.cyl(0, 0, 1.6, y + 1, y + 1, "polished_deepslate")
    c.cyl(0, 0, .6, y + 2, y + 2, "waxed_copper_block")
    c.line((0, y + 3, 1.5), (0, y + 8, -7), 1.1, .8, "waxed_cut_copper")
    c.box(-2, y + 1, -3, 2, y + 1, -3, "air")
    for x, z in ((-9, 3), (-9, -3), (9, 3), (9, -3)):
        c.box(x, y + 1, z, x, y + 3, z, "bookshelf")
    c.set(-7, y + 1, 5, "cartography_table")
    c.set(7, y + 1, 5, "lectern[facing=west,has_book=false,powered=false]")
    c.chest(0, y + 1, 9, "north", "arcane")
    for x, z in ring(7, 4, math.pi / 4):
        c.hang(round(x), y + 11, round(z), 2, SOUL_HANG)
    for n in range(STOREYS):
        if n != 3:
            c.hang(0, (n + 1) * STOREY - 1, 0, 1, SOUL_HANG)
    # Stones that hang in the air around the top.
    for k, (x, z) in enumerate(ring(22, 5, .35)):
        y = 44 + 7 * (k * 2 % 5)
        c.ellipsoid(x, y, z, 2.4, 2.6, 2.4, Mix(("deepslate", 3), ("cobbled_deepslate", 2), seed=209), ymax=y)
        c.cyl(x, z, 2, y, y, "moss_block")
        c.box(round(x), y + 1, round(z), round(x), y + 3, round(z), "light_blue_stained_glass")
        c.set(round(x), y + 4, round(z), "end_rod[facing=up]")
        c.set(round(x), y, round(z), "sea_lantern")
    # Beside it: where the young ones sleep, the greenhouse, a pond.
    c.stamp(wizard_house(0), -26, 0, 3, 3)
    c.stamp(wizard_house(2), -21, 0, 19, 3)
    c.stamp(greenhouse(), 25, 0, 6, 1)
    c.path([(-13, 3), (-20, 3)], 2, PAVING)
    c.path([(-12, 9), (-16, 17)], 2, PAVING)
    c.path([(13, 6), (16, 6)], 2, PAVING)
    c.cyl(14, 23, 5, 0, 0, "mossy_cobblestone")
    c.cyl(14, 23, 4, -1, 0, "water")
    c.cyl(14, 23, 3.2, -2, -2, "clay")
    c.scatter(-38, -38, 38, 38, .05, Mix(("short_grass", 6), ("fern", 2), ("blue_orchid", 1), ("allium", 1), ("azure_bluet", 1), seed=210), seed=211, on=("grass_block", "moss_block"))
    return c


@place("forest_rest", "세 종족의 쉼터", "forest_rest", "dirt")
def forest_rest():
    """People of three kinds once slept here on the way to the mages. A roof held by three stones, a fire, a spring."""
    c = Canvas(18, 20, down=3)
    c.ground(16, Mix(("grass_block", 7), ("moss_block", 3), ("coarse_dirt", .5), seed=221), clear=4, rough=1, depth=2)
    c.path([(-5, -15), (-5, 15)], 3, Mix(("dirt_path", 5), ("coarse_dirt", 2), ("moss_block", 1), seed=222))
    c.path([(-5, 0), (4, 0)], 3, Mix(("mossy_cobblestone", 3), ("cobblestone", 2), ("moss_block", 2), seed=223))
    c.cyl(6, 0, 7, 0, 0, Mix(("mossy_stone_bricks", 4), ("stone_bricks", 2), ("cracked_stone_bricks", 2), ("moss_block", 2), seed=224))
    c.cyl(6, 0, 5.4, 0, 0, "polished_andesite", thick=1)
    # One stone each: gray of the dwarves, white of the elves, red of the people. A ring still lies on them, broken at one spot.
    for a, block, light in ((0, "polished_deepslate", "ochre_froglight[axis=y]"), (2 * math.pi / 3, "calcite", "verdant_froglight[axis=y]"), (4 * math.pi / 3, "bricks", "pearlescent_froglight[axis=y]")):
        x, z = 6 + math.cos(a) * 6, math.sin(a) * 6
        c.cyl(x, z, 1.5, 0, 1, OLD_STONE)
        c.cyl(x, z, .9, 2, 7, block)
        c.set(round(x), 5, round(z), light)
        c.cyl(x, z, 1.5, 8, 8, OLD_STONE)
    c.shape(-3, 9, -9, 15, 9, 9, lambda X, Y, Z: (np.abs(np.hypot(X - 6, Z) - 6) <= 1.1) & ~((turn(X - 6, Z) > 2.6) & (turn(X - 6, Z) < 3.5)), OLD_STONE)
    c.shape(-3, 10, -9, 15, 10, 9, lambda X, Y, Z: (np.abs(np.hypot(X - 6, Z) - 6.4) <= .7) & ~((turn(X - 6, Z) > 2.2) & (turn(X - 6, Z) < 4.0)) & (noise(X, Y, Z, 5) > -.2), "moss_block")
    c.box(-1, 1, 5, 0, 1, 6, OLD_STONE)
    c.set(6, 0, 0, "netherrack")
    c.set(6, 1, 0, FIRE)
    for x, z, f in ((9, 0, "x"), (4, 3, "z"), (4, -3, "z")):
        c.box(x, 1, z - (f == "x"), x, 1, z + (f == "x"), log("stripped_spruce_log", "z" if f == "x" else "x"))
    # The spring.
    c.cyl(8, 12, 3, 0, 0, "mossy_cobblestone")
    c.cyl(8, 12, 2, -1, 0, "water")
    c.box(8, 1, 15, 8, 2, 15, OLD_STONE)
    for x, z in ((-12, -8), (-13, 6), (14, -9), (-9, 13), (0, 14)):
        c.blob(x, 1, z, 1.7, Mix(("mossy_cobblestone", 2), ("stone", 2), ("andesite", 1), seed=225), seed=x)
    c.scatter(-16, -16, 16, 16, .12, Mix(("short_grass", 5), ("fern", 3), ("blue_orchid", 1), ("lily_of_the_valley", 1), seed=226), seed=227, on=("grass_block", "moss_block"))
    return c
