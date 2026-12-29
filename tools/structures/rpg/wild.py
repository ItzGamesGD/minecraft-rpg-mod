"""Structures scattered over the regions, away from towns, landmarks and borders."""
from __future__ import annotations

import math

import numpy as np

from kit import *
from parts import *
from places import dwarf_house, elf_hut, orc_hut, orc_tower, palisade, sphinx, wizard_house
from registry import wild

ALL = ("forest", "plains", "volcano", "winter", "desert")
YARD = Mix(("coarse_dirt", 3), ("dirt_path", 3), ("gravel", 1), ("grass_block", 4), seed=12)
MOSSY = Mix(("moss_block", 3), ("grass_block", 5), ("podzol", 1), seed=13)

# --- every land


# Not in the forest or the plains: the one there is far away from everything (decision 0088).
@wild("wizard_tower", "외딴 마법사의 마탑", "winter", weight=4)
def wizard_tower():
    c = Canvas(15, 66)
    c.ground(11, Mix(("cobblestone", 1), ("gravel", 1), ("stone_bricks", 1), ("coarse_dirt", 1)), rough=1)
    wall = Mix(("deepslate_bricks", 5), ("polished_deepslate", 2), ("cobbled_deepslate", 1))
    c.stamp(round_tower(5, 26, wall=wall, trim="polished_diorite", roof="purple_concrete", roof_h=20, bell=.95, pane="purple_stained_glass_pane", light=SOUL_HANG, tip=["gold_block", "end_rod[facing=up]"], door="dark_oak"), 0, 0, 0)
    side = round_tower(3, 9, wall=wall, trim="polished_diorite", roof="blue_concrete", roof_h=11, bell=.8, pane="purple_stained_glass_pane", light=SOUL_HANG, tip=["end_rod[facing=up]"], inside=False)
    c.line((3, 13, 0), (8, 17, 0), 2, 2.6, "polished_deepslate")  # an oriel carried by a beam
    up = Canvas(8, 24, 8, 0)
    up.stamp(side, 0, 0, 0)
    for dy in range(1, 4):
        up.box(-4, dy, 3, 4, dy, 5, wall, only=["dark_oak_door[facing=north,half=lower,hinge=left,open=false,powered=false]"])
    c.shape(4, 17, -5, 13, 40, 5, lambda X, Y, Z: np.hypot(X - 9, Z) <= 4.4, "air", only=["air"])
    c.cyl(9, 0, 3, 17, 24, wall, thick=1.2)
    c.cyl(9, 0, 1.8, 17, 17, "spruce_planks")
    c.cyl(9, 0, 1.8, 18, 24, "air")
    c.box(4, 18, 0, 7, 19, 0, "air")
    c.box(12, 20, 0, 12, 21, 0, "purple_stained_glass_pane")
    c.cyl(9, 0, 4, 25, 25, "polished_diorite", thick=1.3)
    c.spire(9, 0, 4.4, 26, 12, "blue_concrete", ["end_rod[facing=up]"], .8)
    c.set(0, 19, 0, "enchanting_table")
    for x, z in ((2, 2), (-2, 2), (2, -2), (-2, -2)):
        c.box(x, 19, z, x, 21, z, "bookshelf")
    c.chest(9, 18, -1, "south", "arcane")
    c.set(-1, 13, -1, "brewing_stand[has_bottle_0=true,has_bottle_1=false,has_bottle_2=true]")
    for x, z in ring(9, 5, .9):
        crystal(c, round(x), 1, round(z), 3, r=.8)
    return c


@wild("hermit_tower", "기울어진 옛 마탑", "forest", "plains", "desert", "volcano", weight=2)
def hermit_tower():
    c = Canvas(14, 42)
    c.ground(9, Mix(("cobblestone", 2), ("gravel", 2), ("coarse_dirt", 1)), rough=1)
    for y in range(-3, 27):
        x = y * .16
        c.cyl(x, 0, 4.2, y, y, OLD_STONE, thick=1.4)
        c.cyl(x, 0, 2.9, y, y, "air" if y % 7 and y > 0 else "spruce_planks")
        if y > 0:
            c.set(round(x) - 2, y, 0, "ladder[facing=east]")
            c.set(round(x) - 3, y, 0, "mossy_stone_bricks")
    c.shape(-14, 18, -6, 14, 28, 6, lambda X, Y, Z: X * .7 + Z * .6 + noise(X, Y, Z) * 2 > 32 - Y, "air")
    c.box(-1, 1, 3, 0, 2, 6, "air")
    c.chest(3, 15, 1, "west", "arcane")
    for k in range(9):
        a = k * .7
        c.blob(round(math.cos(a) * 8), 1, round(math.sin(a) * 8), 1.6 + k % 2, OLD_STONE, k)
    for y in (8, 12, 17):
        c.box(round(y * .16) + 4, y, 0, round(y * .16) + 4, y + 1, 0, "glass_pane")
    return c


@wild("goblin_den", "고블린의 소굴", "forest", "plains", "volcano", "winter", weight=4,
      mobs=(("rpgmod:mossear_goblin", 5, 2, 4), ("rpgmod:oliveear_goblin", 3, 1, 2), ("rpgmod:coinpouch_goblin", 2, 1, 1)))
def goblin_den():
    c = Canvas(24, 20, down=8)
    c.ground(21, Mix(("coarse_dirt", 4), ("gravel", 2), ("dirt_path", 2), ("podzol", 1)), rough=1.5, clear=3)
    rock = Mix(("stone", 4), ("cobblestone", 2), ("mossy_cobblestone", 2), ("andesite", 1), seed=14)
    c.ellipsoid(0, 0, -6, 16, 12, 12, rock, ymin=0)
    c.ellipsoid(-9, 0, 0, 8, 8, 8, rock, ymin=0)
    c.ellipsoid(10, 0, -2, 7, 9, 9, rock, ymin=0)
    # caves
    c.ellipsoid(0, 0, -6, 10, 6, 7, "air", ymin=1)
    c.cyl(0, -6, 9, 0, 0, "gravel")
    c.curve([(0, 2, 0), (0, 2, 5), (0, 2, 10)], 2.3, 2.6, "air")
    c.curve([(-6, 2, -5), (-10, 1, -2), (-11, -2, 0)], 1.8, 1.8, "air")
    c.ellipsoid(-10, -3, 0, 5, 2, 4, "air")
    c.cyl(-10, 0, 4, -6, -6, "coarse_dirt")
    c.curve([(7, 2, -5), (11, 2, -3)], 1.7, 1.7, "air")
    c.ellipsoid(11, 2, -3, 3, 2, 3, "air")
    c.chest(-12, -5, 0, "east", "goblin")
    c.chest(12, 1, -4, "west", "goblin", "barrel")
    c.set(-9, -5, 2, "gold_block")
    c.set(-10, -5, 3, "raw_gold_block")
    c.set(0, 1, -7, FIRE)
    for x, z in ((-3, -9), (4, -9), (5, -4), (-4, -4)):
        c.set(x, 1, z, "brown_carpet")
    for x in (-4, 4):  # a mouth of spikes
        c.box(x, 1, 8, x, 5, 8, log("stripped_spruce_log"))
        c.set(x, 6, 8, "skeleton_skull[rotation=0]")
        c.set(x, 4, 9, "wall_torch[facing=south]")
    c.box(-4, 5, 8, 4, 5, 8, log("stripped_spruce_log", "x"))
    for x, z, t in ((-14, 11, 0), (13, 10, 0)):
        c.stamp(hut(3, "mud_bricks", Mix(("moss_block", 2), ("brown_wool", 3)), 2, "stripped_spruce_log", tall=.8), x, 0, z, t)
    for x in range(-9, 10, 2):
        if abs(x) > 3:
            c.box(x, 0, 18, x, 2 + abs(x) % 3, 18, log("spruce_log"))
    c.stamp(totem(5, color="green"), 7, 0, 14)
    return c


@wild("bandit_camp", "산적 야영지", "forest", "plains", "desert", weight=3)
def bandit_camp():
    c = Canvas(17, 16)
    c.ground(14, YARD, rough=1)
    for k, (x, z) in enumerate(((-9, -2), (9, -3), (0, -10))):
        c.stamp(tent(5, 7, ("red_wool", "brown_wool", "gray_wool")[k], "white_wool", loot="bandit" if k == 2 else None), x, 0, z, (3, 1, 0)[k])
    c.cyl(0, 1, 2, 0, 0, "cobblestone")
    c.set(0, 1, 1, FIRE)
    for x, z, f in ((-3, 1, "x"), (3, 1, "x"), (0, 4, "z")):
        c.box(x - (f == "z"), 1, z - (f == "x"), x + (f == "z"), 1, z + (f == "x"), log("oak_log", "x" if f == "z" else "z"))
    c.stamp(orc_tower(), 9, 0, 8, 2)
    c.box(-10, 1, 8, -8, 2, 10, "iron_bars")
    c.box(-10, 3, 8, -8, 3, 10, "spruce_slab[type=bottom]")
    c.set(-9, 1, 9, "air")
    c.set(-5, 1, 9, "barrel[facing=up,open=false]")
    c.set(-5, 2, 9, "barrel[facing=up,open=false]")
    c.set(-4, 1, 10, "hay_block[axis=x]")
    return c


@wild("standing_stones", "거석의 원", "forest", "plains", "winter", weight=2)
def standing_stones():
    c = Canvas(17, 14)
    c.ground(15, Mix(("grass_block", 5), ("moss_block", 1), ("coarse_dirt", 1)), rough=1)
    st = Mix(("stone", 4), ("andesite", 2), ("mossy_cobblestone", 2), seed=15)
    pts = ring(11, 10)
    for k, (x, z) in enumerate(pts):
        x, z = round(x), round(z)
        h = 7 if k % 5 != 3 else 3
        c.box(x - 1, -1, z - 1, x + 1, h, z + 1, st)
        if k % 2 == 0 and k % 5 not in (2, 3):
            q = pts[(k + 1) % 10]
            c.line((x, 9, z), (round(q[0]), 9, round(q[1])), 1.1, 1.1, st)
    c.cyl(0, 0, 4, 0, 0, "chiseled_stone_bricks", thick=1)
    c.box(-1, 1, -1, 1, 1, 1, "smooth_stone")
    c.set(0, 2, 0, "amethyst_cluster[facing=up]")
    c.chest(0, 0, 0, "south", "ruin")
    c.scatter(-15, -15, 15, 15, .2, Mix(("short_grass", 4), ("fern", 1), ("allium", 1)))
    return c


