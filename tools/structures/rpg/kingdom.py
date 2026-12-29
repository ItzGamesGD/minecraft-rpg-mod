"""The outer city of the capital (decision 0086): between the inner wall (capital.py) and the outer one people live, house beside
house along three streets that go round and the lanes across them, with a well square here and there. The barracks stand by the
west gate, and the inns and a small market by the south gate, where the road from the forest comes in.

It is drawn as one and then cut into six structures, because the game cuts off what lies more than 128 blocks from where a
structure begins."""
from __future__ import annotations

import functools
import math

import numpy as np

from capital import EDGE, homes, rows, stores, wing
from furnish import furnish
from kit import EMPTY, Canvas, Mix, house, round_tower
from outside import Outside
from parts import STONE, fountain, ring, ring_wall, statue, well
from places import PAVED
from registry import place
from towns import PEOPLE
from yard import *

WALL = 210  # the middle of the outer wall
RING, MIDDLE, OUTER = 125, 153, 181  # the streets that go round
REACH = 127  # as far as a structure may go from its middle
LANES = 16
SQUARES = (22.5, 67.5, 135, 247.5, 315)  # where a lane crosses the middle street, in degrees
HARD = ("stone_bricks", "cobblestone", "andesite", "gravel", "polished_andesite", "polished_diorite", "mossy_cobblestone", "smooth_stone")
ALLEY = Mix(("cobblestone", 4), ("stone_bricks", 2), ("andesite", 2), ("gravel", 1), ("mossy_cobblestone", 1), seed=232)


REPORT: list = []  # the rooms and what they are used for, for views.py and checks
SHOPS: list = []  # where they stand
HOMES: list = []


def soldiers(c: Canvas):
    """The barracks round a drill ground beside the west gate, and the smith who shoes their horses."""
    x = -160
    c.pad(x - 34, -86, x + 32, -14, ALLEY, clear=0)
    c.pad(x - 16, -66, x + 16, -22, Mix(("gravel", 3), ("coarse_dirt", 2), ("andesite", 1), seed=237), clear=0)
    c.stamp(wing(19, 8, 3, 5, wall=STONE, pane="iron_bars", front=(-6, 6), cell=9, theme="border_fort"), x - 24, 0, -42, 3)
    c.stamp(wing(16, 8, 2, 5, wall=STONE, pane="iron_bars", front=(0,), cell=9, theme="border_fort"), x, 0, -76, 0)
    for z in (-56, -33):
        for s in (-1, 1):
            c.stamp(drill_yard(), x + 2 + 8 * s, 0, z)
    c.stamp(round_tower(4, 16, walk=True, wall=STONE, battlement=True), x - 24, 0, -20, 1)
    c.stamp(house(17, 11, 5, wall="bricks", post="stripped_dark_oak_log", roof="brick", floors=2, inside="forge", pane="iron_bars"), -137, 0, 13, 2)
    c.stamp(stable(), x + 24, 0, -40, 1)
    c.stamp(stable(), x + 24, 0, -58, 1)


