"""The outer city of the capital (decision 0086): the old city wall now rings the inner city, and around it lie the palace
to the north, the abbey to the east, the lower town with its markets to the south, and the soldiers and craftsmen to the
west. It is drawn as one and then cut along its diagonals into four structures, because the game cuts off what lies more than
128 blocks from where a structure begins."""
from __future__ import annotations

import functools
import math

import numpy as np

from furnish import furnish
from kit import EMPTY, HANG, Canvas, Mix, full, house, noise, round_tower, slab, stair
from outside import Outside
from parts import STONE, fountain, lots, ring, ring_wall, stall, statue
from places import PAVED, POSTERN, town_house
from registry import place
from towns import PEOPLE
from yard import *

INNER = 91  # what the capital's own structure covers
WALL = 176  # the middle of the outer wall
RING, OUTER = 98, 147  # the two streets that go round
OFF, REACH = 124, 127  # the middle of a quarter from the middle of the city, and from there to its furthest side
TIP = ["gold_block", "lightning_rod[facing=up]"]
HARD = ("stone_bricks", "cobblestone", "andesite", "gravel", "polished_andesite", "polished_diorite", "mossy_cobblestone", "smooth_stone")
FINE = Mix(("quartz_bricks", 5), ("smooth_quartz", 1), seed=231)
ALLEY = Mix(("cobblestone", 4), ("stone_bricks", 2), ("andesite", 2), ("gravel", 1), ("mossy_cobblestone", 1), seed=232)


REPORT: list = []  # the rooms and what they are used for, for views.py and checks


# --- buildings with many rooms

def wing(rx, rz, floors, h=5, *, wall=STONE, trim="polished_andesite", floor="dark_oak_planks", roof="deepslate_tile", cell=8, pane="glass_pane",
         door="dark_oak", ends=(), front=(0,), theme="imperial_capital", flip=False):
    """A long building: a passage from end to end on every floor, rooms on both sides of it, and a stairwell in the north-east,
    or with `flip` in the north-west.
    `front` are the x at which doors lead out to the south, `ends` the sides ("east", "west") at which the passage goes on into
    another building."""
    c = Canvas(rx + 2, h * floors + rz * 2 + 6, rz + 2, 3)
    c.box(-rx, -2, -rz, rx, 0, rz, "stone_bricks")
    m = -1 if flip else 1
    well = (rx - 7, rx - 1)  # the stairwell's x, seen from the middle toward its end of the building

    def box(x0, y0, z0, x1, y1, z1, block):
        c.box(min(m * x0, m * x1), y0, min(z0, z1), max(m * x0, m * x1), y1, max(z0, z1), block)

    for f in range(floors):
        y = f * h
        c.box(-rx + 1, y, -rz + 1, rx - 1, y, rz - 1, floor if f else "polished_andesite")
        c.walls(-rx, y + 1, -rz, rx, y + h, rz, wall)
        c.walls(-rx, y + h, -rz, rx, y + h, rz, trim)
        c.box(-rx + 1, y + 1, -rz + 1, rx - 1, y + h - 1, rz - 1, "air")
        for s in (-1, 1):
            c.box(-rx + 1, y + 1, 2 * s, rx - 1, y + h - 1, 2 * s, wall)
            at = -rx
            while at < rx:
                to = at + cell
                if rx - to < cell // 2 + 1:
                    to = rx
                if s < 0 and at < well[0] - 1 < to:  # the last room before the stairwell ends at it
                    to = well[0] - 1
                stairs = s < 0 and at >= well[0] - 1
                if to < rx:
                    box(to, y + 1, 3 * s, to, y + h - 1, (rz - 1) * s, wall)
                mid = (at + to) // 2
                if stairs:
                    box(well[0], y + 1, -2, well[1], y + 3, -2, "air")
                    to = rx
                elif to - at >= 4:
                    box(mid, y + 1, 2 * s, mid, y + 2, 2 * s, "air")
                    for x in (mid - 2, mid + 2) if to - at >= 7 else (mid,):
                        box(x, y + 2, rz * s, x, y + 3, rz * s, pane)
                at = to
        for x in range(-rx + 3, rx - 1, 5):
            c.set(x, y + h - 1, 0, HANG)
        for s in (-1, 1):
            c.box(rx * s, y + 2, 0, rx * s, y + 3, 0, pane)
        c.box(-rx + 1, y + h, -rz + 1, rx - 1, y + h, rz - 1, floor)
    # stairs: each flight goes up toward the north wall, in turns on the left and on the right
    for f in range(floors - 1):
        y = f * h
        x = well[0] if f % 2 == 0 else well[1] - 1
        for k in range(h):
            z = -3 - k
            box(x, y + 1, z, x + 1, y + k, z, "stone_bricks")
            box(x, y + 1 + k, z, x + 1, y + 1 + k, z, stair("stone_brick", "north"))
            box(x, y + 2 + k, z, x + 1, y + h + 2, z, "air")
    top = h * floors
    c.gable(-rx, -rz, rx, rz, top + 1, roof, 1, "x", wall, False)
    for x in front:
        # The room at the door is part of the passage.
        c.box(x - 1, 1, 2, x + 1, h - 1, rz - 1, "air")
        for s in (-2, 2):
            c.box(x + s, 1, 3, x + s, h - 1, rz - 1, wall)
        c.door(x, 1, rz, "north", door)
        c.box(x - 1, 0, rz + 1, x + 1, 0, rz + 1, "polished_andesite")
    for side in ends:
        s = 1 if side == "east" else -1
        c.box(rx * s, 1, -1, rx * s, 3, 1, "air")
    furnish(theme, c)
    return c