@wild("graveyard", "버려진 묘지와 납골당", "forest", "plains", "winter", weight=3)
def graveyard():
    c = Canvas(16, 18, 18, down=9)
    c.pad(-13, -15, 13, 15, Mix(("coarse_dirt", 3), ("podzol", 2), ("grass_block", 3), ("gravel", 1)), clear=4)
    c.shape(-13, 1, -15, 13, 1, 15, lambda X, Y, Z: ((abs(X) == 13) | (abs(Z) == 15)) & (noise(X, 0, Z, 3) > .1), "cobblestone_wall")
    c.shape(-13, 2, -15, 13, 2, 15, lambda X, Y, Z: ((abs(X) == 13) | (abs(Z) == 15)) & (noise(X, 0, Z, 3) > .3), "iron_bars", only="empty")
    c.box(-1, 1, 15, 1, 3, 15, "air")
    for x in (-2, 2):
        c.box(x, 0, 15, x, 4, 15, "mossy_stone_bricks")
        c.set(x, 5, 15, "soul_lantern[hanging=false]")
    c.path([(0, 15), (0, -6)], 3, "gravel")
    for x in (-10, -6, 6, 10):
        for z in (-2, 3, 8, 12):
            c.box(x, 0, z, x, 0, z + 1, "rooted_dirt" if (x + z) % 3 else "soul_soil")
            c.set(x, 1, z - 1, ("mossy_cobblestone_wall", "stone_brick_wall", "chiseled_stone_bricks")[(x + z) % 3])
            if (x * z) % 4 == 0:
                c.set(x, 1, z, "wither_rose" if z == 8 else "potted_dead_bush")
    c.box(-5, 0, -14, 5, 6, -6, OLD_STONE)  # crypt
    c.box(-4, 1, -13, 4, 5, -7, "air")
    c.gable(-5, -14, 5, -6, 7, "stone_brick", 1, "x", "mossy_stone_bricks")
    c.box(-1, 1, -6, 1, 3, -6, "air")
    c.set(0, 5, -10, SOUL_HANG)
    c.box(-7, -7, -16, 7, -2, -4, OLD_STONE)
    c.box(-6, -6, -15, 6, -3, -5, "air")
    for i in range(6):
        c.box(3, -i, -7 - i, 4, -i, -7 - i, stair("stone_brick", "south"))
        c.box(3, -i + 1, -7 - i, 4, 1, -7 - i, "air")
    for x in (-5, -3, 0):
        c.box(x, -6, -14, x, -6, -12, "polished_andesite")
        c.box(x, -5, -14, x, -5, -12, slab("smooth_stone"))
    c.set(-5, -6, -6, "skeleton_skull[rotation=3]")
    c.chest(-3, -6, -6, "north", "tomb")
    c.set(-1, -3, -9, SOUL_HANG)
    c.tree(-9, -10, 7, "dark_oak_log", Mix((leaves("dark_oak"), 1), (None, 4)), 3)
    return c


@wild("shrine", "여섯 기둥의 성소", "forest", "plains", "desert", "winter", weight=3)
def shrine():
    c = Canvas(11, 18)
    c.cyl(0, 0, 9, -3, 0, "stone_bricks")
    c.cyl(0, 0, 9, 1, 12, "air")
    c.cyl(0, 0, 8, 1, 1, "polished_diorite")
    c.ring_stairs(0, 0, 9, 1, "diorite")
    c.cyl(0, 0, 5, 1, 1, "smooth_quartz", thick=1)
    for x, z in ring(6.4, 6, .52):
        c.box(round(x), 2, round(z), round(x), 7, round(z), "quartz_pillar[axis=y]")
    c.cyl(0, 0, 7.5, 8, 8, "smooth_quartz", thick=2.4)
    c.dome(0, 0, 7, 9, "waxed_oxidized_copper", 5, 1.3)
    c.box(0, 14, 0, 0, 16, 0, "gold_block")
    c.cyl(0, 0, 1.5, 2, 2, "chiseled_quartz_block")
    c.set(0, 3, 0, "sea_lantern")
    c.set(0, 4, 0, "end_rod[facing=up]")
    c.chest(0, 2, -4, "south", "holy")
    return c


@wild("colossus", "쓰러진 거인상", *ALL, weight=2)
def colossus():
    c = Canvas(17, 38, 20)
    st = Mix(("andesite", 4), ("stone", 4), ("mossy_cobblestone", 2), ("cobblestone", 1), seed=16)
    c.ground(13, Mix(("gravel", 2), ("coarse_dirt", 2), ("grass_block", 3)), rough=1)
    c.ellipsoid(0, 3, 0, 9, 5, 6, st)  # a giant buried to the chest
    c.box(-3, 6, -2, 3, 10, 2, st)
    c.ellipsoid(0, 14, 0, 4.4, 5, 4.4, st)
    c.box(-3, 14, 4, 3, 15, 5, "air")
    for x in (-2, 2):
        c.set(x, 14, 3, "ochre_froglight[axis=y]")
    c.box(-1, 11, 4, 1, 13, 5, st)
    c.cyl(0, 0, 5, 18, 19, "chiseled_stone_bricks", thick=1.4)
    for x, z in ring(4.6, 6):
        c.set(round(x), 20, round(z), "gold_block")
    c.line((9, 2, 1), (12, 11, 5), 2.2, 1.8, st)  # raised arm with a broken sword
    c.line((12, 11, 5), (10, 18, 8), 1.8, 1.6, st)
    c.box(7, 19, 8, 13, 19, 8, "iron_block")
    c.box(10, 20, 8, 10, 31, 8, "iron_block")
    c.box(9, 20, 8, 11, 29, 8, "iron_bars", only="empty")
    c.line((-10, 1, 3), (-13, 1, 13), 2.4, 1.8, st)
    for k in range(4):
        c.line((-14 + k, 1, 14), (-15 + k * 1.4, 0, 18), .7, .5, st)
    c.chest(0, 1, 9, "south", "ruin")
    return c


@wild("ruined_watchtower", "무너진 감시탑", "plains", "forest", "desert", "winter", weight=3)
def ruined_watchtower():
    c = Canvas(12, 24)
    c.ground(9, Mix(("gravel", 2), ("cobblestone", 2), ("grass_block", 3)), rough=1)
    c.cyl(0, 0, 5, -3, 18, OLD_STONE, thick=1.5)
    c.cyl(0, 0, 3.5, 1, 18, "air")
    c.cyl(0, 0, 3.5, 6, 6, Mix(("oak_planks", 5), (None, 2)))
    c.cyl(0, 0, 3.5, 12, 12, Mix(("oak_planks", 3), (None, 2)))
    c.shape(-7, 6, -7, 7, 19, 7, lambda X, Y, Z: Y > 12 - X * 1.3 + Z * .5 + noise(X, 0, Z) * 2, "air")
    c.box(-1, 1, 3, 1, 3, 6, "air")
    c.box(-3, 1, 0, -3, 12, 0, "ladder[facing=east]")
    for k in range(8):
        c.blob(round(math.cos(k) * 8), 1, round(math.sin(k * 1.3) * 7), 1.6, OLD_STONE, k)
    c.chest(0, 7, -2, "south", "common")
    return c


@wild("airship_wreck", "추락한 비공정", "plains", "desert", "winter", "volcano", weight=1, slope=10)
def airship_wreck():
    c = Canvas(14, 32, 25)
    c.ground(12, Mix(("coarse_dirt", 3), ("gravel", 2)), rough=2, clear=2)
    hull = Mix(("dark_oak_planks", 5), ("spruce_planks", 3), seed=17)
    for z in range(-19, 20):  # the hull, nose down
        w = 6 * math.sqrt(max(0, 1 - (z / 20) ** 2))
        dy = -z * .18
        for x in range(-7, 8):
            if abs(x) <= w:
                low = round(1 + dy + 3.2 * (x / max(w, 1)) ** 2)
                c.set(x, low, z, hull)
                if abs(x) > w - 1.2:
                    c.box(x, low, z, x, round(5 + dy), z, hull)
                else:
                    c.box(x, low + 1, z, x, round(4 + dy), z, "air")
                    if noise(x, 0, z) > .25:
                        c.set(x, round(4 + dy), z, "spruce_planks")
    c.box(0, 4, 2, 0, 19, 2, log("stripped_spruce_log"))
    c.ellipsoid(2, 19, -4, 7, 6, 15, Mix(("white_wool", 3), ("red_wool", 2), (None, 3), seed=9), thick=1.2)
    for z in range(-15, 8, 5):
        c.shape(-8, 10, z, 12, 28, z, lambda X, Y, Z: abs(np.hypot((X - 2) / 7.5, (Y - 19) / 6.5) - 1) < .1, log("stripped_oak_log"))
    for x in (-5, 5):
        for z in (-8, 4):
            c.line((x, 6 - z * .18, z), (x * 1.2, 15, z), .3, .3, "iron_chain[axis=y]")
    c.shape(-6, 3, -21, 6, 13, -20, lambda X, Y, Z: (np.hypot(X, Y - 7) < 4) & ((abs(X) < 1) | (abs(Y - 7) < 1)), "iron_block")
    c.set(0, 5, -8, "smithing_table")
    c.chest(2, 6, -12, "south", "arcane")
    c.chest(-2, 6, -12, "south", "common")
    return c


@wild("floating_isle", "떠 있는 섬의 폐허", "forest", "plains", "winter", "desert", weight=2, slope=12)
def floating_isle():
    c = Canvas(20, 66)
    y0 = 38
    floating_rock(c, 0, y0, 0, 13)
    floating_rock(c, 15, y0 - 9, 8, 3)
    floating_rock(c, -14, y0 - 6, -9, 4)
    c.stamp(round_tower(3, 9, wall=OLD_STONE, trim="chiseled_stone_bricks", roof="purpur", roof_h=9, bell=.8, pane="purple_stained_glass_pane", light=SOUL_HANG, tip=["end_rod[facing=up]"]), -4, y0, -3)
    c.chest(-4, y0 + 1, -4, "south", "arcane")
    for x, z in ((6, 4), (9, 0), (6, -5)):
        c.box(x, y0 + 1, z, x, y0 + 3 + x % 4, z, "quartz_pillar[axis=y]")
    c.tree(3, 6, 5, "cherry_log", leaves("cherry"), 3, y=y0 + 1)
    c.scatter(-13, -13, 13, 13, .2, Mix(("short_grass", 4), ("pink_petals", 2), ("allium", 1)), y=y0 + 1)
    c.box(12, y0 - 20, 0, 12, y0 - 1, 0, None)
    x = 13  # a waterfall and a ladder of vines
    c.set(0, y0, 12, "water")
    for y in range(1, y0 + 1):
        c.set(-12, y, 4, "oak_planks" if y % 4 == 0 else "stripped_oak_log[axis=y]")
        c.set(-12, y, 5, "ladder[facing=south]")
    c.box(-12, -3, 4, -12, 0, 4, "cobblestone")
    crystal(c, 0, y0 - 17, 0, -6, block="amethyst_block", tip="amethyst_cluster[facing=down]", r=1.6)
    return c