def south_gate(c: Canvas):
    """What a traveller sees first: an inn on each side of the street, and a small market where the gardens' goods are sold."""
    for s in (-1, 1):
        c.stamp(wing(14, 8, 3, 5, wall="white_terracotta" if s < 0 else "yellow_terracotta", trim="stripped_dark_oak_log[axis=x]", roof="brick", cell=8, front=(0,)), 15 * s, 0, 172, 1 if s > 0 else 3)
        c.stamp(statue("stone_bricks", "gold_block"), 9 * s, 0, 194, 1 if s < 0 else 3)
    colors, goods = ("red", "blue", "yellow", "green", "orange"), ("fruit", "cloth", "pots", "fish", "bread", "flowers")
    x, z = -33, 136
    c.pad(x - 18, z - 13, x + 18, z + 13, Mix(("stone_bricks", 3), ("polished_andesite", 3), ("cobblestone", 1), seed=238), clear=0)
    c.stamp(fountain(4, "polished_andesite", "quartz_pillar[axis=y]"), x, 0, z)
    for k in range(6):
        c.stamp(shop(goods[k], colors[k % 5], "dark_oak"), x - 13 + 13 * (k % 3), 0, z + (-9 if k < 3 else 9), 0 if k < 3 else 2)
    for dx in (-12, 12):
        c.stamp(parasol(colors[(dx + 12) // 12]), x + dx, 0, z)


def squares(c: Canvas):
    for a in SQUARES:
        x, z = (round(f(math.radians(a)) * MIDDLE) for f in (math.cos, math.sin))
        c.cyl(x, z, 10, 0, 0, Mix(("stone_bricks", 3), ("polished_andesite", 2), ("cobblestone", 1), seed=239))
        c.cyl(x, z, 5, 0, 0, "polished_diorite", thick=1)
        c.stamp(well(), x, 0, z)


def towers():
    """The middles of the towers on the outer wall."""
    return [(round(math.cos(a) * (WALL - 2)), round(math.sin(a) * (WALL - 2))) for a in (math.tau / 24 * (k + .5) for k in range(24))]


def walls_and_gates(c: Canvas):
    ring_wall(c, WALL, 15, STONE, 5, "polished_andesite", ("south", "east", "west"), 4, 9, "stone_bricks")
    for x, z in towers():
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
    c = Canvas(WALL + 12, 84, down=5)
    c.ground(WALL + 10, "grass_block", clear=4, depth=3)
    for r in (RING, MIDDLE, OUTER):
        c.cyl(0, 0, r + 2, 0, 0, PAVED, thick=5)
    for k in range(LANES):
        a, main = math.tau / LANES * k, k in (0, 4, 8)  # the streets to the gates in the east, the south and the west, and lanes between
        start, end = (EDGE - 3, WALL + 11) if main else (RING, OUTER)
        c.path([(math.cos(a) * start, math.sin(a) * start), (math.cos(a) * end, math.sin(a) * end)], 8 if main else 4, PAVED)
    squares(c)
    walls_and_gates(c)
    soldiers(c)
    south_gate(c)
    dress(c)
    return c


def dress(c: Canvas):
    o = Outside(c, HARD, PEOPLE["imperial_capital_outer"], reach=WALL - 5)
    anywhere = np.ones_like(o.taken)
    R = np.hypot(o.X, o.Z)
    o.taken |= R <= EDGE + 1  # that is the inner city's
    # a baker, a tavern or another shop at every well, and homes everywhere else
    near = np.zeros_like(o.taken)
    for a in SQUARES:
        near |= np.hypot(o.X - math.cos(math.radians(a)) * MIDDLE, o.Z - math.sin(math.radians(a)) * MIDDLE) <= 24
    SHOPS.extend(rows(o, stores(), near, seed=2.0, most=2 * len(SQUARES)))
    HOMES.extend(rows(o, homes(), R <= WALL - 7, seed=2.0))
    lost = [p for p in o.ways(ALLEY) if math.hypot(*p) > EDGE]
    if lost:
        raise SystemExit(f"outer city: no way to the doors at {lost}")
    # trees and lamps along the streets
    kinds = ("cherry", "oak", "azalea")
    for k in range(LANES):
        a, main = math.tau / LANES * k, k in (0, 4, 8)
        side = 6 if main else 3
        for n, r in enumerate(range(RING + 6, WALL - 8 if main else OUTER - 4, 8)):
            for s in (-side, side):
                x, z = round(math.cos(a) * r - math.sin(a) * s), round(math.sin(a) * r + math.cos(a) * s)
                if main and n % 2:
                    o.put(tub("stone_brick", kinds[(k + n) % 3]), x, z, ground=anywhere, must=False)
                else:
                    lamp(o, x, z)
    for r, n in ((RING - 3, 60), (MIDDLE + 3, 72), (OUTER + 3, 84)):
        for k, (x, z) in enumerate(ring(r, n, .04)):
            if k % 4 or not o.put(post(("blue", "red")[k // 4 % 2]), round(x), round(z), 2 if z > 0 else 0, ground=anywhere, must=False):
                lamp(o, round(x), round(z))
    o.porches(("dark_oak", "spruce"), ("blue", "red", "yellow"))
    o.shutters(("dark_oak", "spruce", "oak", "birch"), .6, bare=("stone", "quartz", "calcite", "diorite"))
    o.pave(ALLEY)
    o.skirts("dark_oak", .5, HARD)
    crops = (("carrots[age=7]", "beetroots[age=3]"), ("wheat[age=7]", "potatoes[age=7]"), ("wheat[age=6]", "carrots[age=5]"))
    o.fill([lambda: patch(9, 7, crops[0], "dark_oak"), lambda: fruit_tree("cherry", 6, 1), lambda: pergola("dark_oak"), coop, lambda: fruit_tree("oak", 6, 2), lambda: pond(3),
            lambda: patch(7, 7, crops[1], "dark_oak", False), lambda: washing(("white", "red", "white")), hives, lambda: woodshed("dark_oak"), lambda: gazebo(2, "dark_oak"), dovecote,
            lambda: patch(9, 5, crops[2], "dark_oak"), haystacks, lambda: fruit_tree("birch", 6, 4), swing, lambda: round_bed(2, rim="stone_brick")], 220, seed=16)
    o.fill([lambda: fruit_tree("oak", 5, 6), topiary, lambda: bed(5, 3, ("red_tulip", "white_tulip"), "stone_brick"), lambda: bench("dark_oak"), lambda: fruit_tree("cherry", 5, 5), crates,
            lambda: bed(3, 3, ("cornflower", "allium"), "stone_brick"), lambda: topiary("oak", "cone"), lambda: washing(("pink", "white", "yellow")), bust], 240, seed=17)
    paved = o.floor(HARD) & ~o.street & (o.away(o.street) > 1)
    o.fill([crates, lambda: wagon("light_gray", "dark_oak"), basin, lambda: tub("stone_brick", "azalea"), lambda: hay_cart(wood="dark_oak"), lambda: bench("dark_oak"), lambda: workbench("dark_oak")],
           120, seed=18, ground=paved)
    o.edging(.4, seed=12)
    e = WALL + 10
    c.scatter(-e, -e, e, e, .08, Mix(("short_grass", 6), ("poppy", 1), ("oxeye_daisy", 1), ("cornflower", 1)), 19)


def lamp(o: Outside, x, z):
    if o.empty(x, 1, z) and o.empty(x, 2, z) and o.empty(x, 3, z) and o.empty(x, 4, z) and not o.taken[o.at(x, z)]:
        o.c.lamp(x, 1, z, "stone_brick_wall", 3)
        o.taken[o.at(x, z)] = True


def grid(c: Canvas):
    return np.meshgrid(np.arange(-c.rx, c.rx + 1), np.arange(-c.rz, c.rz + 1), indexing="ij")


@functools.cache
def whole() -> Canvas:
    c = draw()
    furnish("imperial_capital", c, REPORT)
    # The inner city is the capital's own structure, and outside the wall the land is as it was but for a strip and the streets.
    X, Z = grid(c)
    R = np.hypot(X, Z)
    c.a[np.broadcast_to(((R <= EDGE) | (R > WALL + 8) & (np.minimum(abs(X), abs(Z)) > 8) | (R > WALL + 11))[:, None, :], c.a.shape)] = EMPTY
    return c


# The parts, by the angles between which they lie: clockwise from the east. They meet in lanes, not in houses.
PARTS = {"east": ("동쪽 주택가", -22.5, 45), "south": ("남문과 여관", 45, 112.5), "southwest": ("남서쪽 주택가", 112.5, 157.5), "west": ("병영과 서쪽 주택가", 157.5, 225),
         "north": ("북쪽 주택가", 225, 292.5), "northeast": ("북동쪽 주택가", 292.5, 337.5)}


def middle_of(name):
    """The middle of a part, from the middle of the city."""
    _, a, b = PARTS[name]
    at = [(math.cos(math.radians(d / 4)) * r, math.sin(math.radians(d / 4)) * r) for d in range(int(a * 4), int(b * 4) + 1) for r in (EDGE, WALL + 11)]
    return tuple(round((min(p[i] for p in at) + max(p[i] for p in at)) / 2) for i in (0, 1))


@functools.cache
def owners():
    """Which part each column belongs to. A tower on a border goes to one of them as a whole."""
    X, Z = grid(whole())
    turn, names = np.degrees(np.arctan2(Z, X)) % 360, list(PARTS)
    of = np.full(X.shape, -1)
    side = lambda t: next(n for n, name in enumerate(names) if (t - PARTS[name][1]) % 360 < PARTS[name][2] - PARTS[name][1])
    for n, name in enumerate(names):
        _, a, b = PARTS[name]
        of[(turn - a) % 360 < b - a] = n
    for x, z in towers():
        of[np.hypot(X - x, Z - z) <= 9] = side(math.degrees(math.atan2(z, x)) % 360)
    return of


def part(name) -> Canvas:
    """One of them, drawn around its own middle."""
    c, (mx, mz) = whole(), middle_of(name)
    mine = owners() == list(PARTS).index(name)
    q = Canvas(REACH, c.up, REACH, down=c.down)
    i, k = np.nonzero((c.a != EMPTY).any(axis=1) & mine)
    x, z = i - c.rx - mx, k - c.rz - mz
    if max(abs(x).max(), abs(z).max()) > REACH:
        raise SystemExit(f"the {name} of the city is wider than {REACH} blocks")
    q.a[x + REACH, :, z + REACH] = c.a[i, :, k]
    for (px, y, pz), nbt in c.data.items():
        if mine[px + c.rx, pz + c.rz] and math.hypot(px, pz) > EDGE:
            q.data[(px - mx, y, pz - mz)] = nbt
    q.furnished = True
    return q


for _name, (_title, _, _) in PARTS.items():
    place(f"capital_{_name}", _title, "plains_town", "cobblestone", offset=middle_of(_name))(functools.partial(part, _name))
