"""The reserved places of the region layout: a town, a tower and a boss ground for each region, and the camp where one starts."""
from __future__ import annotations

import math

import numpy as np

from kit import *
from parts import *
from registry import place

# --- forest: elves


def elf_hut(r=4, roof="waxed_weathered_cut_copper"):
    c = round_tower(r, 5, wall="calcite", trim="stripped_birch_log[axis=y]", roof=roof, floor="birch_planks", storey=9, roof_h=int(r * 2.4), bell=0.6,
                    door="birch", tip=["lightning_rod[facing=up]"], base="mossy_cobblestone", flare=0)
    c.chest(-r + 2, 1, -1, "east", "elven", "barrel")
    c.set(r - 2, 1, -1, "potted_flowering_azalea_bush")
    c.bed(1, 1, 0, "north", "green")
    return c


@place("world_tree", "엘프의 세계수", "forest_town", "dirt")
def world_tree():
    c = Canvas(90, 132, down=4)
    c.ground(88, "grass_block", clear=3, depth=2, rough=1)
    bark = Mix(("oak_wood[axis=y]", 12), ("stripped_oak_wood[axis=y]", 1), ("moss_block", 2), ("dark_oak_wood[axis=y]", 3), seed=31)
    leaf = Mix((leaves("oak"), 10), (leaves("azalea_leaves"), 4), (leaves("flowering_azalea_leaves"), 2), ("shroomlight", 0.12), seed=32)
    # ground: ring road, plaza, ponds
    c.cyl(0, 0, 46, 0, 0, Mix(("moss_block", 3), ("calcite", 2), ("dirt_path", 5)), thick=4)
    for a in range(4):
        dx, dz = list(DIRS.values())[a]
        c.path([(dx * 22, dz * 22), (dx * 86, dz * 86)], 5, Mix(("dirt_path", 6), ("calcite", 2), ("moss_block", 1)))
    c.cyl(0, 70, 14, 0, 0, Mix(("calcite", 5), ("polished_diorite", 3), ("moss_block", 1)))
    c.cyl(0, 70, 10, 0, 0, "smooth_quartz", thick=1)
    c.cyl(0, 70, 4, 0, 0, "waxed_oxidized_cut_copper", thick=1)
    for x, z in ring(13, 8, math.pi / 8):
        c.lamp(round(x), 1, round(z) + 70, "birch_fence", 3)
    for a in (0.6, 2.2, 3.7, 5.3):
        x, z = math.cos(a) * 33, math.sin(a) * 33
        c.cyl(x, z, 6.5, 0, 0, "moss_block")
        c.cyl(x, z, 5.5, -2, -1, "clay")
        c.cyl(x, z, 5, -1, 0, "water")
        c.put(round(x), 1, round(z), "lily_pad")
        c.put(round(x) + 2, 1, round(z) - 2, "lily_pad")
    # the trunk, hollow, with halls inside
    rad = lambda y: 10.5 + 9 * np.exp(-np.maximum(y, 0) / 9.0) - np.maximum(y - 60, 0) * 0.06

    def trunk(X, Y, Z):
        a = np.arctan2(Z, X)
        return np.hypot(X, Z) <= rad(Y) + 1.1 * np.sin(a * 7 + Y * 0.06) + 0.6 * np.sin(a * 13)
    c.shape(-24, -3, -24, 24, 88, 24, trunk, bark)
    for k in range(11):
        a = 2 * math.pi * k / 11 + 0.28
        r = 30 + 9 * noise(k, 2, 5)
        if abs(math.cos(a)) * r < 6 or abs(math.sin(a)) * r < 6:
            r = 24
        c.curve([(math.cos(a) * 12, 10, math.sin(a) * 12), (math.cos(a + .1) * 20, 5, math.sin(a + .1) * 20), (math.cos(a) * r, 1, math.sin(a) * r), (math.cos(a) * (r + 5), -3, math.sin(a) * (r + 5))], 3.6, 1.1, bark, steps=7)
    # The crown keeps the daylight out, so the tree glows by itself: knots in the bark, and lamps among the roots.
    def knots(X, Y, Z):
        a = np.arctan2(Z, X)
        turn = (a * 5 / math.pi + Y * 0.11) % 1.0
        return trunk(X, Y, Z) & (np.hypot(X, Z) >= rad(Y) - 2.2) & (turn < 0.22) & (noise(X // 2, Y // 2, Z // 2, 77) > 0.55)
    c.shape(-24, 2, -24, 24, 88, 24, knots, Mix(("shroomlight", 3), ("verdant_froglight[axis=y]", 1), seed=12))
    for r, n in ((23, 12), (31, 16), (39, 20)):
        for x, z in ring(r, n, r * 0.1):
            if c.get(round(x), 1, round(z)) in (None, "air") and c.get(round(x), 0, round(z)) not in (None, "air", "water"):
                c.set(round(x), 1, round(z), "birch_fence")
                c.set(round(x), 2, round(z), "lantern[hanging=false]")
    c.cyl(0, 0, 7.5, 1, 74, "air")
    for y in range(0, 75, 12):
        c.cyl(0, 0, 7.5, y, y, "birch_planks")
        c.cyl(0, 0, 3, y, y, "waxed_oxidized_cut_copper", thick=1)
        if y:
            c.hang(0, y - 1, 0, 2, "verdant_froglight[axis=y]")
    for y in range(1, 73):
        a = y * 0.26
        for rr in (5, 6, 7):
            x, z = round(math.cos(a) * rr), round(math.sin(a) * rr)
            c.box(x, y + 1, z, x, y + 3, z, "air")
            c.set(x, y, z, slab("birch", "bottom"))
    c.set(0, 1, 0, "enchanting_table")
    for x, z in ring(6.2, 6, 0.5):
        c.box(round(x), 1, round(z), round(x), 3, round(z), "bookshelf")
    c.chest(0, 13, -4, "south", "elven")
    c.chest(0, 61, -4, "south", "elven")
    for a in range(4):  # doors at the ground
        dx, dz = list(DIRS.values())[a]
        c.box(dx * 7 - 2 * abs(dz), 1, dz * 7 - 2 * abs(dx), dx * 24 + 2 * abs(dz), 5, dz * 24 + 2 * abs(dx), "air")
        c.box(dx * 7 - 2 * abs(dz), 0, dz * 7 - 2 * abs(dx), dx * 24 + 2 * abs(dz), 0, dz * 24 + 2 * abs(dx), "birch_planks")
    # balconies with huts
    for y, r in ((24, 21), (48, 18)):
        c.cyl(0, 0, r, y, y, "birch_planks", only="empty")
        c.cyl(0, 0, r, y - 1, y - 1, "stripped_oak_wood[axis=y]", thick=1, only="empty")
        c.cyl(0, 0, r, y + 1, y + 1, "birch_fence", thick=1, only="empty")
        for a in range(4):
            dx, dz = list(DIRS.values())[a]
            c.box(dx * 6 - abs(dz), y + 1, dz * 6 - abs(dx), dx * 14 + abs(dz), y + 3, dz * 14 + abs(dx), "air")
        for k, (x, z) in enumerate(ring(r - 4, 4, math.pi / 4)):
            c.stamp(elf_hut(3, ("waxed_weathered_cut_copper", "dark_prismarine")[k % 2]), round(x), y, round(z), (2, 2, 0, 0)[k])
        for x, z in ring(r - 1, 12):
            c.put(round(x), y + 1, round(z), "lantern[hanging=false]", only="empty")
    # branches and crown
    ends = []
    for k in range(9):
        a = 2 * math.pi * k / 9 + 0.2
        r = 30 + 9 * noise(k, 9, 1)
        y = 88 + 12 * noise(k, 4, 2)
        c.curve([(math.cos(a) * 5, 66 + k % 3 * 5, math.sin(a) * 5), (math.cos(a) * 18, 78, math.sin(a) * 18), (math.cos(a) * r, y, math.sin(a) * r)], 4, 1.6, bark, steps=8)
        ends.append((math.cos(a) * r, y + 2, math.sin(a) * r, 15 + 3 * noise(k, 5, 5)))
    c.line((0, 80, 0), (0, 112, 0), 7, 2, bark)
    ends += [(0, 112, 0, 19), (14, 106, 10, 15), (-13, 108, -8, 15), (6, 104, -16, 14), (-8, 105, 15, 14)]
    for n, (x, y, z, r) in enumerate(ends):
        def shell(X, Y, Z, x=x, y=y, z=z, r=r, n=n):
            d = np.sqrt((X - x) ** 2 + ((Y - y) / 0.62) ** 2 + (Z - z) ** 2) + 2.2 * noise(X // 2, Y // 2, Z // 2, n)
            return (d <= r) & (d > r - 4.2)
        c.shape(x - r, y - r, z - r, x + r, y + r, z + r, shell, leaf, only="empty")
    for k in range(70):  # hanging lights and vines
        a, r = noise(k, 1, 1) * 6.283, 14 + 30 * noise(k, 2, 2)
        x, z = round(math.cos(a) * r), round(math.sin(a) * r)
        ys = [y for y in range(60, 100) if c.get(x, y, z) and "leaves" in c.get(x, y, z)]
        if ys:
            n = 2 + int(noise(k, 3, 3) * 6)
            for j in range(1, n):
                c.put(x, ys[0] - j, z, "iron_chain[axis=y]" if k % 3 == 0 else "cave_vines_plant[berries=true]", only="empty")
            c.put(x, ys[0] - n, z, HANG if k % 3 == 0 else "cave_vines[age=20,berries=true]", only="empty")
    # guard trees with walkways to the lower balcony
    for k, (x, z) in enumerate(ring(60, 8, math.pi / 8)):
        x, z = round(x), round(z)
        c.line((x, -2, z), (x, 40, z), 3.4, 2, bark)
        for j in range(5):
            c.curve([(x, 3, z), (x + math.cos(j * 1.26) * 5, 1, z + math.sin(j * 1.26) * 5), (x + math.cos(j * 1.26) * 8, -2, z + math.sin(j * 1.26) * 8)], 1.4, .6, bark, steps=4)
        c.blob(x, 42, z, 11, leaf, k, 0.6)
        c.cyl(x, z, 7, 20, 20, "birch_planks", only="empty")
        c.cyl(x, z, 7, 21, 21, "birch_fence", thick=1, only="empty")
        d = math.hypot(x, z)
        bridge(c, (x * (1 - 6 / d), 20, z * (1 - 6 / d)), (x * 20 / d, 24, z * 20 / d), 3, "birch", "birch_fence")
        c.box(x, 1, z + 4, x, 20, z + 4, "stripped_birch_log[axis=y]")
        c.box(x, 1, z + 5, x, 21, z + 5, "ladder[facing=south]")
        c.put(x + 4, 21, z, "lantern[hanging=false]")
    lots(c, [elf_hut(4), elf_hut(5, "dark_prismarine"), elf_hut(4, "waxed_oxidized_cut_copper")], ring(76, 22, 0.14) + ring(52, 14, 0.3), margin=0, seed=3)
    for x, z in ring(46, 16, 0.2):
        c.put(round(x), 1, round(z), "birch_fence", only="empty")
        c.put(round(x), 2, round(z), "lantern[hanging=false]", only="empty")
    flowers = Mix(("short_grass", 8), ("fern", 4), ("lily_of_the_valley", 2), ("azure_bluet", 2), ("blue_orchid", 1), ("allium", 1), ("firefly_bush", 1), seed=5)
    c.scatter(-88, -88, 88, 88, 0.16, flowers, 4)
    return c


def log_bench(c, x, z, along="x", n=3, wood="stripped_spruce_log"):
    for i in range(n):
        c.set(x + (i if along == "x" else 0), 1, z + (i if along == "z" else 0), log(wood, along))


def big_tent(w=9, d=11, cloth=("white_wool", "green_wool"), pole="spruce_fence", carpet="brown_carpet"):
    """A ridge tent one can stand in, open to the south."""
    rx, rz = w // 2, d // 2
    c = Canvas(rx + 3, w + 4, rz + 2, 1)
    c.box(-rx + 1, 0, -rz, rx - 1, 0, rz, "spruce_planks")
    for i in range(rx + 1):
        y = 2 + i
        for z in range(-rz, rz + 1):
            wool = cloth[1] if abs(z) % 5 == 0 else cloth[0]
            for x in (-rx + i, rx - i):
                c.set(x, y, z, wool)
                if i == 0:
                    c.set(x, 1, z, wool)
    c.box(0, rx + 3, -rz, 0, rx + 3, rz, log("stripped_spruce_log", "z"))
    for i in range(rx + 1):  # the back is closed
        c.box(-rx + i, 1, -rz, -rx + i, 1 + i, -rz, cloth[0])
        c.box(rx - i, 1, -rz, rx - i, 1 + i, -rz, cloth[0])
    c.box(0, 1, rz, 0, rx + 2, rz, pole)
    for x in (-1, 1):
        c.box(x, 1, rz, x, rx + 1, rz, "air")
    c.box(-rx + 1, 1, -rz + 1, rx - 1, 1, rz, "air", only=("air",))
    c.shape(-rx + 1, 1, -rz + 1, rx - 1, rx + 1, rz, lambda X, Y, Z: (Y <= rx + 1 - abs(X)) & ((X != 0) | (Z != rz)), "air")
    c.set(0, rx + 1, 0, HANG)
    for x in (-rx - 2, rx + 2):  # pegs and ropes
        for z in (-rz + 1, 0, rz - 1):
            c.set(x, 1, z, "spruce_fence")
    return c


def wagon(cloth="red_wool"):
    """A covered wagon with one wheel off, its shafts to the south."""
    c = Canvas(4, 8, 7, 0)
    c.box(-1, 2, -4, 1, 2, 3, "spruce_planks")
    for x in (-2, 2):
        c.box(x, 2, -4, x, 2, 3, slab("spruce", "top"))
        c.box(x, 3, -4, x, 4, 2, cloth)
        for z in (-3, 2):
            if (x, z) != (2, 2):
                c.set(x, 1, z, "spruce_trapdoor[facing=%s,half=bottom,open=true]" % ("west" if x > 0 else "east"))
    c.box(-1, 5, -4, 1, 5, 2, cloth)
    c.box(-1, 3, -4, 1, 4, -4, "white_wool")
    c.box(-1, 3, -3, 1, 4, 3, "air")
    c.set(2, 1, 2, log("oak_log", "x"))  # propped up
    c.set(3, 1, 4, "spruce_trapdoor[facing=north,half=bottom,open=false]")  # the wheel
    c.set(-1, 3, -3, "barrel[facing=south,open=false]")
    c.set(0, 3, -3, "barrel[facing=south,open=false]")
    c.set(1, 3, -3, "decorated_pot[cracked=false,facing=south,waterlogged=false]")
    c.set(-1, 3, -1, "hay_block[axis=z]")
    c.set(1, 4, -1, HANG)
    for x in (-1, 1):
        c.box(x, 1, 4, x, 1, 6, "spruce_fence")
    return c


def dummy():
    """Something to hit."""
    c = Canvas(1, 4, 1, 0)
    c.set(0, 1, 0, "spruce_fence")
    c.set(0, 2, 0, "hay_block[axis=y]")
    c.set(-1, 2, 0, "spruce_fence[east=true]")
    c.set(1, 2, 0, "spruce_fence[west=true]")
    c.set(0, 3, 0, "carved_pumpkin[facing=south]")
    return c


def sign(c, x, y, z, lines, rotation=0, wood="spruce"):
    text = [{"translate": key} if key else {"text": ""} for key in (*lines, "", "", "", "")[:4]]
    c.set(x, y, z, f"{wood}_sign[rotation={rotation},waterlogged=false]", {"id": "minecraft:sign", "front_text": {"messages": text, "color": "black"}})


@place("forest_camp", "숲속 야영지", "forest_camp", "dirt")
def forest_camp():
    """The first stop on the way out of the forest: in by the south gate, out by the north one; the fire in the middle; a palisade around."""
    c = Canvas(44, 34, down=4)
    c.ground(42, "grass_block", clear=5, rough=1.2)
    trodden = Mix(("dirt_path", 6), ("coarse_dirt", 2), ("gravel", 1), seed=61)
    c.cyl(0, 0, 9, 0, 0, trodden)
    c.path([(0, -8), (1, -20), (0, -46)], 5, trodden)
    c.path([(0, 8), (-1, 22), (0, 46)], 4, trodden)
    for a, b in (((-7, -2), (-17, -7)), ((7, -3), (18, -8)), ((-6, 6), (-15, 15)), ((6, 6), (14, 15)), ((8, 1), (24, 4))):
        c.path([a, b], 3, trodden)
    # the fire
    c.cyl(0, 0, 3, 0, 0, Mix(("cobblestone", 3), ("andesite", 1), ("gravel", 1), seed=62))
    c.cyl(0, 0, 2, 1, 1, Mix(("cobblestone_slab[type=bottom]", 3), ("andesite_slab[type=bottom]", 1), seed=63), thick=1)
    c.cyl(0, 0, 1, 0, 0, "netherrack")
    c.cyl(0, 0, 1, 1, 1, FIRE)
    c.set(0, 1, 0, "campfire[lit=true,signal_fire=true]")
    for x, z in ((-2, -2), (2, -2), (-2, 2), (2, 2)):
        c.set(x, 1, z, "air")
    log_bench(c, -1, 6, "x")
    log_bench(c, -6, -1, "z")
    log_bench(c, 6, -1, "z", 2)
    for x, z in ((-4, 5), (4, 4), (4, -5)):
        c.set(x, 1, z, stair("spruce", {-4: "east", 4: "west"}[x]))
    c.set(-5, 1, 4, "barrel[facing=up,open=false]")
    c.set(-5, 2, 4, "lantern[hanging=false]")
    c.set(6, 1, 2, "water_cauldron[level=3]")
    # the palisade, and the gate
    def stakes(X, Y, Z):
        a = np.arctan2(Z, X)
        top = 4 + (np.floor(a * 40) % 2) + (np.floor(a * 13) % 3 == 0)
        return (abs(np.hypot(X, Z) - 37) <= 0.55) & (Y <= top)
    c.shape(-39, -1, -39, 39, 7, 39, stakes, Mix((log("spruce_log"), 5), (log("stripped_spruce_log"), 1), (log("dark_oak_log"), 1), seed=64))
    c.box(-4, 1, -39, 4, 7, -34, "air")
    for x in (-5, 5):
        c.box(x - 1, 0, -38, x, 8, -37, log("dark_oak_log"))
        c.box(x - 1, 9, -38, x, 9, -37, slab("dark_oak"))
        c.banner(x if x < 0 else x - 1, 6, -36, "south", "green")
        c.banner(x if x < 0 else x - 1, 6, -39, "north", "green")
        c.set(x + (2 if x < 0 else -2) - (x > 0), 5, -37, HANG)
    c.box(-6, 6, -37, 5, 6, -37, log("stripped_dark_oak_log", "x"))
    c.box(-6, 7, -37, 5, 7, -37, slab("dark_oak"))
    sign(c, 6, 1, -33, ("sign.rpgmod.camp.village.0", "sign.rpgmod.camp.village.1"), 0)
    # the south gate is only a gap between two posts
    c.box(-3, 1, 35, 3, 7, 39, "air")
    for x in (-4, 4):
        c.box(x, 0, 37, x, 6, 37, log("dark_oak_log"))
        c.set(x, 7, 37, "lantern[hanging=false]")
    c.box(-4, 6, 37, 4, 6, 37, log("stripped_dark_oak_log", "x"))
    sign(c, -5, 1, 41, ("sign.rpgmod.camp.name.0", "sign.rpgmod.camp.name.1"), 0)
    # lookouts either side of the gate, inside
    for x in (-13, 12):
        z = -31
        for dx in (-2, 2):
            for dz in (-2, 2):
                c.box(x + dx, 0, z + dz, x + dx, 10, z + dz, log("spruce_log"))
        c.box(x - 2, 7, z - 2, x + 2, 7, z + 2, "spruce_planks")
        c.walls(x - 2, 8, z - 2, x + 2, 8, z + 2, "spruce_fence")
        c.hip(x - 2, z - 2, x + 2, z + 2, 11, "spruce")
        c.box(x, 1, z + 1, x, 7, z + 1, "ladder[facing=south]")
        c.box(x, 1, z, x, 6, z, log("stripped_spruce_log"))
        c.set(x, 7, z + 1, "ladder[facing=south]")
        c.set(x, 7, z, "spruce_planks")
        c.set(x + 1, 8, z - 1, "barrel[facing=up,open=false]")
        c.set(x, 10, z, HANG)
        c.set(x, 11, z, "spruce_planks")
    # the keeper's lodge, west
    c.stamp(house(13, 11, 4, post="dark_oak_log", wall="spruce_log[axis=y]", roof="spruce", door="spruce", steep=True, bed="green"), -23, 0, -9, 3)
    c.box(-15, 1, -14, -15, 1, -12, log("spruce_log", "z"))
    c.box(-15, 2, -13, -15, 2, -12, log("spruce_log", "z"))
    c.set(-14, 1, -4, "potted_fern")
    # tents
    c.stamp(big_tent(9, 11), -18, 0, 20, 2)
    c.stamp(big_tent(9, 9, ("white_wool", "brown_wool")), -29, 0, 6, 3)
    c.stamp(big_tent(9, 9, ("white_wool", "red_wool")), 20, 0, 24, 2)
    c.stamp(big_tent(7, 9, ("green_wool", "white_wool")), 9, 0, 29, 2)
    # the cook's shelter: a roof on posts over two tables
    for x in (12, 18, 24):
        for z in (-17, -9):
            c.box(x, 0, z, x, 4, z, log("dark_oak_log"))
    c.box(12, 0, -17, 24, 0, -9, "spruce_planks")
    c.gable(12, -17, 24, -9, 5, "spruce", 1, "x", "spruce_planks")
    for x in (14, 20):
        c.box(x, 1, -13, x + 2, 1, -13, slab("spruce", "top"))
        for i in range(3):
            c.set(x + i, 1, -14, stair("spruce", "north"))
            c.set(x + i, 1, -12, stair("spruce", "south"))
        c.set(x + 1, 2, -13, "candle[candles=3,lit=true]")
        c.set(x + 1, 5, -13, "spruce_planks")
        c.set(x + 1, 4, -13, HANG)
    c.set(20, 2, -13, "cake[bites=2]")
    c.set(13, 1, -16, "smoker[facing=south,lit=true]")
    c.set(14, 1, -16, slab("spruce", "top"))
    c.set(14, 2, -16, "potted_red_mushroom")
    c.set(15, 1, -16, "water_cauldron[level=3]")
    c.set(16, 1, -16, "barrel[facing=up,open=false]")
    c.set(22, 1, -16, "barrel[facing=south,open=false]")
    c.set(23, 1, -16, "barrel[facing=up,open=false]")
    c.set(23, 2, -16, "decorated_pot[cracked=false,facing=south,waterlogged=false]")
    # the merchant's wagon and stall
    c.stamp(wagon(), 27, 0, 3, 1)
    c.stamp(stall("yellow", "spruce"), 20, 0, 9, 2)
    c.set(23, 1, 7, "hay_block[axis=x]")
    c.set(24, 1, 8, "barrel[facing=up,open=false]")
    # training yard
    c.cyl(-8, -22, 5.5, 0, 0, Mix(("sand", 3), ("coarse_dirt", 2), ("gravel", 1), seed=65))
    for x in (-11, -8, -5):
        c.stamp(dummy(), x, 0, -25)
    for x in (-13, -3):
        c.box(x, 1, -25, x, 2, -25, "hay_block[axis=x]")
        c.set(x, 3, -25, "target")
    # pond with a jetty
    c.cyl(28, 20, 5, 0, 0, "sand")
    c.ellipsoid(29, 0, 20, 5, 2, 4, "clay", ymax=0)
    c.ellipsoid(29, 0, 20, 4, 1, 3, "water", ymax=0)
    c.box(23, 1, 20, 28, 1, 20, slab("spruce"))
    c.set(28, 1, 21, "spruce_fence")
    c.set(28, 2, 21, "lantern[hanging=false]")
    c.put(31, 1, 18, "lily_pad")
    c.put(30, 1, 22, "lily_pad")
    # firewood, washing, a kitchen garden
    c.box(-27, 1, -21, -24, 2, -20, log("oak_log", "x"))
    c.box(-26, 3, -20, -25, 3, -20, log("oak_log", "x"))
    c.set(-22, 1, -19, "stripped_oak_log[axis=y]")
    for x in (-10, -5):
        c.box(x, 1, 13, x, 3, 13, "spruce_fence")
    c.box(-9, 3, 13, -6, 3, 13, "spruce_fence[east=true,west=true]")
    for x, w in ((-9, "white"), (-8, "green"), (-6, "white")):
        c.set(x, 2, 13, f"{w}_wool")
    c.box(-33, 0, -4, -30, 0, 0, "farmland[moisture=7]")
    c.box(-33, 0, -2, -30, 0, -2, "water")
    for x in range(-33, -29):
        for z in (-4, -3, -1, 0):
            c.set(x, 1, z, ("carrots[age=7]", "potatoes[age=7]", "beetroots[age=3]", "wheat[age=7]")[x % 4])
    # lamps along the ways
    for x, z in ((-3, -15), (4, -24), (-3, -31), (-10, -7), (9, -7), (-8, 10), (9, 9), (15, 1), (-4, 18), (-4, 28), (-20, 3), (22, 14)):
        c.lamp(x, 1, z, "spruce_fence", 2)
    # old trees and rocks where the forest leans in
    for k, (x, z) in enumerate(ring(32.5, 13, 0.35)):
        x, z = round(x), round(z)
        if abs(z) > 24 and abs(x) < 9:
            continue
        near = c.a[x - 2 + c.rx:x + 3 + c.rx, c.down + 1:c.down + 5, z - 2 + c.rz:z + 3 + c.rz]
        if (~np.isin(near, [-1, idx("air")])).any() or c.get(x, 0, z) != "grass_block":
            continue
        if k % 3 == 2:
            c.blob(x, 1, z, 2.2, Mix(("mossy_cobblestone", 3), ("stone", 2), ("andesite", 1), seed=66), k)
        elif k % 2:
            c.pine(x, z, 10 + k % 4)
        else:
            c.tree(x, z, 7 + k % 3, r=4, seed=k)
    for k, (x, z) in enumerate(ring(40.5, 26, 0.1)):
        if abs(z) > 30 and abs(x) < 9:
            continue
        x, z = round(x), round(z)
        if k % 5 == 4:
            c.blob(x, 1, z, 2, Mix(("mossy_cobblestone", 3), ("stone", 2), seed=67), k)
        elif abs(x) <= 41 and abs(z) <= 41:
            (c.pine(x, z, 9 + k % 5, r=2.6) if k % 2 else c.tree(x, z, 7 + k % 3, r=3, seed=k))
    c.scatter(-42, -42, 42, 42, .13, Mix(("short_grass", 9), ("fern", 3), ("poppy", 1), ("oxeye_daisy", 1), ("azure_bluet", 1), ("bush", 1), seed=68), 9)
    return c


@place("forest_glade", "숲속 빈터", "forest_start", "dirt")
def forest_glade():
    """Where a new player opens their eyes: no more than a gap between the trees, and a trail that leads out of it."""
    c = Canvas(11, 16, down=3)
    c.ground(10, Mix(("grass_block", 6), ("moss_block", 2), ("podzol", 1), seed=71), clear=3, rough=1.4, depth=2)
    c.path([(0, 0), (4, -2), (12, -5)], 2.6, Mix(("dirt_path", 3), ("coarse_dirt", 2), ("podzol", 1), seed=72))
    c.box(-6, 1, 1, -2, 1, 1, log("oak_log", "x"))  # a fallen trunk
    c.set(-7, 1, 1, "moss_block")
    for x in (-6, -4, -3):
        c.set(x, 2, 1, "moss_carpet")
    c.set(-4, 1, 2, "brown_mushroom")
    c.set(-1, 1, 1, "fern")
    c.set(5, 1, 3, log("stripped_oak_log"))
    c.set(5, 2, 3, "moss_carpet")
    c.blob(3, 1, -5.5, 1.6, Mix(("mossy_cobblestone", 3), ("stone", 1), seed=73), 2)
    for k, (x, z) in enumerate(((-8, -3), (-5, -8), (2, -9), (9, 3), (5, 8), (-1, 9), (-8, 6))):
        c.tree(x, z, 7 + k % 3, ("oak_log", "birch_log")[k % 3 == 1], leaves(("oak", "birch")[k % 3 == 1]), r=3 + (k % 2) * .6, seed=k)
    c.scatter(-10, -10, 10, 10, .34, Mix(("short_grass", 6), ("fern", 6), ("lily_of_the_valley", 1), ("azure_bluet", 1), ("bush", 2), seed=74), 5, on=("grass_block", "moss_block", "podzol"))
    return c


def field(w, d, crops, seed=0):
    """A fenced field with a ditch down the middle."""
    c = Canvas(w // 2 + 1, 4, d // 2 + 1, 2)
    rx, rz = w // 2, d // 2
    c.walls(-rx, 1, -rz, rx, 1, rz, "spruce_fence")
    c.box(-rx + 1, 0, -rz + 1, rx - 1, 0, rz - 1, "farmland[moisture=7]")
    c.box(0, 0, -rz + 1, 0, 0, rz - 1, "water")
    for x in range(-rx + 1, rx):
        if x:
            crop = crops[(abs(x) // 3) % len(crops)]
            c.box(x, 1, -rz + 1, x, 1, rz - 1, crop)
    c.set(0, 1, rz, "spruce_fence_gate[facing=south,in_wall=false,open=true,powered=false]")
    for x in (-rx, rx):
        c.set(x, 2, rz, "lantern[hanging=false]")
    return c


def pen(w=9, d=9):
    c = Canvas(w // 2 + 1, 6, d // 2 + 1, 1)
    rx, rz = w // 2, d // 2
    c.walls(-rx, 1, -rz, rx, 1, rz, "oak_fence")
    c.set(0, 1, rz, "oak_fence_gate[facing=south,in_wall=false,open=false,powered=false]")
    for x in (-rx + 1, 0, rx - 1):
        c.box(x, 1, -rz + 3, x, 3, -rz + 3, "oak_fence")
    c.box(-rx, 1, -rz, rx, 3, -rz, "spruce_planks")
    c.box(-rx, 4, -rz, rx, 4, -rz + 3, slab("spruce"))
    c.box(-rx + 1, 1, -rz + 1, -rx + 2, 2, -rz + 1, "hay_block[axis=x]")
    c.set(rx - 1, 1, -rz + 1, "water_cauldron[level=3]")
    c.set(0, 1, -rz + 1, "composter[level=5]")
    c.set(0, 3, -rz + 2, "lantern[hanging=true]")
    return c


@place("forest_village", "숲속 인간 마을", "forest_village", "dirt")
def forest_village():
    """The second stop: two dozen people between the forest and the river. The road runs through its square."""
    c = Canvas(62, 40, down=4)
    c.ground(60, "grass_block", clear=5, rough=1.2)
    road = Mix(("dirt_path", 5), ("gravel", 2), ("coarse_dirt", 1), ("cobblestone", 1), seed=81)
    c.path([(0, 64), (1, 36), (0, 12)], 5, road)
    c.path([(0, -12), (-1, -36), (0, -64)], 5, road)
    c.path([(-12, 0), (-34, 3), (-52, -4)], 4, road)
    c.path([(12, 0), (32, -3), (52, 5)], 4, road)
    c.cyl(0, 0, 13, 0, 0, Mix(("cobblestone", 4), ("gravel", 2), ("andesite", 2), ("dirt_path", 2), seed=82))
    # the square: an old oak with a bench around it, the well, the notice board
    c.cyl(-5, -4, 3, 0, 0, "grass_block")
    c.cyl(-5, -4, 3, 1, 1, slab("spruce"), thick=1)
    c.tree(-5, -4, 9, r=5, seed=3)
    c.box(-6, 1, -4, -5, 5, -4, log("oak_log"))
    c.box(-5, 1, -5, -5, 4, -5, log("oak_log"))
    c.stamp(well(), 6, 0, 4)
    for x in (-3, 0):
        c.box(x + 5, 1, -9, x + 5, 3, -9, log("stripped_spruce_log"))
    c.box(3, 2, -9, 4, 3, -9, "spruce_planks")
    c.box(2, 4, -9, 5, 4, -9, slab("spruce"))
    for x, y, key in ((3, 3, "goblins"), (4, 2, "wood")):
        text = [{"translate": f"sign.rpgmod.village.{key}.{i}"} for i in range(2)] + [{"text": ""}, {"text": ""}]
        c.set(x, y, -8, "spruce_wall_sign[facing=south,waterlogged=false]", {"id": "minecraft:sign", "front_text": {"messages": text, "color": "black"}})
    for x, z, t in ((9, -7, "red"), (-10, 7, "green"), (10, 9, "yellow")):
        c.stamp(stall(t, "spruce"), x, 0, z, 2 if z > 0 else 0)
    # the chief's house, the inn, the chapel
    c.stamp(house(15, 11, 5, wall="white_terracotta", post="dark_oak_log", roof="dark_oak", floors=2, steep=False, bed="red"), -22, 0, -15, 3)
    c.stamp(house(19, 11, 5, wall="stripped_oak_log[axis=y]", post="spruce_log", roof="spruce", floors=2, inside="none", bed="green"), 23, 0, 14, 1)
    c.box(15, 4, 16, 16, 4, 16, log("stripped_spruce_log", "x"))
    c.set(15, 3, 16, HANG)
    n = Canvas(6, 26, 10, 3)
    n.box(-5, -2, -8, 5, 0, 8, "cobblestone")
    n.box(-4, 0, -7, 4, 0, 7, "spruce_planks")
    n.walls(-5, 1, -8, 5, 6, 8, Mix(("stone_bricks", 4), ("cobblestone", 2), ("mossy_cobblestone", 1), seed=83))
    n.box(-4, 1, -7, 4, 6, 7, "air")
    for z in (-5, 0, 5):
        for x in (-5, 5):
            n.box(x, 2, z, x, 4, z, "yellow_stained_glass_pane")
    n.box(-1, 2, -8, 1, 4, -8, "light_blue_stained_glass_pane")
    n.gable(-5, -8, 5, 8, 7, "dark_oak", 1, "z", "stone_bricks")
    n.box(-1, 1, 8, 1, 3, 8, "air")
    for x in (-1, 0, 1):
        if x:
            n.set(x, 1, 8, "stone_bricks"), n.set(x, 2, 8, "stone_bricks"), n.set(x, 3, 8, "stone_bricks")
    n.set(0, 3, 8, "stone_bricks")
    n.door(0, 1, 8, "south", "dark_oak")
    n.box(-1, 13, 5, 1, 17, 7, "air")
    for x in (-1, 1):
        for z in (5, 7):
            n.box(x, 12, z, x, 17, z, log("dark_oak_log"))
    n.hip(-1, 5, 1, 7, 18, "dark_oak")
    n.set(0, 18, 6, "dark_oak_planks")
    n.set(0, 17, 6, "bell[attachment=ceiling,facing=north]")
    n.box(-1, 2, -6, 1, 1, -6, slab("spruce", "top"))
    n.set(0, 2, -6, "candle[candles=3,lit=true]")
    c.stamp(n, 24, 0, -20, 0)
    # homes, each on the first free ground that faces the road or the square
    homes = [house(9, 9, 4, wall="white_terracotta", roof="spruce", bed="red"),
             house(11, 9, 4, wall="white_terracotta", post="dark_oak_log", roof="dark_oak", bed="blue"),
             house(9, 11, 4, wall="spruce_planks", post="stripped_spruce_log", roof="spruce", axis="z", bed="green"),
             house(9, 9, 4, wall="mud_bricks", post="oak_log", roof="dark_oak", steep=True, bed="brown"),
             house(11, 9, 4, wall="oak_planks", post="spruce_log", roof="spruce", floors=2, bed="yellow")]
    spots = [(-14, 30), (15, 33), (-14, -34), (14, -40), (-34, -11), (-40, 12), (38, -13), (-28, 26), (-44, -16), (44, 14), (-15, 46), (15, 49), (-16, -50)]
    lots(c, homes, spots, ground=("grass_block",), margin=1, seed=4)
    # fields, pens, the woodcutter's yard
    c.stamp(field(15, 13, ("wheat[age=7]", "carrots[age=7]", "wheat[age=6]")), -34, 0, -34)
    c.stamp(field(13, 11, ("potatoes[age=7]", "beetroots[age=3]", "wheat[age=5]")), 38, 0, 33, 2)
    c.stamp(pen(11, 9), 40, 0, -30, 3)
    for k, (x, z) in enumerate(((-36, 30), (-33, 33), (-30, 36))):
        c.box(x, 1, z, x + 4, 2 - k % 2, z + 1, log("oak_log", "x"))
    c.set(-28, 1, 32, "stripped_oak_log[axis=y]")
    c.set(-27, 1, 34, "stonecutter[facing=west]")
    for x, z in ((-22, 38), (-24, 41)):
        c.set(x, 1, z, "bee_nest[facing=south,honey_level=3]" if z == 41 else "beehive[facing=south,honey_level=2]")
    # hedge and lamps
    def hedge(X, Y, Z):
        a = np.arctan2(Z, X)
        return (abs(np.hypot(X, Z) - 56) <= 0.7) & (Y <= 1 + (np.floor(a * 30) % 4 == 0)) & (abs(X) > 4)
    c.shape(-58, 1, -58, 58, 3, 58, hedge, Mix((leaves("oak"), 6), (leaves("azalea_leaves"), 1), ("spruce_fence", 0.4), seed=84), only="empty")
    for z in (-56, 56):
        for x in (-5, 5):
            c.box(x, 0, z, x, 4, z, log("dark_oak_log"))
            c.set(x, 5, z, "lantern[hanging=false]")
    sign_text = lambda key: [{"translate": f"sign.rpgmod.village.{key}.{i}"} for i in range(2)] + [{"text": ""}, {"text": ""}]
    c.set(7, 1, 58, "spruce_sign[rotation=0,waterlogged=false]", {"id": "minecraft:sign", "front_text": {"messages": sign_text("name"), "color": "black"}})
    c.set(7, 1, -53, "spruce_sign[rotation=0,waterlogged=false]", {"id": "minecraft:sign", "front_text": {"messages": sign_text("kingdom"), "color": "black"}})
    for x, z in ((-4, 20), (4, 30), (-4, 42), (4, -18), (-4, -28), (4, -44), (-20, 5), (-32, 0), (20, 2), (32, -6), (12, 12), (-12, -11), (45, 1), (-46, 0)):
        if c.get(x, 1, z) in (None, "air"):
            c.lamp(x, 1, z, "spruce_fence", 2)
    for k, (x, z) in enumerate(ring(51, 24, 0.12)):
        x, z = round(x), round(z)
        near = c.a[x - 2 + c.rx:x + 3 + c.rx, c.down + 1:c.down + 6, z - 2 + c.rz:z + 3 + c.rz]
        if abs(x) < 8 or (~np.isin(near, [-1, idx("air")])).any() or c.get(x, 0, z) != "grass_block":
            continue
        c.pine(x, z, 9 + k % 4) if k % 3 == 0 else c.tree(x, z, 6 + k % 3, ("oak_log", "birch_log")[k % 3 == 1], leaves(("oak", "birch")[k % 3 == 1]), r=3, seed=k)
    c.scatter(-60, -60, 60, 60, .11, Mix(("short_grass", 9), ("poppy", 2), ("dandelion", 2), ("oxeye_daisy", 1), ("cornflower", 1), ("fern", 1), seed=85), 7)
    return c


@place("moon_tower", "엘프의 달빛 공명탑", "forest_tower", "dirt")
def moon_tower():
    c = Canvas(21, 66, down=5)
    c.ground(19, Mix(("moss_block", 2), ("grass_block", 5)), rough=1)
    c.cyl(0, 0, 9, 0, 0, "polished_diorite")
    c.stamp(round_tower(5, 34, wall=Mix(("calcite", 6), ("diorite", 2), ("white_concrete", 1)), trim="waxed_oxidized_cut_copper", roof="waxed_oxidized_cut_copper", floor="birch_planks",
                        storey=8, roof_h=15, bell=0.7, door="birch", tip=["end_rod[facing=up]", "end_rod[facing=up]"], base="mossy_stone_bricks"), 0, 0, 0)
    for k in range(3):  # wooden spirals that climb the tower
        pts = [(math.cos(k * 2.094 + t * 0.55) * (8.5 - t * .22), t * 4 - 2, math.sin(k * 2.094 + t * 0.55) * (8.5 - t * .22)) for t in range(10)]
        c.curve(pts, 1.1, .5, "stripped_birch_wood[axis=y]", steps=6, only="empty")
        x, y, z = pts[-1]
        c.blob(x, y, z, 3, leaves("azalea_leaves"), k)
    for a in range(-60, 61, 6):  # a crescent moon on top
        t = math.radians(a)
        c.line((math.sin(t) * 7, 56 - math.cos(t) * 7, 0), (math.sin(t) * 7, 56 - math.cos(t) * 7, 0), 1.2 * math.cos(t) + .3, 1.2 * math.cos(t) + .3, "pearlescent_froglight[axis=y]")
    c.set(0, 54, 0, "sea_lantern")
    for x, z in ring(14, 7):
        c.box(round(x), 0, round(z), round(x), 3, round(z), "calcite")
        c.set(round(x), 4, round(z), "soul_lantern[hanging=false]")
    c.chest(2, 2, -2, "south", "elven")
    c.scatter(-20, -20, 20, 20, .2, Mix(("fern", 3), ("short_grass", 4), ("blue_orchid", 1)), on=("grass_block", "moss_block"))
    return c


@place("lost_temple", "잊힌 숲의 신전", "forest_boss", "stone")
def lost_temple():
    c = Canvas(60, 44, down=7)
    c.ground(57, "grass_block", clear=6, rough=2)
    floor = Mix(("mossy_stone_bricks", 4), ("stone_bricks", 3), ("moss_block", 2), ("cracked_stone_bricks", 2), ("grass_block", 1), seed=8)
    # the sunken arena
    for i, r in enumerate((32, 30, 28, 26)):
        c.cyl(0, 12, r, -i, -i, OLD_STONE)
        c.cyl(0, 12, r - 1, -i + (1 if i else 0), 4, "air")
    c.cyl(0, 12, 26, -4, -4, floor)
    c.cyl(0, 12, 25, -3, 0, "air")
    c.cyl(0, 12, 14, -4, -4, "chiseled_stone_bricks", thick=1)
    c.cyl(0, 12, 6, -4, -4, "polished_deepslate", thick=2)
    c.set(0, -4, 12, "verdant_froglight[axis=y]")
    for dx, dz in ((0, 1), (1, 0), (-1, 0)):
        for i in range(5):
            r = 31 - i * 2
            c.box(dx * r - 3 * abs(dz), -i, 12 + dz * r - 3 * abs(dx), dx * (r - 1) + 3 * abs(dz), -i, 12 + dz * (r - 1) + 3 * abs(dx), OLD_STONE)
            c.box(dx * r - 3 * abs(dz), -i + 1, 12 + dz * r - 3 * abs(dx), dx * (r - 1) + 3 * abs(dz), 3, 12 + dz * (r - 1) + 3 * abs(dx), "air")
    for k, (x, z) in enumerate(ring(35, 14, .22)):  # broken columns
        h = 4 + int(noise(k, 1, 1) * 9)
        c.box(round(x) - 1, 0, round(z) + 11, round(x) + 1, 1, round(z) + 13, "stone_bricks")
        c.cyl(round(x), round(z) + 12, 1, 2, h, OLD_STONE)
        if k % 3 == 0:
            c.box(round(x) - 1, h + 1, round(z) + 11, round(x) + 1, h + 1, round(z) + 13, "chiseled_stone_bricks")
        else:
            c.scatter(round(x) - 1, round(z) + 11, round(x) + 1, round(z) + 13, .8, "moss_carpet", k, ("stone_bricks", "mossy_stone_bricks", "cracked_stone_bricks", "mossy_cobblestone"), h + 1)
    # the stepped temple to the north
    for i in range(7):
        w = 27 - i * 3
        c.box(-w, i * 3 + (0 if i else -2), -54 + i * 2, w, i * 3 + 2, -24 - i * 2 - i, OLD_STONE)
        c.shape(-w, i * 3 + 3, -54 + i * 2, w, i * 3 + 3, -24 - i * 3, lambda X, Y, Z: noise(X, Y, Z, 6) < .35, "moss_carpet", only="empty")
    for i in range(21):
        c.box(-4, i + 1, -22 - i, 4, i + 1, -22 - i, stair("mossy_stone_brick", "north"))
        c.box(-4, 0, -22 - i, 4, i, -22 - i, "stone_bricks")
        c.box(-4, i + 2, -22 - i, 4, i + 6, -22 - i, "air")
        for x in (-5, 5):
            c.box(x, 0, -22 - i, x, i + 2, -22 - i, OLD_STONE)
    c.box(-8, 21, -52, 8, 21, -40, floor)
    c.box(-7, 22, -51, 7, 29, -43, OLD_STONE)
    c.box(-5, 22, -49, 5, 27, -44, "air")
    c.box(-2, 22, -44, 2, 25, -42, "air")
    c.box(-8, 30, -52, 8, 30, -42, "chiseled_stone_bricks")
    c.hip(-8, -52, 8, -42, 31, "mossy_stone_brick", 0, 4)
    for x in (-4, 4):  # a stone face over the door
        c.box(x - 1, 27, -43, x + 1, 28, -42, "verdant_froglight[axis=y]")
    c.box(-1, 22, -48, 1, 22, -47, "polished_deepslate")
    c.chest(0, 23, -47, "south", "ruin")
    for k in range(4):  # trees that took the walls back
        x, z = ((-24, -30), (22, -46), (-40, 24), (42, 0))[k]
        y = max([0] + [v for v in range(0, 24) if c.get(x, v, z) not in (None, "air")])
        c.line((x, y, z), (x + 2, y + 13, z), 1.6, 1, "dark_oak_wood[axis=y]")
        for j in range(4):
            c.curve([(x, y + 2, z), (x + math.cos(j * 1.57) * 4, y, z + math.sin(j * 1.57) * 4), (x + math.cos(j * 1.57) * 6, y - 5, z + math.sin(j * 1.57) * 6)], .9, .4, "dark_oak_wood[axis=y]", steps=5)
        c.blob(x + 2, y + 15, z, 7, leaves("dark_oak"), k, .6)
    c.scatter(-58, -58, 58, 58, .15, Mix(("fern", 4), ("short_grass", 5), ("moss_carpet", 2), ("azalea", 1)), 9, ("grass_block", "moss_block"))
    return c


# --- plains: the empire of men and the orc host


TOWN_WALLS = [("white_terracotta", "oak_log", "dark_oak"), ("white_terracotta", "spruce_log", "brick"), ("bricks", "oak_log", "deepslate_tile"),
              ("calcite", "dark_oak_log", "spruce"), ("yellow_terracotta", "stripped_oak_log", "brick")]


def town_house(n):
    wall, post, roof = TOWN_WALLS[n % 5]
    w, d, f = ((9, 9, 2), (11, 9, 2), (9, 7, 1), (9, 11, 3), (7, 9, 2))[n * 7 % 5]
    return house(w, d, 4, wall=wall, post=post, roof=roof, floors=f, axis="xz"[n % 2], steep=n % 3 == 0, bed=("red", "blue", "yellow", "white")[n % 4])


@place("imperial_capital", "인간 제국의 수도", "plains_town", "cobblestone")
def imperial_capital():
    c = Canvas(93, 66, down=5)
    c.ground(91, "grass_block", clear=4, depth=3)
    c.cyl(0, 0, 50, 0, 0, PAVED, thick=4)
    for dx, dz in DIRS.values():
        c.path([(0, 0), (dx * 91, dz * 91)], 8, PAVED)
    c.cyl(0, 6, 19, 0, 0, Mix(("stone_bricks", 4), ("polished_andesite", 4), ("andesite", 1)))
    c.cyl(0, 6, 12, 0, 0, "polished_diorite", thick=1)
    # city wall
    ring_wall(c, 86, 12, STONE, 4, "polished_andesite", ("south", "east", "west"), 3, 7, "stone_bricks")
    for k in range(12):
        a = math.pi / 6 * k + math.pi / 12
        x, z = round(math.cos(a) * 85), round(math.sin(a) * 85)
        c.stamp(round_tower(5, 18, wall=STONE, roof="deepslate_tile", roof_h=11, bell=.2, tip=["red_wool", "red_wool"], flare=0), x, 0, z, (2 if z > 0 else 0) if abs(z) > abs(x) else (1 if x > 0 else 3))
    for dx, dz in ((0, 1), (1, 0), (-1, 0)):
        for s in (-7, 7):
            x, z = dx * 85 + s * abs(dz), dz * 85 + s * abs(dx)
            c.box(x - 3, -2, z - 3, x + 3, 19, z + 3, STONE)
            c.box(x - 2, 1, z - 2, x + 2, 18, z + 2, "air")
            c.walls(x - 4, 20, z - 4, x + 4, 20, z + 4, "polished_andesite")
            c.box(x - 3, 20, z - 3, x + 3, 20, z + 3, "stone_bricks")
            c.merlons(x - 4, z - 4, x + 4, z + 4, 21, "stone_bricks")
            for f, (ddx, ddz) in DIRS.items():
                c.banner(x + ddx * 4, 15, z + ddz * 4, f, "red")
        c.box(dx * 85 - 4 * abs(dz) - 2 * abs(dx), 8, dz * 85 - 4 * abs(dx) - 2 * abs(dz), dx * 85 + 4 * abs(dz) + 2 * abs(dx), 14, dz * 85 + 4 * abs(dx) + 2 * abs(dz), STONE)
        c.box(dx * 85 - 3 * abs(dz), 7, dz * 85 - 3 * abs(dx), dx * 85 + 3 * abs(dz), 7, dz * 85 + 3 * abs(dx), "iron_bars")
    # the castle, north
    cz = -56
    c.pad(-34, cz - 24, 34, cz + 22, Mix(("stone_bricks", 3), ("andesite", 2)), clear=0)
    c.box(-30, 0, cz - 20, 30, 14, cz + 18, STONE)
    c.box(-28, 1, cz - 18, 28, 14, cz + 16, "air")
    c.walls(-30, 14, cz - 20, 30, 14, cz + 18, "polished_andesite")
    c.merlons(-30, cz - 20, 30, cz + 18, 15, "stone_bricks")
    c.box(-3, 1, cz + 16, 3, 7, cz + 18, "air")
    for x, z in ((-30, -20), (30, -20), (-30, 18), (30, 18)):
        c.stamp(round_tower(6, 26, wall=STONE, roof="deepslate_tile", roof_h=16, bell=.25, tip=["gold_block", "lightning_rod[facing=up]"]), x, 0, cz + z, 0 if z < 0 else 2)
    c.box(-16, 0, cz - 16, 16, 27, cz + 5, STONE)
    for y in (0, 9, 18):
        c.box(-14, y + 1, cz - 14, 14, y + 8, cz + 3, "air")
        c.box(-14, y, cz - 14, 14, y, cz + 3, "dark_oak_planks" if y else "polished_andesite")
        for x in range(-12, 13, 4):
            for z in (cz - 16, cz - 15, cz + 4, cz + 5):
                c.box(x, y + 3, z, x, y + 6, z, "blue_stained_glass_pane" if x % 8 else "light_blue_stained_glass_pane")
    c.box(-2, 1, cz + 4, 2, 6, cz + 5, "air")
    c.box(-1, 0, cz - 10, 1, 0, cz + 18, "red_wool")
    c.box(-4, 1, cz - 14, 4, 1, cz - 11, "polished_diorite")
    c.box(-1, 2, cz - 14, 1, 5, cz - 14, "gold_block")
    c.set(0, 2, cz - 13, stair("quartz", "north"))
    for x in (-9, 9):
        for z in (cz - 11, cz - 6, cz - 1):
            c.box(x, 1, z, x, 8, z, "quartz_pillar[axis=y]")
            c.set(x + (1 if x < 0 else -1), 5, z, "wall_torch[facing=%s]" % ("east" if x < 0 else "west"))
    for f in (1, 2):
        for k in range(9):
            c.box(11, (f - 1) * 9 + 1 + k, cz - 13 + k, 13, (f - 1) * 9 + 1 + k, cz - 13 + k, stair("stone_brick", "south"))
            c.box(11, (f - 1) * 9 + 2 + k, cz - 13 + k, 13, f * 9 + 2, cz - 13 + k, "air")
    c.chest(0, 19, cz - 13, "south", "imperial")
    c.chest(-3, 10, cz - 13, "south", "imperial")
    c.gable(-16, cz - 16, 16, cz + 5, 28, "deepslate_tile", 1, "x", "stone_bricks", True)
    for x in (-16, 16):
        c.stamp(round_tower(4, 34, wall=STONE, roof="deepslate_tile", roof_h=13, bell=.25, tip=["gold_block", "lightning_rod[facing=up]"]), x, 0, cz + 5, 0)
    # the cathedral, east
    n = Canvas(16, 60, 30, 3)
    n.box(-8, -2, -24, 8, 0, 22, "stone_bricks")
    n.box(-8, 1, -24, 8, 16, 22, Mix(("smooth_quartz", 6), ("calcite", 2), ("polished_diorite", 1)))
    n.box(-7, 1, -23, 7, 22, 21, "air")
    n.box(-7, 0, -23, 7, 0, 21, Mix(("polished_andesite", 1), ("polished_diorite", 1)))
    n.gable(-8, -24, 8, 22, 17, "deepslate_tile", 1, "z", "calcite", True)
    for z in range(-20, 20, 5):
        for x in (-8, 8):
            n.box(x, 4, z, x, 12, z + 1, ("red", "blue", "yellow", "purple")[(z // 5) % 4] + "_stained_glass")
            n.box(x + (2 if x > 0 else -2), 0, z - 2, x + (1 if x > 0 else -1), 11, z - 2, "stone_bricks")
        for x in (-4, 4):
            n.box(x, 1, z - 2, x, 14, z - 2, "quartz_pillar[axis=y]")
        if z < 12:
            for x in (-3, -2, 2, 3):
                n.set(x, 1, z, stair("dark_oak", "south"))
    n.ellipsoid(0, 13, -24, 4, 4, 1, "magenta_stained_glass")
    for x in (-8, 8):
        n.box(x - 3, -2, 19, x + 3, 30, 25, "calcite")
        n.box(x - 2, 1, 20, x + 2, 29, 24, "air")
        n.box(x - 1, 22, 19, x + 1, 27, 25, "air")
        n.box(x - 3, 22, 21, x + 3, 27, 23, "air")
        n.set(x, 27, 22, "bell[attachment=ceiling,facing=north]")
        n.box(x - 1, 28, 22, x + 1, 28, 22, "dark_oak_planks")
        for i in range(18):
            w = 3.6 * (1 - i / 18)
            n.box(x - round(w), 31 + i, 22 - round(w), x + round(w), 31 + i, 22 + round(w), "deepslate_tiles")
        n.box(x, 49, 22, x, 51, 22, "gold_block")
    n.box(-4, 1, 22, 4, 16, 25, "calcite")
    n.ellipsoid(0, 12, 25, 3, 3, 1, "blue_stained_glass")
    n.box(-1, 1, 21, 1, 5, 25, "air")
    n.box(-2, 1, -22, 2, 2, -20, "quartz_block")
    n.set(0, 3, -21, "candle[candles=3,lit=true]")
    n.chest(0, 1, -19, "south", "holy")
    for z in (-14, 0, 12):
        n.hang(0, 20, z, 6)
    c.pad(38, -20, 76, 20, "polished_andesite", clear=0)
    c.stamp(n, 58, 0, 0, 1)
    # square, market, knights' hall
    c.stamp(fountain(6, "polished_andesite", "quartz_pillar[axis=y]"), 0, 0, 6)
    c.stamp(statue("smooth_quartz", "gold_block"), -22, 0, 18, 3)
    c.stamp(statue("smooth_quartz", "gold_block"), 22, 0, 18, 1)
    for k, (x, z) in enumerate(ring(15.5, 10, .3)):
        if abs(x) > 5 and abs(z) > 5:
            c.stamp(stall(("red", "blue", "yellow", "green")[k % 4]), round(x), 0, round(z) + 6, (1 if x > 0 else 3) if abs(x) > abs(z) else (2 if z > 0 else 0))
    c.stamp(house(21, 13, 6, wall="stone_bricks", post="stripped_dark_oak_log", roof="brick", floors=2, inside="forge", pane="iron_bars"), -58, 0, -8, 3)
    c.stamp(house(13, 11, 5, wall="bricks", post="dark_oak_log", roof="deepslate_tile", inside="library", floors=2), -34, 0, 22, 3)
    lots(c, [town_house], ring(42, 26, .1) + ring(58, 36, .05) + ring(73, 44, .02) + ring(30, 18, .3), margin=0, seed=1)
    for dx, dz in DIRS.values():
        for r in range(26, 80, 9):
            for s in (-5, 5):
                x, z = dx * r + s * abs(dz), dz * r + s * abs(dx)
                if c.get(x, 1, z) in (None, "air") and c.get(x, 2, z) in (None, "air"):
                    c.lamp(x, 1, z, "stone_brick_wall", 3)
    c.scatter(-90, -90, 90, 90, .08, Mix(("short_grass", 6), ("poppy", 1), ("oxeye_daisy", 1), ("cornflower", 1)), 6)
    return c


@place("beacon_tower", "제국 봉화 공명탑", "plains_tower", "cobblestone")
def beacon_tower():
    c = Canvas(21, 60, down=5)
    c.ground(18, "grass_block")
    c.cyl(0, 0, 11, 0, 0, PAVED)
    c.cyl(0, 0, 12, 0, 3, "stone_brick_wall", thick=1)
    c.box(-2, 1, 9, 2, 4, 14, "air")
    c.stamp(round_tower(6, 30, wall=STONE, battlement=True, trim="polished_andesite"), 0, 0, 0)
    for x, z in ring(5.5, 6):
        c.box(round(x), 31, round(z), round(x), 37, round(z), "stone_bricks")
    c.cyl(0, 0, 7, 38, 38, "polished_andesite")
    c.spire(0, 0, 7, 39, 11, "deepslate_tile", ["gold_block", "lightning_rod[facing=up]"], .2)
    c.cyl(0, 0, 2.2, 30, 31, "polished_deepslate")
    c.cyl(0, 0, 1, 32, 32, "hay_block[axis=y]")
    c.set(0, 33, 0, "campfire[lit=true,signal_fire=true]")
    for f, (dx, dz) in DIRS.items():
        for y in (14, 24):
            c.banner(dx * 7, y, dz * 7, f, "red")
            c.set(dx * 6, y, dz * 6, "stone_bricks")
    c.chest(2, 25, -2, "south", "imperial")
    c.scatter(-20, -20, 20, 20, .12, Mix(("short_grass", 6), ("dandelion", 1)))
    return c


def orc_hut(n=0):
    return hut(4 + n % 2, ("mud_bricks", "packed_mud")[n % 2], Mix(("brown_wool", 5), ("brown_terracotta", 2), ("spruce_planks", 1), seed=n), 3, "stripped_spruce_log", loot="orc" if n % 3 == 0 else None, fire=n % 2 == 1, tall=.9)


def orc_tower():
    c = Canvas(5, 22, 5, 3)
    for x in (-2, 2):
        for z in (-2, 2):
            c.box(x, -2, z, x, 13, z, log("stripped_spruce_log"))
    c.box(-3, 11, -3, 3, 11, 3, "spruce_planks")
    c.walls(-3, 12, -3, 3, 12, 3, "spruce_fence")
    c.box(2, 1, 0, 2, 10, 0, "spruce_planks")
    c.box(1, 1, 0, 1, 11, 0, "ladder[facing=west]")
    c.hip(-3, -3, 3, 3, 15, "spruce", 1)
    for x in (-3, 3):
        for z in (-3, 3):
            c.box(x, 12, z, x, 14, z, "spruce_fence")
    c.set(0, 12, 3, "skeleton_skull[rotation=0]")
    c.banner(0, 11, 4, "south", "black")
    return c


def palisade(c, r, h=6, gates=(math.pi / 2,), wood="spruce_log", gap=5):
    for k in range(int(2 * math.pi * r)):
        a = k / r
        if any(abs(math.remainder(a - g, 2 * math.pi)) * r < gap for g in gates):
            continue
        x, z = round(math.cos(a) * r), round(math.sin(a) * r)
        t = h + (1 if noise(x, 0, z) > .5 else 0) + (1 if k % 3 == 0 else 0)
        c.box(x, -2, z, x, t, z, log(wood))
        c.set(x, t + 1, z, "pointed_dripstone[thickness=tip,vertical_direction=up]")


@place("orc_fortress", "오크 군단의 요새", "plains_boss", "dirt")
def orc_fortress():
    c = Canvas(92, 46, down=5)
    mud = Mix(("coarse_dirt", 5), ("dirt_path", 2), ("packed_mud", 2), ("grass_block", 1), ("gravel", 1), seed=4)
    c.ground(88, "coarse_dirt", clear=4, depth=3, rough=1)
    c.cyl(0, 0, 87, 0, 0, mud)
    c.cyl(0, 0, 84, -3, 0, "air", thick=4)
    c.cyl(0, 0, 84, -4, -4, Mix(("pointed_dripstone[thickness=tip,vertical_direction=up]", 1), ("coarse_dirt", 1)), thick=4)
    c.cyl(0, 0, 84, -5, -5, "stone", thick=4)
    c.box(-4, 0, 78, 4, 0, 88, "spruce_planks")
    c.box(-4, 1, 78, 4, 1, 88, "air")
    palisade(c, 77, 8)
    palisade(c, 34, 6, (math.pi / 2,), gap=4)
    for k in range(9):
        a = math.pi / 2 + 2 * math.pi * k / 9 + math.pi / 9
        c.stamp(orc_tower(), round(math.cos(a) * 71), 0, round(math.sin(a) * 71), k % 4)
    for x in (-7, 7):  # tusk gate
        c.box(x - 1, 0, 76, x + 1, 10, 78, log("stripped_dark_oak_log"))
        c.curve([(x, 8, 78), (x * 1.3, 14, 79), (x * .7, 19, 79), (x * .2, 20, 79)], 1.6, .4, BONE)
    # the warlord's hall
    h = Canvas(20, 34, 30, 3)
    h.box(-13, -2, -22, 13, 0, 18, "spruce_planks")
    h.walls(-13, 1, -22, 13, 7, 18, Mix(("spruce_log[axis=y]", 3), ("dark_oak_log[axis=y]", 2)))
    h.box(-12, 1, -21, 12, 7, 17, "air")
    h.gable(-13, -22, 13, 18, 8, "dark_oak", 2, "z", "spruce_planks")
    h.box(-3, 1, 17, 3, 5, 19, "air")
    for z in range(-18, 16, 8):
        for x in (-6, 6):
            h.box(x, 1, z, x, 13, z, log("stripped_dark_oak_log"))
        h.box(-1, 0, z, 1, 0, z + 2, "magma_block")
        h.set(0, 1, z + 1, FIRE)
        for x in (-15, 15):
            h.curve([(x * .85, 7, z), (x * 1.15, 13, z), (x * .75, 22, z)], 1.1, .3, BONE, steps=6)
    h.box(-4, 1, -21, 4, 2, -17, "polished_blackstone")
    h.box(-1, 3, -20, 1, 7, -20, BONE)
    h.set(0, 3, -19, stair("polished_blackstone", "north"))
    for x in (-2, 2):
        h.set(x, 6, -20, "wither_skeleton_skull[rotation=0]")
        h.banner(x * 4, 5, -21, "south", "red")
    h.chest(3, 3, -20, "south", "orc")
    h.ellipsoid(0, 15, 20, 3, 3, 2, BONE)
    for x in (-1, 1):
        h.box(x, 15, 21, x, 16, 22, "air")
        h.curve([(x * 3, 17, 20), (x * 7, 19, 20), (x * 8, 24, 20)], 1.2, .3, BONE)
    c.stamp(h, 0, 0, -8, 0)
    # fighting pit
    c.cyl(-52, 14, 14, -4, 0, "stone")
    c.cyl(-52, 14, 12, -3, 0, "air")
    c.cyl(-52, 14, 12, -4, -4, Mix(("sand", 4), ("red_sand", 1), ("bone_block[axis=x]", .3)))
    c.cyl(-52, 14, 14, 1, 1, "spruce_fence", thick=1)
    c.box(-41, -3, 13, -41, 1, 13, "ladder[facing=west]")
    c.box(-40, -3, 13, -40, 0, 13, "stone")
    c.stamp(house(13, 9, 5, wall="cobblestone", post="stripped_spruce_log", roof="dark_oak", inside="forge", pane="iron_bars"), 50, 0, 10, 1)
    for k, (x, z) in enumerate(ring(22, 5, .6)):
        c.stamp(totem(7 + k % 2, color=("red", "black")[k % 2]), round(x) if abs(x) > 16 else round(x) + (18 if x > 0 else -18), 0, round(z) + 4, k % 4)
    lots(c, [orc_hut], ring(46, 13, .3) + ring(60, 19, .1), ground=("coarse_dirt", "dirt_path", "packed_mud", "grass_block", "gravel"), seed=2)
    for k, (x, z) in enumerate(ring(53, 9, .5)):
        if c.get(round(x), 1, round(z)) in (None, "air"):
            c.box(round(x) - 1, 0, round(z) - 1, round(x) + 1, 0, round(z) + 1, "cobblestone")
            c.set(round(x), 1, round(z), FIRE)
    return c


# --- volcano: dwarves and demons


def dwarf_house(n=0):
    w, d = ((9, 9), (11, 9), (9, 7))[n % 3]
    c = house(w, d, 4, base="polished_deepslate", post="polished_basalt", wall=("deepslate_bricks", "tuff_bricks", "polished_tuff")[n % 3], roof=("deepslate_tile", "waxed_cut_copper", "waxed_weathered_cut_copper")[n // 2 % 3],
              floor="dark_oak_planks", door="spruce", pane="orange_stained_glass_pane", inside=("home", "forge")[n % 2], bed="orange")
    return c


# Shelved (2026-12-23): a walled town looked forced into the volcano. It comes back when it has a fitting site.
@place("dwarf_forge_town", "드워프 대장장이 마을", "volcano_town", "deepslate", shelved=True)
def dwarf_forge_town():
    c = Canvas(92, 56, down=6)
    c.ground(88, "smooth_basalt", "basalt", "deepslate", clear=5, depth=3, rough=1)
    c.cyl(0, 0, 87, 0, 0, Mix(("smooth_basalt", 5), ("basalt", 1), ("tuff", 2)), only=["smooth_basalt"])
    road = Mix(("polished_deepslate", 3), ("deepslate_tiles", 3), ("polished_tuff", 1))
    c.cyl(0, 0, 40, 0, 0, road, thick=5)
    for dx, dz in DIRS.values():
        c.path([(dx * 20, dz * 20), (dx * 88, dz * 88)], 7, road)
    ring_wall(c, 82, 9, DEEP, 4, "polished_deepslate", ("south", "west", "east", "north"), 3, 6, "deepslate_brick_wall")
    # lava channels from the great forge to the wall
    for a in (math.pi / 4, 3 * math.pi / 4, 5 * math.pi / 4, 7 * math.pi / 4):
        p, q = (math.cos(a) * 18, math.sin(a) * 18), (math.cos(a) * 74, math.sin(a) * 74)
        c.path([p, q], 5, "polished_blackstone_bricks")
        c.path([p, q], 5, "polished_blackstone_bricks", -1)
        c.path([p, q], 2.2, "lava")
        x, z = q
        c.cyl(x, z, 5, -2, 0, "polished_blackstone_bricks")
        c.cyl(x, z, 4, -1, 0, "lava")
        x, z = round(math.cos(a) * 40), round(math.sin(a) * 40)
        c.box(x - 4, 1, z - 4, x + 4, 1, z + 4, "polished_deepslate_slab[type=bottom]")
    # the great forge
    f = Canvas(26, 54, 22, 5)
    f.box(-20, -3, -16, 20, 1, 16, "polished_deepslate")
    f.box(-18, 2, -14, 18, 15, 14, DEEP)
    f.box(-16, 2, -12, 16, 15, 12, "air")
    for x in range(-18, 19, 6):
        for z in (-15, 15):
            f.box(x, 1, z, x, 17, z, "polished_basalt[axis=y]")
    f.gable(-18, -14, 18, 14, 16, "deepslate_tile", 2, "x", "deepslate_bricks")
    for z in (-14, 14):
        for x in range(-15, 16, 6):
            f.box(x - 1, 6, z, x + 1, 11, z, "orange_stained_glass")
    f.box(-3, 2, 13, 3, 8, 16, "air")
    for i in range(2):
        f.box(-3, 1 - i, 16 + i, 3, 1 - i, 16 + i, stair("polished_deepslate", "north"))
    for x in (-12, 12):  # chimneys
        f.box(x - 3, 1, -13, x + 3, 40, -7, "deepslate_bricks")
        f.box(x - 1, 2, -11, x + 1, 40, -9, "air")
        f.box(x - 1, 2, -7, x + 1, 5, -7, "air")
        f.box(x - 1, 1, -11, x + 1, 1, -9, "lava")
        f.walls(x - 4, 39, -14, x + 4, 40, -6, "waxed_cut_copper")
        f.box(x - 1, 38, -11, x + 1, 38, -9, "hay_block[axis=y]")
        f.box(x - 1, 39, -11, x + 1, 39, -9, "campfire[lit=true,signal_fire=true]")
    f.box(-4, 2, -3, 4, 2, 3, "polished_blackstone")  # a giant anvil
    f.box(-2, 3, -2, 2, 4, 2, "iron_block")
    f.box(-6, 5, -2, 5, 7, 2, "iron_block")
    f.box(-8, 6, -1, -7, 7, 1, "iron_block")
    for x in (-14, 14):
        for z in (2, 6, 10):
            f.set(x, 2, z, ("anvil[facing=north]", "smithing_table", "blast_furnace[facing=%s,lit=true]" % ("east" if x < 0 else "west"))[z // 4 % 3])
    f.chest(0, 2, -11, "south", "smith")
    f.chest(2, 2, -11, "south", "smith")
    for x in (-10, 0, 10):
        f.hang(x, 17, 6, 5)
    c.stamp(f, 0, 0, 0)
    # dwarf kings at the south gate
    for x in (-13, 13):
        s = Canvas(6, 28, 6, 2)
        s.box(-4, -1, -4, 4, 3, 4, "polished_deepslate")
        s.box(-3, 4, -2, 3, 8, 2, "polished_tuff")
        s.box(-4, 9, -3, 4, 15, 3, "tuff_bricks")
        s.box(-2, 16, -2, 2, 20, 2, "polished_tuff")
        s.box(-2, 10, 3, 2, 17, 4, "waxed_copper_block")
        s.box(-3, 21, -3, 3, 21, 3, "gold_block")
        for a in (-3, 0, 3):
            s.set(a, 22, 3, "gold_block")
        for a in (-1, 1):
            s.set(a, 19, 2, "ochre_froglight[axis=y]")
        s.box(-5, 8, 0, -5, 14, 2, "polished_tuff")
        s.box(5, 8, 0, 5, 14, 2, "polished_tuff")
        s.box(5, 1, 4, 5, 13, 4, "stripped_dark_oak_log[axis=y]")
        s.box(4, 13, 3, 6, 17, 5, "iron_block")
        c.stamp(s, x, 0, 72)
    # the mine, north-west
    m = Canvas(12, 18, 10, 5)
    m.ellipsoid(0, 0, -3, 11, 12, 7, Mix(("deepslate", 5), ("tuff", 3), ("deepslate_iron_ore", .3), ("deepslate_gold_ore", .2)), ymin=0)
    m.box(-2, 1, -7, 2, 5, 8, "air")
    m.box(0, 1, -6, 0, 1, 9, "rail[shape=north_south]")
    m.box(-2, 0, -7, 2, 0, 9, "gravel")
    for z in (4, 0, -4):
        for x in (-3, 3):
            m.box(x, 1, z, x, 5, z, log("stripped_spruce_log"))
        m.box(-3, 6, z, 3, 6, z, log("stripped_spruce_log", "x"))
        m.set(0, 5, z, HANG)
    m.box(-1, 1, -8, 1, 3, -8, "deepslate_gold_ore")
    m.chest(1, 1, -7, "south", "smith")
    c.stamp(m, -56, 0, -22, 3)
    c.stamp(house(17, 11, 5, base="polished_deepslate", wall="tuff_bricks", post="polished_basalt", roof="waxed_oxidized_cut_copper", floor="dark_oak_planks", door="dark_oak", floors=2, pane="orange_stained_glass_pane"), 54, 0, -18, 1)
    lots(c, [dwarf_house], ring(50, 26, .12) + ring(64, 34, .05) + ring(31, 14, .4) + ring(74, 40, 0), ground=("smooth_basalt", "basalt", "tuff"), seed=4)
    for x, z in ring(43, 20, .16):
        x, z = round(x), round(z)
        if c.get(x, 1, z) in (None, "air"):
            c.lamp(x, 1, z, "deepslate_brick_wall", 2)
    return c


@place("ember_spire", "잿불 공명탑", "volcano_tower", "blackstone")
def ember_spire():
    c = Canvas(21, 64, down=5)
    c.ground(18, ASH, "blackstone", "deepslate", rough=1)
    c.cyl(0, 0, 13, -2, 0, "polished_blackstone_bricks")
    c.cyl(0, 0, 12, -1, 0, "lava", thick=3)
    c.box(-2, 0, 5, 2, 0, 18, "polished_blackstone_bricks")
    for y in range(-2, 48):
        r = 6.5 - y * .075
        c.cyl(0, 0, r, y, y, DARK, thick=1.5)
        for k in range(4):
            a = y * .09 + k * math.pi / 2
            c.put(round(math.cos(a) * (r + .6)), y, round(math.sin(a) * (r + .6)), "magma_block" if y % 5 else "shroomlight")
    c.cyl(0, 0, 5, 0, 0, "polished_blackstone")
    for y in range(8, 47, 8):
        c.cyl(0, 0, 6 - y * .075 - .6, y, y, "polished_blackstone")
        c.set(0, y - 1, 0, SOUL_HANG)
    for y in range(1, 41):
        c.set(-2, y, 0, "ladder[facing=east]")
        c.set(-3, y, 0, "polished_blackstone")
    c.box(-1, 1, 4, 1, 3, 8, "air")
    for k in range(5):  # claws around a burning heart
        a = 2 * math.pi * k / 5
        c.curve([(math.cos(a) * 3, 46, math.sin(a) * 3), (math.cos(a) * 7, 51, math.sin(a) * 7), (math.cos(a) * 5, 58, math.sin(a) * 5), (math.cos(a) * 1.5, 62, math.sin(a) * 1.5)], 1.2, .3, "polished_blackstone")
    c.ellipsoid(0, 54, 0, 2.5, 2.5, 2.5, Mix(("magma_block", 2), ("shroomlight", 2)))
    c.chest(1, 41, 0, "west", "demon")
    for k in range(6):
        a = 2 * math.pi * k / 6 + .5
        c.line((math.cos(a) * 15, -1, math.sin(a) * 15), (math.cos(a) * 17, 6 + k % 3 * 2, math.sin(a) * 17), 1.4, .3, "basalt[axis=y]")
    return c


@place("demon_citadel", "마왕성", "volcano_boss", "blackstone")
def demon_citadel():
    c = Canvas(93, 100, down=7)
    c.ground(90, ASH, "blackstone", "deepslate", clear=5, depth=4, rough=1)
    c.cyl(0, 0, 82, -4, 0, "blackstone", thick=16)
    c.cyl(0, 0, 80, -3, -1, "lava", thick=12)
    c.cyl(0, 0, 80, 0, 0, "air", thick=12)
    c.box(-5, -4, 60, 5, 0, 84, DARK)
    c.box(-4, 1, 60, 4, 1, 84, "air")
    for z in range(62, 84, 5):
        for x in (-5, 5):
            c.box(x, 1, z, x, 3, z, "polished_blackstone_brick_wall")
            c.set(x, 4, z, "soul_lantern[hanging=false]")
    ring_wall(c, 64, 16, DARK, 4, "polished_blackstone", ("south",), 4, 9, "polished_blackstone_brick_wall")
    for k in range(8):
        a = math.pi / 4 * k + math.pi / 8
        x, z = round(math.cos(a) * 63), round(math.sin(a) * 63)
        c.stamp(round_tower(6, 26, wall=DARK, trim="gilded_blackstone", roof="nether_brick", floor="crimson_planks", roof_h=22, bell=.5, pane="red_stained_glass_pane", light=SOUL_HANG, door="crimson", tip=["iron_bars", "iron_bars"]), x, 0, z,
                (2 if z > 0 else 0) if abs(z) > abs(x) else (1 if x > 0 else 3))
        c.curve([(x * 1.03, 20, z * 1.03), (x * 1.12, 28, z * 1.12), (x * 1.02, 38, z * 1.02)], 1.5, .3, BONE, steps=6)
    c.cyl(0, 0, 59, 0, 0, Mix(("polished_blackstone_bricks", 4), ("cracked_polished_blackstone_bricks", 2), ("magma_block", .5), ("blackstone", 2)))
    # the keep
    c.box(-24, 0, -34, 24, 30, 10, DARK)
    c.box(-21, 1, -31, 21, 28, 7, "air")
    c.box(-21, 0, -31, 21, 0, 7, "polished_blackstone")
    c.box(-2, 0, -26, 2, 0, 12, "red_wool")
    c.walls(-25, 30, -35, 25, 31, 11, "gilded_blackstone")
    c.merlons(-25, -35, 25, 11, 32, "polished_blackstone_brick_wall")
    for x in range(-20, 21, 8):
        for z in (-34, 10):
            for zz in range(0, 3):
                if abs(x) > 5 or z < 0:
                    c.box(x - 1, 8, z + (zz if z < 0 else -zz), x + 1, 22, z + (zz if z < 0 else -zz), "red_stained_glass")
    for z in range(-28, 6, 8):
        for x in (-24, 24):
            for xx in range(3):
                c.box(x + (xx if x < 0 else -xx), 8, z, x + (xx if x < 0 else -xx), 22, z + 1, "red_stained_glass")
        for x in (-12, 12):
            c.cyl(x, z, 1.6, 1, 28, "polished_blackstone_bricks")
            c.put(x + (2 if x < 0 else -2), 6, z, "soul_wall_torch[facing=%s]" % ("east" if x < 0 else "west"))
    c.box(-4, 1, 7, 4, 13, 10, "air")
    c.ellipsoid(0, 13, 9, 4, 4, 3, "air")
    c.box(-9, 1, -30, 9, 2, -22, "polished_blackstone")
    c.box(-9, 1, -21, 9, 1, -21, stair("polished_blackstone", "north"))
    c.box(-3, 3, -30, 3, 14, -29, "obsidian")
    c.box(-2, 3, -28, 2, 4, -26, "crying_obsidian")
    c.set(0, 5, -27, stair("polished_blackstone", "north"))
    for x in (-4, 4):
        c.curve([(x, 10, -29), (x * 1.8, 16, -29), (x * 1.2, 23, -28)], 1.3, .3, BONE)
    c.chest(-5, 3, -28, "south", "demon")
    c.chest(5, 3, -28, "south", "demon")
    for x in (-15, 15):
        c.box(x - 3, 0, -28, x + 3, 0, 4, "polished_blackstone_bricks")
        c.box(x - 2, 0, -27, x + 2, 0, 3, "lava")
    # the great spire behind the throne, with horns
    for y in range(28, 82):
        r = 12.5 * (1 - (y - 28) / 58) ** .8
        c.cyl(0, -14, r, y, y, DARK, thick=2)
        if y % 9 == 0:
            c.cyl(0, -14, r + 1, y, y, "gilded_blackstone", thick=1.2)
    for a in range(4):
        dx, dz = list(DIRS.values())[a]
        c.box(dx * 10 - abs(dz), 36, -14 + dz * 10 - abs(dx), dx * 12 + abs(dz), 44, -14 + dz * 12 + abs(dx), "red_stained_glass")
    for x in (-1, 1):
        c.curve([(x * 8, 48, -14), (x * 24, 56, -14), (x * 28, 72, -12), (x * 20, 90, -8)], 3.4, .5, Mix(("blackstone", 3), ("basalt[axis=y]", 2)), steps=9)
        for z in (-34, 10):
            c.stamp(round_tower(6, 40, wall=DARK, trim="gilded_blackstone", roof="nether_brick", floor="crimson_planks", roof_h=24, bell=.5, pane="red_stained_glass_pane", light=SOUL_HANG, door="crimson", tip=["iron_bars", "iron_bars"]), x * 24, 0, z, 0)
    c.ellipsoid(0, 84, -14, 3, 4, 3, Mix(("shroomlight", 2), ("magma_block", 3)))
    # courtyard: statues, chains, gallows
    for x in (-34, 34):
        for z in (30, 44):
            c.stamp(statue("polished_blackstone_bricks", "shroomlight"), x // 2 if z == 44 else x, 0, z, 0)
    for k, (x, z) in enumerate(ring(48, 12, .26)):
        x, z = round(x), round(z)
        if c.get(x, 1, z) in (None, "air"):
            c.line((x, -1, z), (x + (2 if k % 2 else -2), 7 + k % 4, z), 1.2, .3, "basalt[axis=y]")
    for x in (-9, 9):
        c.box(x - 2, 0, 20, x + 2, 0, 24, "soul_soil")
        c.box(x - 1, 1, 21, x + 1, 1, 23, "soul_fire")
    return c


# --- winter: wizards and the ice queen


def wizard_house(n=0):
    roofs = ("purple_concrete", "blue_concrete", "purpur", "cyan_concrete")
    if n % 3 == 2:
        c = round_tower(4, 13, wall=Mix(("deepslate_bricks", 3), ("polished_deepslate", 1)), trim="polished_diorite", roof=roofs[n % 4], roof_h=14, bell=.9, floor="spruce_planks", pane="purple_stained_glass_pane", light=SOUL_HANG, tip=["end_rod[facing=up]"])
        c.chest(1, 1, -2, "south", "arcane", "barrel")
        return c
    return house(((9, 9), (11, 9))[n % 2][0], 9, 5, base="polished_deepslate", post="stripped_dark_oak_log", wall=("calcite", "light_gray_terracotta")[n % 2], roof=roofs[n % 4], floor="spruce_planks", door="dark_oak", pane="light_blue_stained_glass_pane",
                 light=SOUL_HANG, steep=True, axis="xz"[n // 2 % 2], bed="purple", inside=("home", "library")[n % 2])


@place("wizard_town", "마법사의 마을과 마탑 학원", "winter_town", "stone")
def wizard_town():
    c = Canvas(92, 122, down=5)
    c.ground(88, "snow_block", "dirt", "stone", clear=5, depth=3, rough=1)
    road = Mix(("polished_andesite", 3), ("stone_bricks", 2), ("polished_diorite", 2))
    c.cyl(0, 0, 42, 0, 0, road, thick=4)
    c.cyl(0, 0, 70, 0, 0, road, thick=3)
    for dx, dz in DIRS.values():
        c.path([(dx * 14, dz * 14), (dx * 88, dz * 88)], 6, road)
    # rune circle around the academy
    c.cyl(0, 0, 28, 0, 0, "polished_deepslate")
    c.cyl(0, 0, 27, 0, 0, "amethyst_block", thick=1)
    c.cyl(0, 0, 21, 0, 0, "lapis_block", thick=1)
    star = ring(26.5, 7, -math.pi / 2)
    for k in range(7):
        c.path([star[k], star[(k + 3) % 7]], 1.2, "purpur_block")
    for x, z in star:
        c.box(round(x), 0, round(z), round(x), 4, round(z), "polished_deepslate")
        crystal(c, round(x), 5, round(z), 5, r=1.2)
    # the academy: a tower that widens, with side towers and a floating crystal
    wall = Mix(("deepslate_bricks", 6), ("polished_deepslate", 2), ("deepslate_tiles", 2))
    c.cyl(0, 0, 15, -3, 8, wall, thick=2)
    c.cyl(0, 0, 13, 1, 8, "air")
    c.cyl(0, 0, 13, 0, 0, Mix(("polished_diorite", 1), ("polished_andesite", 1)))
    c.cyl(0, 0, 16, 9, 9, "polished_diorite")
    c.cyl(0, 0, 16, 10, 10, "polished_deepslate_wall", thick=1)
    for y in range(9, 62):
        c.cyl(0, 0, 9.5 if y < 50 else 9.5 + (y - 50) * .35, y, y, wall, thick=1.6)
    for y in range(9, 62, 9):
        c.cyl(0, 0, 8.2, y, y, "spruce_planks")
        c.cyl(0, 0, 10.2, y, y, "polished_diorite", thick=1)
        c.hang(0, y - 1, 0, 1, SOUL_HANG)
        for dx, dz in DIRS.values():
            c.box(dx * 10 - 1 * abs(dz), y + 3, dz * 10 - 1 * abs(dx), dx * 8 + 1 * abs(dz), y + 6, dz * 8 + 1 * abs(dx), "purple_stained_glass")
        for x, z in ring(7, 10, .3):
            c.box(round(x), y + 1, round(z), round(x), y + 3, round(z), "bookshelf")
    for y in range(1, 63):
        a = y * .35
        for rr in (4, 5):
            x, z = round(math.cos(a) * rr), round(math.sin(a) * rr)
            c.box(x, y + 1, z, x, y + 3, z, "air")
            c.set(x, y, z, slab("polished_andesite"))
    c.cyl(0, 0, 14, 62, 62, "polished_diorite")
    c.cyl(0, 0, 14, 63, 63, "polished_deepslate_wall", thick=1)
    c.cyl(0, 0, 9, 62, 70, wall, thick=1.4)
    c.cyl(0, 0, 7.6, 63, 70, "air")
    for dx, dz in DIRS.values():
        c.box(dx * 7 - abs(dz), 63, dz * 7 - abs(dx), dx * 10 + abs(dz), 65, dz * 10 + abs(dx), "air")
    c.spire(0, 0, 11.5, 71, 32, "purple_concrete", ["gold_block"], .8)
    c.ellipsoid(0, 111, 0, 2.6, 5, 2.6, Mix(("amethyst_block", 3), ("sea_lantern", 1)))
    c.set(0, 63, 0, "enchanting_table")
    c.chest(3, 63, -3, "south", "arcane")
    c.chest(-3, 63, -3, "south", "arcane")
    for dx, dz in DIRS.values():
        c.box(dx * 11 - 2 * abs(dz), 1, dz * 11 - 2 * abs(dx), dx * 17 + 2 * abs(dz), 5, dz * 17 + 2 * abs(dx), "air")
    for k, (x, z) in enumerate(ring(17, 4, math.pi / 4)):
        c.stamp(round_tower(4, 30 + k * 4, wall=wall, trim="polished_diorite", roof=("blue_concrete", "purpur")[k % 2], roof_h=16, bell=.8, pane="purple_stained_glass_pane", light=SOUL_HANG, tip=["end_rod[facing=up]"]), round(x), 0, round(z), 0)
        bridge(c, (round(x) * .78, 28, round(z) * .78), (round(x) * .5, 28, round(z) * .5), 0, "spruce", "spruce_fence")
    for k, (x, z) in enumerate(ring(30, 6, .5)):  # floating stones with crystals
        y = 34 + 9 * (k % 3)
        c.ellipsoid(x, y, z, 3, 3, 3, Mix(("stone", 3), ("andesite", 1), ("snow_block", 1)), ymax=y)
        crystal(c, round(x), y + 1, round(z), 5 + k % 3)
    # observatory and greenhouse
    o = Canvas(12, 26, 12, 3)
    o.cyl(0, 0, 9, -2, 8, "polished_diorite", thick=1.5)
    o.cyl(0, 0, 7.5, 0, 0, "spruce_planks")
    o.cyl(0, 0, 7.5, 1, 9, "air")
    o.dome(0, 0, 9, 9, "waxed_oxidized_copper", 9, 1.2)
    o.shape(-1, 9, -10, 1, 20, 1, lambda X, Y, Z: Z < 1, "air", only=["waxed_oxidized_copper"])
    o.line((0, 4, 2), (0, 17, -8), 1.6, 1.3, "waxed_copper_block")
    o.set(0, 18, -9, "light_blue_stained_glass")
    o.door(0, 1, 9, "south", "dark_oak")
    o.box(0, 1, 8, 0, 2, 8, "air")
    o.set(4, 1, 0, "cartography_table")
    o.chest(-5, 1, 0, "east", "arcane")
    c.stamp(o, -56, 0, -10, 3)
    g = Canvas(9, 14, 13, 2)
    g.box(-7, -1, -11, 7, 0, 11, "polished_deepslate")
    g.box(-6, 0, -10, 6, 0, 10, "podzol")
    g.box(-1, 0, -10, 1, 0, 11, "polished_andesite")
    g.walls(-7, 1, -11, 7, 5, 11, "light_blue_stained_glass")
    g.box(-6, 1, -10, 6, 5, 10, "air")
    g.gable(-7, -11, 7, 11, 6, "waxed_oxidized_cut_copper", 0, "z", "light_blue_stained_glass")
    for z in range(-9, 10, 3):
        for x in (-5, -3, 3, 5):
            g.set(x, 1, z, ("flowering_azalea", "warped_fungus", "crimson_fungus", "red_mushroom", "azalea")[(x + z) % 5])
    g.door(0, 1, 11, "south", "warped")
    g.hang(0, 9, 0, 3, SOUL_HANG)
    c.stamp(g, 56, 0, 14, 1)
    lots(c, [wizard_house], ring(52, 28, .1) + ring(80, 42, .03) + ring(62, 34, .07), ground=("snow_block",), seed=6)
    for r, n in ((44, 16), (72, 26)):
        for x, z in ring(r, n, .1):
            x, z = round(x), round(z)
            if c.get(x, 1, z) in (None, "air"):
                c.lamp(x, 1, z, "polished_deepslate_wall", 2, "soul_lantern[hanging=false]")
    for k, (x, z) in enumerate(ring(66, 14, .2)):
        if c.get(round(x), 1, round(z)) in (None, "air") and c.get(round(x), 0, round(z)) == "snow_block" and c.get(round(x) + 2, 2, round(z)) in (None, "air"):
            c.pine(round(x), round(z), 7 + k % 3)
    return c


@place("frost_tower", "서리 공명탑", "winter_tower", "packed_ice")
def frost_tower():
    c = Canvas(21, 66, down=5)
    c.ground(18, "snow_block", "packed_ice", "stone", rough=1.5)
    c.cyl(0, 0, 10, 0, 0, "polished_diorite")
    for y in range(-2, 40):
        t = y * .06
        r = 6.2 - y * .06

        def hexa(X, Y, Z, t=t, r=r, inner=0.0):
            a = np.arctan2(Z, X) + t
            d = np.hypot(X, Z) * np.cos(np.mod(a, math.pi / 3) - math.pi / 6)
            return (d <= r) & (d > r - 1.7)
        c.shape(-8, y, -8, 8, y, 8, hexa, ICE if y % 8 else "blue_ice")
    for y in range(8, 40, 8):
        c.cyl(0, 0, 4.2 - y * .05, y, y, "packed_ice")
        c.set(0, y - 1, 0, SOUL_HANG)
    c.cyl(0, 0, 4, 0, 0, "blue_ice")
    c.box(-2, 1, 0, -2, 33, 0, "ladder[facing=east]")
    c.box(-3, 1, 0, -3, 33, 0, "packed_ice")
    c.box(-1, 1, 3, 1, 3, 8, "air")
    for k in range(9):
        a = 2 * math.pi * k / 9
        crystal(c, math.cos(a) * 3, 36, math.sin(a) * 3, 9 + k % 3 * 4, (math.cos(a) * 6, math.sin(a) * 6), Mix(("blue_ice", 2), ("packed_ice", 2), ("light_blue_stained_glass", 1)), "snow[layers=2]", 1.5)
    crystal(c, 0, 38, 0, 22, (0, 0), Mix(("light_blue_stained_glass", 3), ("sea_lantern", 1)), "end_rod[facing=up]", 2.4)
    for k in range(10):
        a = 2 * math.pi * k / 10 + .3
        crystal(c, math.cos(a) * 14, -1, math.sin(a) * 14, 5 + k % 4 * 2, (math.cos(a) * 3, math.sin(a) * 3), ICE, "snow[layers=1]", 1.6)
    c.chest(1, 33, 0, "west", "frost")
    return c


@place("ice_palace", "얼음 여왕의 궁전", "winter_boss", "packed_ice")
def ice_palace():
    c = Canvas(92, 92, down=6)
    c.ground(88, "snow_block", "packed_ice", "stone", clear=5, depth=3, rough=1)
    white = Mix(("snow_block", 3), ("smooth_quartz", 4), ("white_concrete", 2), ("packed_ice", 1))
    c.cyl(0, 0, 70, 0, 0, "blue_ice", thick=10)
    c.cyl(0, 0, 70, -1, -1, "packed_ice", thick=10)
    c.path([(0, 30), (0, 88)], 9, "polished_diorite")
    ring_wall(c, 56, 12, white, 3, "smooth_quartz", ("south",), 4, 8, "ice")
    for k in range(10):
        a = 2 * math.pi * k / 10 + math.pi / 10
        x, z = round(math.cos(a) * 56), round(math.sin(a) * 56)
        c.stamp(round_tower(4, 22, wall=white, trim="blue_ice", roof="light_blue_concrete", floor="polished_diorite", roof_h=18, bell=.4, pane="light_blue_stained_glass_pane", light=SOUL_HANG, door="pale_oak", tip=["ice", "ice"]), x, 0, z, (2 if z > 0 else 0) if abs(z) > abs(x) else (1 if x > 0 else 3))
    c.cyl(0, 0, 53, 0, 0, Mix(("polished_diorite", 4), ("snow_block", 3), ("packed_ice", 2)))
    c.path([(0, 0), (0, 56)], 7, Mix(("blue_ice", 1), ("smooth_quartz", 3)))
    # terraces and stairs
    for i in range(3):
        c.box(-30 + i * 2, 1 + i * 2, -36 + i * 2, 30 - i * 2, 2 + i * 2, 16 - i * 4, white)
    for i in range(6):
        c.box(-5, 1 + i, 22 - i * 2 - 1, 5, 1 + i, 22 - i * 2, "smooth_quartz")
        c.box(-5, 0, 22 - i * 2 - 1, 5, i, 22 - i * 2, "packed_ice")
        c.box(-5, 2 + i, 22 - i * 2 - 1, 5, 9 + i, 22 - i * 2, "air")
    # the great hall
    c.box(-18, 6, -30, 18, 30, 6, white)
    c.box(-16, 7, -28, 16, 32, 4, "air")
    c.box(-16, 6, -28, 16, 6, 4, Mix(("blue_ice", 2), ("polished_diorite", 5)))
    for x in range(-14, 15, 7):
        for z in (-30, -29, 5, 6):
            if not (x == 0 and z > 0):
                c.box(x - 1, 11, z, x + 1, 25, z, "light_blue_stained_glass")
    for z in range(-26, 4, 7):
        for x in (-18, -17, 17, 18):
            c.box(x, 11, z - 1, x, 25, z + 1, "light_blue_stained_glass")
        for x in (-10, 10):
            c.box(x, 7, z, x, 30, z, "quartz_pillar[axis=y]")
    c.box(-3, 7, 4, 3, 15, 7, "air")
    c.ellipsoid(0, 15, 6, 3, 4, 2, "air")
    top = c.hip(-18, -30, 18, 6, 31, "light_blue_concrete", 1, 9)
    c.box(-10, top, -22, 10, top, -2, "packed_ice")
    c.hip(-9, -21, 9, -3, top + 1, "light_blue_concrete", 0)
    c.box(-7, 7, -28, 7, 8, -21, "packed_ice")
    c.box(-7, 7, -20, 7, 7, -20, stair("smooth_quartz", "north"))
    c.box(-2, 9, -27, 2, 9, -25, "blue_ice")
    c.set(0, 10, -26, stair("quartz", "north"))
    for k in range(-4, 5):
        crystal(c, k * 1.5, 9, -28, 12 - abs(k) * 2, (k * .8, 0), "blue_ice", "ice", 1)
    c.chest(-4, 9, -26, "south", "frost")
    c.chest(4, 9, -26, "south", "frost")
    c.hang(0, 38, -10, 12, "sea_lantern")
    # towers
    for x, z, r, h in ((-18, -30, 6, 44), (18, -30, 6, 44), (-18, 6, 5, 36), (18, 6, 5, 36), (0, -34, 8, 56)):
        c.stamp(round_tower(r, h, wall=white, trim="blue_ice", roof="light_blue_concrete", floor="polished_diorite", roof_h=int(r * 3.8), bell=.45, pane="light_blue_stained_glass_pane", light=SOUL_HANG, door="pale_oak", tip=["ice", "ice", "ice"], storey=8), x, 0, z, 0)
    # frozen garden: crystal trees and spikes
    for k, (x, z) in enumerate(ring(42, 14, .22)):
        x, z = round(x), round(z)
        if abs(x) > 8 and c.get(x, 1, z) in (None, "air"):
            if k % 2:
                c.tree(x, z, 6, "stripped_birch_log", Mix(("light_blue_stained_glass", 2), ("ice", 2), ("white_stained_glass", 1)), 3, seed=k)
            else:
                for j in range(3):
                    crystal(c, x + j - 1, 0, z, 7 + j * 2, (j * 2 - 2, j - 1), ICE, "snow[layers=1]", 1.2)
    for k, (x, z) in enumerate(ring(80, 26, .1)):
        if abs(x) > 8 or z < 0:
            crystal(c, x, -1, z, 6 + k * 5 % 9, (x * .06, z * .06), ICE, "snow[layers=1]", 1.8)
    return c


# --- desert: the oasis city and the dead kings


def desert_house(n=0):
    w, d = ((9, 9), (11, 9), (7, 9))[n % 3]
    h = 4 if n % 2 else 5
    rx, rz = w // 2, d // 2
    f = 1 + n % 2
    c = Canvas(rx + 3, h * f + 8, rz + 3, 3)
    wall = (SAND, Mix(("smooth_sandstone", 4), ("white_terracotta", 1)), Mix(("mud_bricks", 3), ("packed_mud", 2)))[n % 3]
    c.box(-rx, -2, -rz, rx, 0, rz, "sandstone")
    c.walls(-rx, 1, -rz, rx, h * f, rz, wall)
    for k in range(f):
        c.box(-rx + 1, k * h + 1, -rz + 1, rx - 1, k * h + h - 1, rz - 1, "air")
        c.box(-rx + 1, k * h, -rz + 1, rx - 1, k * h, rz - 1, "smooth_sandstone" if k == 0 else "acacia_planks")
        for x in (-rx + 2, rx - 2):
            for z in (-rz, rz):
                c.box(x, k * h + 2, z, x, k * h + 3, z, "acacia_fence" if k % 2 else ("cyan_stained_glass_pane", "acacia_fence")[n % 2])
        c.set(0, k * h + h - 1, 0, HANG)
    c.box(-rx + 1, h * f, -rz + 1, rx - 1, h * f, rz - 1, "smooth_sandstone")
    c.merlons(-rx, -rz, rx, rz, h * f + 1, "cut_sandstone")
    c.box(rx - 1, 1, 0, rx - 1, h * f, 0, "ladder[facing=west]")
    c.door(0, 1, rz, "south", "acacia")
    col = ("red", "orange", "cyan", "purple", "lime")[n % 5]
    for x in (-1, 0, 1):
        c.set(x, 4 if h > 4 else 3, rz + 1, f"{col}_wool")
    c.bed(-rx + 1, 1, -rz + 2, "north", col)
    c.set(rx - 1, 1, -rz + 1, "decorated_pot[facing=south]")
    if n % 2:
        c.chest(0, 1, -rz + 1, "south", "desert", "barrel")
        for x in (-2, 2):
            c.box(x, h * f + 1, -1, x, h * f + 2, -1, "acacia_fence")
            c.box(x, h * f + 1, 2, x, h * f + 2, 2, "acacia_fence")
        c.box(-2, h * f + 3, -1, 2, h * f + 3, 2, f"{col}_wool")
    return c


def minaret(h=30, dome="waxed_oxidized_copper"):
    c = Canvas(6, h + 14, 6, 3)
    c.cyl(0, 0, 4, -2, 3, "cut_sandstone")
    c.cyl(0, 0, 3, 4, h, SAND, thick=1.3)
    c.cyl(0, 0, 1.6, 1, h, "air")
    c.cyl(0, 0, 4.4, h - 5, h - 5, "smooth_sandstone")
    c.cyl(0, 0, 4.4, h - 4, h - 4, "sandstone_wall", thick=1)
    c.box(0, h - 4, 3, 0, h - 3, 3, "air")
    c.box(0, 1, 2, 0, 2, 4, "air")
    c.box(0, 1, -1, 0, h - 4, -1, "ladder[facing=south]")
    c.box(0, 1, -2, 0, h - 4, -2, "sandstone")
    c.cyl(0, 0, 4, h + 1, h + 1, "chiseled_sandstone")
    c.dome(0, 0, 3.4, h + 2, dome, 5)
    c.box(0, h + 7, 0, 0, h + 9, 0, "gold_block")
    return c


@place("oasis_city", "사막의 오아시스 왕도", "desert_town", "sandstone")
def oasis_city():
    c = Canvas(92, 66, down=6)
    c.ground(89, "sand", "sandstone", "sandstone", clear=5, depth=3)
    road = Mix(("smooth_sandstone", 4), ("cut_sandstone", 2), ("sand", 2))
    c.cyl(0, 0, 46, 0, 0, road, thick=5)
    for dx, dz in DIRS.values():
        c.path([(dx * 22, dz * 22), (dx * 89, dz * 89)], 7, road)
    ring_wall(c, 84, 11, SAND, 4, "smooth_sandstone", ("south", "east", "west"), 3, 7, "cut_sandstone")
    for k in range(10):
        a = 2 * math.pi * k / 10 + math.pi / 10
        x, z = round(math.cos(a) * 83), round(math.sin(a) * 83)
        c.box(x - 4, -2, z - 4, x + 4, 16, z + 4, SAND)
        c.box(x - 3, 1, z - 3, x + 3, 15, z + 3, "air")
        c.merlons(x - 4, z - 4, x + 4, z + 4, 17, "cut_sandstone")
        c.box(x - 4, 12, z - 4, x + 4, 12, z + 4, "orange_terracotta", only=["sandstone", "smooth_sandstone", "cut_sandstone"])
    # the oasis
    c.shape(-24, -4, -20, 24, 0, 20, lambda X, Y, Z: (X / 22) ** 2 + (Z / 17) ** 2 + .12 * np.sin(np.arctan2(Z, X) * 3) <= 1, "grass_block")
    for y in range(-3, 1):
        c.shape(-24, y, -20, 24, y, 20, lambda X, Y, Z, y=y: (X / (17 + y)) ** 2 + (Z / (12 + y)) ** 2 + .12 * np.sin(np.arctan2(Z, X) * 3) <= 1, "water")
    for k, (x, z) in enumerate(ring(1, 11, .2)):
        c.stamp(palm(7 + k % 4, 2 + k % 2, k * .3), round(x * 20.5), 0, round(z * 15.5), k % 4)
    c.scatter(-24, -20, 24, 20, .3, Mix(("short_grass", 5), ("fern", 2), ("blue_orchid", 1), ("poppy", 1)), 3)
    # the palace, north
    p = Canvas(36, 56, 24, 3)
    p.box(-30, -2, -18, 30, 2, 18, "cut_sandstone")
    p.box(-28, 3, -16, 28, 15, 12, SAND)
    p.box(-26, 3, -14, 26, 14, 10, "air")
    p.box(-26, 2, -14, 26, 2, 10, Mix(("smooth_sandstone", 1), ("cyan_terracotta", 1)))
    p.box(-28, 15, -16, 28, 15, 12, "smooth_sandstone")
    p.merlons(-28, -16, 28, 12, 16, "cut_sandstone")
    for x in range(-24, 25, 8):
        p.box(x - 1, 3, 13, x + 1, 13, 17, "air")
        for xx in (x - 4, x + 4):
            p.box(xx, 3, 16, xx, 12, 16, "quartz_pillar[axis=y]")
        if x:
            p.box(x - 1, 5, 12, x + 1, 10, 12, "cyan_stained_glass_pane")
            p.box(x - 1, 5, -16, x + 1, 10, -16, "cyan_stained_glass_pane")
    p.box(-28, 13, 13, 28, 14, 17, "smooth_sandstone")
    p.box(-28, 12, 17, 28, 12, 17, "orange_terracotta")
    p.box(-2, 3, 10, 2, 9, 13, "air")
    for i in range(3):
        p.box(-5, 2 - i, 18 + i, 5, 2 - i, 18 + i, stair("smooth_sandstone", "north"))
    p.cyl(0, -2, 13, 16, 21, SAND, thick=1.5)
    p.cyl(0, -2, 11.5, 15, 21, "air")
    p.dome(0, -2, 13, 22, "waxed_oxidized_copper", 14, 1.3)
    p.cyl(0, -2, 13.5, 21, 21, "gold_block", thick=1)
    p.box(0, 36, -2, 0, 40, -2, "gold_block")
    for x in (-20, 20):
        p.dome(x, -2, 7, 16, "waxed_oxidized_copper", 8, 1.2)
        p.box(x, 24, -2, x, 26, -2, "gold_block")
    p.hang(0, 35, -2, 14, "ochre_froglight[axis=y]")
    p.box(-4, 3, -13, 4, 3, -9, "red_wool")
    p.box(-1, 4, -13, 1, 8, -13, "gold_block")
    p.set(0, 4, -12, stair("smooth_quartz", "north"))
    p.chest(-3, 4, -13, "south", "desert")
    p.chest(3, 4, -13, "south", "desert")
    c.pad(-34, -78, 34, -36, "smooth_sandstone", clear=0)
    c.stamp(p, 0, 0, -56)
    for x, z in ((-32, -40), (32, -40), (-32, -74), (32, -74)):
        c.stamp(minaret(34), x, 0, z, 0)
    # bazaar
    for k, r in enumerate((27, 32, 37)):
        for s in (-1, 1):
            c.stamp(stall(("red", "cyan", "purple", "orange", "lime")[(k * 2 + s) % 5], "acacia"), 7 * s, 0, r + 1, 1 if s > 0 else 3)
            c.stamp(stall(("yellow", "magenta", "blue")[k % 3], "acacia"), (r + 4) * s, 0, 7, 0)
    c.stamp(minaret(24), -40, 0, 30, 0)
    lots(c, [desert_house], ring(52, 26, .1) + ring(63, 34, .06) + ring(74, 42, .02) + ring(36, 18, .2), ground=("sand",), margin=0, seed=7)
    for x, z in ring(43, 18, .1):
        x, z = round(x), round(z)
        if c.get(x, 1, z) in (None, "air"):
            c.lamp(x, 1, z, "sandstone_wall", 2)
    return c


@place("sun_obelisk", "태양의 공명탑", "desert_tower", "sandstone")
def sun_obelisk():
    c = Canvas(21, 64, down=5)
    c.ground(18, "sand", "sandstone", "sandstone")
    for i in range(4):
        c.box(-12 + i * 2, i, -12 + i * 2, 12 - i * 2, i, 12 - i * 2, "cut_sandstone" if i % 2 else "smooth_sandstone")
    for y in range(4, 46):
        w = 5 - (y - 4) // 14
        c.walls(-w, y, -w, w, y, w, SAND if (y - 4) % 14 else "chiseled_sandstone")
        c.box(-w + 1, y, -w + 1, w - 1, y, w - 1, "air")
        if (y - 4) % 7 == 3:
            c.walls(-w, y, -w, w, y, w, Mix(("orange_terracotta", 2), ("lapis_block", 1), ("sandstone", 1)))
    for y in (3, 18, 32, 45):
        c.box(-2, y, -2, 2, y, 2, "smooth_sandstone")
    for i in range(5):
        c.box(-3 + min(i, 3), 46 + i, -3 + min(i, 3), 3 - min(i, 3), 46 + i, 3 - min(i, 3), "gold_block")
    c.box(0, 4, -2, 0, 45, -2, "ladder[facing=south]")
    c.box(0, 4, -3, 0, 45, -3, "sandstone")
    c.box(-1, 4, 4, 1, 6, 6, "air")
    c.shape(-9, 47, -1, 9, 63, 1, lambda X, Y, Z: (abs(np.hypot(X, Y - 55) - 7) <= .8) & (Z == 0), Mix(("gold_block", 3), ("ochre_froglight[axis=y]", 1)))
    c.ellipsoid(0, 55, 0, 2, 2, 1, "ochre_froglight[axis=y]")
    c.box(0, 51, 0, 0, 53, 0, "gold_block")
    for x in (-15, 15):
        for z in (-15, 15):
            if math.hypot(x, z) < 22:
                c.box(x, 0, z, x, 7, z, "chiseled_sandstone")
                c.set(x, 8, z, "gold_block")
    c.chest(1, 33, 1, "north", "desert")
    return c


def sphinx():
    c = Canvas(6, 16, 12, 2)
    c.box(-4, 0, -9, 4, 1, 10, "smooth_sandstone")
    c.ellipsoid(0, 4, -3, 3.4, 3, 6, SAND)
    c.box(-3, 2, -8, 3, 5, 2, SAND)
    for x in (-3, 3):
        c.box(x - (x > 0), 2, 2, x + (x < 0), 3, 9, SAND)
    c.box(-2, 5, 1, 2, 11, 4, SAND)
    c.box(-3, 7, 0, 3, 11, 3, Mix(("lapis_block", 1), ("gold_block", 1)))
    c.box(-2, 7, 4, 2, 11, 4, "smooth_sandstone")
    c.set(-1, 9, 4, "black_terracotta")
    c.set(1, 9, 4, "black_terracotta")
    c.box(-3, 12, 1, 3, 12, 3, "gold_block")
    return c


@place("great_pyramid", "태양왕의 대피라미드", "desert_boss", "sandstone")
def great_pyramid():
    c = Canvas(92, 66, down=6)
    c.ground(88, "sand", "sandstone", "sandstone", clear=5, depth=3, rough=1)
    for i in range(52):
        w = 53 - i
        c.shape(-w, i, -w - 18, w, i, w - 18, lambda X, Y, Z, w=w: (np.maximum(abs(X), abs(Z + 18)) > w - 3.5), Mix(("smooth_sandstone", 5), ("cut_sandstone", 3), ("sandstone", 3)) if i % 6 else "chiseled_sandstone")
    c.box(-49, 0, -67, 49, 0, 31, "cut_sandstone")
    c.shape(-3, 46, -21, 3, 56, -15, lambda X, Y, Z: np.maximum(abs(X), abs(Z + 18)) <= 53 - Y + 1, "gold_block")
    # entrance and hall of the king
    c.box(-6, 0, 28, 6, 13, 40, SAND)
    c.box(-3, 1, 26, 3, 8, 41, "air")
    for x in (-6, 6):
        c.box(x - 1, 0, 39, x + 1, 16, 41, "chiseled_sandstone")
        c.set(x, 17, 40, FIRE)
    c.path([(0, 40), (0, -50)], 7, Mix(("smooth_red_sandstone", 2), ("cut_red_sandstone", 1)))
    for z in range(-56, 24, 10):
        for x in (-14, 14):
            c.cyl(x, z, 2, 1, 22, SAND)
            c.cyl(x, z, 2.6, 1, 2, "chiseled_sandstone")
            c.cyl(x, z, 2.6, 21, 22, "chiseled_sandstone")
            c.cyl(x, z, 2.2, 11, 11, "lapis_block", thick=1)
            c.put(x + (3 if x < 0 else -3), 5, z, "wall_torch[facing=%s]" % ("east" if x < 0 else "west"))
        c.box(-14, 23, z, 14, 24, z, "cut_sandstone")
    for i in range(5):
        c.box(-12 + i, 1 + i, -52 + i, 12 - i, 1 + i, -34 - i, "smooth_sandstone")
        c.box(-4, 1 + i, -34 - i, 4, 1 + i, -34 - i, stair("smooth_sandstone", "north"))
    c.box(-2, 6, -48, 2, 7, -42, "gold_block")
    c.box(-1, 7, -47, 1, 7, -43, "lapis_block")
    c.box(-1, 8, -47, 1, 8, -45, "cut_sandstone_slab[type=bottom]")
    for x in (-6, 6):
        c.stamp(statue("chiseled_sandstone", "gold_block"), x * 3, 0, -46, 0)
        c.chest(x // 2 * 3 // 2, 6, -47, "south", "tomb")
    c.hang(0, 22, -14, 6, "ochre_froglight[axis=y]")
    c.hang(0, 22, -34, 4, "ochre_froglight[axis=y]")
    # avenue of sphinxes and side pyramids
    c.path([(0, 41), (0, 88)], 9, Mix(("smooth_sandstone", 3), ("cut_sandstone", 2), ("sand", 1)))
    for z in (50, 66, 82):
        for x in (-13, 13):
            if math.hypot(x, z) < 86:
                c.stamp(sphinx(), x, 0, z, 1 if x > 0 else 3)
    for x, z in ((-52, 50), (52, 50), (-68, 16), (68, 16)):
        for i in range(14):
            w = 13 - i
            c.shape(x - w, i, z - w, x + w, i, z + w, lambda X, Y, Z, w=w, x=x, z=z: np.maximum(abs(X - x), abs(Z - z)) > w - 2.5, SAND)
        c.set(x, 14, z, "gold_block")
        c.box(x, 1, z + 9, x, 2, z + 14, "air")
        c.chest(x, 1, z - 3, "south", "tomb", "barrel")
    return c