@wild("meteor", "별이 떨어진 자리", *ALL, weight=2)
def meteor():
    c = Canvas(17, 12, down=9)
    crust = Mix(("coarse_dirt", 3), ("cobbled_deepslate", 2), ("basalt", 2), ("magma_block", .4), seed=18)
    c.cyl(0, 0, 15, 0, 0, crust)
    c.ellipsoid(0, 1, 0, 14, 8, 14, "deepslate", ymax=0)
    c.ellipsoid(0, 2, 0, 12.5, 7.5, 12.5, crust, ymax=0)
    c.ellipsoid(0, 3, 0, 11.5, 7, 11.5, "air", ymax=5)
    c.cyl(0, 0, 13, 1, 4, "air")
    for k in range(18):
        a = k * .35 + noise(k, 0, 0) * .2
        c.blob(math.cos(a) * 14, 0, math.sin(a) * 14, 1.6 + noise(k, 1, 0), crust, k, only=None)
    c.ellipsoid(0, -3, 0, 3.4, 3, 3.4, Mix(("obsidian", 3), ("crying_obsidian", 2), ("amethyst_block", 2), ("raw_iron_block", 1)))
    for x, z in ring(3, 5):
        crystal(c, x, -2, z, 4, (x * .7, z * .7), r=.8)
    c.chest(0, -4 + 5, 0, "south", "arcane")
    return c


# --- forest


@wild("elf_waystation", "엘프의 나무 위 초소", "forest", weight=3)
def elf_waystation():
    c = Canvas(18, 38)
    bark = Mix(("oak_wood[axis=y]", 8), ("moss_block", 1), ("dark_oak_wood[axis=y]", 2))
    for k, (x, z, h) in enumerate(((-7, -5, 24), (8, -3, 21), (0, 9, 26))):
        c.line((x, -3, z), (x, h, z), 2.2, 1.4, bark)
        for j in range(4):
            a = j * 1.57 + k
            c.curve([(x, 2, z), (x + math.cos(a) * 3, 1, z + math.sin(a) * 3), (x + math.cos(a) * 5, -2, z + math.sin(a) * 5)], 1.1, .5, bark, steps=4)
        c.blob(x, h + 3, z, 7, Mix((leaves("oak"), 6), (leaves("azalea_leaves"), 2), (leaves("flowering_azalea_leaves"), 1)), k, .6)
        c.cyl(x, z, 5, 11 + k, 11 + k, "birch_planks", only="empty")
        c.cyl(x, z, 5, 12 + k, 12 + k, "birch_fence", thick=1, only="empty")
        c.put(x + 3, 12 + k, z, "lantern[hanging=false]", only="empty")
    bridge(c, (-3, 11, -5), (4, 12, -3), 1, "birch", "birch_fence", 0)
    bridge(c, (7, 12, 1), (3, 13, 6), 1, "birch", "birch_fence", 0)
    c.cyl(0, 9, 4, 17, 17, "waxed_weathered_cut_copper", thick=3)
    c.box(-7, 1, -2, -7, 11, -2, "ladder[facing=south]")
    c.box(-7, 1, -3, -7, 11, -3, "stripped_birch_log[axis=y]")
    c.chest(0, 14, 5, "north", "elven", "barrel")
    return c


@wild("treehouse_village", "숲지기의 나무집", "forest", weight=2)
def treehouse_village():
    c = Canvas(19, 34)
    bark = "dark_oak_wood[axis=y]"
    spots = ((-9, 0, 9), (8, -7, 11), (6, 9, 8))
    for k, (x, z, y) in enumerate(spots):
        c.line((x, -3, z), (x, y + 14, z), 1.8, 1.2, bark)
        c.blob(x, y + 15, z, 6, leaves("dark_oak"), k, .6)
        c.box(x - 4, y, z - 4, x + 4, y, z + 4, "spruce_planks")
        c.walls(x - 4, y + 1, z - 4, x + 4, y + 1, z + 4, "spruce_fence")
        c.walls(x - 3, y + 1, z - 3, x + 3, y + 4, z + 3, "stripped_oak_wood[axis=y]")
        for d, (dx, dz) in DIRS.items():
            c.box(x + dx * 3, y + 2, z + dz * 3, x + dx * 3, y + 2, z + dz * 3, "glass_pane")
        c.door(x, y + 1, z + 3, "south", "spruce")
        c.set(x, y + 1, z + 4, "air")
        c.hip(x - 3, z - 3, x + 3, z + 3, y + 5, "dark_oak", 1)
        c.line((x, y, z), (x, y + 14, z), 1, 1, bark)
        c.bed(x + 2, y + 1, z - 1, "north", "green")
        c.set(x - 2, y + 4, z, HANG)
    c.chest(-11, 10, -2, "east", "elven", "barrel")
    bridge(c, (-5, 9, 0), (4, 11, -7), 2, "spruce", "spruce_fence", 0)
    bridge(c, (8, 11, -3), (6, 8, 5), 1, "spruce", "spruce_fence", 0)
    c.box(-9, 1, 4, -9, 8, 4, "stripped_oak_log[axis=y]")
    c.box(-9, 1, 5, -9, 9, 5, "ladder[facing=south]")
    return c


@wild("witch_hut", "늪 마녀의 오두막", "forest", weight=3)
def witch_hut():
    c = Canvas(14, 26)
    c.ground(11, Mix(("mud", 3), ("podzol", 3), ("moss_block", 2), ("coarse_dirt", 1)), rough=1.5)
    c.cyl(-6, 6, 3, 0, 0, "water")
    c.cyl(-6, 6, 3, -1, -1, "mud")
    for x in (-3, 3):
        for z in (-3, 3):
            c.line((x, 4, z), (x * 1.5, -2, z * 1.5), .7, .9, "dark_oak_wood[axis=y]")
    c.box(-4, 4, -4, 4, 4, 4, "dark_oak_planks")
    c.walls(-4, 5, -4, 4, 8, 4, Mix(("dark_oak_planks", 4), ("spruce_planks", 2), ("mangrove_planks", 1)))
    c.box(-3, 5, -3, 3, 8, 3, "air")
    c.door(0, 5, 4, "south", "dark_oak")
    for x in (-4, 4):
        c.box(x, 6, -1, x, 7, 1, "purple_stained_glass_pane")
    for i in range(16):  # a crooked hat of a roof
        r = 6.4 * (1 - i / 16) ** 1.4
        c.cyl(max(0, i - 7) * .35, 0, r, 9 + i, 9 + i, Mix(("purple_terracotta", 3), ("dark_oak_planks", 2)), thick=2 if i < 13 else 0)
    c.set(0, 5, -2, "water_cauldron[level=3]")
    c.set(-2, 5, -2, "brewing_stand[has_bottle_0=true,has_bottle_1=true,has_bottle_2=false]")
    c.set(0, 8, 0, SOUL_HANG)
    c.chest(3, 5, -3, "south", "arcane")
    for i in range(4):
        c.box(-1, 4 - i, 5 + i, 1, 4 - i, 5 + i, stair("dark_oak", "north"))
    c.scatter(-12, -12, 12, 12, .16, Mix(("red_mushroom", 2), ("brown_mushroom", 2), ("fern", 2)), on=("podzol", "moss_block", "mud"))
    return c


def big_mushroom(c, x, z, h, r, cap="red_mushroom_block", spots=True, y=0, seed=0):
    c.line((x, y - 2, z), (x, y + h, z), 1.3 if r > 4 else .6, 1.0 if r > 4 else .5, "mushroom_stem")
    c.ellipsoid(x, y + h, z, r, r * .75, r, Mix((cap, 6), ("bone_block[axis=y]" if spots else cap, 1), seed=seed), ymin=y + h)
    if r > 2:
        c.ellipsoid(x, y + h, z, r - 1, r * .75 - 1, r - 1, "air", ymin=y + h)
        c.cyl(x, z, r - 1, y + h, y + h, "mushroom_stem", thick=1.2)
        c.box(x, y + h, z, x, y + round(h + r * .6), z, "mushroom_stem")
        c.put(x + 1, y + h + 1, z, "shroomlight")


@wild("mushroom_village", "요정의 버섯 마을", "forest", weight=3)
def mushroom_village():
    c = Canvas(20, 26)
    c.ground(17, Mix(("mycelium", 3), ("moss_block", 3), ("grass_block", 3)), rough=1.5)
    for k, (x, z, r) in enumerate(((-9, -5, 4), (8, -8, 4), (9, 7, 4), (-6, 9, 3))):
        c.cyl(x, z, r - 1, -1, 5, "mushroom_stem", thick=1)
        c.cyl(x, z, r - 2, 1, 5, "air")
        c.cyl(x, z, r - 2, 0, 0, "birch_planks")
        cap = ("red_mushroom_block", "brown_mushroom_block", "red_wool", "purple_wool")[k]
        c.ellipsoid(x, 6, z, r + 2, r, r + 2, Mix((cap, 7), ("white_wool", 1), seed=k), thick=1.4, ymin=5)
        c.ellipsoid(x, 6, z, r - 1, r - 1, r - 1, "air", ymin=6)
        c.set(x, 6 + r - 2, z, HANG)
        f = "south" if z < 0 else "north"
        s = 1 if z < 0 else -1
        c.door(x, 1, z + s * (r - 1), f, "birch")
        c.set(x + (r - 1), 3, z, "yellow_stained_glass")
        c.set(x - (r - 1), 3, z, "yellow_stained_glass")
        c.set(x + 1, 1, z, "potted_red_mushroom")
        c.path([(x, z + s * r), (0, 0)], 2, "dirt_path")
    big_mushroom(c, 0, -14, 13, 6, seed=3)
    big_mushroom(c, -14, 3, 9, 4, "brown_mushroom_block", False)
    big_mushroom(c, 15, 0, 7, 3, seed=5)
    c.cyl(0, 0, 3, 0, 0, "mossy_cobblestone")
    c.cyl(0, 0, 2, 0, 0, "water")
    c.chest(-9, 1, -6, "south", "elven", "barrel")
    c.scatter(-18, -18, 18, 18, .2, Mix(("red_mushroom", 2), ("brown_mushroom", 1), ("short_grass", 3), ("firefly_bush", 1), ("lily_of_the_valley", 1)), on=("mycelium", "moss_block", "grass_block"))
    return c


