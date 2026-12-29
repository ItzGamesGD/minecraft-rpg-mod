"""The inner city of the capital (decision 0086), as a royal city is usually told: the great fountain in the middle, the palace
right behind it, the cathedral beside it, and shops along every street up to the wall. Around it lies the outer city (kingdom.py)."""
from __future__ import annotations

import functools
import math

import numpy as np

from furnish import furnish
from kit import DIRS, HANG, Canvas, Mix, house, noise, round_tower, slab, stair
from outside import Outside
from parts import STONE, fountain, ring, ring_wall, stall, statue
from places import PAVED
from registry import place
from towns import dress_capital
from yard import *

WALL = 114  # the middle of the wall
EDGE = 120  # what this structure covers
PALACE = -74  # z of the middle of the throne hall
TIP = ["gold_block", "lightning_rod[facing=up]"]
PAVED_BLOCKS = ("stone_bricks", "cobblestone", "andesite", "gravel")
FINE = Mix(("quartz_bricks", 5), ("smooth_quartz", 1), seed=231)


# --- houses

TOWN_WALLS = [("white_terracotta", "oak_log", "dark_oak"), ("white_terracotta", "spruce_log", "brick"), ("bricks", "oak_log", "deepslate_tile"),
              ("calcite", "dark_oak_log", "spruce"), ("yellow_terracotta", "stripped_oak_log", "brick")]


def plain(c: Canvas, n):
    """Most people keep nothing for strangers: only one house in six has something in its chest."""
    if n % 6:
        for at in [at for at, nbt in c.data.items() if "LootTable" in nbt]:
            c.set(*at, "barrel[facing=up,open=false]")
            del c.data[at]
    return c


def town_house(n):
    wall, post, roof = TOWN_WALLS[n % 5]
    w, d, f = ((9, 9, 2), (11, 9, 2), (9, 7, 1), (9, 11, 3), (7, 9, 2))[n * 7 % 5]
    return house(w, d, 4, wall=wall, post=post, roof=roof, floors=f, axis="xz"[n % 2], steep=n % 3 == 0, bed=("red", "blue", "yellow", "white")[n % 4])


def burgher(n):
    """A larger house, for those who have done well."""
    wall, post, roof = (("white_terracotta", "dark_oak_log", "brick"), ("bricks", "stripped_dark_oak_log", "deepslate_tile"), ("stone_bricks", "spruce_log", "dark_oak"),
                        ("yellow_terracotta", "dark_oak_log", "spruce"))[n % 4]
    return house(13, 11, 4, wall=wall, post=post, roof=roof, floors=3 if n % 3 else 2, axis="xz"[n % 2], steep=n % 2 == 0, bed=("red", "blue", "green")[n % 3])


# --- shops

# What stands in the window, on the street and on the shelves, and the colour of the awning. The names are in the language files.
WARES = {
    "bakery": ("yellow", ("hay_block[axis=x]", "cake[bites=0]", "smoker[facing=south,lit=true]", "barrel[facing=up,open=false]")),
    "fruit": ("red", ("melon", "pumpkin", "composter[level=7]", "hay_block[axis=y]")),
    "fish": ("light_blue", ("water_cauldron[level=3]", "dried_kelp_block", "packed_ice", "barrel[facing=up,open=false]")),
    "clothes": ("purple", ("red_wool", "light_blue_wool", "loom[facing=south]", "yellow_wool")),
    "pots": ("orange", ("decorated_pot[cracked=false,facing=south,waterlogged=false]", "potted_fern", "decorated_pot[cracked=false,facing=south,waterlogged=false]", "bricks")),
    "flowers": ("pink", ("potted_red_tulip", "flowering_azalea", "potted_cornflower", "potted_allium")),
    "books": ("blue", ("bookshelf", "chiseled_bookshelf[facing=south]", "lectern[facing=south,has_book=false,powered=false]", "bookshelf")),
    "candles": ("white", ("candle[candles=4,lit=true]", "honeycomb_block", "lantern[hanging=false]", "red_candle[candles=3,lit=true]")),
    "furniture": ("brown", ("crafting_table", "stripped_spruce_log[axis=x]", "loom[facing=south]", "stripped_oak_log[axis=x]")),
    "tea": ("lime", ("potted_azalea_bush", "water_cauldron[level=2]", "flower_pot", "barrel[facing=up,open=false]")),
    "tavern": ("red", ("barrel[facing=south,open=false]", "candle[candles=2,lit=true]", "barrel[facing=up,open=false]", "note_block")),
    "spices": ("orange", ("orange_terracotta", "potted_dead_bush", "yellow_terracotta", "red_sand")),
    "shoes": ("green", ("brown_wool", "stripped_dark_oak_log[axis=x]", "crafting_table", "brown_wool")),
    "music": ("magenta", ("note_block", "jukebox", "note_block", "stripped_birch_log[axis=x]")),
    "maps": ("cyan", ("cartography_table", "bookshelf", "potted_fern", "cartography_table")),
    "toys": ("light_blue", ("red_wool", "note_block", "yellow_wool", "carved_pumpkin[facing=south]")),
}
SMALL = ("potted", "flower_pot", "lantern", "candle", "cake")


