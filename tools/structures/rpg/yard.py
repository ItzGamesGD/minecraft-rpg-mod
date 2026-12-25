"""Things that stand outside in a town: carts, gardens, stalls, benches. towns.py and outside.py put them there.

Every piece is a small Canvas that faces south around its own middle. Its whole box counts as taken, so what reaches
over the edge (a crown, an awning) belongs inside it.
"""
from __future__ import annotations

import math

from kit import DIRS, HANG, Canvas, Mix, full, leaves, log, round_tower, slab, stair
from parts import ring

LAMP = "lantern[hanging=false]"
BLOOMS = ("poppy", "dandelion", "oxeye_daisy", "cornflower", "red_tulip", "orange_tulip", "pink_tulip", "white_tulip", "allium", "azure_bluet")
TALL = ("rose_bush", "lilac", "peony")
POTS = ("potted_poppy", "potted_red_tulip", "potted_cornflower", "potted_allium", "potted_oxeye_daisy", "potted_fern", "potted_azalea_bush",
        "potted_pink_tulip", "potted_flowering_azalea_bush")
FRUIT = Mix((leaves("oak"), 5), (leaves("flowering_azalea_leaves"), 2), seed=201)


def yard(w, d, up=7):
    return Canvas(w // 2, up, d // 2, 2)


def flap(wood, facing, half="bottom"):
    """A trapdoor that stands upright, flat against what is behind it when seen from `facing`."""
    return f"{wood}_trapdoor[facing={facing},half={half},open=true,powered=false,waterlogged=false]"


def shelf(wood, half="top"):
    """A trapdoor that lies flat."""
    return f"{wood}_trapdoor[facing=south,half={half},open=false,powered=false,waterlogged=false]"


def tall(c, x, z, kind, y=1):
    c.set(x, y, z, f"{kind}[half=lower]")
    c.set(x, y + 1, z, f"{kind}[half=upper]")


def rack(wood, items, facing="south"):
    """A shelf block with things on it, and what is on it."""
    things = [{"Slot": k, "id": f"minecraft:{i}", "count": 1} for k, i in enumerate(items)]
    return f"{wood}_shelf[facing={facing},powered=false,side_chain=unconnected]", {"id": "minecraft:shelf", "Items": things}


# --- to sit

def bench(wood="spruce", w=3):
    c = yard(w, 1, 3)
    for x in range(-(w // 2), w // 2 + 1):
        c.set(x, 1, 0, stair(wood, "north"))
    return c


def table(wood="spruce", pot="potted_poppy"):
    """A table with two benches."""
    c = yard(5, 5, 4)
    for x in (-1, 0, 1):
        c.set(x, 1, 0, slab(wood, "top"))
        c.set(x, 1, -2, stair(wood, "north"))
        c.set(x, 1, 2, stair(wood, "south"))
    c.set(0, 2, 0, pot)
    c.set(-1, 2, 0, "candle[candles=2,lit=true]")
    return c


def parasol(color="red", wood="dark_oak"):
    """A table under a cloth, chairs on four sides."""
    c = yard(5, 5, 6)
    c.box(0, 1, 0, 0, 3, 0, f"{wood}_fence")
    for x in (-1, 0, 1):
        for z in (-1, 0, 1):
            c.set(x, 4, z, f"{color}_wool" if (x + z) % 2 == 0 else "white_wool")
    c.set(0, 5, 0, f"{color}_carpet")
    for x, z in ((-1, 0), (1, 0)):
        c.set(x, 1, z, slab(wood, "top"))
    c.set(-1, 2, 0, "cake[bites=2]")
    c.set(1, 2, 0, "candle[candles=2,lit=true]")
    c.set(-2, 1, 0, stair(wood, "west"))
    c.set(2, 1, 0, stair(wood, "east"))
    return c


def pergola(wood="spruce"):
    """A bench under a roof of leaves."""
    c = yard(5, 3, 6)
    for x in (-2, 2):
        for z in (-1, 1):
            c.box(x, 1, z, x, 3, z, f"{wood}_fence")
    c.box(-2, 4, -1, 2, 4, 1, FRUIT)
    c.box(-2, 4, 0, 2, 4, 0, log(f"stripped_{wood}_log", "x"))
    for x in (-1, 0, 1):
        c.set(x, 1, -1, stair(wood, "north"))
    c.set(0, 3, 0, HANG)
    return c


def hearth():
    """A fire with logs to sit on."""
    c = yard(5, 5, 4)
    c.cyl(0, 0, 1.4, 0, 0, Mix(("cobblestone", 2), ("gravel", 1), seed=202))
    c.set(0, 1, 0, "campfire[lit=true,signal_fire=false]")
    for z in (-2, 2):
        c.box(-1, 1, z, 1, 1, z, log("stripped_oak_log", "x"))
    c.set(-2, 1, 0, log("stripped_oak_log"))
    c.set(2, 1, 0, "barrel[facing=up,open=false]")
    return c


def swing(wood="oak"):
    c = yard(5, 1, 6)
    for x in (-2, 2):
        c.box(x, 1, 0, x, 4, 0, log(f"{wood}_log"))
    c.box(-2, 5, 0, 2, 5, 0, log(f"stripped_{wood}_log", "x"))
    for x in (-1, 1):
        c.box(x, 3, 0, x, 4, 0, "iron_chain[axis=y]")
    c.box(-1, 2, 0, 1, 2, 0, slab(wood))
    return c


# --- gardens

def patch(w=7, d=5, crops=("carrots[age=7]", "potatoes[age=7]"), wood="spruce", scarecrow=True):
    """A kitchen garden behind a low fence."""
    c = yard(w, d, 5)
    rx, rz = w // 2, d // 2
    c.walls(-rx, 1, -rz, rx, 1, rz, f"{wood}_fence")
    c.box(-rx + 1, 0, -rz + 1, rx - 1, 0, rz - 1, "farmland[moisture=7]")
    c.box(0, 0, -rz + 1, 0, 0, rz - 1, "water")
    c.box(0, 1, rz - 1, 0, 1, rz - 1, slab(wood))
    for x in range(-rx + 1, rx):
        if x:
            c.box(x, 1, -rz + 1, x, 1, rz - 1, crops[x > 0])
    c.set(0, 1, rz, f"{wood}_fence_gate[facing=south,in_wall=false,open=true,powered=false]")
    if scarecrow:
        c.box(0, 1, -rz, 0, 1, -rz, f"{wood}_fence")
        c.set(0, 2, -rz, "hay_block[axis=y]")
        c.set(0, 3, -rz, "carved_pumpkin[facing=south]")
        for x in (-1, 1):
            c.set(x, 2, -rz, f"{wood}_fence")
    return c


def pumpkins():
    c = yard(5, 5, 3)
    c.box(-2, 0, -2, 2, 0, 2, Mix(("coarse_dirt", 3), ("grass_block", 2), ("rooted_dirt", 1), seed=203))
    for x, z, b in ((-2, -1, "pumpkin"), (0, -2, "pumpkin"), (1, 0, "pumpkin"), (-1, 1, "melon"), (2, 2, "pumpkin"), (2, -2, "melon")):
        c.set(x, 1, z, b)
    c.set(-2, 1, 2, "composter[level=5]")
    return c


def bed(w=5, d=3, kinds=("red_tulip", "white_tulip"), rim="spruce", middle=None):
    """A flower bed inside a rim of slabs."""
    c = yard(w, d, 4)
    rx, rz = w // 2, d // 2
    c.walls(-rx, 1, -rz, rx, 1, rz, slab(rim))
    c.box(-rx + 1, 0, -rz + 1, rx - 1, 0, rz - 1, "grass_block")
    for x in range(-rx + 1, rx):
        for z in range(-rz + 1, rz):
            c.set(x, 1, z, kinds[(x + z) % len(kinds)])
    if middle:
        tall(c, 0, 0, middle)
    return c


def round_bed(r=2, kinds=("poppy", "oxeye_daisy", "cornflower"), rim="mossy_cobblestone", middle="lilac"):
    c = yard(2 * r + 1, 2 * r + 1, 4)
    c.cyl(0, 0, r, 0, 0, "grass_block")
    c.cyl(0, 0, r, 1, 1, slab(rim), thick=1)
    for x in range(-r, r + 1):
        for z in range(-r, r + 1):
            if c.get(x, 1, z) is None and math.hypot(x, z) < r:
                c.set(x, 1, z, kinds[(x * 2 + z) % len(kinds)])
    tall(c, 0, 0, middle)
    return c


def fruit_tree(kind="oak", h=5, seed=0):
    """A tree with fallen petals under it."""
    c = yard(5, 5, h + 5)
    wood, leaf, below = {"oak": ("oak_log", FRUIT, "wildflowers"), "cherry": ("cherry_log", leaves("cherry"), "pink_petals"),
                         "birch": ("birch_log", leaves("birch"), "leaf_litter")}[kind]
    count = "segment_amount" if below == "leaf_litter" else "flower_amount"
    for k, (x, z) in enumerate(((-1, 0), (1, 1), (0, -1), (-1, 2), (2, 0), (1, -2), (-2, -1))):
        c.set(x, 0, z, "grass_block")
        c.set(x, 1, z, f"{below}[facing={list(DIRS)[k % 4]},{count}={1 + (k + seed) % 4}]")
    c.set(0, 0, 0, "grass_block")
    c.tree(0, 0, h, wood, leaf, r=2, seed=seed)
    return c


def topiary(leaf="oak", shape="ball"):
    """A clipped tree in a square of low hedge."""
    c = yard(3, 3, 6)
    c.box(-1, 0, -1, 1, 0, 1, "grass_block")
    c.set(0, 1, 0, log("oak_log"))
    if shape == "ball":
        c.box(-1, 2, -1, 1, 3, 1, leaves(leaf))
        c.set(0, 4, 0, leaves(leaf))
    else:
        c.box(-1, 2, -1, 1, 2, 1, leaves(leaf))
        c.box(0, 3, 0, 0, 5, 0, leaves(leaf))
        for dx, dz in DIRS.values():
            c.set(dx, 3, dz, leaves(leaf))
    for x in (-1, 1):
        for z in (-1, 1):
            c.set(x, 1, z, "pink_tulip" if x == z else "white_tulip")
    return c


def tub(stone="stone_brick", kind="oak", h=4):
    """A street tree in a stone tub."""
    c = yard(3, 3, h + 4)
    for x in (-1, 0, 1):
        for z in (-1, 0, 1):
            if x or z:
                c.set(x, 1, z, slab(stone))
    c.set(0, 0, 0, "dirt")
    c.set(0, 1, 0, "grass_block")
    leaf = {"oak": leaves("oak"), "cherry": leaves("cherry"), "azalea": FRUIT}[kind]
    wood = {"oak": "oak_log", "cherry": "cherry_log", "azalea": "oak_log"}[kind]
    c.box(-1, h, -1, 1, h + 1, 1, leaf)
    for dx, dz in DIRS.values():
        c.set(dx, h + 2, dz, leaf)
    c.set(0, h + 2, 0, leaf)
    c.box(0, 2, 0, 0, h, 0, log(wood))
    return c


def pond(r=3, bank=Mix(("mossy_cobblestone", 2), ("cobblestone", 2), ("grass_block", 5), seed=204)):
    """A pond with lilies, reeds and a bench."""
    c = yard(2 * r + 3, 2 * r + 3, 5)
    c.cyl(0, 0, r + 1, 0, 0, bank)
    c.cyl(0, 0, r, -1, -1, "clay")
    c.cyl(0, 0, r - 0.8, 0, 0, "water")
    for x, z in ((-1, -1), (1, 0), (0, 1)):
        c.set(x, 1, z, "lily_pad")
    for x, z, h in ((-r, 1, 2), (-r + 1, r - 1, 3), (r - 1, -r + 1, 2), (-r, 0, 3)):  # reeds want water right beside their soil
        if c.get(x, 0, z) != "water" and any(c.get(x + dx, 0, z + dz) == "water" for dx, dz in DIRS.values()):
            c.set(x, 0, z, "grass_block")
            c.box(x, 1, z, x, h, z, "sugar_cane")
    c.set(r, 0, -1, "mossy_cobblestone")
    c.set(r, 1, -1, LAMP)
    return c


# --- work

def woodshed(wood="spruce"):
    c = yard(5, 3, 6)
    for x in (-2, 2):
        c.box(x, 1, -1, x, 4, -1, log(f"stripped_{wood}_log"))
        c.box(x, 1, 1, x, 3, 1, f"{wood}_fence")
    c.box(-1, 1, -1, 1, 3, -1, full(wood))
    for z, y, kind in ((-1, 4, "top"), (0, 4, "bottom"), (1, 4, "bottom")):
        for x in range(-2, 3):
            if c.get(x, y, z) is None:
                c.set(x, y, z, slab(wood, kind))
    c.box(-2, 1, 0, 0, 2, 0, log("oak_log", "z"))
    c.set(-2, 3, 0, log("oak_log", "z"))
    c.set(1, 1, 0, log("stripped_oak_log"))
    c.set(1, 3, 0, HANG)
    return c


def washing(colors=("white", "light_blue", "white")):
    """Washing on a line."""
    c = yard(5, 3, 4)
    for x in (-2, 2):
        c.box(x, 1, 0, x, 3, 0, "oak_fence")
    c.box(-1, 3, 0, 1, 3, 0, "oak_fence")
    for x, color in zip((-1, 0, 1), colors):
        c.banner(x, 3, 1, "south", color)
    c.set(2, 1, -1, "water_cauldron[level=3]")
    c.set(-1, 1, -1, "composter[level=0]")
    return c


def coop():
    """A hen house on posts with a fenced run."""
    c = yard(5, 5, 6)
    c.walls(-2, 1, -2, 2, 1, 2, "oak_fence")
    c.box(-1, 0, 0, 1, 0, 1, Mix(("coarse_dirt", 2), ("grass_block", 1), seed=205))
    c.box(-2, 1, -2, 2, 1, -1, "spruce_planks")
    c.box(-1, 2, -2, 1, 2, -1, "stripped_spruce_wood[axis=x]")
    c.set(0, 2, -1, "hay_block[axis=x]")
    c.box(-2, 3, -2, 2, 3, -1, slab("dark_oak"))
    c.box(-1, 3, -2, 1, 3, -2, "dark_oak_planks")
    c.set(0, 1, 2, "oak_fence_gate[facing=south,in_wall=false,open=false,powered=false]")
    c.set(1, 1, 1, "hay_block[axis=y]")
    c.set(2, 2, 2, LAMP)
    return c


def hives():
    c = yard(5, 3, 4)
    for x, b in ((-2, "beehive"), (0, "beehive"), (2, "bee_nest")):
        c.set(x, 1, -1, log("stripped_oak_log"))
        c.set(x, 2, -1, f"{b}[facing=south,honey_level={2 + (x > 0) * 2}]")
        c.set(x, 3, -1, slab("oak"))
    for x in range(-2, 3):
        c.set(x, 0, 1, "grass_block")
        c.set(x, 1, 1, BLOOMS[(x * 3) % len(BLOOMS)])
    return c


def haystacks():
    c = yard(5, 3, 5)
    c.box(-2, 1, -1, 0, 1, 1, "hay_block[axis=x]")
    c.box(-2, 2, -1, -1, 2, 0, "hay_block[axis=z]")
    c.set(-1, 3, 0, "hay_block[axis=y]")
    c.set(2, 1, 0, "hay_block[axis=z]")
    c.set(2, 1, -1, "barrel[facing=up,open=false]")
    c.set(1, 1, 1, "hay_block[axis=y]")
    return c


def crates(wood="spruce"):
    c = yard(3, 3, 5)
    c.set(-1, 1, -1, "barrel[facing=up,open=false]")
    c.set(0, 1, -1, "barrel[facing=south,open=false]")
    c.set(0, 2, -1, "barrel[facing=up,open=false]")
    c.set(1, 1, -1, log(f"stripped_{wood}_log", "x"))
    c.set(-1, 1, 0, "composter[level=6]")
    c.set(-1, 2, -1, LAMP)
    c.set(1, 1, 0, "hay_block[axis=x]")
    c.set(1, 1, 1, "decorated_pot[cracked=false,facing=south,waterlogged=false]")
    return c


def workbench(wood="oak"):
    """A lean-to with tools."""
    c = yard(5, 3, 6)
    c.box(-2, 1, -1, 2, 3, -1, full(wood))
    for x in (-2, 2):
        c.box(x, 1, 1, x, 2, 1, f"{wood}_fence")
        c.set(x, 3, 1, f"{wood}_fence")
    c.box(-2, 4, -1, 2, 4, -1, slab(wood))
    c.box(-2, 3, 0, 2, 3, 0, slab(wood, "top"))
    c.box(-1, 3, 1, 1, 3, 1, slab(wood))
    c.set(-2, 1, 0, "fletching_table")
    c.set(-1, 1, 0, "grindstone[face=floor,facing=south]")
    c.set(1, 1, 0, "stonecutter[facing=south]")
    c.set(2, 1, 0, "barrel[facing=up,open=false]")
    return c


def _wheels(c, xs, zs, wood="dark_oak"):
    for x in xs:
        for z in zs:
            c.set(x, 1, z, flap(wood, "east" if x > 0 else "west"))


def hay_cart(load="hay_block[axis=z]", wood="spruce"):
    c = yard(5, 7, 5)
    c.box(-1, 1, -2, 1, 1, 2, slab(wood, "top"))
    _wheels(c, (-2, 2), (-1, 1))
    c.box(0, 2, -2, 0, 2, 1, load)
    c.box(-1, 2, -1, 1, 2, 1, load)
    c.box(0, 3, -1, 0, 3, 0, load)
    for x in (-1, 1):
        c.set(x, 2, 2, flap(wood, "north"))
        c.set(x, 1, 3, f"{wood}_fence")
    return c


def wagon(cloth="white", wood="spruce"):
    """A covered wagon."""
    c = yard(5, 7, 6)
    c.box(-1, 1, -3, 1, 1, 2, full(wood))
    _wheels(c, (-2, 2), (-2, 1))
    for z in range(-3, 3):
        for x in (-1, 1):
            c.set(x, 2, z, f"{cloth}_wool")
            c.set(x, 3, z, f"{cloth}_wool")
        c.set(0, 4, z, f"{cloth}_wool")
        for x in (-1, 1):
            c.set(x, 4, z, f"{cloth}_carpet")
    c.set(0, 2, -3, "barrel[facing=south,open=false]")
    c.set(0, 2, -1, "hay_block[axis=x]")
    c.set(0, 2, 1, "barrel[facing=up,open=false]")
    c.set(0, 3, -3, f"{cloth}_wool")
    c.set(0, 3, 2, HANG)
    for x in (-1, 1):
        c.set(x, 1, 3, f"{wood}_fence")
    return c


def carriage(color="blue"):
    """A closed carriage, for people with money."""
    c = yard(5, 7, 6)
    c.box(-1, 1, -2, 1, 1, 1, "dark_oak_planks")
    _wheels(c, (-2, 2), (-2, 1))
    c.box(-1, 2, -2, 1, 2, 0, f"{color}_terracotta")
    c.box(0, 2, -1, 0, 2, -1, "red_wool")
    for x in (-1, 1):
        c.set(x, 3, -2, "gold_block")
        c.set(x, 3, -1, "light_gray_stained_glass_pane")
        c.set(x, 3, 0, "gold_block")
    c.set(0, 3, -2, "light_gray_stained_glass_pane")
    c.set(0, 3, 0, "light_gray_stained_glass_pane")
    c.box(-1, 4, -2, 1, 4, 0, slab("dark_oak"))
    c.set(0, 2, 1, stair("dark_oak", "north"))
    for x in (-1, 1):
        c.set(x, 2, 1, LAMP)
        c.set(x, 1, 2, "dark_oak_fence")
        c.set(x, 1, 3, "dark_oak_fence")
    return c


# --- streets and squares

GOODS = {
    "fruit": ("melon", "pumpkin", "composter[level=7]", "cake[bites=0]"),
    "cloth": ("red_wool", "light_blue_wool", "loom[facing=south]", "yellow_wool"),
    "pots": ("decorated_pot[cracked=false,facing=south,waterlogged=false]", "flower_pot", "decorated_pot[cracked=false,facing=south,waterlogged=false]", "potted_fern"),
    "bread": ("hay_block[axis=x]", "smoker[facing=south,lit=true]", "cake[bites=0]", "barrel[facing=up,open=false]"),
    "flowers": ("potted_red_tulip", "potted_cornflower", "potted_flowering_azalea_bush", "potted_allium"),
    "lamps": (LAMP, "soul_lantern[hanging=false]", "candle[candles=4,lit=true]", "copper_lantern[hanging=false]"),
    "fish": ("water_cauldron[level=3]", "barrel[facing=up,open=false]", "packed_ice", "dried_kelp_block"),
    "books": ("bookshelf", "candle[candles=2,lit=true]", "bookshelf", "lectern[facing=south,has_book=false,powered=false]"),
}


def shop(goods="fruit", color="red", wood="spruce"):
    """A market stall with something on it: wares on the counter and behind it, a striped awning."""
    c = yard(5, 5, 6)
    front = GOODS[goods]
    for x in (-2, 2):
        c.box(x, 1, -2, x, 4, -2, f"{wood}_fence")
        c.box(x, 1, 1, x, 3, 1, f"{wood}_fence")
    for x in range(-2, 3):
        cloth = f"{color}_wool" if x % 2 == 0 else "white_wool"
        c.box(x, 4, -1, x, 4, 1, cloth)
        c.set(x, 5, -2, cloth.replace("wool", "carpet"))
        c.set(x, 4, -2, cloth)
        c.set(x, 3, 2, cloth)  # hangs down over the customers
    small = ("potted", "flower_pot", "lantern", "candle", "cake", "decorated")
    for x, thing in zip((-1, 0, 1), front):
        if any(s in thing for s in small):
            c.set(x, 1, 1, slab(wood, "top"))
            c.set(x, 2, 1, thing)
        else:
            c.set(x, 1, 1, thing)
    c.set(-1, 1, -2, "barrel[facing=south,open=false]")
    c.set(1, 1, -2, front[3] if not any(s in front[3] for s in small) else "barrel[facing=up,open=false]")
    c.set(0, 3, 0, HANG)
    return c


def post(color="blue", wood="dark_oak", h=5):
    """A lamp post with a flag."""
    c = yard(3, 3, h + 2)
    c.set(0, 1, 0, "stone_brick_wall")
    c.box(0, 2, 0, 0, h, 0, f"{wood}_fence")
    c.set(1, h, 0, f"{wood}_fence")
    c.set(1, h - 1, 0, HANG)
    c.banner(0, h, 1, "south", color)
    return c


def arch(half=4, wood="spruce", h=5):
    """A beam over a street with lamps and greenery. The street is 2 * half - 1 wide."""
    c = yard(2 * half + 1, 3, h + 3)
    for x in (-half, half):
        c.box(x, 1, 0, x, h, 0, log(f"stripped_{wood}_log"))
        c.set(x, 1, 1, slab("mossy_cobblestone"))
        c.set(x, 1, -1, slab("mossy_cobblestone"))
    c.box(-half, h, 0, half, h, 0, log(f"stripped_{wood}_log", "x"))
    for x in range(-half, half + 1):
        c.set(x, h + 1, 0, FRUIT)
    for x in (-half + 1, half - 1):
        c.set(x, h - 1, 0, FRUIT)
    c.set(0, h - 1, 0, HANG)
    return c


def basin(stone="stone_brick"):
    """A little stone basin for birds."""
    c = yard(3, 3, 4)
    for dx, dz in DIRS.values():
        c.set(dx, 1, dz, stair(stone, {"north": "south", "south": "north", "east": "west", "west": "east"}[[k for k, v in DIRS.items() if v == (dx, dz)][0]]))
    c.set(0, 1, 0, full(stone))
    c.set(0, 2, 0, "water_cauldron[level=3]")
    return c


def shrine():
    c = yard(3, 3, 5)
    c.box(-1, 0, -1, 1, 0, 1, "mossy_cobblestone")
    c.box(-1, 1, -1, 1, 1, -1, "mossy_stone_bricks")
    c.set(0, 1, 0, "chiseled_stone_bricks")
    c.set(0, 2, -1, "chiseled_stone_bricks")
    c.set(0, 3, -1, slab("stone_brick"))
    c.set(0, 2, 0, "candle[candles=3,lit=true]")
    for x in (-1, 1):
        c.set(x, 2, -1, slab("mossy_stone_brick"))
        c.set(x, 1, 0, POTS[x + 1])
    return c


def dovecote():
    c = yard(3, 3, 8)
    c.box(0, 1, 0, 0, 3, 0, log("stripped_oak_log"))
    c.box(-1, 4, -1, 1, 5, 1, "white_terracotta")
    for f, (dx, dz) in DIRS.items():
        c.set(dx, 5, dz, "dark_oak_planks")
    c.hip(-1, -1, 1, 1, 6, "dark_oak", over=0)
    for dx, dz in DIRS.values():
        c.set(dx, 3, dz, slab("spruce", "top"))
    return c


def bust(stone="smooth_quartz"):
    c = yard(3, 3, 6)
    c.box(-1, 0, -1, 1, 0, 1, "polished_andesite")
    c.box(0, 1, 0, 0, 2, 0, "chiseled_stone_bricks")
    c.set(0, 3, 0, stone)
    c.set(-1, 3, 0, f"{stone}_stairs[facing=east,half=bottom,shape=straight]")
    c.set(1, 3, 0, f"{stone}_stairs[facing=west,half=bottom,shape=straight]")
    c.set(0, 4, 0, stone)
    for x in (-1, 1):
        for z in (-1, 1):
            c.set(x, 1, z, POTS[(x + z * 2) % len(POTS)])
    return c


def snug(c):
    """The same canvas without the empty rim, so that its box is what it covers."""
    (x0, _, z0), (x1, _, z1) = c.bounds()
    out = Canvas(max(-x0, x1), c.up, max(-z0, z1), c.down)
    out.stamp(c, 0, 0, 0)
    return out


def gazebo(r=3, roof="spruce", post="stripped_birch_log", floor="polished_andesite"):
    c = yard(2 * r + 5, 2 * r + 5, r + 9)
    c.cyl(0, 0, r, 0, 0, floor)
    for x, z in ring(r, 6, math.pi / 6):
        x, z = round(x), round(z)
        c.box(x, 1, z, x, 3, z, log(post))
    c.cyl(0, 0, r + 0.4, 4, 4, log(post, "x"), thick=1.4)
    c.spire(0, 0, r + 1.4, 5, r + 2, roof, tip=[LAMP])
    c.set(0, 5, 0, full(roof))
    c.hang(0, 4, 0, 1)
    for x in (-1, 0, 1):
        c.set(x, 1, -r + 1, stair(roof, "north"))
    return c


# --- larger ones, each for one spot

def graves(w=11, d=13, wall="cobblestone_wall", seed=0):
    """A small graveyard with a gap in the wall to the south."""
    c = yard(w, d, 9)
    rx, rz = w // 2, d // 2
    c.box(-rx, 0, -rz, rx, 0, rz, Mix(("grass_block", 6), ("podzol", 1), ("moss_block", 1), seed=206))
    c.walls(-rx, 1, -rz, rx, 1, rz, wall)
    c.box(-1, 0, -rz + 2, 1, 0, rz, Mix(("gravel", 2), ("dirt_path", 2), seed=207))
    c.box(-1, 1, rz, 1, 1, rz, "air")
    for x in (-2, 2):
        c.box(x, 1, rz, x, 2, rz, wall)
        c.set(x, 3, rz, LAMP)
    n = 0
    for z in range(-rz + 2, rz - 1, 3):
        for x in range(-rx + 2, rx - 1, 2):
            if abs(x) < 2:
                continue
            n += 1
            stone = ("mossy_stone_brick_wall", "stone_brick_wall", "cobblestone_wall", "chiseled_stone_bricks")[(n * 7 + seed) % 4]
            c.set(x, 1, z, stone)
            if n % 3 == 0:
                c.set(x, 2, z, "candle[candles=1,lit=true]" if stone == "chiseled_stone_bricks" else stone)
            c.set(x, 0, z + 1, "coarse_dirt" if n % 2 else "podzol")
            if n % 2 == 0:
                c.set(x, 1, z + 1, ("poppy", "lily_of_the_valley", "azure_bluet")[n % 3] if n % 4 else "fern")
    c.box(-1, 1, -rz + 1, 1, 1, -rz + 1, "chiseled_stone_bricks")
    c.box(0, 2, -rz + 1, 0, 4, -rz + 1, "stone_brick_wall")
    for x in (-1, 1):
        c.set(x, 3, -rz + 1, "stone_brick_wall")
    return c


def windmill():
    """Four sails to the south, over a door."""
    c = Canvas(9, 28, 9, 4)
    wall = Mix(("white_terracotta", 6), ("calcite", 2), ("mushroom_stem", 1), seed=208)
    c.stamp(round_tower(4, 14, wall=wall, trim="stripped_dark_oak_log[axis=y]", roof="dark_oak", floor="spruce_planks", storey=5, roof_h=6,
                        bell=0.1, base="cobblestone", flare=0, door="dark_oak"), 0, 0, 0)
    y = 13
    c.box(0, y, 4, 0, y, 6, log("dark_oak_log", "z"))
    for k, (dx, dy) in enumerate(((1, 1), (-1, 1), (-1, -1), (1, -1))):
        for r in range(1, 8):
            c.set(dx * r, y + dy * r, 6, log("stripped_spruce_log", "x"))
            if r > 1:  # the cloth lies on one side of each arm
                sx, sy = (dy, 0) if k % 2 == 0 else (0, dy)
                sx, sy = (dx, 0) if k % 2 else (0, dy)
                for w in (1, 2):
                    c.put(dx * r - sx * w, y + dy * r - sy * w, 6, "white_wool" if (r + w) % 3 else full("spruce"), only="empty")
    c.set(0, y, 6, "stripped_dark_oak_wood[axis=z]")
    c.set(0, y, 7, "dark_oak_button[face=wall,facing=south,powered=false]")
    for x, z, b in ((-3, 5, "barrel[facing=up,open=false]"), (-4, 4, "hay_block[axis=x]"), (3, 5, "hay_block[axis=z]"), (4, 4, "barrel[facing=south,open=false]")):
        c.set(x, 1, z, b)
    c.set(3, 2, 5, "hay_block[axis=y]")
    return c


def oven():
    """The village's bread oven, under its own roof."""
    c = yard(7, 5, 8)
    c.box(-3, 0, -2, 3, 0, 2, Mix(("cobblestone", 3), ("gravel", 1), ("andesite", 1), seed=209))
    c.box(-1, 1, -2, 1, 3, -1, "bricks")
    c.set(0, 1, -1, "smoker[facing=south,lit=true]")
    c.set(0, 2, -1, "furnace[facing=south,lit=true]")
    c.box(0, 4, -2, 0, 6, -2, "bricks")
    c.set(0, 7, -2, "campfire[lit=true,signal_fire=false]")
    for x in (-3, 3):
        c.box(x, 1, -2, x, 4, -2, log("stripped_spruce_log"))
        c.box(x, 1, 1, x, 3, 1, "spruce_fence")
    for x in range(-3, 4):
        for z, y, kind in ((-2, 5, "bottom"), (-1, 4, "top"), (0, 4, "top"), (1, 4, "bottom"), (2, 4, "bottom")):
            if c.get(x, y, z) is None:
                c.set(x, y, z, slab("spruce", kind))
    c.set(-2, 1, -2, log("oak_log", "z"))
    c.set(-2, 2, -2, log("oak_log", "z"))
    c.set(2, 1, -2, "barrel[facing=south,open=false]")
    c.set(2, 2, -2, "hay_block[axis=x]")
    c.set(-2, 1, 1, slab("spruce", "top"))
    c.set(-1, 1, 1, slab("spruce", "top"))
    c.set(-2, 2, 1, "cake[bites=0]")
    c.set(2, 3, 1, HANG)  # nothing hangs from an upper slab
    return c


def stable(w=13, wood="spruce"):
    """Four boxes under one roof, open to the south."""
    c = yard(w, 9, 10)
    rx = w // 2
    c.box(-rx, 0, -4, rx, 0, 2, Mix(("coarse_dirt", 2), ("packed_mud", 2), ("gravel", 1), seed=210))
    c.box(-rx, 1, -4, rx, 4, -4, full(wood))
    for x in range(-rx, rx + 1, 3):
        c.box(x, 1, -4, x, 4, -4, log(f"stripped_{wood}_log"))
        c.box(x, 1, 1, x, 4, 1, log(f"stripped_{wood}_log"))
        c.box(x, 1, -3, x, 1, 0, f"{wood}_fence")
    for x in (-rx, rx):
        c.box(x, 1, -3, x, 3, 0, full(wood), only="empty")
    for k, x in enumerate(range(-rx, rx, 3)):
        c.set(x + 1, 1, -3, "hay_block[axis=x]")
        c.set(x + 2, 1, -3, "water_cauldron[level=3]" if k % 2 else "barrel[facing=up,open=false]")
        c.box(x + 1, 1, 1, x + 2, 1, 1, f"{wood}_fence_gate[facing=south,in_wall=false,open={'true' if k == 1 else 'false'},powered=false]")
    for x in range(-rx, rx + 1):
        for z, y in ((-4, 5), (-3, 6), (-2, 6), (-1, 6), (0, 5), (1, 5), (2, 4)):
            c.set(x, y, z, stair("dark_oak", "south") if z in (-4, -3) else slab("dark_oak", "top" if z in (0, -2) else "bottom") if z != 2 else slab("dark_oak"))
        for z in (-3, -2, -1, 0, 1):
            c.put(x, 5, z, "air", only="empty")
    c.box(-rx, 5, -4, rx, 5, -4, full("dark_oak"))
    c.box(-rx, 4, 1, rx, 4, 1, log(f"stripped_{wood}_log", "x"))
    for x in (-rx + 1, 1, rx - 2):
        c.set(x, 3, 1, HANG)
    c.set(-rx, 1, 3, "hay_block[axis=z]")
    c.set(rx, 1, 3, "water_cauldron[level=3]")
    return c


def drill_yard():
    """Where the knights practise: straw men, butts to shoot at, weapons on a rack."""
    c = yard(13, 15, 8)
    c.box(-6, 0, -7, 6, 0, 7, Mix(("coarse_dirt", 3), ("gravel", 2), ("packed_mud", 2), seed=211))
    c.walls(-6, 1, -7, 6, 1, 7, "dark_oak_fence")
    c.box(1, 1, 7, 3, 1, 7, "air")
    for x, z in ((-6, -7), (6, -7), (-6, 7), (0, 7), (4, 7), (6, 7)):
        c.box(x, 1, z, x, 2, z, log("stripped_dark_oak_log"))
        c.set(x, 3, z, LAMP)
    for x, z in ((-3, -1), (0, -1), (-3, 3)):  # straw men
        c.set(x, 1, z, "dark_oak_fence")
        c.set(x, 2, z, "hay_block[axis=y]")
        c.set(x, 3, z, "carved_pumpkin[facing=south]")
        for s in (-1, 1):
            c.set(x + s, 2, z, "dark_oak_fence")
    for z in (-3, 1, 5):
        c.box(5, 1, z - 1, 5, 3, z + 1, "hay_block[axis=x]")
        c.set(5, 2, z, "target")
    c.box(-5, 1, -6, 2, 3, -6, "dark_oak_planks")
    c.box(-5, 4, -6, 2, 4, -6, slab("dark_oak"))
    for x, arms in ((-4, ("iron_sword", "shield", "bow")), (-2, ("iron_axe", "iron_sword", "arrow")), (0, ("shield", "iron_spear", "shield"))):
        c.set(x, 2, -5, *rack("dark_oak", arms))
    for x, color in ((-5, "blue"), (-3, "red"), (-1, "red"), (1, "blue")):
        c.banner(x, 3, -5, "south", color)
    c.set(-5, 1, 1, "grindstone[face=floor,facing=east]")
    c.set(-5, 1, 2, "smithing_table")
    c.set(-5, 1, 5, "barrel[facing=up,open=false]")
    c.box(-5, 1, 6, -3, 1, 6, stair("dark_oak", "south"))
    return c


def stage(color="red"):
    """A little stage for players, with a curtain."""
    c = yard(9, 7, 8)
    c.box(-4, 1, -3, 4, 1, 1, "spruce_planks")
    c.box(-4, 1, 2, 4, 1, 2, stair("spruce", "north"))
    for x in (-4, 4):
        for z in (-3, 1):
            c.box(x, 2, z, x, 5, z, log("stripped_dark_oak_log"))
    c.box(-3, 2, -3, 3, 5, -3, f"{color}_wool")
    for x in (-4, 4):
        c.box(x, 2, -2, x, 5, -1, f"{color}_wool")
    c.box(-4, 6, -3, 4, 6, 1, slab("dark_oak"))
    for x in (-2, 0, 2):
        c.set(x, 5, 0, HANG)
        c.box(x, 6, 0, x, 6, 0, "dark_oak_planks")
    for x in (-3, -1, 1, 3):
        c.set(x, 5, 1, "yellow_wool")
        c.set(x, 6, 1, "dark_oak_planks")
    c.set(-3, 2, -1, "barrel[facing=up,open=false]")
    c.set(3, 2, -2, "note_block")
    return c