@wild("spider_nest", "거대 거미의 둥지", "forest", "volcano", weight=2)
def spider_nest():
    c = Canvas(18, 26, down=8)
    c.ground(14, Mix(("podzol", 3), ("coarse_dirt", 3), ("gravel", 1)), rough=2)
    trunks = [(-10, -6), (9, -9), (11, 6), (-7, 10), (0, -13)]
    for k, (x, z) in enumerate(trunks):
        c.line((x, -2, z), (x * .75, 19, z * .75), 1.6, .8, "dark_oak_wood[axis=y]")
        for j in range(3):
            c.curve([(x * .8, 14, z * .8), (x * .8 + math.cos(j * 2 + k) * 4, 17, z * .8 + math.sin(j * 2 + k) * 4)], .8, .4, "dark_oak_wood[axis=y]")
    for p in range(5):  # webs between the trunks
        a, b = trunks[p], trunks[(p + 1) % 5]
        for y in (7, 10, 13):
            c.line((a[0] * .85, y, a[1] * .85), (b[0] * .85, y, b[1] * .85), .4, .4, Mix(("cobweb", 3), ("white_wool", 1)), only="empty")
        c.line((a[0] * .85, 11, a[1] * .85), (0, 9, 0), .5, .5, Mix(("cobweb", 3), ("white_wool", 1)), only="empty")
    c.ellipsoid(0, 9, 0, 4, 3, 4, Mix(("white_wool", 3), ("cobweb", 2)))
    for k, (x, z) in enumerate(ring(7, 6)):
        c.ellipsoid(round(x), 1, round(z), 1, 2, 1, Mix(("white_wool", 2), ("cobweb", 1)))
    c.ellipsoid(0, -3, 0, 5, 3, 5, "air")
    c.cyl(0, 0, 4, -7, -7, "coarse_dirt")
    c.cyl(0, 0, 5, -8, -8, "stone")
    c.scatter(-5, -5, 5, 5, .3, "cobweb", on=("coarse_dirt",), y=-6)
    c.chest(0, -6, 3, "north", "ruin")
    c.box(3, -6, 0, 3, 0, 0, "dirt")
    c.box(2, -6, 0, 2, 0, 0, "ladder[facing=west]")
    return c


@wild("dryad_grove", "드라이어드의 정원", "forest", weight=3)
def dryad_grove():
    c = Canvas(18, 24)
    c.ground(16, MOSSY, rough=1.5)
    c.cyl(0, 0, 6, -2, 0, "moss_block")
    c.cyl(0, 0, 5, -1, 0, "water")
    c.cyl(0, 0, 2, -1, 0, "moss_block")
    bark = "cherry_wood[axis=y]"
    c.curve([(0, 0, 0), (1, 5, 1), (-1, 9, 0), (1, 13, 0)], 1.8, .9, bark)
    for k in range(5):
        a = k * 1.257
        c.curve([(0, 9, 0), (math.cos(a) * 4, 12, math.sin(a) * 4), (math.cos(a) * 7, 12, math.sin(a) * 7)], .9, .4, bark, steps=5)
        c.blob(math.cos(a) * 7, 13, math.sin(a) * 7, 4, leaves("cherry"), k, .6)
    c.blob(1, 15, 0, 5, leaves("cherry"), 7, .7)
    for x, z in ring(12, 6, .3):  # living arches
        x2, z2 = x * 1.0 - z * .45, z * 1.0 + x * .45
        c.curve([(x, -1, z), (x, 4, z), ((x + x2) / 2, 6, (z + z2) / 2), (x2, 4, z2), (x2, -1, z2)], .7, .7, Mix(("mangrove_roots", 1), ("oak_wood[axis=y]", 3)), steps=6)
        c.blob((x + x2) / 2, 6, (z + z2) / 2, 1.6, leaves("flowering_azalea_leaves"), 1)
    c.chest(0, 1, 2, "south", "elven")
    c.scatter(-17, -17, 17, 17, .35, Mix(("pink_petals", 3), ("short_grass", 3), ("lily_of_the_valley", 1), ("peony[half=lower]", 0.0001), ("blue_orchid", 1), ("spore_blossom", .0001)), on=("moss_block", "grass_block"))
    return c


@wild("vampire_manor", "흡혈귀의 저택", "forest", "winter", weight=1)
def vampire_manor():
    c = Canvas(24, 40, 22)
    c.pad(-20, -16, 20, 18, Mix(("coarse_dirt", 2), ("podzol", 2), ("gravel", 1)), clear=5)
    c.walls(-20, 1, -16, 20, 1, 18, "polished_blackstone_brick_wall")
    c.walls(-20, 2, -16, 20, 3, 18, "iron_bars")
    c.box(-2, 1, 18, 2, 4, 18, "air")
    c.path([(0, 18), (0, 4)], 4, "polished_blackstone_bricks")
    main = house(19, 13, 6, base="polished_blackstone_bricks", post="dark_oak_log", wall=DEEP, roof="deepslate_tile", floor="dark_oak_planks", door="dark_oak", pane="red_stained_glass_pane", floors=2, light=SOUL_HANG, steep=True, chimney=False, bed="black")
    c.stamp(main, 0, 0, -6)
    c.stamp(round_tower(5, 22, wall=DEEP, trim="polished_blackstone", roof="deepslate_tile", roof_h=15, bell=.4, pane="red_stained_glass_pane", light=SOUL_HANG, door="dark_oak", tip=["iron_bars"], floor="dark_oak_planks"), -13, 0, -8)
    c.stamp(house(9, 11, 5, base="polished_blackstone_bricks", post="dark_oak_log", wall=DEEP, roof="deepslate_tile", floor="dark_oak_planks", door="dark_oak", pane="red_stained_glass_pane", light=SOUL_HANG, steep=True, inside="library", axis="z", chimney=False), 13, 0, -5)
    c.box(-1, 1, -11, 1, 1, -10, "polished_blackstone")
    c.box(-1, 2, -11, 1, 2, -10, "dark_oak_slab[type=bottom]")
    c.chest(4, 7, -11, "south", "tomb")
    for x, z in ((-12, 9), (12, 9), (-7, 14), (8, 14)):
        c.tree(x, z, 6, "dark_oak_log", Mix((leaves("dark_oak"), 1), (None, 3)), 3, seed=x + 20)
    for x in (-3, 3):
        c.lamp(x, 1, 14, "polished_blackstone_brick_wall", 2, "soul_lantern[hanging=false]")
    return c


# --- plains


@wild("windmill", "들판의 풍차", "plains", weight=3)
def windmill():
    c = Canvas(16, 34, 14)
    c.ground(11, YARD, rough=1)
    for y in range(-3, 18):
        r = 5.6 - y * .1
        c.cyl(0, 0, r, y, y, "cobblestone" if y < 4 else Mix(("white_terracotta", 6), ("calcite", 2)), thick=1.4)
        if y > 0:
            c.cyl(0, 0, r - 1.4, y, y, "air" if y % 6 else "spruce_planks")
    c.cyl(0, 0, 4, 0, 0, "spruce_planks")
    c.spire(0, 0, 4.6, 18, 7, "dark_oak")
    c.door(0, 1, 5, "south", "spruce")
    c.set(0, 1, 4, "air")
    c.set(0, 2, 4, "air")
    c.box(-3, 1, 0, -3, 17, 0, "ladder[facing=east]")
    c.box(-4, 1, 0, -4, 17, 0, "cobblestone")
    c.box(0, 16, 4, 0, 16, 8, log("stripped_dark_oak_log", "z"))
    for dx, dy, wx, wy in ((1, 1, -1, 1), (-1, 1, -1, -1), (-1, -1, 1, -1), (1, -1, 1, 1)):  # sails
        for i in range(1, 12):
            c.set(dx * i, 16 + dy * i, 8, "spruce_fence" if i < 2 else "stripped_oak_wood[axis=y]")
            if i > 2:
                c.put(dx * i + wx, 16 + dy * i, 8, "white_wool", only="empty")
                c.put(dx * i + wx * 2, 16 + dy * i, 8, "white_wool", only="empty")
    c.set(1, 1, 0, "grindstone[face=floor,facing=east]")
    c.chest(2, 1, -2, "south", "common", "barrel")
    for x, z in ((8, 4), (8, 5), (9, 4), (-8, 5)):
        c.set(x, 1, z, "hay_block[axis=x]")
    return c


@wild("farmstead", "농장", "plains", weight=4)
def farmstead():
    c = Canvas(22, 18, 18)
    c.pad(-19, -15, 19, 15, YARD)
    c.stamp(house(9, 7, 4, wall="white_terracotta", roof="spruce"), -11, 0, -8)
    barn = house(11, 9, 6, base="cobblestone", post="stripped_spruce_log", wall="red_terracotta", roof="dark_oak", floor="coarse_dirt", chimney=False, inside=None, axis="z")
    barn.box(-1, 1, 4, 1, 4, 4, "air")
    barn.box(-4, 1, -3, -2, 3, -1, "hay_block[axis=x]")
    barn.chest(4, 1, -3, "west", "common", "barrel")
    c.stamp(barn, 9, 0, -7)
    for x0, crop in ((-17, "wheat[age=7]"), (-7, "carrots[age=7]"), (3, "potatoes[age=7]"), (12, "beetroots[age=3]")):
        c.box(x0, 0, 3, x0 + 6, 0, 13, "farmland[moisture=7]")
        c.box(x0, 1, 3, x0 + 6, 1, 13, crop)
        c.box(x0 + 3, 0, 3, x0 + 3, 0, 13, "water")
        c.box(x0 + 3, 1, 3, x0 + 3, 1, 13, "air")
    c.set(-1, 1, 8, "oak_fence")
    c.set(-1, 2, 8, "hay_block[axis=y]")
    c.set(-1, 3, 8, "carved_pumpkin[facing=south]")
    c.stamp(well(), -1, 0, -7)
    return c


