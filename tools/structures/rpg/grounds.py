"""Hunting grounds and dungeon rooms (decision 0044, steps 8 and 10).

The game puts the dungeon rooms up in a world of their own (decision 0055). The measures at the top are
the ones in docs/자료/사냥터와-던전-방.md, which says where the mobs may stand; change both together.
"""
from __future__ import annotations

import math

import numpy as np

from furnish import BARE, GOBLIN, THEMES
from kit import *
from parts import BONE, FIRE, OLD_STONE, hut, tent, totem
from places import wagon
from registry import place, room
from rooms import KINDS

# --- the goblin hunting ground

# Level, open ground to fight on: x, z, radius. Packs notice players from 20 blocks, so the middles are at least 24 apart.
GLADES = {"outer_1": (-18, 27, 8), "outer_2": (20, 19, 8), "outer_3": (33, -6, 8),
          "inner_1": (7, -4, 8), "inner_2": (-27, -5, 8), "elite": (-3, -31, 11)}
ELITE = (4, -31)  # where the strongest one stands, its back to the den
PAD = (8, 40, 4)  # kept free beside the way in, for the waypoint and the board
GATE = (16, 39, 3)  # and beyond it, for the way into the dungeon
# From the way in, through each glade in turn. The gates stand where a way runs straight: x, z.
WAYS = {"outer": [[(0, 45), (0, 39), (-6, 32), (-18, 27)], [(-18, 27), (-6, 20), (7, 17), (20, 19)], [(20, 19), (30, 10), (33, -6)], [(33, -6), (26, -5), (20, -5)]],
        "inner": [[(20, -5), (14, -5), (7, -4)], [(7, -4), (-5, -1), (-15, -6), (-27, -5)], [(-27, -5), (-29, -17), (-26, -26), (-19, -31)]],
        "elite": [[(-19, -31), (-12, -31), (-3, -31)]]}
GATES = {"inner": (20, -5), "elite": (-19, -31)}

EARTH = {"outer": Mix(("grass_block", 9), ("moss_block", 1), ("coarse_dirt", .4), seed=91),
         "inner": Mix(("podzol", 8), ("coarse_dirt", 1), ("moss_block", 1), seed=92),
         "elite": Mix(("coarse_dirt", 5), ("gravel", 3), ("rooted_dirt", 2), ("podzol", 1), seed=93)}
TRODDEN = {"outer": Mix(("coarse_dirt", 5), ("grass_block", 4), seed=94),
           "inner": Mix(("coarse_dirt", 6), ("podzol", 2), ("rooted_dirt", 2), seed=95),
           "elite": Mix(("gravel", 4), ("coarse_dirt", 3), ("cobblestone", 2), ("andesite", 1), seed=96)}
WAY = {"outer": Mix(("dirt_path", 7), ("coarse_dirt", 1), seed=97), "inner": Mix(("dirt_path", 7), ("gravel", 1), seed=98),
       "elite": Mix(("gravel", 4), ("cobblestone", 2), ("dirt_path", 1), seed=99)}
ROCK = Mix(("stone", 4), ("cobblestone", 2), ("mossy_cobblestone", 2), ("andesite", 1), seed=14)


def bend(points):
    """The points of a way, rounded off between those given."""
    p = [np.array(q, float) for q in (points[0], *points, points[-1])]
    out = [.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t ** 3)
           for a, b, c, d in zip(p, p[1:], p[2:], p[3:]) for t in np.arange(0, 1, .1)]
    return [tuple(q) for q in (*out, p[-1])]


def goblin_gate(c: Canvas, x, z, skulls):
    """Two posts and a beam over a way that runs along x, with loose stakes on both sides that one can slip between."""
    for s in (-1, 1):
        c.box(x, 1, z + s * 4, x, 6, z + s * 4, log("stripped_spruce_log"))
        c.set(x, 7, z + s * 4, "skeleton_skull[rotation=4]" if skulls else "lantern[hanging=false]")
        for f, dx in (("east", 1), ("west", -1)):
            c.set(x + dx, 4, z + s * 4, f"wall_torch[facing={f}]")
        for k in range(7, 14, 3):
            if math.hypot(x, z + s * k) < 45:
                c.box(x + k % 2, 1, z + s * k, x + k % 2, 2 + k % 4, z + s * k, log("spruce_log"))
    c.box(x, 5, z - 5, x, 5, z + 5, log("stripped_spruce_log", "z"))
    for dz in (-2, 0, 2):
        c.set(x + 1, 5, z + dz, "green_wall_banner[facing=east]")


THEMES["goblin_hunting_ground"] = GOBLIN


