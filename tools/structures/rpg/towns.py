"""What is particular to the outside of the forest village and the capital: the larger pieces, each on a spot picked by hand.
The rest follows from the rules in outside.py."""
from __future__ import annotations

import math

import numpy as np

from kit import HANG, Canvas, Mix, full, house, idx, leaves, log, noise, slab, stair
from outside import Outside
from parts import STONE, ring, well
from yard import *

# Where npcs, waypoints and those who arrive at one stand: x, z and how much room they get.
PEOPLE = {
    "forest_village": ((0, 3, 3), (0, 1, 3), (-2, -11, 2.5), (33, 24, 4), (3, 54, 3)),
    "imperial_capital": ((0, 20, 4), (0, 18, 4), (6, 22, 2.5), (-26, 24, 2.5), (-23, 24, 2.5), (-15, 24, 2), (-50, -6, 2.5), (-46, -5, 2.5)),
    "imperial_capital_outer": ((3, 180, 3), (3, 183, 3), (-4, 181, 1.5), (-46, 112, 1.5), (33, 134, 1.5), (20, 112, 1.5), (-33, 134, 1.5), (-55, 121, 1.5), (-128, 16, 1.5), (-125, -44, 1.5), (-4, -101, 1.5), (4, -101, 1.5), (-10, -126, 1.5), (98, 9, 1.5), (154, 8, 1.5)),
}


def dress_village(c: Canvas):
    o = Outside(c, ("dirt_path", "gravel", "coarse_dirt", "cobblestone", "andesite"), PEOPLE["forest_village"], reach=53)
    anywhere = np.ones_like(o.taken)
    lane = Mix(("dirt_path", 5), ("gravel", 1), ("coarse_dirt", 2), seed=221)
    # the mill west of the square, its sails toward it
    c.stamp(windmill(), -27, 0, 12, 3)
    o.reserve(-32, 7, -20, 17)
    # the graveyard beside the chapel
    o.put(graves(9, 11), 11, -24)
    # a pond with a bower on the other side of the road, for a rest
    o.put(pond(3), -9, -20, 3)
    o.put(pergola(), -9, -27)
    # the oven, and the tables of the inn
    o.put(oven(), -10, 19, 3)
    for k, (x, z) in enumerate(((7, 17), (13, 18), (7, 23), (13, 24))):
        o.put(table("spruce", POTS[k * 2]), x, z)
    # around the square
    for piece, x, z, t in ((shop("bread", "orange"), 10, -1, 1), (crates(), -7, 9, 0), (crates("oak"), 6, 10, 2), (tub("mossy_cobblestone", "azalea"), 5, -12, 0),
                           (tub("mossy_cobblestone", "cherry"), -12, 3, 0), (bench(), -5, 8, 2), (hay_cart(), -12, -6, 1)):
        o.put(piece, x, z, t, ground=anywhere, must=False)
    for z in (15, -14):
        c.stamp(arch(4), 0, 0, z)
    lost = o.ways(lane)
    if lost:
        raise SystemExit(f"forest_village: no way to the doors at {lost}")
    o.porches(("spruce", "dark_oak"))
    o.shutters(("spruce", "dark_oak", "oak", "birch"))
    o.skirts("oak")
    crops = (("carrots[age=7]", "potatoes[age=7]"), ("beetroots[age=3]", "wheat[age=7]"), ("wheat[age=6]", "carrots[age=5]"))
    o.fill([lambda: patch(7, 7, crops[0]), coop, lambda: fruit_tree("oak", 5, 1), woodshed, lambda: patch(9, 5, crops[1]), haystacks, hay_cart, lambda: fruit_tree("cherry", 5, 2),
            washing, hives, pumpkins, workbench, lambda: patch(7, 5, crops[2]), hearth, swing, lambda: wagon("white"), lambda: fruit_tree("birch", 6, 3), dovecote],
           54, seed=2)
    o.fill([lambda: fruit_tree("oak", 4, 4), lambda: round_bed(2), lambda: washing(("pink", "white", "yellow")), lambda: bed(5, 3), crates, lambda: fruit_tree("cherry", 4, 5), haystacks,
            shrine, bench, lambda: bed(3, 3, ("cornflower", "allium")), basin], 77, seed=3)
    o.edging(.34, seed=1)
    c.scatter(-52, -52, 52, 52, .10, Mix(("bush", 3), ("fern", 3), ("firefly_bush", 1), ("sweet_berry_bush[age=1]", 0.4), ("leaf_litter[facing=north,segment_amount=3]", 2), seed=222), 17)