def great_hall(rx, rz, h, wall, *, roof="deepslate_tile", glass=("light_blue", "blue"), floor=Mix(("polished_andesite", 1), ("polished_diorite", 1), seed=233)):
    """One room as high as the building, with a row of pillars on each side and tall windows. Open to the south."""
    c = Canvas(rx + 3, h + 2 * rx + 8, rz + 3, 3)
    c.box(-rx - 1, -2, -rz - 1, rx + 1, 0, rz + 1, "stone_bricks")
    c.box(-rx, 1, -rz, rx, h, rz, wall)
    c.box(-rx + 2, 1, -rz + 2, rx - 2, h, rz - 2, "air")
    c.box(-rx + 2, 0, -rz + 2, rx - 2, 0, rz - 2, floor)
    c.box(-rx + 2, h, -rz + 2, rx - 2, h, rz - 2, "dark_oak_planks")
    for k, z in enumerate(range(-rz + 5, rz - 4, 5)):
        for s in (-1, 1):
            c.box(rx * s, 4, z, (rx - 1) * s, h - 4, z + 1, glass[k % len(glass)] + "_stained_glass")
            c.box((rx + 1) * s, 1, z + 3, (rx + 1) * s, h - 3, z + 3, "stone_bricks")  # buttresses
            c.set((rx + 1) * s, h - 2, z + 3, stair("stone_brick", "west" if s > 0 else "east"))
            c.box((rx - 6) * s, 1, z + 3, (rx - 6) * s, h - 1, z + 3, "quartz_pillar[axis=y]")
            c.set((rx - 6) * s, 1, z + 3, "chiseled_quartz_block")
            c.set((rx - 6) * s, h - 1, z + 3, "chiseled_quartz_block")
            for dx in (-1, 1):  # lamps on brackets, low enough to light the floor
                c.set((rx - 6) * s + dx, 6, z + 3, slab("dark_oak", "top"))
                c.set((rx - 6) * s + dx, 5, z + 3, HANG)
    c.box(-2, 1, rz - 1, 2, 7, rz, "air")
    c.ellipsoid(0, h - 5, rz, 3, 3, 1.4, glass[0] + "_stained_glass", only=None)
    c.gable(-rx, -rz, rx, rz, h + 1, roof, 1, "z", wall, True)
    return c


