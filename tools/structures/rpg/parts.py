"""Things more than one structure uses."""
from __future__ import annotations

import math

import numpy as np

from kit import (DIRS, HANG, SOUL_HANG, Canvas, Mix, full, house, idx, leaves, log, noise, round_tower, slab, stair)

STONE = Mix(("stone_bricks", 8), ("cracked_stone_bricks", 1), ("andesite", 1), seed=1)
OLD_STONE = Mix(("stone_bricks", 4), ("cracked_stone_bricks", 2), ("mossy_stone_bricks", 3), ("mossy_cobblestone", 1), seed=2)
RUIN = Mix(("stone_bricks", 3), ("cracked_stone_bricks", 2), ("mossy_stone_bricks", 3), ("mossy_cobblestone", 1), (None, 1), seed=3)
ROAD = Mix(("dirt_path", 6), ("gravel", 2), ("coarse_dirt", 1), seed=4)
PAVED = Mix(("stone_bricks", 4), ("cobblestone", 2), ("andesite", 2), ("gravel", 1), seed=5)
DARK = Mix(("polished_blackstone_bricks", 6), ("cracked_polished_blackstone_bricks", 2), ("blackstone", 2), seed=6)
DEEP = Mix(("deepslate_bricks", 6), ("cracked_deepslate_bricks", 1), ("deepslate_tiles", 1), ("polished_deepslate", 1), seed=7)
SAND = Mix(("sandstone", 4), ("smooth_sandstone", 4), ("cut_sandstone", 2), seed=8)
ICE = Mix(("packed_ice", 6), ("blue_ice", 2), ("snow_block", 1), seed=9)
ASH = Mix(("basalt", 3), ("blackstone", 3), ("smooth_basalt", 3), ("gravel", 1), seed=10)
THATCH = Mix(("hay_block", 5), ("brown_wool", 1), seed=11)
BONE = "bone_block[axis=y]"
FIRE = "campfire[lit=true]"
SOUL_FIRE = "soul_campfire[lit=true]"


def lots(c: Canvas, makers, spots, ground=("grass_block",), margin=1, seed=0, face="in"):
    """Puts buildings on free ground. spots: (x, z) middles, tried in order; makers: Canvas or function(n) -> Canvas.
    Each front turns toward (0, 0), or away with face="out". Returns where buildings went."""
    ok = [idx(g) for g in ground]
    done = []
    for n, (x, z) in enumerate(spots):
        b = makers[int(noise(x, 3, z, seed) * len(makers)) % len(makers)]
        b = b(n) if callable(b) else b
        x, z = round(x), round(z)
        if abs(x) > abs(z):
            t = 1 if x > 0 else 3
        else:
            t = 2 if z > 0 else 0
        if face == "out":
            t = (t + 2) % 4
        (x0, _, z0), (x1, _, z1) = b.bounds()
        w, d = max(-x0, x1), max(-z0, z1)
        if t % 2:
            w, d = d, w
        w, d = w + margin, d + margin
        if abs(x) + w > c.rx or abs(z) + d > c.rz:
            continue
        g = c.a[x - w + c.rx:x + w + 1 + c.rx, c.down, z - d + c.rz:z + d + 1 + c.rz]
        over = c.a[x - w + c.rx:x + w + 1 + c.rx, c.down + 1:c.down + 4, z - d + c.rz:z + d + 1 + c.rz]
        if not np.isin(g, ok).all() or not np.isin(over, [-1, idx("air")]).all():
            continue
        c.stamp(b, x, 0, z, t)
        done.append((x, z))
    return done


def ring(r, n, start=0.0, jitter=0.0):
    return [(math.cos(start + 2 * math.pi * k / n) * (r + jitter * (noise(k, 1, r) - 0.5)), math.sin(start + 2 * math.pi * k / n) * (r + jitter * (noise(k, 1, r) - 0.5))) for k in range(n)]


def ring_wall(c: Canvas, r, h, block, thick=3, walk=None, gates=("south",), gate_w=3, gate_h=6, merlon=None):
    c.cyl(0, 0, r, -2, h, block, thick=thick)
    if walk:
        c.cyl(0, 0, r - 0.5, h, h, walk, thick=thick - 1)
    if merlon:
        c.shape(-r - 1, h + 1, -r - 1, r + 1, h + 1, r + 1, lambda X, Y, Z: (abs(np.hypot(X, Z) - r) <= 0.5) & ((X + Z) % 2 == 0), merlon)
    for g in gates:
        dx, dz = DIRS[g]
        a, b = (gate_w, thick + 2) if dx == 0 else (thick + 2, gate_w)
        c.box(dx * (r - 1) - a, 1, dz * (r - 1) - b, dx * (r - 1) + a, gate_h, dz * (r - 1) + b, "air")