@wild("roadside_inn", "길가의 여관", "plains", "forest", weight=3)
def roadside_inn():
    c = Canvas(19, 26, 16)
    c.pad(-16, -12, 16, 13, YARD, clear=5)
    c.path([(-16, 11), (16, 11)], 3, ROAD)
    c.stamp(house(15, 11, 5, wall="white_terracotta", roof="brick", floors=2, bed="blue"), -3, 0, -3)
    c.stamp(house(9, 9, 4, wall="calcite", post="spruce_log", roof="brick", axis="z", chimney=False, inside=None), 10, 0, -4)
    for x in (8, 10, 12):
        c.set(x, 1, -7, "barrel[facing=up,open=false]")
        c.set(x, 2, -7, "barrel[facing=up,open=false]")
    for x in (-6, -2, 2):
        c.set(x, 1, 6, "oak_fence")
        c.set(x, 2, 6, "oak_pressure_plate[powered=false]")
        c.set(x - 1, 1, 6, stair("oak", "west"))
        c.set(x + 1, 1, 6, stair("oak", "east"))
    for x in (-14, 14):
        c.lamp(x, 1, 9)
    c.box(10, 1, 6, 14, 1, 6, "hay_block[axis=x]")
    c.chest(-9, 1, -3, "east", "common")
    return c


@wild("imperial_watchtower", "제국 감시탑", "plains", weight=3)
def imperial_watchtower():
    c = Canvas(12, 28)
    c.ground(9, PAVED, rough=.5)
    c.stamp(round_tower(4, 17, wall=STONE, battlement=True, trim="polished_andesite"), 0, 0, 0)
    c.cyl(0, 0, 8, 1, 2, "cobblestone_wall", thick=1)
    c.box(-1, 1, 7, 1, 2, 9, "air")
    for f, (dx, dz) in DIRS.items():
        c.banner(dx * 5, 12, dz * 5, f, "red")
        c.set(dx * 4, 12, dz * 4, "stone_bricks")
    c.set(0, 18, 0, "campfire[lit=true,signal_fire=true]")
    c.chest(1, 13, -1, "south", "imperial")
    return c


@wild("border_fort", "제국 국경 요새", "plains", weight=4)
def border_fort():
    c = Canvas(22, 24)
    c.pad(-18, -18, 18, 18, PAVED, clear=6)
    c.walls(-16, -2, -16, 16, 8, 16, STONE)
    c.walls(-15, 7, -15, 15, 7, 15, "spruce_planks")
    c.walls(-14, 7, -14, 14, 7, 14, "spruce_planks")
    c.merlons(-16, -16, 16, 16, 9, "stone_bricks")
    for x in (-16, 16):
        for z in (-16, 16):
            c.stamp(round_tower(4, 12, wall=STONE, battlement=True, trim="polished_andesite"), x, 0, z, 0 if z < 0 else 2)
    c.box(-2, 1, 16, 2, 5, 16, "air")
    c.box(-2, 6, 16, 2, 6, 16, "iron_bars")
    for x in (-4, 4):
        c.banner(x, 6, 17, "south", "red")
    c.stamp(house(13, 9, 5, base="stone_bricks", wall="stone_bricks", roof="deepslate_tile", pane="iron_bars", inside="forge"), 0, 0, -8)
    c.stamp(house(7, 9, 4, wall="white_terracotta", roof="brick", axis="z"), -10, 0, 5, 3)
    c.stamp(tent(5, 7, "red_wool", loot="imperial"), 9, 0, 4, 1)
    for y in range(1, 8):
        c.set(13, y, y - 6, stair("stone_brick", "south"))
        c.box(13, 0, y - 6, 13, y - 1, y - 6, "stone_bricks")
        c.box(13, y + 1, y - 6, 13, y + 3, y - 6, "air")
    for z in (8, 11):
        c.set(3, 1, z, "oak_fence")
        c.set(3, 2, z, "target")
    return c