def throne_hall():
    c = great_hall(18, 22, 20, FINE)
    c.box(-1, 0, -14, 1, 0, 22, "red_wool")
    for k, (w, z) in enumerate(((8, -14), (6, -16))):
        c.box(-w, 1 + k, -20, w, 1 + k, z, "polished_diorite")
        c.box(-w, 1 + k, z + 1, w, 1 + k, z + 1, stair("quartz", "north"))
    c.box(-1, 2, -18, 1, 6, -19, "gold_block")
    c.box(-1, 7, -19, 1, 7, -19, stair("quartz", "north"))
    c.box(0, 3, -18, 0, 5, -18, "air")
    c.set(0, 3, -18, stair("quartz", "north"))
    for s in (-1, 1):
        c.set(3 * s, 3, -18, "gold_block")
        c.set(3 * s, 4, -18, "lantern[hanging=false]")
        for z in (-12, -7, -2, 3, 8, 13):
            c.banner(16 * s, 9, z - 1, "east" if s < 0 else "west", "blue" if z % 2 else "red")
        for x, y in ((5, 12), (9, 11)):
            c.banner(x * s, y, -20, "south", "yellow" if x == 5 else "blue")
    for z in (-8, 2, 12):
        for x in (-6, 0, 6):
            c.hang(x, 19, z, 10)
    c.chest(-5, 3, -19, "south", "imperial")
    c.chest(5, 3, -19, "south", "imperial")
    # the ways into the side wings
    for s in (-1, 1):
        c.box(16 * s, 1, -1, 19 * s, 4, 1, "air")
    c.furnished = True
    return c


def palace(c: Canvas):
    z = -140
    c.pad(-62, z - 30, 62, z + 38, Mix(("stone_bricks", 3), ("polished_andesite", 3), ("andesite", 1), seed=234), clear=0)
    c.stamp(throne_hall(), 0, 0, z)
    for s in (-1, 1):
        # the household's rooms on one side, the offices of the realm on the other
        c.stamp(wing(20, 10, 3, 6, wall=FINE, front=(0,), ends=("west" if s > 0 else "east",), pane="light_blue_stained_glass_pane", flip=s > 0), 39 * s, 0, z)
        c.box(19 * s, 0, z - 1, 20 * s, 0, z + 1, "polished_andesite")
        for zz in (z - 10, z + 10):
            c.stamp(round_tower(5, 27, walk=True, wall=STONE, roof="deepslate_tile", roof_h=16, bell=.25, tip=TIP), 60 * s, 0, zz, 0 if zz < z else 2)
        for zz, r, h in ((z + 22, 5, 34),):
            c.stamp(round_tower(r, h, walk=True, wall=FINE, roof="deepslate_tile", roof_h=17, bell=.25, tip=TIP), 19 * s, 0, zz, 0 if zz > z else 2)
        c.banner(5 * s, 9, z + 23, "south", "red")
    # the tall tower behind the hall, seen from all over the land
    c.stamp(round_tower(8, 52, walk=True, wall=STONE, roof="deepslate_tile", roof_h=24, bell=.3, tip=["gold_block", "gold_block", "lightning_rod[facing=up]"]), 38, 0, z - 19, 3)
    # the forecourt behind a low wall, open to the street
    front = z + 37
    for x0, x1 in ((-62, -5), (5, 62)):
        c.box(x0, 1, front, x1, 1, front, "stone_bricks", only="empty")
        c.box(x0, 2, front, x1, 3, front, "iron_bars", only="empty")
        for x in range(x0, x1 + 1, 6):
            c.box(x, 1, front, x, 4, front, "polished_andesite")
            c.set(x, 5, front, "lantern[hanging=false]")
    for s in (-1, 1):
        c.box(6 * s - 1, 1, front - 1, 6 * s + 1, 8, front + 1, STONE)
        c.walls(6 * s - 2, 9, front - 2, 6 * s + 2, 9, front + 2, slab("polished_andesite", "top"))
        c.box(6 * s - 1, 9, front - 1, 6 * s + 1, 9, front + 1, "polished_andesite")
        c.set(6 * s, 10, front, "lantern[hanging=false]")
        c.banner(6 * s, 6, front + 2, "south", "blue")
        # lawns with a fountain, clipped trees and flowers
        a, b = sorted((s * 12, s * 58))
        c.box(a, 0, z + 14, b, 0, front - 3, "grass_block")
        c.box(a + (4 if s > 0 else 0), 0, z + 23, b, 0, z + 25, PAVED)
        c.cyl(36 * s, z + 24, 9, 0, 0, PAVED)
        c.stamp(fountain(5, "polished_andesite", "quartz_pillar[axis=y]"), 36 * s, 0, z + 24)
        for x in (16, 24, 48, 56):
            c.stamp(topiary("oak", "cone" if x % 16 else "ball"), x * s, 0, z + 31)
            c.stamp(bed(5, 3, ("red_tulip", "blue_orchid", "white_tulip"), "stone_brick", "rose_bush"), x * s, 0, z + 17)
        c.stamp(statue("smooth_quartz", "gold_block"), 9 * s, 0, z + 29, 1 if s < 0 else 3)
    c.box(-3, 0, z + 22, 3, 0, front + 3, PAVED)
    c.box(-1, 0, z + 22, 1, 0, front, "red_wool")