def stall(color="red", wood="oak"):
    """A market stall."""
    c = Canvas(3, 6, 3, 0)
    for x in (-2, 2):
        for z in (-1, 1):
            c.box(x, 1, z, x, 3, z, f"{wood}_fence")
    for x in range(-2, 3):
        c.box(x, 4, -2, x, 4, 2, "white_wool" if x % 2 else f"{color}_wool")
    c.box(-2, 1, 1, 2, 1, 1, slab(wood, "top"))
    c.set(-1, 1, -1, "barrel[facing=up,open=false]")
    c.set(1, 1, -1, "composter")
    c.set(0, 2, 1, "potted_poppy")
    return c


def well():
    c = Canvas(3, 7, 3, 4)
    c.box(-1, -4, -1, 1, 1, 1, "cobblestone")
    c.box(0, -3, 0, 0, 0, 0, "water")
    c.set(0, 1, 0, "air")
    for x in (-1, 1):
        c.box(x, 2, 0, x, 3, 0, "oak_fence")
    c.gable(-1, -1, 1, 1, 4, "spruce", 1, "x")
    return c


def fountain(r=5, stone="stone_bricks", top="chiseled_stone_bricks", water="water"):
    c = Canvas(r + 1, 8, r + 1, 2)
    c.cyl(0, 0, r, -1, 0, stone)
    c.cyl(0, 0, r, 1, 1, stone, thick=1)
    c.cyl(0, 0, r - 1, 1, 1, water)
    c.box(0, 0, 0, 0, 4, 0, top)
    c.cyl(0, 0, 1.4, 4, 4, stone)
    c.set(0, 5, 0, water)
    return c


def statue(material="stone_bricks", accent="gold_block", weapon="iron_bars", s=1):
    """A standing figure with a sword, facing south, about 12 blocks high."""
    c = Canvas(5 * s, 17 * s, 4 * s, 1)
    c.box(-3, 0, -3, 3, 2, 3, material)
    for x in (-1, 1):
        c.box(x, 3, 0, x, 6, 0, material)
    c.box(-1, 6, -1, 1, 10, 0, material)
    c.box(-2, 9, -1, 2, 10, 0, material)
    c.box(-1, 11, -1, 1, 13, 0, material)
    c.set(0, 14, -1, accent)
    c.box(-3, 6, 0, -3, 10, 0, material)
    c.box(3, 8, 0, 3, 10, 0, material)
    c.box(3, 8, 1, 3, 8, 2, material)
    c.box(3, 4, 2, 3, 13, 2, weapon)
    c.set(-1, 12, 1, "air")
    c.set(0, 8, 0, accent)
    return c


def palm(h=8, lean=2, seed=0):
    c = Canvas(7, h + 4, 7, 1)
    top = [0, 0]
    for y in range(1, h + 1):
        x = round(lean * (y / h) ** 2)
        c.set(x, y, 0, log("jungle_log"))
        top = [x, y]
    for k in range(8):
        a = math.pi / 4 * k + seed
        for r in range(1, 5):
            c.set(top[0] + round(math.cos(a) * r), top[1] + (1 if r < 3 else 0 if r < 4 else -1), round(math.sin(a) * r), leaves("jungle"))
    c.set(top[0], top[1] + 1, 0, leaves("jungle"))
    return c


def hut(r=4, wall="mud_bricks", roof=THATCH, h=3, post="spruce_log", light=HANG, loot=None, fire=False, tall=1.2):
    """A round hut with a pointed roof, open to the south."""
    c = Canvas(r + 3, h + int(r * 2 * tall) + 4, r + 3, 2)
    c.cyl(0, 0, r, -2, 0, "coarse_dirt")
    c.cyl(0, 0, r, 1, h, wall, thick=1.2)
    c.cyl(0, 0, r - 1.2, 1, h, "air")
    for x, z in ring(r, 8, math.pi / 8):
        c.box(round(x), 1, round(z), round(x), h, round(z), log(post) if post.endswith("log") else post)
    top = int((r + 1.5) * tall)
    for i in range(top + 1):
        c.cyl(0, 0, (r + 1.6) * (1 - i / (top + 0.5)), h + 1 + i, h + 1 + i, roof, thick=1.9 if i < top - 1 else 0)
    c.box(0, 1, r - 1, 0, 2, r + 1, "air")
    c.set(0, h, 0, "air")
    c.set(0, h + top - 1, 0, light)
    c.set(-r + 2, 1, 0, "brown_carpet")
    if fire:
        c.set(0, 1, 0, FIRE)
    if loot:
        c.chest(0, 1, -r + 2, "south", loot, "barrel")
    return c