def store(kind, n):
    """A house whose ground floor is a shop: a wide window with the wares in it, more of them on the street under a striped
    awning, a counter inside, and the name over the door."""
    color, goods = WARES[kind]
    wall, post, roof = TOWN_WALLS[n % 5]
    w, d, f = ((9, 9, 2), (11, 9, 2), (9, 9, 3), (9, 11, 2))[n % 4]
    c = house(w, d, 4, wall=wall, post=post, roof=roof, floors=f, axis="xz"[n // 2 % 2], steep=n % 3 == 0, inside="shop", door="dark_oak")
    rx, rz = w // 2, d // 2

    def ware(x, z, thing):
        if any(s in thing for s in SMALL):
            c.set(x, 1, z, "barrel[facing=up,open=false]")
            c.set(x, 2, z, thing)
        else:
            c.set(x, 1, z, thing)

    for s in (-1, 1):
        for x in range(2, rx):
            c.set(s * x, 1, rz, "dark_oak_planks")
            c.box(s * x, 2, rz, s * x, 3, rz, "glass_pane")
            if x < rx - 1 or s < 0:  # the ladder is in the other corner
                ware(s * x, rz - 1, goods[(x + (s > 0)) % 4])
    for x in range(-rx, rx + 1):
        cloth = f"{color}_wool" if x % 2 == 0 else "white_wool" if color != "white" else "light_gray_wool"
        c.set(x, 4, rz + 1, cloth)
        c.set(x, 3, rz + 2, cloth)
    for x in (-1, 1):
        c.set(x, 3, rz + 1, HANG)
    for k, x in enumerate(range(-rx + 1, -1)):  # what stands on the street
        ware(x, rz + 1, goods[k % 4])
    text = [{"text": ""}, {"translate": f"sign.rpgmod.shop.{kind}"}, {"text": ""}, {"text": ""}]
    c.set(0, 5, rz + 1, "dark_oak_wall_sign[facing=south,waterlogged=false]", {"id": "minecraft:sign", "front_text": {"messages": text, "color": "yellow", "has_glowing_text": True}})
    # inside: a counter with room to walk around it, and shelves along the back
    for x in range(-rx + 2, rx - 2):
        c.set(x, 1, -rz + 3, slab("dark_oak", "top"))
    c.set(-rx + 2, 2, -rz + 3, "lantern[hanging=false]")
    for k, x in enumerate(range(-rx + 2, rx - 1)):
        ware(x, -rz + 1, goods[k % 4])
    return c


# --- buildings in rows along the streets

def turned(box, t):
    """Where a box (x0, z0, x1, z1) lies after so many quarter turns."""
    x0, z0, x1, z1 = box
    for _ in range(t % 4):
        x0, z0, x1, z1 = -z1, x0, -z0, x1
    return x0, z0, x1, z1


def rows(o: Outside, makers, within, seed=0, most=999, along=True):
    """Puts buildings side by side along the streets, first where a front lies right on one, then also where a street runs past
    at a slant. `along` picks the streets. Returns where each went: its middle, which of the makers and its quarter turns."""
    done = _rows(o, makers, within, seed, most, 2, .8, along)
    o.taken |= ~o.clear(4)
    return done + _rows(o, makers, within, seed, most - len(done), 7, .7, along)


def _rows(o: Outside, makers, within, seed, most, slack, share, along):
    """They are set down going round the city, so that every row is filled up before the next stretch begins."""
    c, done = o.c, []
    built = [(m, m.bounds()) for m in makers]
    built = [(m, (a[0], a[2], b[0], b[2])) for m, (a, b) in built]
    street = o.street & along
    for _ in range(slack):  # so many blocks may lie between
        street = street | np.roll(street, 1, 0) | np.roll(street, -1, 0) | np.roll(street, 1, 1) | np.roll(street, -1, 1)
    sum2 = lambda m: np.pad(m.astype(np.int32), ((1, 0), (1, 0))).cumsum(0).cumsum(1)
    S, turn = sum2(street), (np.arctan2(o.Z, o.X) + seed) % math.tau
    free = o.free() & within
    n, size = 0, free.shape

    def count(table, x0, z0, x1, z1):
        """How many cells are set in the box around each (i, k), for those whose box is inside."""
        i, k = np.meshgrid(np.arange(size[0]), np.arange(size[1]), indexing="ij")
        ok = (i + x0 >= 0) & (i + x1 < size[0]) & (k + z0 >= 0) & (k + z1 < size[1])
        clip = lambda v, m: np.clip(v, 0, m)
        a, b, p, q = clip(i + x0, size[0]), clip(i + x1 + 1, size[0]), clip(k + z0, size[1]), clip(k + z1 + 1, size[1])
        return np.where(ok, table[b, q] - table[a, q] - table[b, p] + table[a, p], -1)

    fronts = {}
    for m, box in enumerate(built):
        for t in range(4):
            x0, z0, x1, z1 = turned(box[1], t)
            line = ((x0, z1 + 1, x1, z1 + 1), (x0 - 1, z0, x0 - 1, z1), (x0, z0 - 1, x1, z0 - 1), (x1 + 1, z0, x1 + 1, z1))[t]
            wide = max(line[2] - line[0], line[3] - line[1]) + 1
            fronts[m, t] = count(S, *line) >= wide * share
    fails = 0
    while fails < len(built) and len(done) < most:
        m = n % len(built)
        n += 1
        F, best = sum2(free), None
        for t in range(4):
            x0, z0, x1, z1 = turned(built[m][1], t)
            i, k = np.nonzero(fronts[m, t] & (count(F, x0, z0, x1, z1) == (x1 - x0 + 1) * (z1 - z0 + 1)))
            if len(i):
                b = np.argmin(turn[i, k])
                if best is None or turn[i[b], k[b]] < best[0]:
                    best = (turn[i[b], k[b]], int(i[b]), int(k[b]), t)
        if best is None:
            fails += 1
            continue
        fails = 0
        _, i, k, t = best
        c.stamp(built[m][0], i - c.rx, 0, k - c.rz, t)
        x0, z0, x1, z1 = turned(built[m][1], t)
        free[i + x0:i + x1 + 1, k + z0:k + z1 + 1] = False
        done.append((i - c.rx, k - c.rz, m, t))
    return done


@functools.cache
def stores():
    kinds = list(WARES)
    return [store(kinds[k * 5 % 16], k) for k in range(32)]


@functools.cache
def homes():
    return [plain(town_house(n) if n % 3 else burgher(n), n) for n in range(24)]


# --- the king's hall and the church, and the long buildings of both

def wing(rx, rz, floors, h=5, *, wall=STONE, trim="polished_andesite", floor="dark_oak_planks", roof="deepslate_tile", cell=8, pane="glass_pane",
         door="dark_oak", ends=(), front=(0,), back=(), theme="imperial_capital", flip=False):
    """A long building: a passage from end to end on every floor, rooms on both sides of it, and a stairwell in the north-east,
    or with `flip` in the north-west.
    `front` and `back` are the x at which doors lead out to the south and to the north, `ends` the sides ("east", "west") at which the passage goes on into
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
    for x, way in [(x, 1) for x in front] + [(x, -1) for x in back]:
        # The room at the door is part of the passage.
        c.box(x - 1, 1, min(2 * way, (rz - 1) * way), x + 1, h - 1, max(2 * way, (rz - 1) * way), "air")
        for s in (-2, 2):
            c.box(x + s, 1, min(3 * way, (rz - 1) * way), x + s, h - 1, max(3 * way, (rz - 1) * way), wall)
        c.door(x, 1, rz * way, "north" if way > 0 else "south", door)
        c.box(x - 1, 0, (rz + 1) * way, x + 1, 0, (rz + 1) * way, "polished_andesite")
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
                c.set((rx - 6) * s + dx, 6, z + 3, slab("dark_oak"))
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
    """The king's hall on the north side of the inner city, its forecourt open toward the square."""
    z = PALACE
    c.shape(-62, 0, z - 12, 62, 0, z + 38, lambda X, Y, Z: np.hypot(X, Z) <= WALL - 5, Mix(("stone_bricks", 3), ("polished_andesite", 3), ("andesite", 1), seed=234))
    c.stamp(throne_hall(), 0, 0, z)
    for s in (-1, 1):
        # the household's rooms on one side, the offices of the realm on the other
        c.stamp(wing(20, 10, 3, 6, wall=FINE, front=(0,), back=(0,), ends=("west" if s > 0 else "east",), pane="light_blue_stained_glass_pane", flip=s > 0), 39 * s, 0, z)
        c.box(19 * s, 0, z - 1, 20 * s, 0, z + 1, "polished_andesite")
        # On the other corners the towers of the city wall stand close by.
        c.stamp(round_tower(5, 27, walk=True, wall=STONE, roof="deepslate_tile", roof_h=16, bell=.25, tip=TIP), 60 * s, 0, z + 10, 2)
        for zz, r, h in ((z + 22, 5, 34),):
            c.stamp(round_tower(r, h, walk=True, wall=FINE, roof="deepslate_tile", roof_h=17, bell=.25, tip=TIP), 19 * s, 0, zz, 0 if zz > z else 2)
        c.banner(5 * s, 9, z + 23, "south", "red")
    # the tall tower behind the hall, seen from all over the land
    c.stamp(round_tower(8, 52, walk=True, wall=STONE, roof="deepslate_tile", roof_h=24, bell=.3, tip=["gold_block", "gold_block", "lightning_rod[facing=up]"]), 27, 0, z - 19, 3)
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


def cathedral(c: Canvas):
    """The great church, its front to the fountain, and beside it the abbey: cells, a sickroom and a herb garden."""
    x = 60
    c.pad(x - 24, -18, x + 24, 18, Mix(("polished_andesite", 4), ("andesite", 1), ("stone_bricks", 1), seed=235), clear=0)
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
    c.stamp(wing(20, 8, 2, 5, wall="calcite", front=(-4, 8), cell=7), 75, 0, -42, 3)
    c.pad(85, -51, 93, -27, "grass_block", clear=0)
    c.box(88, 0, -51, 90, 0, -27, PAVED)
    c.stamp(well_house(), 89, 0, -39)
    for k, z in enumerate((-49, -45, -33, -29)):
        for s in (-1, 1):
            c.stamp(bed(3, 3, (("allium", "cornflower"), ("lily_of_the_valley", "oxeye_daisy"))[k % 2], "stone_brick"), 89 + 3 * s, 0, z)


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


def great_fountain():
    """Two basins, one over the other, and the water falls from the upper into the lower."""
    c = Canvas(10, 14, 10, 2)
    rim, pillar = "polished_andesite", "quartz_pillar[axis=y]"
    c.cyl(0, 0, 8, -1, 0, rim)
    c.cyl(0, 0, 8, 1, 1, rim, thick=1)
    c.cyl(0, 0, 7, 1, 1, "water")
    for x, z in ring(8, 8, math.pi / 8):
        c.set(round(x), 2, round(z), "lantern[hanging=false]")
    c.cyl(0, 0, 1.5, 1, 4, "chiseled_quartz_block")
    c.cyl(0, 0, 3.3, 4, 4, "smooth_quartz")
    c.cyl(0, 0, 4.3, 5, 5, "smooth_quartz", thick=1)
    c.cyl(0, 0, 3.3, 5, 5, "water")
    for dx, dz in DIRS.values():  # over the edge
        c.box(4 * dx, 1, 4 * dz, 4 * dx, 5, 4 * dz, "water")
    c.box(0, 5, 0, 0, 8, 0, pillar)
    c.cyl(0, 0, 1.4, 8, 8, "smooth_quartz")
    c.set(0, 9, 0, "gold_block")
    c.set(0, 10, 0, "lightning_rod[facing=up]")
    return c


# --- the whole

@place("imperial_capital", "인간 제국의 수도", "plains_town", "cobblestone")
def imperial_capital():
    c = Canvas(EDGE, 84, down=5)
    c.ground(EDGE - 1, "grass_block", clear=4, depth=3)
    # the ring streets, the four main streets, and the streets between them
    for r, w in ((50, 4), (80, 4), (104, 3)):
        c.cyl(0, 0, r + w // 2, 0, 0, PAVED, thick=w)
    c.box(52, 0, -72, 84, 0, -19, "grass_block", only=[*PAVED_BLOCKS])  # the abbey's ground
    for dx, dz in DIRS.values():
        c.path([(0, 0), (dx * (EDGE - 1), dz * (EDGE - 1))], 8, PAVED)
    for a in (30, 60, 120, 150, 207):
        x, z = math.cos(math.radians(a)), math.sin(math.radians(a))
        c.path([(x * 48, z * 48), (x * 104, z * 104)], 5, PAVED)
    c.cyl(0, 6, 24, 0, 0, Mix(("stone_bricks", 4), ("polished_andesite", 4), ("andesite", 1)))
    c.cyl(0, 6, 14, 0, 0, "polished_diorite", thick=1)
    c.cyl(0, 6, 24, 0, 0, "polished_diorite", thick=1)
    palace(c)
    cathedral(c)
    # the wall
    ring_wall(c, WALL, 13, STONE, 4, "polished_andesite", ("south", "east", "west"), 3, 7, "stone_bricks")
    for k in range(16):
        a = math.tau / 16 * (k + .5)
        x, z = round(math.cos(a) * (WALL - 1)), round(math.sin(a) * (WALL - 1))
        c.stamp(round_tower(5, 19, wall=STONE, walk=True, roof="deepslate_tile", roof_h=11, bell=.2, tip=["red_wool", "red_wool"], flare=0), x, 0, z,
                (2 if z > 0 else 0) if abs(z) >= abs(x) else (1 if x > 0 else 3))
    for dx, dz in ((0, 1), (1, 0), (-1, 0)):
        gate(c, dx * (WALL - 1), dz * (WALL - 1), dx, dz)
    # the square
    c.stamp(great_fountain(), 0, 0, 6)
    c.stamp(statue("smooth_quartz", "gold_block"), -22, 0, 18, 3)
    c.stamp(statue("smooth_quartz", "gold_block"), 22, 0, 18, 1)
    for k, (x, z) in enumerate(ring(15.5, 10, .3)):
        if abs(x) > 5 and abs(z) > 5:
            c.stamp(stall(("red", "blue", "yellow", "green")[k % 4]), round(x), 0, round(z) + 6, (1 if x > 0 else 3) if abs(x) > abs(z) else (2 if z > 0 else 0))
    # the royal smithy and the adventurers' guild
    c.stamp(house(21, 13, 6, wall="stone_bricks", post="stripped_dark_oak_log", roof="brick", floors=2, inside="forge", pane="iron_bars"), -58, 0, -8, 3)
    c.stamp(house(13, 11, 5, wall="bricks", post="dark_oak_log", roof="deepslate_tile", inside="library", floors=2), -34, 0, 22, 3)
    dress_capital(c, WALL, fill_streets)
    c.scatter(1 - EDGE, 1 - EDGE, EDGE - 1, EDGE - 1, .08, Mix(("short_grass", 6), ("poppy", 1), ("oxeye_daisy", 1), ("cornflower", 1)), 6)
    return c


def fill_streets(o: Outside):
    """Shops wherever the crowd goes, and homes in what is left toward the wall."""
    R = np.where((o.Z < -60) & (abs(o.X) < 66), 999, np.hypot(o.X, o.Z))  # behind the palace lies its garden
    main = (np.minimum(abs(o.X), abs(o.Z)) <= 4) | (np.hypot(o.X, o.Z - 6) <= 24)
    for along in (main, True):  # the way from the gates to the fountain first
        SHOPS.extend(rows(o, stores(), R <= WALL - 9, seed=1.2, along=along))
    HOMES.extend(rows(o, homes(), R <= WALL - 5, seed=1.2))


SHOPS: list = []  # where they stand, for checks and for those who keep them
HOMES: list = []


def gate(c, x0, z0, dx, dz):
    for s in (-7, 7):
        x, z = x0 + s * abs(dz), z0 + s * abs(dx)
        c.box(x - 3, -2, z - 3, x + 3, 20, z + 3, STONE)
        c.box(x - 2, 1, z - 2, x + 2, 19, z + 2, "air")
        c.walls(x - 4, 21, z - 4, x + 4, 21, z + 4, "polished_andesite")
        c.box(x - 3, 21, z - 3, x + 3, 21, z + 3, "stone_bricks")
        c.merlons(x - 4, z - 4, x + 4, z + 4, 22, "stone_bricks")
        for f, (ddx, ddz) in DIRS.items():
            c.banner(x + ddx * 4, 16, z + ddz * 4, f, "red")
    a, b = 4 * abs(dz) + 2 * abs(dx), 4 * abs(dx) + 2 * abs(dz)
    c.box(x0 - a, 8, z0 - b, x0 + a, 15, z0 + b, STONE)
    c.box(x0 - 3 * abs(dz), 7, z0 - 3 * abs(dx), x0 + 3 * abs(dz), 7, z0 + 3 * abs(dx), "iron_bars")