def abbey(c: Canvas):
    """A great church, and behind it a cloister with cells, a sickroom and a herb garden."""
    x = 122
    c.pad(x - 20, -24, x + 46, 24, Mix(("polished_andesite", 4), ("andesite", 1), ("stone_bricks", 1), seed=235), clear=0)
    n = great_hall(12, 21, 17, "calcite", glass=("magenta", "blue", "yellow", "red"))
    n.box(-4, 1, -19, 4, 1, -16, "quartz_block")
    n.box(-1, 2, -18, 1, 2, -18, "chiseled_quartz_block")
    n.set(0, 3, -18, "candle[candles=4,lit=true]")
    n.box(-1, 0, -15, 1, 0, 21, "white_wool")
    n.ellipsoid(0, 11, -21, 4, 4, 1.4, "yellow_stained_glass")
    for z in range(-10, 14, 3):
        for s in (-1, 1):
            n.box(2 * s, 1, z, 4 * s, 1, z, stair("dark_oak", "south"))
    for z in (-8, 2, 12):
        n.hang(0, 16, z, 6)
    n.chest(3, 2, -18, "south", "holy")
    n.furnished = True
    c.stamp(n, x, 0, 0, 1)
    for z in (-14, 14):
        c.stamp(round_tower(4, 36, walk=True, wall="calcite", roof="deepslate_tile", roof_h=20, bell=.2, tip=TIP), x - 21, 0, z, 1)
    # the cloister
    for s in (-1, 1):
        c.stamp(wing(20, 8, 2, 5, wall="calcite", front=(-4, 8), cell=7, theme="wizard_town" if s < 0 else "imperial_capital"), x + 14, 0, 38 * s, 2 if s > 0 else 0)
    c.pad(x + 24, -26, x + 40, 26, "grass_block", clear=0)
    c.box(x + 31, 0, -26, x + 33, 0, 26, PAVED)
    c.box(x + 24, 0, -1, x + 40, 0, 1, PAVED)
    c.stamp(well_house(), x + 32, 0, 0)
    for k, z in enumerate((-20, -12, 12, 20)):
        for s in (-1, 1):
            c.stamp(bed(5, 5, (("allium", "cornflower"), ("lily_of_the_valley", "oxeye_daisy"), ("azure_bluet", "poppy"))[k % 3], "stone_brick"), x + 32 + 5 * s, 0, z)
    c.stamp(graves(17, 13, "stone_brick_wall", 5), x - 4, 0, 60, 0)


