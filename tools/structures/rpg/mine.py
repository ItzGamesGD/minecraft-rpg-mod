"""The sapphire mine northeast of the kingdom, taken by orcs (decision 0091): burnt fields, the orcs' camp and the pit.

The measures at the top are the ones in docs/자료/사냥터와-던전-방.md, which says where the orcs stand; change both together.
"""
from __future__ import annotations

import math

import numpy as np

from furnish import ORC, THEMES
from grounds import bend
from kit import *
from parts import BONE, FIRE, crystal, hut, tent, totem
from places import orc_tower, palisade, wagon
from registry import place

# Level, open ground to fight on: x, z, radius. Packs notice players from 20 blocks, so the middles are at least 24 apart.
YARDS = {"field_1": (-25, 44, 9), "field_2": (24, 40, 9), "camp_1": (-27, 6, 9), "camp_2": (1, 3, 9), "camp_3": (28, 6, 9), "rim_1": (-37, -25, 7), "rim_2": (37, -25, 7)}
PIT = (0, -36)
# From the middle of the pit: how far each step reaches, and how deep it lies. The last is its floor.
STEPS = ((24, -3), (20, -6), (16, -9))
CENTURION = (0, -36)  # where the strongest one stands, on the floor of the pit
PAD = (9, 57, 3)  # kept free beside the way in, for the waypoint
FENCE = 22  # z of the stakes between the fields and the camp
THEMES["sapphire_mine"] = ORC

# Of what nothing grows on: the plains would put grass and flowers on anything else.
BURNT = Mix(("soul_soil", 9), ("gravel", 1.2), ("coarse_dirt", .6), ("black_concrete_powder", .5), seed=201)
MUD = Mix(("packed_mud", 9), ("coarse_dirt", .7), ("gravel", .8), seed=202)
SPOIL = Mix(("gravel", 7), ("andesite", 2.5), ("cobblestone", 1), seed=203)
WAY = Mix(("dirt_path", 9), ("gravel", 1), seed=204)
# Plain stone and deepslate would be left to whatever ground is there (build.py), which may be earth.
CUT = Mix(("andesite", 6), ("tuff", 2), ("cobblestone", 1.5), ("lapis_ore", .7), seed=205)  # sapphires in it
DEEP = Mix(("deepslate[axis=y]", 6), ("cobbled_deepslate", 2), ("tuff", 1), ("deepslate_lapis_ore", 1), ("amethyst_block", .35), seed=206)
FLOOR = Mix(("tuff", 6), ("cobbled_deepslate", 2), ("gravel", 1.5), seed=207)
CLUSTER = "amethyst_cluster[facing=up]"


@place("sapphire_mine", "사파이어 채굴장", "plains_mine", "stone")
def sapphire_mine():
    """The way comes in from the south between burnt fields, through the stakes into the camp and down into the pit."""
    c = Canvas(64, 34, down=13)
    c.ground(61, Mix(("grass_block", 8), ("coarse_dirt", 1), ("moss_block", .5), seed=200), clear=4, rough=1, depth=3)
    c.shape(-64, 0, FENCE, 64, 0, 64, lambda X, Y, Z: np.hypot(X, Z) + 5 * noise(X, 3, Z, 21) < 57, BURNT, only=["grass_block", "coarse_dirt", "moss_block"])
    c.shape(-64, 0, -20, 64, 0, FENCE, lambda X, Y, Z: np.hypot(X * .92, Z - 4) + 5 * noise(X, 4, Z, 22) < 46, MUD, only=["grass_block", "coarse_dirt", "moss_block"])
    c.shape(-64, 0, -64, 64, 0, -8, lambda X, Y, Z: (np.hypot(X - PIT[0], Z - PIT[1]) + 5 * noise(X, 5, Z, 23) < 35) & (np.hypot(X, Z) <= 60), SPOIL)
    for name, (x, z, r) in YARDS.items():
        c.cyl(x, z, r, 0, 0, {"field": BURNT, "camp": MUD, "rim": SPOIL}[name.split("_")[0]])
    ways = [bend(w) for w in ([(0, 62), (0, 52), (0, 40), (0, 24), (1, 3)], [(0, 47), (-10, 46), (-25, 44)], [(0, 43), (10, 41), (24, 40)],
                              [(1, 3), (-12, 7), (-27, 6)], [(1, 3), (14, 7), (28, 6)], [(1, 3), (0, -6), (0, -13)],
                              [(-27, 6), (-35, -8), (-37, -25)], [(28, 6), (36, -8), (37, -25)])]
    _pit(c)
    for w in ways:
        c.path(w, 4, WAY)
    x, z, r = PAD
    c.path([(0, z), (x, z)], 3, WAY)
    c.cyl(x, z, r, 0, 0, Mix(("stone_bricks", 4), ("cobblestone", 3), ("andesite", 2), seed=209))
    for x in (-4, 4):
        c.lamp(x, 1, 60, "spruce_fence")
    _fields(c)
    _camp(c)
    _rim(c)
    points = np.array([p for w in ways for p in w])
    _edges(c, points)
    c.scatter(-62, -62, 62, 62, .16, Mix(("short_grass", 9), ("dead_bush", 1), ("cornflower", .6), ("oxeye_daisy", .6), seed=210), 12, on=("grass_block", "moss_block"))
    c.scatter(-62, 24, 62, 62, .05, "dead_bush", 13, on=("coarse_dirt", "rooted_dirt"))
    return c