@place("goblin_hunting_ground", "고블린 사냥터", "forest_hunting", "dirt")
def goblin_hunting_ground():
    """One way winds from the south through three bright glades, a goblin camp under dark oaks and up to the den of the strongest."""
    c = Canvas(48, 30, down=3)
    c.ground(45, EARTH["outer"], clear=3, rough=1, depth=2)
    # Whose ground it is shows in the soil and the trees: that of the nearest glade, with a few more points to steer by.
    marks = [(x, z, name.split("_")[0]) for name, (x, z, _) in GLADES.items()] + [(0, 40, "outer"), (28, -23, "inner"), (-29, -26, "inner"), (15, -31, "elite"), (25, -36, "elite"), (-20, -38, "elite")]
    zones = ("outer", "inner", "elite")

    def zone(x, z):
        near = np.stack([np.hypot(x - mx, z - mz) for mx, mz, _ in marks]) + 2.5 * noise(x, 5, z, 17)
        return np.array([zones.index(m[2]) for m in marks])[near.argmin(0)]
    for n, name in enumerate(zones[1:], 1):
        c.shape(-47, 0, -47, 47, 0, 47, lambda X, Y, Z: (zone(X, Z) == n), EARTH[name], only=["grass_block", "moss_block", "coarse_dirt"])
    ways = {name: [bend(w) for w in group] for name, group in WAYS.items()}
    for name, group in ways.items():
        for w in group:
            c.path(w, 4, WAY[name])
    for name, (x, z, r) in GLADES.items():
        c.cyl(x, z, r, 0, 0, TRODDEN[name.split("_")[0]])
    x, z, r = PAD
    c.path([(0, z), (x, z)], 3, WAY["outer"])
    c.cyl(x, z, r, 0, 0, Mix(("stone_bricks", 4), ("cobblestone", 3), ("andesite", 2), ("mossy_cobblestone", 1), seed=90))
    x, z, r = GATE
    c.path([(PAD[0] + PAD[2], PAD[1]), (x, z)], 2, WAY["outer"])
    c.cyl(x, z, r, 0, 0, Mix(("mossy_stone_bricks", 3), ("cracked_stone_bricks", 2), ("stone_bricks", 2), ("moss_block", 1), seed=89))
    for x in (-4, 4):
        c.lamp(x, 1, 44, "spruce_fence")
    built = _outer_props(c) + _inner_props(c) + _elite_props(c)
    _woods(c, zone, np.array([p for group in ways.values() for w in group for p in w]), built)
    _close_pockets(c)
    c.scatter(-46, -46, 46, 46, .2, Mix(("short_grass", 8), ("fern", 4), ("bush", 1), ("azure_bluet", 1), ("oxeye_daisy", 1), seed=101), 7, on=("grass_block", "moss_block"))
    c.scatter(-46, -46, 46, 46, .07, Mix(("fern", 4), ("brown_mushroom", 1), seed=102), 8, on=("podzol",))
    return c


def _outer_props(c: Canvas):
    """Traces of goblins: a robbed wagon and a cold fire, felled trees, a lone tent. Returns what trees keep off: x, z, radius."""
    c.stamp(wagon("brown_wool"), -16, 0, 14, 1)
    c.set(-18, 1, 16, log("spruce_log", "z"))  # its prop is of oak elsewhere; see _woods
    for x, z, b in ((-10, 14, "barrel[facing=east,open=false]"), (-10, 16, "hay_block[axis=x]"), (-29, 25, "campfire[lit=false]")):
        c.set(x, 1, z, b)
    c.box(-31, 1, 27, -28, 1, 27, log("spruce_log", "x"))
    for x, z in ((30, 24), (27, 28), (33, 20), (12, 27)):
        c.set(x, 1, z, log("stripped_spruce_log"))
    for y, zs in ((1, (29, 30, 31)), (2, (29, 30))):
        for z in zs:
            c.box(18, y, z, 23, y, z, log("spruce_log", "x"))
    c.stamp(tent(5, 7, "brown_wool", "green_wool"), 34, 0, -19)
    c.set(42, 1, -10, FIRE)
    c.set(43, 1, -7, "barrel[facing=up,open=false]")
    return [(-16, 14, 6), (20, 30, 4), (34, -19, 4)]


def _inner_props(c: Canvas):
    """The goblins' camp: a gate, huts around both glades, totems, a cage."""
    goblin_gate(c, *GATES["inner"], skulls=False)
    roof = Mix(("moss_block", 2), ("brown_wool", 3), seed=103)
    huts = ((7, -18, 0), (2, 10, 2), (-41, -4, 3), (-27, 9, 2))
    for x, z, t in huts:
        c.stamp(hut(3, "mud_bricks", roof, 2, "stripped_spruce_log", tall=.8), x, 0, z, t)
    for x, z in ((-2, -12), (-18, -14)):
        c.stamp(totem(5, color="green"), x, 0, z)
    c.box(-18, 1, 3, -15, 2, 6, "iron_bars")
    c.box(-17, 1, 3, -16, 2, 5, "air")  # its door is gone
    c.box(-18, 3, 3, -15, 3, 6, slab("spruce"))
    for x, z, b in ((14, -12, "barrel[facing=up,open=false]"), (15, -12, "barrel[facing=up,open=false]"), (14, -13, "hay_block[axis=x]"), (-35, 4, FIRE), (13, 5, FIRE)):
        c.set(x, 1, z, b)
    return [(x, z, 4) for x, z, _ in huts] + [(-16.5, 4, 3)]