def well_house():
    c = Canvas(3, 8, 3, 1)
    c.cyl(0, 0, 2.2, 0, 1, "stone_bricks")
    c.cyl(0, 0, 1.2, 0, 1, "water")
    for x in (-2, 2):
        for z in (-2, 2):
            c.box(x, 1, z, x, 4, z, "stone_brick_wall")
    c.hip(-2, -2, 2, 2, 5, "deepslate_tile", 1)
    c.set(0, 4, 0, HANG)
    c.box(0, 5, 0, 0, 5, 0, "dark_oak_planks")
    return c


def soldiers(c: Canvas):
    """The barracks round a drill ground, and the street of the smiths."""
    x = -126
    c.pad(x - 16, -66, x + 16, -22, Mix(("gravel", 3), ("coarse_dirt", 2), ("andesite", 1), seed=237), clear=0)
    c.stamp(wing(19, 8, 3, 5, wall=STONE, pane="iron_bars", front=(-6, 6), cell=9, theme="border_fort"), x - 24, 0, -42, 3)
    c.stamp(wing(16, 8, 2, 5, wall=STONE, pane="iron_bars", front=(0,), cell=9, theme="border_fort"), x, 0, -76, 0)
    for z in (-56, -33):
        for s in (-1, 1):
            c.stamp(drill_yard(), x + 2 + 8 * s, 0, z)
    c.stamp(round_tower(4, 16, walk=True, wall=STONE, battlement=True), x - 24, 0, -20, 1)
    # smiths, carpenters and store houses on the other side of the street
    for k, (dx, z, t) in enumerate(((-22, 24, 2), (0, 24, 2), (22, 24, 2), (-22, 52, 2), (0, 54, 2))):
        c.stamp(house(17, 11, 5, wall=("bricks", "stone_bricks", "mud_bricks")[k % 3], post="stripped_dark_oak_log", roof=("brick", "deepslate_tile")[k % 2], floors=2,
                      inside="forge", pane="iron_bars"), x + dx, 0, z, t)
    c.stamp(stable(), x + 24, 0, -40, 1)
    c.stamp(stable(), x + 24, 0, -58, 1)