def dress_capital(c: Canvas, town_house):
    hard = ("stone_bricks", "cobblestone", "andesite", "gravel", "polished_andesite", "polished_diorite", "mossy_cobblestone", "smooth_stone")
    alley = Mix(("cobblestone", 4), ("stone_bricks", 2), ("andesite", 2), ("gravel", 1), ("mossy_cobblestone", 1), seed=223)
    c.box(-78, 0, 5, -48, 0, 8, alley, only=["grass_block"])  # around the smithy, which stands in the way to the west gate
    c.box(-27, 0, 22, -6, 0, 26, alley, only=["grass_block"])  # between the park and the statue, to the big hall's door
    _market_ground(c, alley)
    o = Outside(c, hard + ("red_wool",), PEOPLE["imperial_capital"], reach=81)
    anywhere = np.ones_like(o.taken)
    _castle_front(c)
    _ivy(c)
    # the market south-east of the fountain: two rows of stalls and lamps strung across
    wares = (("fruit", "red"), ("cloth", "purple"), ("pots", "orange"), ("fish", "light_blue"), ("bread", "yellow"), ("flowers", "pink"))
    for k, (goods, color) in enumerate(wares):
        o.put(shop(goods, color, "dark_oak"), 9 + k % 3 * 6, 27 if k < 3 else 37, 0 if k < 3 else 2, ground=anywhere)
    for x in (12, 18):
        c.stamp(arch(2, "dark_oak"), x, 0, 32, 1)
    for x, z, color in ((27, 28, "red"), (27, 34, "blue"), (-15, 10, "yellow"), (15, 10, "green")):
        o.put(parasol(color), x, z, ground=anywhere)
    _park(c, o)
    # the knights' yard beside their hall, the stables and what is parked there, the churchyard
    o.put(drill_yard(), -35, -13)
    o.put(stable(), 30, -21)
    for piece, x, z, t in ((carriage("blue"), 25, -11, 1), (wagon("white", "dark_oak"), 34, -11, 3), (hay_cart(), 41, -13, 0)):
        o.put(piece, x, z, t, must=False)
    o.put(graves(17, 9, "stone_brick_wall", 3), 60, -16, 2, ground=anywhere)
    for k, x in enumerate(range(42, 76, 5)):
        o.put((tub("quartz", "cherry", 5), bench("birch"), topiary("azalea_leaves", "cone"), bust())[k % 4], x, 15, 0, ground=anywhere)
    _court(c, o, anywhere)
    _smithy_front(c, o, anywhere)
    # more houses where a gap was
    o.fill([lambda n=n: snug(town_house(n)) for n in (1, 5, 3, 8, 11, 6, 14, 2)], 8, seed=5)
    # trees and flags along the streets
    kinds = ("cherry", "oak", "azalea")
    for k, r in enumerate(range(30, 80, 9)):
        for n, (dx, dz) in enumerate(((0, 1), (1, 0), (0, -1), (-1, 0))):
            for s in (-6, 6):
                o.put(tub("stone_brick", kinds[(k + n) % 3]), dx * r + s * abs(dz), dz * r + s * abs(dx), ground=anywhere, must=False)
    for k, (x, z) in enumerate(ring(43.5, 20, .08) + ring(52.5, 24, .02)):
        if min(abs(x), abs(z)) < 7 or z < -34 and abs(x) < 38:  # not in the main streets, and not in the castle
            continue
        o.put(post(("blue", "red")[k % 2]), round(x), round(z), 2 if z > 0 else 0, ground=anywhere, must=False)
    lost = o.ways(alley)
    if lost:
        raise SystemExit(f"imperial_capital: no way to the doors at {lost}")
    o.porches(("dark_oak", "spruce"), ("blue", "red", "yellow"))
    o.shutters(("dark_oak", "spruce", "oak", "birch"), .7)
    o.pave(alley)
    o.skirts("dark_oak", .55, hard)
    crops = ("carrots[age=7]", "beetroots[age=3]")
    o.fill([lambda: fruit_tree("cherry", 6, 1), lambda: patch(7, 5, crops, "dark_oak", False), lambda: pergola("dark_oak"), lambda: fruit_tree("oak", 6, 2), lambda: round_bed(2, rim="stone_brick"),
            well, lambda: table("dark_oak"), lambda: washing(("white", "red", "white")), hives, lambda: woodshed("dark_oak"), lambda: patch(7, 7, crops[::-1], "dark_oak")],
           44, seed=6)
    o.fill([topiary, lambda: fruit_tree("birch", 5, 3), lambda: bed(5, 3, ("red_tulip", "white_tulip"), "stone_brick"), lambda: topiary("oak", "cone"), lambda: bench("dark_oak"),
            lambda: bed(3, 3, ("cornflower", "allium"), "stone_brick"), bust], 50, seed=7)
    paved = o.floor(hard) & ~o.street & (o.away(o.street) > 1)
    o.fill([crates, lambda: wagon("light_gray", "dark_oak"), basin, lambda: tub("stone_brick", "azalea"), lambda: hay_cart(wood="dark_oak"), lambda: bench("dark_oak"), lambda: workbench("dark_oak"),
            lambda: parasol("orange")], 40, seed=8, ground=paved)
    o.edging(.4, seed=2)