# --- the fields that burned

def _fields(c: Canvas):
    """What was a farm for the miners: rows of black stalks, a house of which the frame stands, a barn that still smokes."""
    for x0, z0, x1, z1 in ((-35, 26, -20, 32), (-16, 27, -6, 38), (-45, 36, -37, 43), (38, 36, 46, 42), (7, 26, 13, 34), (20, 25, 34, 29)):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                if math.hypot(x, z) > 57:
                    continue
                n = noise(x, 9, z, 31)
                if (x - x0) % 4 == 3:
                    c.set(x, 0, z, "gravel" if n < .5 else "soul_soil")
                    continue
                c.set(x, 0, z, "farmland[moisture=0]" if n < .35 else "coarse_dirt" if n > .62 else "soul_soil")
                if n < .3:
                    c.set(x, 1, z, "wheat[age=%d]" % int(n * 10))
                elif n > .62:
                    c.set(x, 1, z, "dead_bush")
        for x, z in ((x0 - 1, z0 - 1), (x1 + 1, z0 - 1), (x0 - 1, z1 + 1), (x1 + 1, z1 + 1), (x0 - 1, (z0 + z1) // 2), (x1 + 1, (z0 + z1) // 2)):
            if math.hypot(x, z) < 57:
                c.set(x, 1, z, "dark_oak_fence")
    _burnt_house(c, -44, 28)
    _burnt_house(c, 44, 28)
    c.stamp(wagon("brown_wool"), -14, 0, 51, 3)
    c.stamp(wagon("white_wool"), 16, 0, 49, 2)
    for x, z in ((-19, 34), (29, 51), (12, 37), (-34, 34)):
        c.set(x, 1, z, "campfire[lit=true,signal_fire=false]" if x > 0 else "campfire[lit=false]")
        c.set(x + 1, 1, z, "coal_block")
    scarecrow = (-28, 29)
    c.box(scarecrow[0], 1, scarecrow[1], scarecrow[0], 2, scarecrow[1], "dark_oak_fence")
    c.set(scarecrow[0], 3, scarecrow[1], "carved_pumpkin[facing=south]")


def _burnt_house(c: Canvas, x, z):
    """Its posts, its chimney, a corner of its wall and a beam that came down."""
    c.box(x - 5, 0, z - 4, x + 5, 0, z + 4, Mix(("cobblestone", 3), ("coarse_dirt", 2), ("coal_block", 1), seed=211))
    c.box(x - 4, 1, z - 3, x + 4, 1, z + 3, "air")
    for k, (dx, dz) in enumerate(((-5, -4), (5, -4), (-5, 4), (5, 4), (0, -4), (0, 4))):
        c.box(x + dx, 1, z + dz, x + dx, (5, 3, 2, 4, 6, 1)[k], z + dz, log("dark_oak_log"))
        c.set(x + dx, (5, 3, 2, 4, 6, 1)[k], z + dz, "coal_block")
    c.shape(x - 5, 1, z - 4, x + 5, 3, z + 4, lambda X, Y, Z: ((X == x - 5) | (Z == z - 4)) & (Y <= 3 - 2.6 * noise(X, 1, Z, 33)), Mix(("cobblestone", 3), ("coal_block", 1), seed=212), only="empty")
    c.box(x + 3, 1, z - 3, x + 4, 6, z - 3, "bricks")
    c.set(x + 3, 7, z - 3, "bricks")
    c.line((x - 3, 1, z + 2), (x + 2, 3, z - 2), .4, .4, log("dark_oak_log", "x"))
    c.set(x + 3, 1, z - 2, "campfire[lit=true,signal_fire=false]")
    for dx, dz in ((-2, -2), (1, 2), (-3, 1)):
        c.set(x + dx, 1, z + dz, "coal_block")


# --- the camp of the orcs

def _camp(c: Canvas):
    """Behind a row of stakes: huts around three yards, a pen for the boars and what they beat the drum on."""
    for x in range(-50, 51):
        z = FENCE - round(6 * (abs(x) / 50) ** 2 * 1.5)
        if abs(x) < 5:
            continue
        h = 4 + int(3 * noise(x, 3, 1, 41))
        c.box(x, 1, z, x, h, z, log("stripped_spruce_log" if noise(x, 4, 1, 42) < .25 else "spruce_log"))
        if x % 2:
            c.set(x, h + 1, z, "pointed_dripstone[thickness=tip,vertical_direction=up]")
    for s in (-1, 1):  # the gate, with tusks over it
        c.box(s * 5, 1, FENCE, s * 5, 8, FENCE, log("stripped_dark_oak_log"))
        c.set(s * 5, 9, FENCE, "skeleton_skull[rotation=0]")
        c.set(s * 5, 5, FENCE + 1, "wall_torch[facing=south]")
        c.curve([(s * 5, 7, FENCE), (s * 7, 10, FENCE), (s * 4, 13, FENCE)], .8, .3, BONE)
        c.banner(s * 3, 7, FENCE + 1, "south", "red")
    c.box(-5, 7, FENCE, 5, 7, FENCE, log("stripped_dark_oak_log", "x"))
    c.banner(0, 7, FENCE + 1, "south", "black")
    roof = Mix(("brown_wool", 5), ("brown_terracotta", 2), ("spruce_planks", 1), seed=43)
    for k, (x, z, t) in enumerate(((-13, 14, 2), (-42, 6, 3), (-24, -8, 0), (14, 15, 2), (27, -8, 0))):
        c.stamp(hut(4, ("mud_bricks", "packed_mud")[k % 2], roof, 3, "stripped_spruce_log", tall=.9), x, 0, z, t)
    c.stamp(orc_tower(), 12, 0, -7, 2)
    c.stamp(tent(5, 7, "red_wool", "black_wool"), -13, 0, -6, 0)
    c.stamp(totem(8), -9, 0, 5)
    c.stamp(totem(6, color="black"), 9, 0, 9)
    for x, z in ((1, 9), (-27, 13), (22, 12)):
        c.set(x, 1, z, FIRE)
    c.box(-1, 1, -1 - 3, 3, 1, -4, log("stripped_spruce_log", "x"))  # the bench at the drum
    c.set(-4, 1, -2, "barrel[facing=up,open=false]")
    # The boars' pen in the east; its gate has been left open towards the yard.
    c.walls(38, 1, 0, 47, 1, 12, "spruce_fence")
    c.box(39, 1, 1, 46, 1, 11, "air")
    c.box(38, 1, 4, 38, 1, 8, "air")
    c.box(39, 0, 1, 46, 0, 11, Mix(("mud", 4), ("coarse_dirt", 2), ("packed_mud", 2), seed=213))
    for x, z in ((45, 2), (46, 2), (45, 3)):
        c.set(x, 1, z, "hay_block[axis=x]")
    c.box(44, 1, 10, 46, 1, 10, "composter[level=6]")
    # What they eat from, and sleep on.
    for x, z, b in ((-34, 11, "barrel[facing=up,open=false]"), (-35, 11, "barrel[facing=up,open=false]"), (-34, 12, "hay_block[axis=z]"), (33, 14, "barrel[facing=up,open=false]"), (19, 0, "barrel[facing=up,open=false]")):
        c.set(x, 1, z, b)


# --- the pit

def _pit(c: Canvas):
    """Cut down in steps, a ramp from the camp, and in the north wall the tunnel where the violet stone comes out."""
    px, pz = PIT
    c.cyl(px, pz, STEPS[0][0] + 2, -13, -1, CUT)
    c.cyl(px, pz, STEPS[0][0] + 2, -13, -7, DEEP)
    top = 0
    for r, y in STEPS:
        c.cyl(px, pz, r, y + 1, 4, "air")
        c.cyl(px, pz, r, y, y, SPOIL if y > -9 else FLOOR)
    floor = STEPS[-1][1]
    # The ramp: one down for one ahead, five wide, where the steps are cut through.
    for k in range(1, -floor + 1):
        z = pz + STEPS[0][0] + 2 - k
        c.box(px - 2, -k + 1, z, px + 2, 4, z, "air")
        c.box(px - 2, -13, z, px + 2, -k, z, "cobblestone")
        c.box(px - 2, -k + 1, z, px + 2, -k + 1, z, stair("cobblestone", "south"))
        for s in (-3, 3):
            c.box(px + s, -k - 1, z, px + s, -k + 1, z, log("stripped_spruce_log"), only="empty")
    for x in (-4, 4):
        c.lamp(px + x, 1, pz + STEPS[0][0] + 3, "spruce_fence")
    # The northern wall is sheer. In it lies the tunnel, propped up with timber.
    z = pz - STEPS[-1][0]
    c.box(px - 8, floor + 1, z - 9, px + 8, -1, z, DEEP)
    c.box(px - 8, 0, z - 9, px + 8, 0, z, SPOIL)
    c.box(px - 2, floor + 1, z - 6, px + 2, floor + 4, z + 1, "air")
    c.box(px - 2, floor, z - 6, px + 2, floor, z + 1, FLOOR)
    c.box(px - 3, floor + 1, z - 7, px + 3, floor + 5, z - 7, Mix(("amethyst_block", 3), ("deepslate[axis=y]", 2), ("calcite", .5), seed=214))
    for dz in (1, -3):
        for s in (-1, 1):
            c.box(px + s * 3, floor + 1, z + dz, px + s * 3, floor + 4, z + dz, log("stripped_dark_oak_log"))
        c.box(px - 3, floor + 5, z + dz, px + 3, floor + 5, z + dz, log("stripped_dark_oak_log", "x"))
    c.set(px, floor + 4, z - 2, HANG)
    c.box(px, floor + 1, z - 5, px, floor + 1, z + 7, "rail[shape=north_south]")
    for dx, dz in ((-2, -5), (2, -4), (2, -6), (-1, -6), (1, -6)):
        c.set(px + dx, floor + 1, z + dz, CLUSTER)
    # Violet stone breaks through the wall to the east, blue lies about where nobody cares for it.
    crystal(c, px + 13, floor, pz - 6, 6, (-2, 1), r=1.5)
    crystal(c, px + 14, floor, pz - 2, 4, (-2, -1), r=1.2)
    crystal(c, px - 13, floor, pz - 7, 5, (2, 1), r=1.3)
    c.blob(px - 12, floor + 1, pz + 6, 2.2, Mix(("lapis_block", 2), ("blue_concrete_powder", 2), ("gravel", 2), seed=215), seed=3)
    c.blob(px + 12, floor + 1, pz + 6, 1.8, Mix(("amethyst_block", 3), ("calcite", 1), seed=216), seed=5)
    for x, zz, b in ((-9, 11, "barrel[facing=up,open=false]"), (-10, 11, "barrel[facing=up,open=false]"), (9, 11, "barrel[facing=up,open=false]"), (13, 1, FIRE), (-14, 0, FIRE)):
        c.set(px + x, floor + 1, pz + zz, b)
    for a in range(0, 360, 45):  # torches on the steps
        if a == 90:
            continue
        for (r, _), (_, y) in zip(STEPS[1:], STEPS):
            x, zz = round(px + (r + 2.4) * math.cos(math.radians(a + 11))), round(pz + (r + 2.4) * math.sin(math.radians(a + 11)))
            if c.get(x, y + 1, zz) in (None, "air"):
                c.set(x, y + 1, zz, "spruce_fence")
                c.set(x, y + 2, zz, "torch")
    # The hoist on the western rim: a beam over the pit with a bucket of ore.
    x = px - STEPS[0][0] - 2
    for s in (-2, 2):
        c.box(x, 1, pz + s, x, 8, pz + s, log("stripped_spruce_log"))
    c.box(x, 9, pz - 3, x, 9, pz + 3, log("stripped_spruce_log", "z"))
    c.box(x - 3, 10, pz, x + 11, 10, pz, log("stripped_dark_oak_log", "x"))
    c.box(x + 11, 2, pz, x + 11, 9, pz, "iron_chain[axis=y]")
    c.set(x + 11, 1, pz, "lapis_block")
    c.box(x - 3, 8, pz, x - 3, 9, pz, "iron_chain[axis=y]")
    c.set(x - 3, 7, pz, "iron_block")


def _rim(c: Canvas):
    """Beside the pit: what the miners left, thrown on heaps, and the bags the orcs fill."""
    for x, z, r, what in ((-49, -20, 3.4, SPOIL), (-45, -33, 3, SPOIL), (48, -19, 3.2, SPOIL), (46, -34, 3, SPOIL), (-34, -45, 2.6, SPOIL), (33, -47, 2.8, SPOIL),
                          (-45, -26, 1.9, Mix(("lapis_block", 2), ("blue_concrete_powder", 3), ("gravel", 2), seed=217))):
        c.blob(x, 1, z, r, what, seed=int(x + z), squash=.7)
    c.stamp(tent(5, 7, "brown_wool", "black_wool"), -33, 0, -13, 1)
    # The miners' shed, its door broken in.
    c.box(41, 1, -13, 48, 4, -8, "spruce_planks")
    c.box(42, 1, -12, 47, 4, -9, "air")
    c.gable(41, -13, 48, -8, 5, "spruce", over=1, axis="x", wall="spruce_planks")
    c.box(44, 1, -13, 45, 2, -13, "air")
    c.box(42, 1, -9, 43, 1, -9, "barrel[facing=up,open=false]")
    c.set(47, 1, -9, "crafting_table")
    c.set(44, 4, -10, HANG)
    for x, z in ((43, -28), (44, -28), (43, -29)):
        c.set(x, 1, z, "barrel[facing=up,open=false]")
    c.set(44, 1, -29, "amethyst_block")
    c.set(44, 2, -29, CLUSTER)
    c.stamp(wagon("brown_wool"), 41, 0, -36, 1)
    c.set(-31, 1, -24, FIRE)
    c.set(31, 1, -22, FIRE)


def _edges(c: Canvas, ways):
    """Trees at the edge: charred ones in the south, dry ones elsewhere."""
    for k in range(46):
        a = 2 * math.pi * k / 46
        r = 56.5 - 5 * noise(k, 1, 0, 51)
        x, z = round(r * math.sin(a)), round(r * math.cos(a))
        if (z < -50 and abs(x) < 8) or np.hypot(ways[:, 0] - x, ways[:, 1] - z).min() < 6 or min(math.hypot(x - gx, z - gz) - gr for gx, gz, gr in (*YARDS.values(), PAD)) < 3:
            continue
        if any(c.get(x + dx, 1, z + dz) not in (None, "air") for dx in range(-2, 3) for dz in range(-2, 3)):
            continue
        h = 5 + int(5 * noise(k, 2, 0, 52))
        if z > 18:
            c.box(x, 1, z, x, h, z, Mix(("dark_oak_log[axis=y]", 3), ("coal_block", 1), seed=218))
            c.set(x + 1, h - 1, z, log("dark_oak_log", "x"))
            c.set(x, h - 2, z - 1, log("dark_oak_log", "z"))
        elif k % 3:
            c.pine(x, z, h + 3, r=2.8)
        else:
            c.blob(x, 1, z, 2.2, Mix(("stone", 4), ("cobblestone", 2), ("andesite", 1), seed=219), seed=k)