def lower_town(c: Canvas):
    """The markets on both sides of the main street, an inn beside each, and the traders' houses."""
    colors, goods = ("red", "blue", "yellow", "green", "orange"), ("fruit", "cloth", "pots", "fish", "bread", "flowers")
    for s in (-1, 1):
        x, z = 33 * s, 123
        c.pad(x - 18, z - 16, x + 18, z + 16, Mix(("stone_bricks", 3), ("polished_andesite", 3), ("cobblestone", 1), seed=238), clear=0)
        c.stamp(fountain(4, "polished_andesite", "quartz_pillar[axis=y]") if s < 0 else gazebo(3, "dark_oak"), x, 0, z)
        for k in range(6):
            dx, dz = (-13 + 13 * (k % 3), -11 if k < 3 else 11)
            c.stamp(shop(goods[(k + (3 if s > 0 else 0)) % 6], colors[k % 5], "dark_oak"), x + dx, 0, z + dz, 0 if k < 3 else 2)
        for dx in (-12, 12):
            c.stamp(parasol(colors[(dx + 12) // 12 + (s > 0)]), x + dx, 0, z)
        # the inns look onto the markets
        c.stamp(wing(14, 8, 3, 5, wall="white_terracotta" if s < 0 else "yellow_terracotta", trim="stripped_dark_oak_log[axis=x]", roof="brick", cell=8, front=(0,)), 66 * s, 0, 117, 1 if s > 0 else 3)
    for s in (-1, 1):
        c.stamp(statue("stone_bricks", "gold_block"), 9 * s, 0, 158, 1 if s < 0 else 3)


def burgher(n):
    """A larger house, for those who have done well."""
    wall, post, roof = (("white_terracotta", "dark_oak_log", "brick"), ("bricks", "stripped_dark_oak_log", "deepslate_tile"), ("stone_bricks", "spruce_log", "dark_oak"),
                        ("yellow_terracotta", "dark_oak_log", "spruce"))[n % 4]
    return house(13, 11, 4, wall=wall, post=post, roof=roof, floors=3 if n % 3 else 2, axis="xz"[n % 2], steep=n % 2 == 0, bed=("red", "blue", "green")[n % 3])


def walls_and_gates(c: Canvas):
    ring_wall(c, WALL, 15, STONE, 5, "polished_andesite", ("south", "east", "west"), 4, 9, "stone_bricks")
    for k in range(24):  # none on a diagonal, where the city is cut
        a = math.tau / 24 * (k + .5)
        x, z = round(math.cos(a) * (WALL - 2)), round(math.sin(a) * (WALL - 2))
        c.stamp(round_tower(6, 23, walk=True, wall=STONE, roof="deepslate_tile", roof_h=14, bell=.2, tip=["red_wool", "red_wool"], flare=0), x, 0, z,
                (2 if z > 0 else 0) if abs(z) > abs(x) else (1 if x > 0 else 3))
    for dx, dz in ((0, 1), (1, 0), (-1, 0)):
        for s in (-10, 10):
            x, z = dx * (WALL - 2) + s * abs(dz), dz * (WALL - 2) + s * abs(dx)
            c.box(x - 5, -2, z - 5, x + 5, 25, z + 5, STONE)
            c.box(x - 3, 1, z - 3, x + 3, 24, z + 3, "air")
            for y in (0, 8, 16):
                c.box(x - 3, y, z - 3, x + 3, y, z + 3, "spruce_planks")
            # in from the city, and up by the ladder to the wall and the roof
            c.box(x - 6 * dx, 1, z - 6 * dz, x - 4 * dx, 2, z - 4 * dz, "air")
            up = (x + 3 * dx, z + 3 * dz)
            side = {(0, 1): "north", (1, 0): "west", (-1, 0): "east"}[(dx, dz)]
            c.walls(x - 6, 26, z - 6, x + 6, 26, z + 6, "polished_andesite")
            c.box(x - 5, 26, z - 5, x + 5, 26, z + 5, "stone_bricks")
            c.merlons(x - 6, z - 6, x + 6, z + 6, 27, "stone_bricks")
            c.box(up[0], 1, up[1], up[0], 26, up[1], f"ladder[facing={side}]")
            for f, (ddx, ddz) in (("north", (0, -1)), ("east", (1, 0)), ("south", (0, 1)), ("west", (-1, 0))):
                c.banner(x + ddx * 6, 20, z + ddz * 6, f, "red")
                c.box(x + ddx * 5, 11, z + ddz * 5, x + ddx * 5, 13, z + ddz * 5, "iron_bars")
        a, b = 4 * abs(dz) + 3 * abs(dx), 4 * abs(dx) + 3 * abs(dz)
        x, z = dx * (WALL - 2), dz * (WALL - 2)
        c.box(x - a, 10, z - b, x + a, 18, z + b, STONE)
        c.merlons(x - a, z - b, x + a, z + b, 19, "stone_bricks")
        c.box(x - 4 * abs(dz), 8, z - 4 * abs(dx), x + 4 * abs(dz), 9, z + 4 * abs(dx), "iron_bars")
        for f, (ddx, ddz) in (("in", (-dx, -dz)), ("out", (dx, dz))):
            side = {(0, 1): "south", (0, -1): "north", (1, 0): "east", (-1, 0): "west"}[(ddx, ddz)]
            c.banner(x + ddx * 4, 15, z + ddz * 4, side, "blue")


# --- the whole

def draw() -> Canvas:
    c = Canvas(188, 84, down=5)
    c.ground(186, "grass_block", clear=4, depth=3)
    for r, w in ((RING, 4), (OUTER, 3)):
        c.cyl(0, 0, r + w, 0, 0, PAVED, thick=w * 2)
    for k in range(12):
        a, main = math.tau / 12 * k, k in (0, 3, 6)  # the streets to the gates in the east, the south and the west, and lanes between
        if k != 9:  # there is the palace
            start = 88 if main else RING
            c.path([(math.cos(a) * start, math.sin(a) * start), (math.cos(a) * (187 if main else OUTER), math.sin(a) * (187 if main else OUTER))], 8 if main else 4, PAVED)
    c.path([(math.cos(POSTERN) * r, math.sin(POSTERN) * r) for r in (88, RING)], 4, PAVED)
    walls_and_gates(c)
    palace(c)
    abbey(c)
    soldiers(c)
    lower_town(c)
    makers = [lambda n: town_house(n), lambda n: town_house(n + 3), lambda n: burgher(n)]
    for r, n in ((110, 60), (134, 72), (122, 60), (160, 84), (158, 90)):
        lots(c, makers, ring(r, n, r * .013), margin=1, seed=r)
    dress(c)
    return c


def dress(c: Canvas):
    o = Outside(c, HARD + ("red_wool",), PEOPLE["imperial_capital_outer"], reach=WALL - 5)
    anywhere = np.ones_like(o.taken)
    o.taken |= np.hypot(o.X, o.Z) <= INNER + 1  # that is the inner city's
    lost = [p for p in o.ways(ALLEY) if math.hypot(*p) > INNER]
    if lost:
        raise SystemExit(f"outer city: no way to the doors at {lost}")
    # trees and lamps along the streets
    kinds = ("cherry", "oak", "azalea")
    for k in range(12):
        a, main = math.tau / 12 * k, k in (0, 3, 6)
        if k == 9:
            continue
        side = 6 if main else 4
        for n, r in enumerate(range(106, 170 if main else OUTER - 4, 8)):
            for s in (-side, side):
                x, z = round(math.cos(a) * r - math.sin(a) * s), round(math.sin(a) * r + math.cos(a) * s)
                if main and n % 2:
                    o.put(tub("stone_brick", kinds[(k + n) % 3]), x, z, ground=anywhere, must=False)
                elif o.empty(x, 1, z) and o.empty(x, 2, z) and not o.taken[o.at(x, z)]:
                    c.lamp(x, 1, z, "stone_brick_wall", 3)
                    o.taken[o.at(x, z)] = True
    for r, n in ((RING - 5, 36), (RING + 5, 40), (OUTER + 4, 56)):
        for k, (x, z) in enumerate(ring(r, n, .04)):
            x, z = round(x), round(z)
            if k % 3 == 0:
                o.put(post(("blue", "red")[k % 2]), x, z, 2 if z > 0 else 0, ground=anywhere, must=False)
            elif o.empty(x, 1, z) and o.empty(x, 2, z) and o.empty(x, 3, z) and not o.taken[o.at(x, z)]:
                c.lamp(x, 1, z, "stone_brick_wall", 3)
                o.taken[o.at(x, z)] = True
    o.porches(("dark_oak", "spruce"), ("blue", "red", "yellow"))
    o.shutters(("dark_oak", "spruce", "oak", "birch"), .6, bare=("stone", "quartz", "calcite", "diorite"))
    green = o.floor(("grass_block",)) & (np.abs(o.X) <= 60) & (o.Z >= -126) & (o.Z <= -104)  # the lawns before the palace
    o.taken |= green
    o.pave(ALLEY)
    i, k = np.nonzero(green & ~o.floor(("grass_block",)))
    c.put(i - c.rx, 0, k - c.rz, "grass_block")
    o.skirts("dark_oak", .5, HARD)
    crops = (("carrots[age=7]", "beetroots[age=3]"), ("wheat[age=7]", "potatoes[age=7]"), ("wheat[age=6]", "carrots[age=5]"))
    o.fill([lambda: patch(9, 7, crops[0], "dark_oak"), lambda: fruit_tree("cherry", 6, 1), lambda: pergola("dark_oak"), coop, lambda: fruit_tree("oak", 6, 2), lambda: pond(3),
            lambda: patch(7, 7, crops[1], "dark_oak", False), lambda: washing(("white", "red", "white")), hives, lambda: woodshed("dark_oak"), lambda: gazebo(2, "dark_oak"), dovecote,
            lambda: patch(9, 5, crops[2], "dark_oak"), haystacks, lambda: fruit_tree("birch", 6, 4), swing, lambda: round_bed(2, rim="stone_brick")], 150, seed=16)
    o.fill([lambda: fruit_tree("oak", 5, 6), topiary, lambda: bed(5, 3, ("red_tulip", "white_tulip"), "stone_brick"), lambda: bench("dark_oak"), lambda: fruit_tree("cherry", 5, 5), crates,
            lambda: bed(3, 3, ("cornflower", "allium"), "stone_brick"), lambda: topiary("oak", "cone"), lambda: washing(("pink", "white", "yellow")), bust], 170, seed=17)
    paved = o.floor(HARD) & ~o.street & (o.away(o.street) > 1)
    o.fill([crates, lambda: wagon("light_gray", "dark_oak"), basin, lambda: tub("stone_brick", "azalea"), lambda: hay_cart(wood="dark_oak"), lambda: bench("dark_oak"), lambda: workbench("dark_oak")],
           90, seed=18, ground=paved)
    o.edging(.4, seed=12)
    c.scatter(-186, -186, 186, 186, .08, Mix(("short_grass", 6), ("poppy", 1), ("oxeye_daisy", 1), ("cornflower", 1)), 19)


@functools.cache
def whole() -> Canvas:
    c = draw()
    furnish("imperial_capital", c, REPORT)
    # The inner city is the capital's own structure, and outside the wall the land is as it was but for a strip and the streets.
    X, Z = np.meshgrid(np.arange(-c.rx, c.rx + 1), np.arange(-c.rz, c.rz + 1), indexing="ij")
    R = np.hypot(X, Z)
    c.a[np.broadcast_to(((R <= INNER) | (R > 184) & (np.minimum(abs(X), abs(Z)) > 8) | (R > 187) | (np.minimum(abs(X), abs(Z)) > REACH - 1))[:, None, :], c.a.shape)] = EMPTY
    return c


def quarter(dx, dz) -> Canvas:
    """The quarter toward (dx, dz), drawn around its own middle."""
    c = whole()
    q = Canvas(REACH, c.up, REACH, down=c.down)
    X, Z = np.meshgrid(np.arange(-c.rx, c.rx + 1), np.arange(-c.rz, c.rz + 1), indexing="ij")
    # Each diagonal belongs to one of the two quarters beside it.
    ahead, across = X * dx + Z * dz, X * -dz + Z * dx
    mine = (ahead > 0) & (across > -ahead) & (across <= ahead)
    there = (c.a != EMPTY).any(axis=1) & mine
    i, k = np.nonzero(there)
    x, z = X[i, k] - dx * OFF, Z[i, k] - dz * OFF
    if max(abs(x).max(), abs(z).max()) > REACH:
        raise SystemExit(f"the quarter toward {(dx, dz)} is wider than {REACH} blocks")
    q.a[x + REACH, :, z + REACH] = c.a[i, :, k]
    for (px, y, pz), nbt in c.data.items():
        if mine[px + c.rx, pz + c.rz] and math.hypot(px, pz) > INNER:
            q.data[(px - dx * OFF, y, pz - dz * OFF)] = nbt
    q.furnished = True
    return q


for _name, _title, _way in (("north", "왕궁", (0, -1)), ("east", "수도원", (1, 0)), ("south", "아랫마을", (0, 1)), ("west", "병영과 대장간 거리", (-1, 0))):
    place(f"capital_{_name}", _title, "plains_town", "cobblestone", offset=(_way[0] * OFF, _way[1] * OFF))(functools.partial(quarter, *_way))