def _market_ground(c, block):
    def test(X, Y, Z):
        return (X >= 5) & (X <= 30) & (Z >= 24) & (Z <= 40) & (np.hypot(X, Z) <= 47)
    c.shape(5, 0, 24, 30, 0, 40, test, Mix(("stone_bricks", 3), ("polished_andesite", 3), ("cobblestone", 1), seed=224), only=["grass_block"])


def _park(c, o):
    """A garden behind a hedge, south-west of the fountain. Between it and the statue the way to the big hall's door stays open."""
    X, Z = o.X, o.Z
    park = (X >= -27) & (X <= -7) & (Z >= 27) & (Z <= 44) & (np.hypot(X, Z) <= 45) & o.floor(o.soil) & o.clear(4)
    rim = park & ~(np.roll(park, 1, 0) & np.roll(park, -1, 0) & np.roll(park, 1, 1) & np.roll(park, -1, 1))
    gate = (X >= -8) & (abs(Z - 31.5) <= 1)
    for i, k in np.argwhere(rim & ~gate):
        x, z = int(X[i, k]), int(Z[i, k])
        c.set(x, 1, z, leaves("oak") if noise(x, 1, z, 41) < .8 else leaves("flowering_azalea_leaves"))
        o.taken[i, k] = True
    walk = Mix(("gravel", 3), ("dirt_path", 2), ("andesite", 1), seed=225)
    c.box(-18, 0, 31, -4, 0, 32, walk)
    for z in (30, 34):
        c.lamp(-7, 1, z, "stone_brick_wall", 2)
    o.reserve(-18, 31, -5, 32)
    o.put(gazebo(2, "dark_oak"), -22, 31, 3, must=False) or o.put(pergola("dark_oak"), -21, 32, 3)
    o.put(pond(3), -12, 37, 2)
    o.put(bed(7, 3, ("pink_tulip", "white_tulip", "allium"), "stone_brick"), -12, 29, must=False)
    o.fill([lambda: fruit_tree("cherry", 5, 7), lambda: bench("dark_oak"), topiary, lambda: bed(3, 3, ("pink_tulip", "white_tulip"), "stone_brick"), lambda: topiary("oak", "cone")],
           9, seed=4, margin=0, within=park & ~rim)
    o.taken |= park