def _elite_props(c: Canvas):
    """The den at the far end, its mouth towards the way in, and a ring of stakes with skulls."""
    goblin_gate(c, *GATES["elite"], skulls=True)
    x, z = ELITE
    c.cyl(x, z, 2, 0, 0, "mossy_cobblestone")
    c.ellipsoid(17, 0, z, 7, 8, 8, ROCK, ymin=0)
    c.ellipsoid(12, 1, z, 5, 4, 3, "air", ymin=1)
    c.box(9, 0, z - 3, 17, 0, z + 3, TRODDEN["elite"])
    c.box(15, 1, z - 1, 15, 1, z + 1, BONE)  # its seat
    c.box(16, 1, z - 1, 16, 3, z + 1, log("stripped_spruce_log"))
    for s in (-1, 1):  # teeth of the mouth
        c.box(9, 1, z + s * 4, 9, 5, z + s * 4, log("stripped_spruce_log"))
        c.set(9, 6, z + s * 4, "skeleton_skull[rotation=4]")
        c.set(8, 4, z + s * 4, "wall_torch[facing=west]")
    x, z, r = GLADES["elite"]
    for k in range(12):
        a = math.pi / 6 * k + math.pi / 12
        px, pz = round(x + math.cos(a) * (r + 2)), round(z + math.sin(a) * (r + 2))
        if abs(pz - z) > 5:
            c.box(px, 1, pz, px, 2 + k % 3, pz, log("stripped_spruce_log"))
            c.set(px, 3 + k % 3, pz, "skeleton_skull[rotation=0]" if k % 2 else "lantern[hanging=false]")
    return [(16, z, 8)]


def _woods(c: Canvas, zone, ways, built):
    """Trees and undergrowth wherever nobody walks or fights. No oak or birch logs: those are the forest's own, which get felled
    on ground that is to stay open (TrailFeature)."""
    kinds = (("oak_wood", "oak", 6, 3.0), ("dark_oak_log", "dark_oak", 9, 3.5), ("stripped_spruce_log", "spruce", 6, 1.5))
    open_ground = [*GLADES.values(), PAD, GATE, *built]

    def room(x, z, reach):
        """How far something `reach` wide stays from the open ground and the ways."""
        return min(min(math.hypot(x - gx, z - gz) - r for gx, gz, r in open_ground), np.hypot(ways[:, 0] - x, ways[:, 1] - z).min() - 2) - reach

    def free(x, z, r):
        return all(c.get(x + dx, 1, z + dz) in (None, "air") for dx in range(-r, r + 1) for dz in range(-r, r + 1))
    for i in range(-12, 13):
        for j in range(-12, 13):
            x, z = round(4 * i + 2 * (j % 2) + 2 * (noise(i, 1, j, 3) - .5)), round(3.8 * j + 2 * (noise(i, 2, j, 3) - .5))
            kind = int(zone(np.array([x]), np.array([z]))[0])
            wood, leaf, h, r = kinds[kind]
            if math.hypot(x, z) > 43.5 or room(x, z, r) < 1 or not free(x, z, 1):
                continue
            n = int(noise(i, 3, j, 3) * 97)
            if kind == 2:  # dead, with what is left of its branches
                c.box(x, 1, z, x, h + n % 5, z, log(wood))
                c.set(x + 1, h - 1, z, log(wood, "x"))
                c.set(x, h - 2 + n % 3, z - 1, log(wood, "z"))
            elif kind == 1 and n % 5 < 2:
                c.pine(x, z, h + 2 + n % 4, r=r)
            else:
                c.tree(x, z, h + n % 4, wood, leaves(leaf), r=r, seed=n)
    for i in range(-15, 16):
        for j in range(-15, 16):
            x, z = round(3 * i + 2 * (noise(i, 4, j, 3) - .5)), round(3 * j + 2 * (noise(i, 5, j, 3) - .5))
            far = math.hypot(x, z)
            if noise(i, 6, j, 3) > (.9 if far > 39 else .3) or far > 44 or room(x, z, 1.5) < 1 or not free(x, z, 1):
                continue
            kind = int(zone(np.array([x]), np.array([z]))[0])
            c.blob(x, 1, z, 1.6, leaves(kinds[kind][1]) if noise(i, 7, j, 3) < .8 else ROCK, seed=i * 31 + j)