@wild("hobbit_burrows", "언덕 난쟁이의 굴집", "plains", weight=5)
def hobbit_burrows():
    c = Canvas(22, 16, 16)
    c.pad(-19, -12, 19, 13, "grass_block", clear=2)
    for k, (x, r) in enumerate(((-12, 7), (1, 8), (14, 6))):
        c.ellipsoid(x, 0, -4, r, r * .8, 8, "dirt", ymin=0)
        c.shape(x - 9, 1, -13, x + 9, 9, 6, lambda X, Y, Z: (((X - x) / (r + .3)) ** 2 + (Y / (r * .8 + .3)) ** 2 + ((Z + 4) / 8.3) ** 2 <= 1) & (((X - x) / (r + .3)) ** 2 + ((Y + 1) / (r * .8 + .3)) ** 2 + ((Z + 4) / 8.3) ** 2 > 1), "grass_block")
        c.ellipsoid(x, 1, -5, r - 2, r * .8 - 2, 5, "air", ymin=1)
        c.shape(x - r, 0, -10, x + r, 0, 0, lambda X, Y, Z: ((X - x) / (r - 2)) ** 2 + ((Z + 5) / 5) ** 2 <= 1.2, "oak_planks")
        c.box(x - 3, 1, 1, x + 3, 4, 4, "air")
        c.box(x - 3, 0, 1, x + 3, 5, 1, "stripped_oak_wood[axis=y]")
        c.box(x - 2, 1, 0, x + 2, 3, 0, "air")
        c.shape(x - 3, 0, 1, x + 3, 5, 1, lambda X, Y, Z: np.hypot(X - x, Y - 2) <= 1.6, ("green_concrete", "yellow_concrete", "blue_concrete")[k])
        c.door(x, 1, 1, "south", "spruce")
        for d in (-2, 2):
            c.set(x + d, 3, 1, "yellow_stained_glass")
            c.set(x + d, 1, 2, ("poppy", "cornflower")[k % 2])
        c.box(x + r // 2, round(r * .6), -5, x + r // 2, round(r * .8) + 2, -5, "bricks")
        c.set(x + r // 2, round(r * .8) + 3, -5, "campfire[lit=true,signal_fire=false]")
        c.set(x, max(2, round(r * .8) - 2), -5, HANG)
        c.bed(x - 2, 1, -5, "north", ("green", "yellow", "blue")[k])
        c.path([(x, 2), (x, 9)], 2, "dirt_path")
    c.chest(3, 1, -6, "west", "common", "barrel")
    c.path([(-19, 10), (19, 10)], 3, "dirt_path")
    c.scatter(-19, -12, 19, 13, .1, Mix(("dandelion", 1), ("poppy", 1), ("short_grass", 4), ("oxeye_daisy", 1)))
    return c


@wild("broken_aqueduct", "무너진 수도교", "plains", "desert", weight=2, slope=12)
def broken_aqueduct():
    c = Canvas(30, 22, 6)
    for k, x in enumerate(range(-26, 27, 9)):
        h = (15, 15, 15, 8, 15, 5, 11)[k % 7]
        c.box(x - 1, -6, -2, x + 1, h, 2, OLD_STONE)
        c.box(x - 2, -6, -3, x + 2, 1, 3, OLD_STONE)
    for a, b in ((-26, -17), (-17, -8)):
        c.shape(a, 9, -2, b, 15, 2, lambda X, Y, Z: np.hypot(X - (a + b) / 2, (Y - 9)) > 3.6, OLD_STONE)
        c.box(a - 1, 16, -2, b + 1, 16, 2, "stone_bricks")
        c.box(a - 1, 17, -2, b + 1, 17, 2, Mix(("stone_bricks", 4), ("mossy_stone_bricks", 2), (None, 1)))
        c.box(a - 1, 17, -1, b + 1, 17, 1, "air")
    for k in range(10):
        c.blob(-4 + k * 3.2, 1, (k * 5 % 7) - 3, 1.7, OLD_STONE, k)
    c.chest(-8, 17, 0, "south", "ruin")
    return c


@wild("merchant_caravan", "떠돌이 상단", "plains", "desert", "forest", weight=3)
def merchant_caravan():
    c = Canvas(17, 10, 12)
    c.ground(11, YARD, rough=1)
    for k, (x, z) in enumerate(((-9, -3), (0, -6), (9, -2))):
        col = ("red", "blue", "yellow")[k]
        c.box(x - 1, 2, z - 3, x + 1, 2, z + 2, "spruce_planks")
        for dx in (-2, 2):
            for dz in (-2, 1):
                c.set(x + dx, 1, z + dz, "spruce_trapdoor[facing=%s,half=bottom,open=true]" % ("west" if dx > 0 else "east"))
                c.set(x + (dx > 0) - (dx < 0), 1, z + dz, "spruce_fence")
        for dx in (-1, 1):
            c.box(x + dx * 2, 3, z - 3, x + dx * 2, 4, z + 2, f"{col}_wool" if dx > 0 else "white_wool")
        c.box(x - 1, 5, z - 3, x + 1, 5, z + 2, f"{col}_wool")
        c.set(x, 3, z - 2, "chest[facing=south]") if k != 1 else c.chest(x, 3, z - 2, "south", "common")
        c.set(x, 3, z, "barrel[facing=up,open=false]")
        c.box(x, 2, z + 3, x, 2, z + 5, "spruce_fence")
    c.set(0, 1, 5, FIRE)
    c.stamp(stall("green"), -8, 0, 7, 2)
    c.set(4, 1, 6, "hay_block[axis=x]")
    return c


@wild("griffin_nest", "그리핀의 바위 둥지", "plains", "winter", weight=2, slope=12)
def griffin_nest():
    c = Canvas(14, 34)
    rock = Mix(("stone", 5), ("andesite", 3), ("cobblestone", 1), seed=19)
    c.curve([(0, -4, 0), (2, 8, 1), (-1, 17, 0), (0, 24, 0)], 7.5, 5, rock)
    c.curve([(8, -3, 4), (7, 4, 4), (5, 9, 3)], 4, 1.5, rock)
    c.cyl(0, 0, 7, 25, 25, rock)
    c.cyl(0, 0, 7, 26, 27, Mix(("mangrove_roots[waterlogged=false]", 3), ("stripped_oak_wood[axis=y]", 2), ("hay_block[axis=x]", 2)), thick=2)
    c.cyl(0, 0, 5, 26, 26, "hay_block[axis=y]")
    for x, z in ((1, 1), (-1, 0), (0, -2)):
        c.box(x, 27, z, x, 28, z, ("white_concrete", "calcite", "smooth_quartz")[x + 1])
    c.chest(-3, 27, 2, "east", "ruin")
    for k in range(50):  # a rough stair up the rock
        a = k * .32
        y = 1 + k // 2
        c.put(round(1 + math.cos(a) * 8), y, round(math.sin(a) * 8), "cobblestone_slab[type=%s]" % ("top" if k % 2 else "bottom"), only="empty")
        c.put(round(1 + math.cos(a) * 7), y, round(math.sin(a) * 7), "cobblestone_slab[type=%s]" % ("top" if k % 2 else "bottom"), only="empty")
    return c


@wild("orc_camp", "오크 마을", "plains", "volcano", weight=4)
def orc_camp():
    c = Canvas(28, 22)
    c.ground(25, Mix(("coarse_dirt", 5), ("dirt_path", 2), ("packed_mud", 2), ("gravel", 1)), rough=1)
    palisade(c, 24, 5, (math.pi / 2,), gap=4)
    hall = hut(6, "packed_mud", Mix(("brown_wool", 4), ("spruce_planks", 2), ("brown_terracotta", 2)), 4, "stripped_spruce_log", loot="orc", fire=True, tall=.9)
    c.stamp(hall, 0, 0, -11)
    for x in (-1, 1):
        c.curve([(x * 4, 5, -4), (x * 7, 9, -4), (x * 5, 13, -4)], .9, .3, BONE)
    lots(c, [orc_hut], ring(15, 7, .35), ground=("coarse_dirt", "dirt_path", "packed_mud", "gravel"), seed=5)
    c.cyl(0, 3, 2, 0, 0, "cobblestone")
    c.set(0, 1, 3, FIRE)
    c.box(-3, 1, 3, -3, 3, 3, "spruce_fence")
    c.box(3, 1, 3, 3, 3, 3, "spruce_fence")
    c.box(-3, 4, 3, 3, 4, 3, log("stripped_spruce_log", "x"))
    c.stamp(orc_tower(), 9, 0, 19, 2)
    c.stamp(totem(8), -7, 0, 17)
    c.stamp(totem(6, color="black"), 6, 0, -2)
    return c


# --- volcano


@wild("demon_gate", "마계의 문", "volcano", weight=2, foundation="blackstone")
def demon_gate():
    c = Canvas(16, 28)
    c.ground(13, ASH, "blackstone", "deepslate", rough=1.5)
    c.cyl(0, 0, 9, 0, 0, "polished_blackstone_bricks")
    c.cyl(0, 0, 7, 0, 0, "magma_block", thick=1)
    c.box(-8, 1, -2, 8, 1, 2, "polished_blackstone")
    c.shape(-9, 2, -1, 9, 22, 1, lambda X, Y, Z: (abs(np.hypot(X / 7, (Y - 11) / 9.5) - 1) < .17), Mix(("obsidian", 3), ("crying_obsidian", 2), ("gilded_blackstone", 1)))
    c.shape(-7, 2, 0, 7, 20, 0, lambda X, Y, Z: np.hypot(X / 7, (Y - 11) / 9.5) < .86, "purple_stained_glass")
    for x in (-1, 1):
        c.curve([(x * 7, 14, 0), (x * 12, 18, 0), (x * 11, 25, 0)], 1.3, .3, BONE)
        c.box(x * 9 - 1, 0, 6, x * 9 + 1, 1, 8, "polished_blackstone_bricks")
        c.set(x * 9, 2, 7, "soul_campfire[lit=true]")
    c.set(0, 21, 1, "wither_skeleton_skull[rotation=0]")
    c.chest(0, 1, 5, "south", "demon")
    for x, z in ring(11, 7, .5):
        c.line((x, -1, z), (x * 1.1, 4, z * 1.1), 1, .3, "basalt[axis=y]")
    return c


@wild("dwarf_mine", "드워프 광산", "volcano", "winter", weight=3, foundation="deepslate")
def dwarf_mine():
    c = Canvas(20, 22, down=10)
    c.ground(16, Mix(("gravel", 3), ("cobbled_deepslate", 2), ("tuff", 2)), "tuff", "deepslate", rough=1)
    rock = Mix(("deepslate", 4), ("tuff", 3), ("stone", 2), ("deepslate_iron_ore", .3), ("deepslate_coal_ore", .3), seed=20)
    c.ellipsoid(0, 0, -8, 13, 13, 8, rock, ymin=0)
    c.box(-3, 1, -8, 3, 7, 1, DEEP)
    c.box(-2, 1, -13, 2, 5, 3, "air")
    c.box(-5, 0, 0, 5, 9, 1, DEEP)
    c.box(-2, 1, 0, 2, 6, 1, "air")
    c.ellipsoid(0, 9, 1, 3, 3, 1, "polished_deepslate")
    c.set(0, 9, 2, "gold_block")
    c.box(0, 1, -7, 0, 1, 12, "rail[shape=north_south]")
    c.box(-4, -8, -15, 4, 1, -8, "deepslate", only="empty")
    c.box(-3, -7, -14, 3, 5, -9, "air")
    c.box(-3, -8, -14, 3, -8, -9, "gravel")
    c.box(-3, 0, -9, 3, 0, -9, "spruce_planks")
    c.box(0, -7, -10, 0, 0, -10, "ladder[facing=north]")
    c.box(0, -7, -9, 0, -1, -9, "spruce_planks")
    c.box(-3, -7, -15, 3, -4, -15, Mix(("deepslate_gold_ore", 2), ("deepslate_iron_ore", 2), ("deepslate_diamond_ore", .3), ("deepslate", 3)))
    c.set(2, -4, -12, HANG)
    c.chest(-2, -7, -13, "south", "smith")
    c.stamp(dwarf_house(1), -11, 0, 6, 3)
    for x in (4, 8):
        c.box(x, 1, 8, x, 8, 8, log("stripped_spruce_log"))
    c.box(3, 9, 8, 9, 9, 8, log("stripped_spruce_log", "x"))
    c.box(6, 4, 8, 6, 8, 8, "iron_chain[axis=y]")
    c.set(6, 3, 8, "raw_iron_block")
    c.box(10, 1, 10, 12, 1, 12, "raw_copper_block")
    c.set(11, 2, 11, "raw_iron_block")
    return c


@wild("dwarf_outpost", "드워프 망치 전초기지", "volcano", weight=3, foundation="deepslate")
def dwarf_outpost():
    c = Canvas(18, 26)
    c.ground(15, Mix(("smooth_basalt", 3), ("tuff", 2), ("gravel", 1)), "basalt", "deepslate", rough=1)
    c.box(-5, 0, -13, 5, 15, -3, DEEP)
    c.box(-4, 1, -12, 4, 14, -4, "air")
    for y in (0, 7):
        c.box(-4, y, -12, 4, y, -4, "dark_oak_planks")
    c.box(-6, 15, -14, 6, 15, -2, "polished_deepslate")
    c.merlons(-6, -14, 6, -2, 16, "deepslate_brick_wall")
    c.box(4, 1, -8, 4, 15, -8, "ladder[facing=west]")
    c.door(0, 1, -3, "south", "dark_oak")
    for x in (-3, 3):
        c.box(x, 9, -3, x, 11, -3, "orange_stained_glass_pane")
        c.box(x, 9, -13, x, 11, -13, "orange_stained_glass_pane")
    c.box(-1, 9, -2, 1, 12, -2, "iron_block")  # a hammer for a sign
    c.box(0, 5, -2, 0, 8, -2, "stripped_dark_oak_log[axis=y]")
    c.set(0, 6, -8, HANG)
    c.chest(-3, 8, -11, "south", "smith")
    c.stamp(dwarf_house(1), 9, 0, 7, 1)
    c.stamp(dwarf_house(2), -9, 0, 7, 3)
    c.cyl(0, 6, 2.4, 0, 0, "polished_blackstone_bricks")
    c.cyl(0, 6, 1.3, 0, 0, "lava")
    c.set(3, 1, 3, "anvil[facing=north]")
    return c


@wild("salamander_nest", "도롱뇽 용암 둥지", "volcano", weight=2, foundation="blackstone")
def salamander_nest():
    c = Canvas(16, 16, down=6)
    c.ground(13, ASH, "blackstone", "deepslate", rough=2)
    c.cyl(0, 0, 8, -4, 0, "basalt[axis=y]")
    c.cyl(0, 0, 7, -3, 0, "lava")
    for k in range(16):
        a = k * .393
        h = 3 + int(noise(k, 3, 3) * 6)
        c.line((math.cos(a) * 9.5, -2, math.sin(a) * 9.5), (math.cos(a) * 8, h, math.sin(a) * 8), 1.3, .8, Mix(("basalt[axis=y]", 3), ("magma_block", 1), ("smooth_basalt", 2)))
    c.cyl(0, 0, 3, -3, 0, "magma_block")
    c.cyl(0, 0, 2.5, 0, 0, "netherrack")
    for x, z in ((0, 0), (1, 1), (-1, 1), (0, -1)):
        c.set(x, 1, z, "shroomlight" if x else "red_glazed_terracotta")
    c.box(0, 0, 3, 0, 0, 9, "blackstone")
    c.box(-1, 1, 7, 1, 4, 11, "air")
    c.chest(-1, 1, -1, "south", "demon")
    return c


@wild("fire_shrine", "불의 제단", "volcano", weight=2, foundation="blackstone")
def fire_shrine():
    c = Canvas(14, 22)
    c.ground(11, ASH, "blackstone", "deepslate", rough=1)
    for i in range(4):
        c.box(-8 + i * 2, 1 + i, -8 + i * 2, 8 - i * 2, 1 + i, 8 - i * 2, "red_nether_bricks" if i % 2 else "nether_bricks")
        c.box(-1, 1 + i, 8 - i * 2, 1, 1 + i, 8 - i * 2, stair("nether_brick", "north"))
    c.cyl(0, 0, 1.4, 5, 5, "polished_blackstone")
    c.set(0, 6, 0, "netherrack")
    c.set(0, 7, 0, "fire")
    for x in (-7, 7):
        for z in (-7, 7):
            c.box(x, 1, z, x, 11, z, "red_nether_bricks")
            c.curve([(x, 11, z), (x * .8, 14, z * .8), (x * .3, 16, z * .3)], .8, .5, "nether_bricks")
            c.hang(round(x * .8), 12, round(z * .8), 2)
    c.ellipsoid(0, 17, 0, 1.6, 1.6, 1.6, "shroomlight")
    c.chest(2, 5, 0, "west", "demon")
    return c


@wild("dragon_nest", "용의 둥지", "volcano", "winter", weight=1, slope=12, foundation="blackstone")
def dragon_nest():
    c = Canvas(22, 26, 24)
    rock = Mix(("blackstone", 3), ("basalt[axis=y]", 2), ("deepslate", 3), seed=21)
    c.ground(18, Mix(("gravel", 2), ("blackstone", 2), ("smooth_basalt", 2)), "blackstone", "deepslate", rough=2)
    for k in range(12):
        a = k * .524
        if abs(math.remainder(a - math.pi / 2, 2 * math.pi)) > .6:
            h = 10 + int(noise(k, 1, 7) * 12)
            c.curve([(math.cos(a) * 16, -2, math.sin(a) * 16), (math.cos(a) * 16, h * .6, math.sin(a) * 16), (math.cos(a) * 12, h, math.sin(a) * 12)], 3.6, .8, rock)
    c.cyl(0, 0, 8, 1, 2, Mix(("dark_oak_wood[axis=y]", 2), ("bone_block[axis=x]", 2), ("mangrove_roots[waterlogged=false]", 1)), thick=3)
    c.ellipsoid(0, 1, 0, 5, 2, 5, Mix(("gold_block", 5), ("raw_gold_block", 3), ("emerald_block", .3), ("diamond_block", .1)), ymin=1)
    for x, z, m in ((1, 1, "red_glazed_terracotta"), (-2, 0, "black_glazed_terracotta"), (0, -2, "red_glazed_terracotta")):
        c.box(x, 3, z, x, 4, z, m)
    c.chest(3, 3, -1, "west", "dragon")
    c.chest(-3, 3, -1, "east", "dragon")
    c.stamp(ribs(12, 3), -11, 0, 8, 1)
    return c


# --- winter


@wild("viking_village", "북부인의 긴 집", "winter", weight=6)
def viking_village():
    c = Canvas(26, 24, 22)
    c.ground(20, Mix(("snow_block", 5), ("coarse_dirt", 1), ("gravel", 1)), rough=1.5)
    h = Canvas(9, 22, 15, 3)
    h.box(-5, -2, -11, 5, 0, 11, "cobblestone")
    h.box(-4, 0, -10, 4, 0, 10, "spruce_planks")
    h.walls(-5, 1, -11, 5, 3, 11, "spruce_log[axis=y]")
    h.box(-4, 1, -10, 4, 3, 10, "air")
    h.gable(-5, -11, 5, 11, 4, "dark_oak", 1, "z", "spruce_planks", True)
    for z in (-13, 13):
        for s in (-1, 1):
            h.curve([(s * 1, 15, z * .92), (s * 2, 18, z), (s * 3, 20, z * 1.04)], .5, .3, "stripped_spruce_wood[axis=y]")
    h.door(0, 1, 11, "south", "spruce")
    h.box(-1, 0, -5, 1, 0, 5, "cobblestone")
    for z in (-4, 0, 4):
        h.set(0, 1, z, FIRE)
        h.set(-4, 1, z, stair("spruce", "west"))
        h.set(4, 1, z, stair("spruce", "east"))
    h.chest(0, 1, -10, "south", "frost")
    for x in (-3, 3):
        h.banner(x, 2, 12, "south", "blue")
    c.stamp(h, -5, 0, -5)
    for x, z, t in ((13, -7, 1), (14, 6, 1), (-18, 5, 3)):
        c.stamp(house(7, 9, 3, post="spruce_log", wall="spruce_planks", roof="dark_oak", door="spruce", axis="z", steep=True, chimney=False, bed="light_blue"), x, 0, z, t)
    c.stamp(totem(8, "stripped_dark_oak_log", color="blue"), 6, 0, 12)
    c.box(2, 1, 14, 2, 1, 17, log("spruce_log", "z"))
    return c


@wild("ice_fisher", "얼음 낚시터", "winter", weight=3)
def ice_fisher():
    c = Canvas(14, 12, down=5)
    c.ground(12, "snow_block", rough=1.5)
    c.shape(-12, 0, -12, 12, 0, 12, lambda X, Y, Z: np.hypot(X + 2, Z - 2) <= 7.5, "ice")
    c.shape(-12, -2, -12, 12, -1, 12, lambda X, Y, Z: np.hypot(X + 2, Z - 2) <= 7, "water")
    c.cyl(-2, 2, 1, 0, 0, "water")
    c.stamp(house(5, 5, 3, base="spruce_planks", post="spruce_log", wall="spruce_planks", roof="spruce", door="spruce", chimney=False, inside=None), 7, 0, -6)
    c.chest(8, 1, -7, "south", "frost", "barrel")
    c.set(0, 1, 5, "spruce_stairs[facing=south,half=bottom,shape=straight]")
    c.set(-5, 1, 0, "campfire[lit=true]")
    c.set(-5, 1, 4, "barrel[facing=up,open=false]")
    c.pine(-9, -8, 8)
    c.pine(9, 7, 7)
    return c


@wild("mammoth_bones", "매머드의 무덤", "winter", "desert", weight=2)
def mammoth_bones():
    c = Canvas(18, 20, 24)
    c.stamp(ribs(24, 6, skull=False), 0, 0, -4)
    c.ellipsoid(0, 7, 12, 4, 4.5, 4, BONE)
    for x in (-2, 2):
        c.ellipsoid(x, 7, 15, 1, 1, 2, "air")
        c.curve([(x * 1.2, 5, 15), (x * 3, 2, 19), (x * 3, 4, 23), (x * 1.5, 8, 23)], 1.1, .4, "bone_block[axis=z]")
    c.stamp(tent(5, 7, "brown_wool", "white_wool", loot="common"), -11, 0, -4, 3)
    c.set(-10, 1, 3, FIRE)
    return c


@wild("frozen_ship", "얼어붙은 배", "winter", weight=4)
def frozen_ship():
    c = Canvas(12, 32, 22)
    c.ground(11, Mix(("packed_ice", 3), ("snow_block", 3)), "packed_ice", rough=2)
    hull = Mix(("spruce_planks", 4), ("dark_oak_planks", 2), ("packed_ice", 1), seed=22)
    for z in range(-17, 19):
        w = 5 * min(1, (19 - z) / 9, (z + 24) / 9)
        tilt = .12
        for x in range(-6, 7):
            if abs(x) <= w:
                y0 = round(1 + 4 * (abs(x) / 5.5) ** 2 + max(0, z - 9) * .35 + x * tilt)
                deck = 6 + round(x * tilt)
                c.set(x, y0, z, hull)
                if abs(x) > w - 1:
                    c.box(x, y0, z, x, deck + 1 + (2 if z < -11 else 0), z, hull)
                else:
                    c.box(x, y0 + 1, z, x, deck - 1, z, "air")
                    c.set(x, deck, z, "spruce_planks")
    for z, h in ((-8, 20), (4, 24)):
        c.line((0, 3, z), (2, h, z), .6, .4, "stripped_spruce_wood[axis=y]")
        c.box(-5, h - 6, z, 7, h - 6, z, log("stripped_spruce_log", "x"))
        c.shape(-4, h - 13, z + 1, 6, h - 7, z + 1, lambda X, Y, Z: noise(X, Y, Z) > .35, Mix(("white_wool", 3), ("light_gray_wool", 1), ("snow_block", 1)))
    c.line((0, 8, 17), (0, 12, 21), .5, .3, "stripped_spruce_wood[axis=y]")
    c.chest(0, 2, -6, "south", "frost")
    c.chest(1, 7, -13, "south", "common")
    for k in range(8):
        x = 9 * (1 if k % 2 else -1)
        crystal(c, x, -1, -14 + k * 4, 5 + k % 3 * 2, (1.5 if x > 0 else -1.5, 0), ICE, "snow[layers=1]", 1.6)
    return c


@wild("ice_spire_shrine", "얼음 정령의 제단", "winter", weight=3, foundation="packed_ice")
def ice_spire_shrine():
    c = Canvas(14, 24)
    c.ground(11, Mix(("snow_block", 3), ("packed_ice", 2)), "packed_ice", rough=1.5)
    c.cyl(0, 0, 5, 0, 1, "blue_ice")
    c.cyl(0, 0, 4, 1, 1, "polished_diorite")
    for k in range(7):
        a = k * .898
        if k != 1 and k != 2:
            crystal(c, math.cos(a) * 9, -1, math.sin(a) * 9, 11 + k % 3 * 3, (-math.cos(a) * 4, -math.sin(a) * 4), ICE, "snow[layers=1]", 1.8)
    crystal(c, 0, 4, 0, 5, block=Mix(("light_blue_stained_glass", 2), ("sea_lantern", 1)), tip="end_rod[facing=up]", r=1.3)
    c.chest(0, 2, -3, "south", "frost")
    return c


@wild("hunter_lodge", "사냥꾼의 산장", "winter", "forest", weight=3)
def hunter_lodge():
    c = Canvas(16, 20, 14)
    c.ground(12, Mix(("coarse_dirt", 2), ("podzol", 2), ("gravel", 1)), rough=1)
    c.stamp(house(11, 9, 4, post="stripped_spruce_log", wall="spruce_log[axis=y]", roof="spruce", door="spruce", steep=True, bed="brown"), 0, 0, -3)
    c.set(0, 4, 3, "bone_block[axis=x]")
    for x in (7, 10):
        c.box(x, 1, 5, x, 3, 5, "spruce_fence")
    c.box(7, 4, 5, 10, 4, 5, log("stripped_spruce_log", "x"))
    for x in (8, 9):
        c.box(x, 2, 5, x, 3, 5, "brown_wool")
    c.box(-9, 1, 0, -8, 2, 4, log("spruce_log", "z"))
    c.set(-3, 1, 6, FIRE)
    c.chest(4, 1, -1, "west", "common")
    for x, z in ((-11, -6), (11, -5)):
        c.pine(x, z, 9)
    return c


# --- desert


@wild("nomad_camp", "유목민의 천막촌", "desert", weight=4, foundation="sandstone")
def nomad_camp():
    c = Canvas(18, 14)
    c.ground(15, Mix(("sand", 5), ("coarse_dirt", 1)), "sandstone", "sandstone", rough=1)
    big = Canvas(8, 14, 8, 1)
    big.cyl(0, 0, 5, 1, 3, Mix(("white_wool", 3), ("orange_wool", 1)), thick=1.2)
    big.cyl(0, 0, 3.8, 1, 3, "air")
    for i in range(6):
        big.cyl(0, 0, 6 - i * 1.1, 4 + i, 4 + i, "orange_wool" if i % 2 else "white_wool", thick=1.8)
    big.box(0, 1, 0, 0, 10, 0, "acacia_fence")
    big.box(-1, 1, 4, 1, 3, 5, "air")
    big.set(2, 1, -2, "red_carpet")
    big.chest(-2, 1, -2, "south", "desert")
    c.stamp(big, 0, 0, -7)
    for x, z, col, t in ((-10, 2, "yellow_wool", 3), (10, 3, "cyan_wool", 1), (-5, 10, "red_wool", 2)):
        c.stamp(tent(5, 7, col, "white_wool", "acacia_fence"), x, 0, z, t)
    c.set(0, 1, 3, FIRE)
    c.box(-2, 1, 5, 2, 1, 5, "red_carpet")
    c.stamp(palm(8, 2), 6, 0, 10)
    return c


@wild("small_oasis", "작은 오아시스", "desert", weight=4, foundation="sandstone")
def small_oasis():
    c = Canvas(17, 14, down=5)
    c.ground(14, "sand", "sandstone", "sandstone", rough=1.5)
    c.shape(-13, 0, -13, 13, 0, 13, lambda X, Y, Z: (X / 10) ** 2 + (Z / 8) ** 2 <= 1, "grass_block")
    for y in range(-2, 1):
        c.shape(-13, y, -13, 13, y, 13, lambda X, Y, Z, y=y: (X / (7 + y)) ** 2 + (Z / (5 + y)) ** 2 <= 1, "water")
    for k, (x, z) in enumerate(((-9, -2), (8, -4), (6, 6), (-5, 7), (1, -8))):
        c.stamp(palm(6 + k % 3 * 2, 2 + k % 2, k), x, 0, z, k % 4)
    c.scatter(-12, -12, 12, 12, .35, Mix(("short_grass", 5), ("fern", 2), ("blue_orchid", 1), ("bush", 2)))
    c.chest(9, 1, 2, "west", "desert", "barrel")
    return c


@wild("sandworm_bones", "모래벌레의 해골", "desert", weight=2, slope=10, foundation="sandstone")
def sandworm_bones():
    c = Canvas(20, 26, 30, down=6)
    path = [(-10, -6, -26), (-9, 6, -20), (-4, 13, -11), (3, 12, -2), (6, 7, 6)]
    pts = c.curve(path, 1.0, 1.4, "bone_block[axis=z]")
    for k, p in enumerate(pts[4:-2:3]):
        for s in (-1, 1):
            c.curve([tuple(p), (p[0] + s * 4.5, p[1] - 1, p[2] - s), (p[0] + s * 5, p[1] - 5, p[2] - s), (p[0] + s * 2, p[1] - 9, p[2] - s)], .5, .4, BONE, steps=5)
    c.curve([(6, 6, 6), (6, 5, 12), (6, 4, 19)], 4.6, 5.6, "bone_block[axis=z]")
    c.curve([(6, 5, 11), (6, 4, 21)], 3, 4.4, "air")
    c.box(0, 0, 8, 12, 0, 20, "sand")
    for x, z in ((3, 19), (6, 20), (9, 19)):
        c.set(x, 8, z, "pointed_dripstone[thickness=tip,vertical_direction=down]")
        c.set(x, 1, z, "pointed_dripstone[thickness=tip,vertical_direction=up]")
    c.cyl(-3, 8, 2, -1, 0, "sandstone")
    c.chest(-3, 1, 8, "south", "desert")
    return c


@wild("lone_sphinx", "모래에 묻힌 스핑크스", "desert", weight=2, foundation="sandstone")
def lone_sphinx():
    c = Canvas(14, 24, 24)
    c.pad(-9, -18, 9, 18, Mix(("sand", 2), ("smooth_sandstone", 2)), "sandstone", "sandstone", clear=3)
    c.ellipsoid(0, 4, -5, 7, 6, 12, SAND)
    c.box(-6, 0, -16, 6, 4, -8, SAND)
    for x in (-5, 5):
        c.box(x - 1, 1, 2, x + 1, 3, 17, SAND)
        c.box(x - 1, 1, 16, x + 1, 2, 18, "smooth_sandstone")
    c.box(-4, 5, 4, 4, 12, 9, SAND)
    c.shape(-6, 9, 3, 6, 20, 8, lambda X, Y, Z: abs(X) <= 6 - np.maximum(0, Y - 16) * 1.2, Mix(("smooth_sandstone", 3), ("lapis_block", 1), ("gold_block", .6)))
    c.box(-3, 10, 8, 3, 17, 9, "smooth_sandstone")
    for x in (-2, 2):
        c.box(x - 1, 16, 10, x + 1, 16, 10, "lapis_block")  # brows, eyes, then nose, mouth and beard
        c.box(x - 1, 15, 9, x + 1, 15, 9, "black_concrete")
        c.set(x, 15, 9, "ochre_froglight[axis=y]")
    c.box(0, 13, 10, 0, 15, 10, "cut_sandstone")
    c.box(-2, 11, 9, 2, 11, 9, "red_sandstone")
    c.box(0, 6, 10, 0, 10, 10, "gold_block")
    c.box(-1, 1, 2, 1, 3, 10, "air")
    c.box(-3, 1, -10, 3, 4, 3, "air")
    c.box(-3, 0, -10, 3, 0, 9, "cut_sandstone")
    c.set(0, 4, -4, HANG)
    c.chest(0, 1, -9, "south", "tomb")
    c.box(-2, 1, -9, -2, 2, -9, "gold_block")
    return c


@wild("buried_temple", "모래 속 뱀의 신전", "desert", weight=2, foundation="sandstone")
def buried_temple():
    c = Canvas(18, 20, 18, down=11)
    c.pad(-14, -14, 14, 14, Mix(("sand", 3), ("smooth_sandstone", 2)), "sandstone", "sandstone")
    for x in (-10, -5, 5, 10):
        for z in (-10, 10):
            h = 5 + int(noise(x, 0, z) * 6)
            c.box(x - 1, 0, z - 1, x + 1, h, z + 1, SAND)
            c.set(x, h + 1, z, "chiseled_sandstone")
    c.box(-7, 0, -7, 7, 7, 7, SAND)
    c.box(-5, 1, -5, 5, 6, 5, "air")
    c.box(-8, 8, -8, 8, 8, 8, "cut_sandstone")
    c.box(-1, 1, 6, 1, 4, 7, "air")
    c.shape(-6, 9, -6, 6, 14, 6, lambda X, Y, Z: np.maximum(abs(X), abs(Z)) <= 14 - Y, "smooth_sandstone")
    c.box(-10, -10, -10, 10, -2, 10, "cut_sandstone")
    c.box(-8, -9, -8, 8, -4, 8, "air")
    c.box(-1, -4, -1, 1, 0, 1, "air")
    c.box(0, -9, -2, 0, 0, -2, "sandstone")
    c.box(0, -9, -1, 0, 0, -1, "ladder[facing=south]")
    c.curve([(0, -9, 6), (6, -8, 4), (5, -8, -3), (-3, -8, -6), (-6, -8, 0), (-3, -6, 5)], .9, .7, Mix(("green_glazed_terracotta", 1), ("prismarine_bricks", 3)))
    for x in (-7, 7):
        c.set(x, -9, 0, FIRE)
    c.chest(0, -9, -7, "south", "tomb")
    c.chest(-7, -9, 7, "east", "tomb")
    return c


@wild("desert_watch", "사막 봉수대", "desert", weight=3, foundation="sandstone")
def desert_watch():
    c = Canvas(12, 26)
    c.ground(9, "sand", "sandstone", "sandstone")
    for y in range(-3, 17):
        w = 5 if y < 4 else 4 if y < 14 else 5
        c.box(-w, y, -w, w, y, w, SAND)
        if y > 0:
            c.box(-w + 1, y, -w + 1, w - 1, y, w - 1, "air" if y not in (7, 14) else "smooth_sandstone")
    c.merlons(-5, -5, 5, 5, 17, "cut_sandstone")
    c.box(-4, 16, -4, 4, 16, 4, "smooth_sandstone")
    c.box(3, 1, 0, 3, 16, 0, "ladder[facing=west]")
    c.box(-1, 1, 4, 1, 3, 5, "air")
    for x in (-3, 3):
        for z in (-3, 3):
            c.box(x, 17, z, x, 19, z, "acacia_fence")
    c.box(-4, 20, -4, 4, 20, 4, Mix(("orange_wool", 1), ("white_wool", 1)))
    c.set(0, 17, 0, FIRE)
    c.chest(-2, 8, -2, "south", "desert")
    return c


@wild("scorpion_pit", "전갈 구덩이", "desert", weight=3, foundation="sandstone")
def scorpion_pit():
    c = Canvas(16, 14, 18, down=8)
    c.ground(13, Mix(("sand", 3), ("red_sand", 1)), "sandstone", "sandstone", rough=1.5)
    c.ellipsoid(0, 1, -2, 9, 7.5, 9, "sandstone", ymax=0)
    c.ellipsoid(0, 2, -2, 8, 7, 8, "air", ymax=4)
    shell = Mix(("black_terracotta", 3), ("brown_terracotta", 2))
    c.ellipsoid(0, -2, -2, 3, 1.6, 5, shell)
    c.curve([(0, -1, -6), (0, 4, -10), (0, 9, -7), (0, 7, -3)], 1.2, .6, shell)
    c.set(0, 6, -2, "pointed_dripstone[thickness=tip,vertical_direction=down]")
    for s in (-1, 1):
        for k in range(3):
            c.curve([(s * 2, -2, -4 + k * 2), (s * 5, 0, -5 + k * 3), (s * 6, -3, -6 + k * 3)], .5, .4, shell, steps=5)
        c.curve([(s * 2, -2, 2), (s * 5, -1, 5), (s * 2, -1, 7)], .7, .9, shell)
    c.chest(4, -3, 1, "west", "ruin")
    return c