def _court(c, o, anywhere):
    """The castle's forecourt: clipped trees and flower beds on both sides of the carpet, and the household's things to the sides."""
    for s in (-1, 1):
        for z in (-43, -48):
            o.put(topiary("oak", "cone"), 6 * s, z, ground=anywhere, must=False)
        o.put(bed(7, 5, ("red_tulip", "blue_orchid", "white_tulip"), "stone_brick", "rose_bush"), 12 * s, -44, ground=anywhere, must=False)
        o.put(bust(), 18 * s, -43, ground=anywhere, must=False)
    o.put(carriage("red"), 23, -48, 2, ground=anywhere, must=False)
    sides = (abs(o.X) >= 18) & (abs(o.X) <= 27) & (o.Z >= -73) & (o.Z <= -46) & o.open_sky()
    o.fill([lambda: woodshed("dark_oak"), crates, lambda: tub("stone_brick", "cherry"), lambda: wagon("light_gray", "dark_oak"), lambda: workbench("dark_oak"), basin, haystacks, lambda: bench("dark_oak"),
            lambda: tub("stone_brick", "azalea")], 14, seed=9, ground=sides, within=sides)


def _smithy_front(c, o, anywhere):
    """The smithy shows what it is: flags on the wall, and work left outside the door."""
    for z, color in ((-17, "red"), (-14, "blue"), (-2, "blue"), (1, "red")):
        for y in (5, 11):
            if o.full(-52, y, z) and o.empty(-51, y, z):
                c.banner(-51, y, z, "east", color)
    for z, b in ((-12, "anvil[facing=north]"), (-13, "barrel[facing=up,open=false]"), (-14, "grindstone[face=floor,facing=east]"), (-16, "blast_furnace[facing=east,lit=true]"),
                 (-17, "blast_furnace[facing=east,lit=true]"), (-1, "smithing_table"), (0, "water_cauldron[level=3]"), (1, "barrel[facing=east,open=false]")):
        if o.empty(-51, 1, z):
            c.set(-51, 1, z, b)
            o.taken[o.at(-51, z)] = True


def _castle_front(c):
    """Buttresses, flags and lamps on the castle's bare front wall."""
    for x in (8, 14, 20):
        for s in (-1, 1):
            c.box(s * x, 1, -37, s * x, 11, -37, STONE)
            c.set(s * x, 12, -37, stair("stone_brick", "north"))
            c.set(s * x, 1, -36, stair("stone_brick", "north"))
    for x in (11, 17):
        for s in (-1, 1):
            c.banner(s * x, 10, -37, "south", "blue" if x == 11 else "red")
            c.box(s * x, 4, -38, s * x, 6, -38, "iron_bars")
    for s in (-1, 1):
        c.box(s * 4, 1, -37, s * 4, 8, -37, "polished_andesite")
        c.set(s * 5, 5, -37, "wall_torch[facing=south]")
        c.banner(s * 6, 9, -37, "south", "yellow")
    c.box(-4, 8, -37, 4, 8, -37, "polished_andesite")
    for x in (-3, 3):
        c.set(x, 7, -37, HANG)


def _ivy(c):
    """Green on the city wall, inside and out."""
    leaf = Mix((leaves("oak"), 4), (leaves("azalea_leaves"), 1), (leaves("flowering_azalea_leaves"), 1), seed=226)
    for r in (81.6, 86.8):
        def test(X, Y, Z):
            # Not in the towers nor before their doors: one stands every 30 degrees.
            tower = np.radians(15 - abs((np.degrees(np.arctan2(Z, X)) - 15) % 30 - 15)) * r
            high = 8 * noise(np.floor(np.arctan2(Z, X) * r / 3), 1, 0, 42)
            return (abs(np.hypot(X, Z) - r) <= .55) & (Y <= high - 2.5) & (abs(X) > 12) & (abs(Z) > 12) & (tower > 6.5)
        c.shape(-88, 1, -88, 88, 7, 88, test, leaf, only="empty")