def _close_pockets(c: Canvas):
    """Lets undergrowth fill ground that nobody can walk to, so that no mob is ever shut in there."""
    KINDS.refresh()
    a, d = c.a, c.down
    todo = (a[:, d, :] != EMPTY) & KINDS.soft[a[:, d + 1, :]] & KINDS.soft[a[:, d + 2, :]]
    front = [(c.rx, c.rz)]  # the middle lies in the open
    while front:
        x, z = front.pop()
        if 0 <= x < todo.shape[0] and 0 <= z < todo.shape[1] and todo[x, z]:
            todo[x, z] = False
            front += [(x + dx, z + dz) for dx, dz in DIRS.values()]
    for x, z in np.argwhere(todo):
        c.box(x - c.rx, 1, z - c.rz, x - c.rx, 2, z - c.rz, leaves("oak" if z > c.rz else "dark_oak"))


# --- where the rest of the bandits hide

# Two yards, the ground before the den and the gate: x, z, radius. As in the hunting ground, the middles are at least 24 apart.
YARDS = {"gate": (0, 23, 5), "tents": (-17, 3, 8), "loot": (17, 0, 8), "den": (0, -18, 9)}
FENCE = 29  # from the middle to the stakes
HIDEOUT_PAD = (9, 33, 3)  # for the waypoint, outside the gate
BOX = (0, -31)  # at the back of the den, what the deputy keeps to himself
THEMES["bandit_hideout"] = GOBLIN


@place("bandit_hideout", "산적의 은신처", "forest_hideout", "dirt")
def bandit_hideout():
    """A camp behind stakes deep in the woods (decision 0071): a gate to the south, tents, what was taken from the road, and a den in the rock."""
    c = Canvas(42, 24, down=3)
    c.ground(37, Mix(("podzol", 5), ("grass_block", 3), ("coarse_dirt", 2), ("moss_block", 1), seed=131), clear=3, rough=1, depth=2)
    bare = Mix(("coarse_dirt", 6), ("dirt_path", 3), ("podzol", 1), ("gravel", 1), seed=132)
    way = Mix(("dirt_path", 7), ("coarse_dirt", 2), ("gravel", 1), seed=133)
    c.cyl(0, 0, 14, 0, 0, bare)
    for x, z, r in YARDS.values():
        c.cyl(x, z, r, 0, 0, bare)
    ways = [bend([(0, 37), (0, 31), (0, 23)]), bend([(0, 23), (-6, 13), (-17, 3)]), bend([(0, 23), (7, 13), (17, 0)]),
            bend([(-17, 3), (-10, -10), (0, -18)]), bend([(17, 0), (10, -11), (0, -18)]), [(0, -18), (0, -30)]]
    for w in ways:
        c.path(w, 4, way)
    x, z, r = HIDEOUT_PAD
    c.path([(0, z), (x, z)], 2, way)
    c.cyl(x, z, r, 0, 0, Mix(("cobblestone", 3), ("andesite", 2), ("mossy_cobblestone", 2), seed=134))
    _den(c)
    _stakes(c)
    built = _lookout(c) + _tents(c) + _loot_yard(c)
    points = np.array([p for w in ways for p in w])
    open_ground = [*YARDS.values(), HIDEOUT_PAD, *built]
    for k in range(64):  # the woods it hides in, close to the stakes on both sides
        a, r = 2 * math.pi * k / 64 * 2 + .1, 35 if k % 2 else (26 if k % 4 else 36)
        x, z = round(r * math.sin(a) + 1.5 * noise(k, 1, 0, 5)), round(-r * math.cos(a) + 1.5 * noise(k, 2, 0, 5))
        if math.hypot(x, z) > 36.5 or abs(math.hypot(x, z) - FENCE) < 2 or np.hypot(points[:, 0] - x, points[:, 1] - z).min() < 6:
            continue
        if min(math.hypot(x - gx, z - gz) - gr for gx, gz, gr in open_ground) < 2.5 or (abs(x) < 11 and z < -22) or c.get(x, 1, z) not in (None, "air"):
            continue
        if k % 3:
            c.tree(x, z, 9 + k % 4, "dark_oak_log", leaves("dark_oak"), r=3.2, seed=140 + k)
        else:
            c.pine(x, z, 11 + k % 4, r=3)
        c.blob(x + 1, 1, z + 1, 1.4, leaves("dark_oak"), seed=k)
    c.scatter(-36, -36, 36, 36, .16, Mix(("short_grass", 5), ("fern", 5), ("brown_mushroom", 1), ("dead_bush", 1), seed=135), 11, on=("grass_block", "moss_block", "podzol"))
    return c