def tent(w=5, d=7, cloth="red_wool", trim="white_wool", pole="oak_fence", loot=None):
    c = Canvas(w // 2 + 2, w + 3, d // 2 + 2, 1)
    rx, rz = w // 2 + 1, d // 2
    for i in range(rx + 1):
        for x in (-rx + i, rx - i):
            c.box(x, 1 + i, -rz, x, 1 + i, rz, cloth)
            c.set(x, 1 + i, -rz, trim)
            c.set(x, 1 + i, rz, trim)
    c.box(0, 1, -rz, 0, rx, -rz, pole)
    c.box(0, 1, rz, 0, rx, rz, pole)
    c.set(-rx + 1, 1, -rz + 1, "white_carpet")
    c.bed(rx - 2, 1, -rz + 2, "north", "white")
    if loot:
        c.chest(-1, 1, -rz + 1, "south", loot, "barrel")
    else:
        c.set(-1, 1, -rz + 1, "barrel[facing=up,open=false]")
    c.set(-1, 2, -rz + 1, "lantern[hanging=false]")
    c.box(-1, 1, -rz + 3, 1, 1, rz - 1, "brown_carpet", only="empty")
    c.box(0, 1, -rz + 2, 0, 1, rz - 1, trim.replace("_wool", "_carpet") if trim.endswith("_wool") else "white_carpet")
    return c


def totem(height=7, a="stripped_spruce_log", skull="skeleton_skull[rotation=0]", color="red"):
    c = Canvas(3, height + 3, 3, 1)
    c.box(0, 0, 0, 0, height, 0, log(a))
    for y in range(2, height, 3):
        c.box(-1, y, 0, 1, y, 0, "bone_block[axis=x]")
        c.banner(0, y + 1, 1, "south", color)
    c.set(0, height + 1, 0, skull)
    return c


def ribs(length=26, r=6, spine=BONE, skull=True, seed=0):
    """A half-buried skeleton lying along z, head to the south."""
    c = Canvas(r + 6, r * 2 + 6, length // 2 + 12, 5)
    half = length // 2
    path = [(math.sin(k * 0.9 + seed) * 1.5, r + 1 - 3 * abs(t) ** 3, t * half) for k, t in enumerate(np.linspace(-1, 1, 6))]
    c.curve(path, 0.9, 1.1, "bone_block[axis=z]")
    for z in range(-half + 3, half - 2, 4):
        s = math.cos(z / half * 1.2)
        for side in (-1, 1):
            c.curve([(0, r + 1, z), (side * r * s, r * 0.8, z), (side * (r + 1) * s, 1, z + 1), (side * (r - 1) * s, -3, z + 1)], 0.6, 0.5, BONE, steps=6)
    if skull:
        z = half + 5
        c.ellipsoid(0, 4, z, 4, 3.5, 5, "bone_block[axis=z]")
        c.ellipsoid(0, 3, z, 2.5, 2, 4, "air")
        for x in (-2, 2):
            c.ellipsoid(x, 5, z + 3, 1, 1, 2, "air")
            c.curve([(x * 1.5, 7, z - 2), (x * 2, 10, z - 5), (x * 2.5, 11, z - 9)], 0.9, 0.3, "bone_block[axis=z]")
        c.box(-3, 1, z + 1, 3, 1, z + 5, "bone_block[axis=x]")
        for x in range(-3, 4, 2):
            c.set(x, 2, z + 5, "pointed_dripstone[thickness=tip,vertical_direction=up]")
    return c


def crystal(c: Canvas, x, y, z, h, lean=(0, 0), block="amethyst_block", tip="amethyst_cluster[facing=up]", r=1.6):
    c.line((x, y, z), (x + lean[0], y + h, z + lean[1]), r, 0.3, block)
    c.put(round(x + lean[0]), y + h + 1, round(z + lean[1]), tip, only="empty")


def bridge(c: Canvas, p, q, sag=3, deck="spruce", rail="spruce_fence", width=1):
    """A hanging bridge between two (x, y, z) points."""
    n = int(max(abs(q[0] - p[0]), abs(q[2] - p[2]), 1) * 1.5)
    along_x = abs(q[0] - p[0]) >= abs(q[2] - p[2])
    for k in range(n + 1):
        t = k / n
        x, z = round(p[0] + (q[0] - p[0]) * t), round(p[2] + (q[2] - p[2]) * t)
        y = round(p[1] + (q[1] - p[1]) * t - sag * 4 * t * (1 - t))
        for w in range(-width - 1, width + 2):
            X, Z = (x, z + w) if along_x else (x + w, z)
            if abs(w) <= width:
                c.put(X, y, Z, full(deck), only="empty")
                c.box(X, y + 1, Z, X, y + 3, Z, "air", only=[rail])
            elif c.get(X, y, Z) in (None, "air"):
                c.set(X, y, Z, full(deck))
                c.put(X, y + 1, Z, rail, only="empty")


def floating_rock(c: Canvas, x, y, z, r, top="grass_block", rock=Mix(("stone", 5), ("andesite", 2), ("cobblestone", 1))):
    """An island in the air whose flat top is at y."""
    c.ellipsoid(x, y, z, r, r * 1.3, r, rock, ymax=y - 1)
    c.cyl(x, z, r, y, y, top)