def _stakes(c: Canvas):
    """The ring of sharpened trunks with its gate. The den's rock closes it to the north."""
    for x in range(-FENCE - 1, FENCE + 2):
        for z in range(-FENCE - 1, FENCE + 2):
            if not FENCE - .5 <= math.hypot(x, z) < FENCE + .6 or (abs(x) < 4 and z > 0) or (abs(x) < 7 and z < 0):
                continue
            h = 4 + int(3 * noise(x, 3, z, 7))
            c.box(x, 1, z, x, h, z, log("stripped_spruce_log" if noise(x, 4, z, 9) < .25 else "spruce_log"))
            if (x + z) % 2:
                c.set(x, h + 1, z, "spruce_fence")
    # The gate, with a beam that a skull and a red rag hang from.
    for s in (-1, 1):
        c.box(s * 4, 1, FENCE, s * 4, 7, FENCE, log("stripped_dark_oak_log"))
        c.set(s * 4, 8, FENCE, "lantern[hanging=false]")
        c.set(s * 4, 4, FENCE + 1, "wall_torch[facing=south]")
        c.banner(s * 2, 6, FENCE + 1, "south", "red")
        c.box(s * 3, 1, FENCE - 1, s * 3, 3, FENCE - 1, "spruce_planks")  # its wings stand open
        c.box(s * 3, 1, FENCE - 3, s * 3, 3, FENCE - 2, "spruce_planks")
    c.box(-5, 6, FENCE, 5, 6, FENCE, log("stripped_dark_oak_log", "x"))
    c.set(0, 7, FENCE, "skeleton_skull[rotation=0]")


def _den(c: Canvas):
    """A rock with a cave in it, propped up with timber. At the back lie the box and what broke out of it."""
    c.ellipsoid(0, 0, -32, 10, 9, 6, ROCK, ymin=0)
    c.ellipsoid(-6, 0, -30, 5, 6, 5, ROCK, ymin=0)
    c.ellipsoid(6, 0, -31, 5, 5, 5, ROCK, ymin=0)
    c.ellipsoid(0, 1, -30, 4.4, 4, 4.4, "air", ymin=1)
    c.box(-2, 1, -30, 2, 4, -22, "air")
    c.box(-4, 0, -34, 4, 0, -23, Mix(("coarse_dirt", 3), ("gravel", 2), ("cobblestone", 1), seed=136))
    for z in (-25, -28):
        for s in (-1, 1):
            c.box(s * 3, 1, z, s * 3, 4, z, log("stripped_dark_oak_log"))
        c.box(-3, 5, z, 3, 5, z, log("stripped_dark_oak_log", "x"))
    for s in (-1, 1):
        c.set(s * 3, 3, -24, "wall_torch[facing=south]")
    c.set(0, 4, -28, HANG)
    c.set(2, 1, -31, "barrel[facing=up,open=false]")
    c.set(-2, 1, -32, "amethyst_cluster[facing=up]")
    c.set(-3, 1, -31, "medium_amethyst_bud[facing=up]")
    c.set(-1, 1, -29, "small_amethyst_bud[facing=up]")
    c.set(3, 1, -29, "large_amethyst_bud[facing=up]")


def _lookout(c: Canvas):
    """In the middle, over everything: a platform on four posts."""
    for x in (-2, 2):
        for z in (0, 4):
            c.box(x, 1, z, x, 11, z, log("spruce_log"))
    c.box(-3, 8, -1, 3, 8, 5, "spruce_planks")
    c.walls(-3, 9, -1, 3, 9, 5, "spruce_fence")
    for x in (-2, 2):
        for z in (0, 4):
            c.set(x, 9, z, log("spruce_log"))
    c.hip(-3, -1, 3, 5, 12, "spruce", over=1, levels=3)
    c.box(0, 1, 0, 0, 7, 0, "spruce_planks")
    c.box(0, 1, 1, 0, 8, 1, "ladder[facing=south]")
    c.set(0, 9, 4, "lantern[hanging=false]")
    c.banner(0, 8, 6, "south", "red")
    for x, z in ((-1, 3), (1, 3)):
        c.set(x, 1, z, "barrel[facing=up,open=false]")
    return [(0, 2, 5)]


def _tents(c: Canvas):
    """Where they sleep, around a fire."""
    spots = ((-25, 9, 1, "brown_wool"), (-26, -3, 1, "gray_wool"), (-17, -9, 0, "red_wool"), (-14, 15, 2, "brown_wool"))
    for k, (x, z, t, cloth) in enumerate(spots):
        c.stamp(tent(5, 7, cloth, "white_wool", loot="bandit" if k == 2 else None), x, 0, z, (3, 3, 0, 2)[k])
    c.set(-17, 1, 3, FIRE)
    for x, z, axis in ((-20, 3, "z"), (-17, 6, "x")):
        c.set(x, 1, z, log("stripped_spruce_log", axis))
    c.set(-13, 1, 6, "barrel[facing=up,open=false]")
    return [(x, z, 4) for x, z, _, _ in spots]


def _loot_yard(c: Canvas):
    """What they took from the road: two carts, heaps of goods and a cage."""
    c.stamp(wagon("green_wool"), 24, 0, 6, 1)
    c.stamp(wagon("blue_wool"), 23, 0, -9, 2)
    for x, y, z, b in ((13, 1, 9, "barrel[facing=up,open=false]"), (14, 1, 9, "barrel[facing=up,open=false]"), (13, 2, 9, "barrel[facing=east,open=false]"),
                       (15, 1, 10, "hay_block[axis=x]"), (14, 1, 10, "hay_block[axis=z]"), (14, 2, 10, "hay_block[axis=x]"),
                       (12, 1, -8, "iron_block"), (13, 1, -8, "iron_block"), (12, 2, -8, "iron_block"), (12, 1, -9, "chest[facing=south]"),
                       (17, 1, -10, "barrel[facing=up,open=false]"), (27, 1, 0, "barrel[facing=up,open=false]"), (27, 1, 1, "decorated_pot[cracked=false,facing=south,waterlogged=false]")):
        c.set(x, y, z, b)
    c.box(8, 1, 13, 11, 3, 16, "iron_bars")
    c.box(9, 1, 14, 10, 3, 15, "air")
    c.box(8, 4, 13, 11, 4, 16, slab("spruce"))
    c.box(9, 1, 13, 9, 2, 13, "air")  # nobody is in it any more
    return [(24, 6, 5), (23, -9, 5), (14, 10, 2), (12, -8, 2), (9.5, 14.5, 3)]


# --- the ring of stones where the violet stones are sold

STONES_AT = 18  # from the middle to the stones; the fight stays 14 blocks around the middle
HIDES = (-6, 14)  # behind the fallen stone, where the player waits
THEMES["trading_stones"] = GOBLIN


@place("trading_stones", "거석의 원", "forest_stones", "dirt")
def trading_stones():
    """Old stones in the deep woods (decision 0072): level ground inside of them, a way in from the south, an altar to the north."""
    c = Canvas(32, 24, down=3)
    c.ground(27, Mix(("podzol", 4), ("grass_block", 4), ("moss_block", 2), ("coarse_dirt", 1), seed=151), clear=3, rough=1, depth=2)
    c.cyl(0, 0, 15, 0, 0, Mix(("grass_block", 5), ("coarse_dirt", 3), ("moss_block", 2), seed=152))
    c.cyl(0, 0, 9, 0, 0, Mix(("mossy_cobblestone", 3), ("cobblestone", 1), ("andesite", 2), ("moss_block", 2), seed=153), thick=1)
    c.cyl(0, 0, 4, 0, 0, Mix(("mossy_stone_bricks", 3), ("cracked_stone_bricks", 1), ("andesite", 2), seed=154))
    c.cyl(0, 0, 2, 0, 0, "polished_andesite")
    c.path(bend([(0, 27), (1, 20), (0, 12), (0, 4)]), 3, Mix(("dirt_path", 5), ("coarse_dirt", 2), ("moss_block", 1), seed=155))
    # Something in the ground still glows, in two circles. By night it is all the light there is.
    for r, n in ((3.2, 4), (8, 12)):
        for k in range(n):
            a = 2 * math.pi * (k + .5) / n
            c.set(round(r * math.sin(a)), 0, round(r * math.cos(a)), "pearlescent_froglight[axis=y]")
    stone = Mix(("stone", 4), ("andesite", 2), ("mossy_cobblestone", 2), ("cobblestone", 1), seed=156)
    # Twelve of them, with the way in between two. Three pairs still carry their beam.
    feet = [(STONES_AT * math.sin(2 * math.pi * (k + .5) / 12), STONES_AT * math.cos(2 * math.pi * (k + .5) / 12)) for k in range(12)]
    high = [10, 9, 6, 9, 9, 11, 11, 4, 8, 8, 0, 10]
    for k, ((x, z), h) in enumerate(zip(feet, high)):
        if h:
            c.line((x, -1, z), (x * .97, h, z * .97), 1.9, 1.5, stone)
    for a, b in ((0, 11), (3, 4), (5, 6)):
        (x, z), (u, v), h = feet[a], feet[b], min(high[a], high[b])
        c.line((x * .97, h + 1, z * .97), (u * .97, h + 1, v * .97), 1.3, 1.3, stone)
    # One lies where it fell, inwards. Whoever crouches behind it is not seen from the middle.
    c.line((-10, 1, 9), (-4, 1, 12), 1.3, 1.1, stone)
    for x, z in ((-11, 11), (-8, 13), (-3, 14)):
        c.blob(x, 1, z, 1.2, leaves("dark_oak"), seed=x)
    x, z = HIDES
    c.box(x - 1, 1, z - 1, x + 1, 3, z + 1, "air")
    # It is worn down there to where one can look over it, at the middle and whoever stands beyond that.
    for k in range(9):
        for d in range(-2, 3):
            c.box(round(x + (0 - x) * k / 20) + d, 2, round(z + (-2 - z) * k / 20), round(x + (0 - x) * k / 20) + d, 5, round(z + (-2 - z) * k / 20), "air")
    # The altar, with what grows out of it.
    c.box(-3, 1, -15, 3, 1, -13, Mix(("mossy_stone_bricks", 2), ("stone_bricks", 2), ("cracked_stone_bricks", 1), seed=157))
    c.box(-1, 2, -15, 1, 2, -14, "chiseled_stone_bricks")
    c.set(0, 3, -15, "amethyst_cluster[facing=up]")
    c.set(-1, 3, -14, "medium_amethyst_bud[facing=up]")
    c.set(2, 2, -14, "large_amethyst_bud[facing=up]")
    for x in (-3, 3):
        c.set(x, 2, -13, "candle[candles=3,lit=true,waterlogged=false]")
    for s in (-1, 1):
        c.lamp(s * 4, 1, 21, "dark_oak_fence", 2, "soul_lantern[hanging=false]")
    for k in range(44):  # the woods stand close around it
        a, r = 2 * math.pi * k / 44 + .07, 22.5 + 3.2 * noise(k, 3, 0, 6)
        x, z = round(r * math.sin(a)), round(r * math.cos(a))
        if (abs(x) < 6 and z > 0) or min(math.hypot(x - u, z - v) for u, v in feet) < 3.4:
            continue
        if k % 3:
            c.tree(x, z, 9 + k % 4, "dark_oak_log", leaves("dark_oak"), r=3.2, seed=160 + k)
        else:
            c.pine(x, z, 11 + k % 4, r=3)
    c.scatter(-27, -27, 27, 27, .2, Mix(("short_grass", 5), ("fern", 5), ("brown_mushroom", 1), ("dead_bush", 1), seed=158), 12, on=("grass_block", "moss_block", "podzol"))
    return c


# --- a dungeon's rooms, gray boxes to try the dungeon steps with

# Half the free floor, the height under the ceiling. The walls are 3 thick. All share the floor (y 0) and the doors.
ROOMS = {"entry": (7, 8), "hall": (10, 10), "boss": (14, 13)}
WALL = 3
TRIM = "deepslate_tiles"  # door frames, beams and the lines on the floor
DOOR = (2, 5)  # from -2 to 2, five high
FLOOR = Mix(("stone_bricks", 6), ("cracked_stone_bricks", 2), ("mossy_stone_bricks", 2), ("andesite", 1), seed=104)
BARE.update(f"test_dungeon_{name}" for name in ROOMS)  # nothing may stand on the floor
BARE.add("training_ring")


def dungeon_room(name, lamps, lamp_y, doors=("north", "south")):
    """A closed box with smooth walls. lamps: x, z of those that hang from the ceiling down to lamp_y."""
    half, high = ROOMS[name]
    out = half + WALL
    c = Canvas(out, high + 2, down=2)
    c.box(-out, -1, -out, out, high + 2, out, OLD_STONE)
    c.box(-half, 0, -half, half, 0, half, FLOOR)
    c.box(-half, 1, -half, half, high, half, "air")
    for x, z in lamps:
        c.hang(x, high, z, high - lamp_y)
    for x in range(-half + 2, half, 5):  # beams
        c.box(x, high, -half, x, high, half, TRIM)
    # Niches with lamps, above anyone's head, so that the walls are smooth where one fights.
    step = half - 2 if half < 12 else 8
    for f, (dx, dz) in DIRS.items():
        for k in (-step, 0, step):
            if k == 0 and f in ("north", "south"):
                continue
            a, b = half + 1, half + 2
            x0, x1, z0, z1 = (k - 1, k + 1, dz * a, dz * b) if dz else (dx * a, dx * b, k - 1, k + 1)
            c.box(x0, 4, z0, x1, min(high - 2, 8), z1, "air")
            c.set(k if dz else dx * a, 4, dz * a if dz else k, "lantern[hanging=false]")
    for f in doors:
        s = DIRS[f][1]
        w, h = DOOR
        c.box(-w - 1, 1, s * (half + 1), w + 1, h + 1, s * out, TRIM)
        c.box(-w, 1, s * (half + 1), w, h, s * out, "air")
        c.box(-w, 0, s * (half + 1), w, 0, s * out, FLOOR)
    return c


@room("test_dungeon_entry", "시험용 던전 입구 방")
def test_dungeon_entry():
    return dungeon_room("entry", [(0, 0)], 6, doors=("north",))


@room("test_dungeon_hall", "시험용 던전 가운데 방")
def test_dungeon_hall():
    c = dungeon_room("hall", [(x, z) for x in (-6, 0, 6) for z in (-6, 0, 6)], 7)
    c.walls(-7, 0, -7, 7, 0, 7, TRIM)
    return c


@room("test_dungeon_boss", "시험용 던전 보스 방")
def test_dungeon_boss():
    """One door, to the south. The circle on the floor is the ground for the fight; the pillars stand outside it."""
    c = dungeon_room("boss", [(x, z) for x in (-8, 0, 8) for z in (-8, 0, 8)], 7, doors=("south",))
    c.cyl(0, 0, 14, 0, 0, TRIM, thick=1)
    c.cyl(0, 0, 4, 0, 0, TRIM, thick=1)
    for x in (-13, 13):
        for z in (-13, 13):
            c.box(x - 1, 1, z - 1, x + 1, 13, z + 1, OLD_STONE)
    return c


# --- the room of the training yard

RING = 11  # from the middle to its walls


@room("training_ring", "왕국 훈련장 안쪽 방")
def training_ring():
    """A hall of the knights with sand to fight on (decision 0063). What decorates it stands in the walls, so that nothing is in the way."""
    half, high = RING, 9
    out = half + WALL
    stone = Mix(("stone_bricks", 8), ("cracked_stone_bricks", 1), ("polished_andesite", 1), seed=121)
    sand = Mix(("sand", 6), ("sandstone", 1), ("packed_mud", 1), ("coarse_dirt", 1), seed=122)
    c = Canvas(out, high + 3, down=2)
    c.box(-out, -1, -out, out, high + 3, out, stone)
    c.box(-half, 0, -half, half, 0, half, "polished_andesite")
    c.box(-half, -1, -half, half, -1, half, "stone_bricks")
    c.cyl(0, 0, 9, 0, 0, sand)
    c.cyl(0, 0, 10, 0, 0, "stripped_dark_oak_log[axis=y]", thick=1)
    c.box(-half, 1, -half, half, high, half, "air")
    c.box(-half, high + 1, -half, half, high + 1, half, "dark_oak_planks")
    for k in (-8, 0, 8):  # beams, and the lamps on them
        c.box(k, high, -half, k, high, half, log("stripped_dark_oak_log", "z"))
        for z in (-7, 0, 7):
            c.hang(k, high - 1, z, 1)
    # Along each wall: posts, and between them niches with what the knights practise with.
    for f, (dx, dz) in DIRS.items():
        a, b = half + 1, half + 2
        turn = {"north": "south", "south": "north", "east": "west", "west": "east"}[f]

        def at(k, depth):
            return (k, dz * depth) if dz else (dx * depth, k)

        for k in (-11, -5, 5, 11):
            x, z = at(k, half + 1)
            c.box(x, 1, z, x, high, z, log("stripped_dark_oak_log"))
        for n, k in enumerate((-8, 0, 8)):
            if f == "south" and k == 0:
                continue
            for j in (k - 1, k, k + 1):
                for depth in (a, b):
                    x, z = at(j, depth)
                    c.box(x, 1, z, x, 4, z, "air")
                    c.set(x, 0, z, "polished_andesite")
                x, z = at(j, a)
                c.set(x, 5, z, "dark_oak_planks")
                c.set(x, 4, z, slab("dark_oak", "top"))
            x, z = at(k, b)
            if k == 0:
                c.set(x, 1, z, "chiseled_stone_bricks")
                c.set(x, 2, z, "lantern[hanging=false]")
            elif (n + (dx + dz)) % 4 < 2:  # a straw man
                c.set(x, 1, z, "dark_oak_fence")
                c.set(x, 2, z, "hay_block[axis=y]")
                c.set(x, 3, z, f"carved_pumpkin[facing={turn}]")
            else:
                c.box(x, 1, z, x, 3, z, "hay_block[axis=y]")
                c.set(x, 2, z, "target")
                x, z = at(k + 1, b)
                c.set(x, 1, z, "barrel[facing=up,open=false]")
            x, z = at(k, half)
            c.banner(x, 6, z, turn, "red" if k == 0 else "blue")
    w, h = DOOR
    c.box(-w - 1, 1, half + 1, w + 1, h + 1, out, "stripped_dark_oak_log[axis=y]")
    c.box(-w, 1, half + 1, w, h, out, "air")
    c.box(-w, 0, half + 1, w, 0, out, "polished_andesite")
    c.box(-w, 1, out, w, h, out, "dark_oak_planks")
    return c
