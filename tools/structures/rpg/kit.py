"""Voxel building kit for the RPG world's structures (decision 0015).

A Canvas is a box of blocks around (0, 0, 0). x and z are centered, y 0 is the ground surface layer (where grass would
be) and y 1 is the first layer above it. A cell that is never set leaves the world as it is; "air" clears it.
Block states are written the way commands write them: "oak_stairs[facing=north]". Everything is deterministic.
"""
from __future__ import annotations

import math

import numpy as np

PALETTE: list[str] = []
_INDEX: dict[str, int] = {}
EMPTY = -1
DIRS = {"north": (0, -1), "east": (1, 0), "south": (0, 1), "west": (-1, 0)}
ORDER = ["north", "east", "south", "west"]


def idx(block: str) -> int:
    if block not in _INDEX:
        _INDEX[block] = len(PALETTE)
        PALETTE.append(block)
    return _INDEX[block]


def noise(x, y, z, seed=0):
    """A repeatable pseudo-random number in 0..1 for each position."""
    h = (np.asarray(np.floor(x), dtype=np.int64) * 374761393 + np.asarray(np.floor(y), dtype=np.int64) * 668265263
         + np.asarray(np.floor(z), dtype=np.int64) * 2147483647 + int(seed) * 1274126177) & 0xFFFFFFFF
    h = ((h ^ (h >> 13)) * 1274126177) & 0xFFFFFFFF
    h = ((h ^ (h >> 16)) * 1540483477) & 0xFFFFFFFF
    return ((h ^ (h >> 13)) & 0xFFFFFF) / float(0x1000000)


class Mix:
    """A block picked per position, by weight: Mix(stone_bricks=6, mossy_stone_bricks=1)."""

    def __init__(self, *pairs, seed=0, **named):
        items = list(pairs) + list(named.items())
        total = sum(w for _, w in items)
        self.ids = np.array([idx(b) if b else EMPTY for b, _ in items])
        self.edges = np.cumsum([w / total for _, w in items])
        self.seed = seed

    def pick(self, x, y, z):
        return self.ids[np.minimum(np.searchsorted(self.edges, noise(x, y, z, self.seed), side="right"), len(self.ids) - 1)]


def rot_state(state: str, turns: int) -> str:
    """The block state after turning the building clockwise (seen from above) by quarter turns."""
    if turns % 4 == 0 or "[" not in state:
        return state
    name, props = state[:-1].split("[")
    out = []
    for p in props.split(","):
        k, v = p.split("=")
        if k in ORDER:
            k = ORDER[(ORDER.index(k) + turns) % 4]
        elif k == "facing" and v in ORDER:
            v = ORDER[(ORDER.index(v) + turns) % 4]
        elif k == "axis" and turns % 2 and v in "xz":
            v = "z" if v == "x" else "x"
        elif k == "rotation":
            v = str((int(v) + 4 * turns) % 16)
        out.append(f"{k}={v}")
    return f"{name}[{','.join(sorted(out))}]"


FULL = {"brick": "bricks", "stone_brick": "stone_bricks", "mossy_stone_brick": "mossy_stone_bricks", "quartz": "quartz_block",
        "smooth_quartz": "smooth_quartz", "deepslate_tile": "deepslate_tiles", "deepslate_brick": "deepslate_bricks",
        "nether_brick": "nether_bricks", "red_nether_brick": "red_nether_bricks", "mud_brick": "mud_bricks", "purpur": "purpur_block",
        "polished_blackstone_brick": "polished_blackstone_bricks", "end_stone_brick": "end_stone_bricks", "tuff_brick": "tuff_bricks",
        "prismarine_brick": "prismarine_bricks", "resin_brick": "resin_bricks", "waxed_cut_copper": "waxed_cut_copper",
        "waxed_oxidized_cut_copper": "waxed_oxidized_cut_copper", "waxed_weathered_cut_copper": "waxed_weathered_cut_copper"}
WOODS = {"oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak", "crimson", "warped", "bamboo"}


def full(mat: str) -> str:
    return FULL.get(mat, mat + "_planks" if mat in WOODS else mat)


def stair(mat: str, facing: str, half="bottom", shape="straight") -> str:
    """Stairs that climb toward `facing`."""
    return f"{mat}_stairs[facing={facing},half={half},shape={shape}]"


def slab(mat: str, kind="bottom") -> str:
    return f"{mat}_slab[type={kind}]"


def log(name: str, axis="y") -> str:
    return f"{name}[axis={axis}]"


def leaves(kind: str) -> str:
    return f"{kind}_leaves[persistent=true]" if "azalea" not in kind else f"{kind}[persistent=true]"


HANG = "lantern[hanging=true]"
SOUL_HANG = "soul_lantern[hanging=true]"


class Canvas:
    def __init__(self, rx, up, rz=None, down=8):
        rz = rx if rz is None else rz
        self.rx, self.rz, self.up, self.down = rx, rz, up, down
        self.a = np.full((2 * rx + 1, up + down + 1, 2 * rz + 1), EMPTY, dtype=np.int16)
        self.data: dict[tuple[int, int, int], dict] = {}

    # --- writing

    def put(self, x, y, z, block, only=None):
        x, y, z = (np.atleast_1d(np.asarray(v, dtype=np.int64)) for v in (x, y, z))
        x, y, z = np.broadcast_arrays(x, y, z)
        ok = (abs(x) <= self.rx) & (abs(z) <= self.rz) & (y >= -self.down) & (y <= self.up)
        x, y, z = x[ok], y[ok], z[ok]
        v = block.pick(x, y, z) if isinstance(block, Mix) else np.full(x.shape, idx(block) if block else EMPTY)
        i = (x + self.rx, y + self.down, z + self.rz)
        keep = v != EMPTY if isinstance(block, Mix) else np.ones(x.shape, bool)
        if only == "empty":
            keep = keep & ((self.a[i] == EMPTY) | (self.a[i] == idx("air")))
        elif only is not None:
            keep = keep & np.isin(self.a[i], [idx(o) for o in only])
        self.a[i[0][keep], i[1][keep], i[2][keep]] = v[keep]

    def set(self, x, y, z, block, nbt=None):
        self.put(x, y, z, block)
        if nbt:
            self.data[(int(x), int(y), int(z))] = nbt

    def get(self, x, y, z):
        if abs(x) > self.rx or abs(z) > self.rz or y < -self.down or y > self.up:
            return None
        v = self.a[x + self.rx, y + self.down, z + self.rz]
        return None if v == EMPTY else PALETTE[v]

    def shape(self, x0, y0, z0, x1, y1, z1, test, block, only=None):
        """Fills the cells of a box for which test(X, Y, Z) holds."""
        x0, x1 = max(math.floor(x0), -self.rx), min(math.ceil(x1), self.rx)
        z0, z1 = max(math.floor(z0), -self.rz), min(math.ceil(z1), self.rz)
        y0, y1 = max(math.floor(y0), -self.down), min(math.ceil(y1), self.up)
        if x0 > x1 or y0 > y1 or z0 > z1:
            return
        X, Y, Z = np.meshgrid(np.arange(x0, x1 + 1), np.arange(y0, y1 + 1), np.arange(z0, z1 + 1), indexing="ij")
        m = np.broadcast_to(test(X, Y, Z), X.shape)
        self.put(X[m], Y[m], Z[m], block, only)

    def box(self, x0, y0, z0, x1, y1, z1, block, only=None):
        x0, x1, y0, y1, z0, z1 = min(x0, x1), max(x0, x1), min(y0, y1), max(y0, y1), min(z0, z1), max(z0, z1)
        self.shape(x0, y0, z0, x1, y1, z1, lambda X, Y, Z: np.ones(X.shape, bool), block, only)

    def walls(self, x0, y0, z0, x1, y1, z1, block):
        self.shape(x0, y0, z0, x1, y1, z1, lambda X, Y, Z: (X == x0) | (X == x1) | (Z == z0) | (Z == z1), block)

    def cyl(self, cx, cz, r, y0, y1, block, thick=0, only=None):
        def test(X, Y, Z):
            d = np.hypot(X - cx, Z - cz)
            return (d <= r + 0.35) & ((d > r + 0.35 - thick) if thick else True)
        self.shape(cx - r - 1, y0, cz - r - 1, cx + r + 1, y1, cz + r + 1, test, block, only)

    def ellipsoid(self, cx, cy, cz, rx, ry, rz, block, thick=0, ymin=None, ymax=None, only=None):
        def test(X, Y, Z):
            d = ((X - cx) / (rx + 0.3)) ** 2 + ((Y - cy) / (ry + 0.3)) ** 2 + ((Z - cz) / (rz + 0.3)) ** 2
            m = d <= 1
            if thick:
                i = ((X - cx) / max(rx + 0.3 - thick, 0.1)) ** 2 + ((Y - cy) / max(ry + 0.3 - thick, 0.1)) ** 2 + ((Z - cz) / max(rz + 0.3 - thick, 0.1)) ** 2
                m &= i > 1
            return m
        self.shape(cx - rx - 1, cy - ry - 1 if ymin is None else ymin, cz - rz - 1, cx + rx + 1,
                   cy + ry + 1 if ymax is None else ymax, cz + rz + 1, test, block, only)

    def dome(self, cx, cz, r, y, block, h=None, thick=1):
        self.ellipsoid(cx, y, cz, r, h or r, r, block, thick, ymin=y)

    def line(self, p, q, r0, r1, block, only=None):
        """A tapered round beam from p to q."""
        p, q = np.array(p, float), np.array(q, float)
        d = q - p
        n = max(float(d @ d), 1e-9)
        r = max(r0, r1) + 1

        def test(X, Y, Z):
            t = np.clip(((X - p[0]) * d[0] + (Y - p[1]) * d[1] + (Z - p[2]) * d[2]) / n, 0, 1)
            dist = np.sqrt((X - p[0] - t * d[0]) ** 2 + (Y - p[1] - t * d[1]) ** 2 + (Z - p[2] - t * d[2]) ** 2)
            return dist <= r0 + (r1 - r0) * t + 0.3
        lo, hi = np.minimum(p, q) - r, np.maximum(p, q) + r
        self.shape(lo[0], lo[1], lo[2], hi[0], hi[1], hi[2], test, block, only)

    def curve(self, points, r0, r1, block, steps=10, only=None):
        """A smooth tapered beam through the points."""
        pts = [np.array(p, float) for p in points]
        pts = [2 * pts[0] - pts[1]] + pts + [2 * pts[-1] - pts[-2]]
        path = []
        for i in range(1, len(pts) - 2):
            for s in range(steps):
                t = s / steps
                a, b, c, d = pts[i - 1:i + 3]
                path.append(0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t ** 3))
        path.append(pts[-2])
        for i in range(len(path) - 1):
            f, g = i / (len(path) - 1), (i + 1) / (len(path) - 1)
            self.line(path[i], path[i + 1], r0 + (r1 - r0) * f, r0 + (r1 - r0) * g, block, only)
        return path

    # --- ground

    def ground(self, r, block="grass_block", under="dirt", deep="stone", clear=4, cx=0, cz=0, rough=0.0, depth=None):
        """A round pad: surface, soil, foundation down to the canvas floor, and cleared air above."""
        def test(X, Y, Z):
            a = np.arctan2(Z - cz, X - cx)
            wob = rough * (np.sin(a * 3 + r) + 0.6 * np.sin(a * 7 + 2 * r))
            return np.hypot(X - cx, Z - cz) <= r + 0.35 + wob
        self._pad(cx - r - 3, cz - r - 3, cx + r + 3, cz + r + 3, test, block, under, deep, clear, depth)

    def pad(self, x0, z0, x1, z1, block="grass_block", under="dirt", deep="stone", clear=4, depth=None):
        self._pad(x0, z0, x1, z1, lambda X, Y, Z: np.ones(X.shape, bool), block, under, deep, clear, depth)

    def _pad(self, x0, z0, x1, z1, test, block, under, deep, clear, depth):
        depth = min(self.down, 3 if depth is None else depth)
        if clear:
            self.shape(x0, 1, z0, x1, clear, z1, test, "air", only=None)
        self.shape(x0, 0, z0, x1, 0, z1, test, block)
        self.shape(x0, -min(2, depth), z0, x1, -1, z1, test, under)
        if depth > 2:
            self.shape(x0, -depth, z0, x1, -3, z1, test, deep)

    def path(self, points, width, block, y=0):
        for (x0, z0), (x1, z1) in zip(points, points[1:]):
            d2 = max((x1 - x0) ** 2 + (z1 - z0) ** 2, 1e-9)

            def test(X, Y, Z):
                t = np.clip(((X - x0) * (x1 - x0) + (Z - z0) * (z1 - z0)) / d2, 0, 1)
                return np.hypot(X - x0 - t * (x1 - x0), Z - z0 - t * (z1 - z0)) <= width / 2
            self.shape(min(x0, x1) - width, y, min(z0, z1) - width, max(x0, x1) + width, y, max(z0, z1) + width, test, block)

    def scatter(self, x0, z0, x1, z1, chance, block, seed=1, on=("grass_block",), y=1):
        """Plants and small things on ground that is one of `on` with nothing above it."""
        X, Z = np.meshgrid(np.arange(max(x0, -self.rx), min(x1, self.rx) + 1), np.arange(max(z0, -self.rz), min(z1, self.rz) + 1), indexing="ij")
        X, Z = X[noise(X, 7, Z, seed) < chance], Z[noise(X, 7, Z, seed) < chance]
        below = np.isin(self.a[X + self.rx, y - 1 + self.down, Z + self.rz], [idx(o) for o in on])
        over = self.a[X + self.rx, y + self.down, Z + self.rz]
        ok = below & ((over == EMPTY) | (over == idx("air")))
        self.put(X[ok], y, Z[ok], block)

    # --- roofs

    def gable(self, x0, z0, x1, z1, y, mat, over=1, axis="x", wall=None, steep=False):
        """A pitched roof over a rectangle; `axis` is the ridge direction. Gable ends are filled with `wall`."""
        if axis == "z":
            sub = Canvas(max(abs(z0), abs(z1)) + over + 1, self.up, max(abs(x0), abs(x1)) + over + 1, self.down)
            sub.gable(z0, -x1, z1, -x0, y, mat, over, "x", wall, steep)
            self.stamp(sub, 0, 0, 0, 1)
            return y + 2
        lo, hi, i = z0 - over, z1 + over, 0
        rise = 2 if steep else 1
        while lo + i < hi - i:
            yy = y + i * rise
            for z, f in ((lo + i, "south"), (hi - i, "north")):
                self.box(x0 - over, yy, z, x1 + over, yy, z, stair(mat, f))
                if steep:
                    self.box(x0 - over, yy + 1, z, x1 + over, yy + 1, z, full(mat))
            if wall and i >= over - 1:  # from the first layer above the walls, or the sky shows under the ridge
                for x in (x0, x1):
                    self.box(x, yy, lo + i + 1, x, yy + rise - 1, hi - i - 1, wall)
            i += 1
        yy = y + i * rise
        if lo + i == hi - i:
            self.box(x0 - over, yy, lo + i, x1 + over, yy, lo + i, slab(mat) if not steep else full(mat))
        return yy

    def hip(self, x0, z0, x1, z1, y, mat, over=1, levels=99):
        """A roof that slopes in on all four sides."""
        x0, z0, x1, z1, i = x0 - over, z0 - over, x1 + over, z1 + over, 0
        while x0 <= x1 and z0 <= z1 and i < levels:
            yy = y + i
            if x0 == x1 or z0 == z1:
                self.box(x0, yy, z0, x1, yy, z1, slab(mat))
                return yy
            self.box(x0, yy, z0, x1, yy, z0, stair(mat, "south"))
            self.box(x0, yy, z1, x1, yy, z1, stair(mat, "north"))
            self.box(x0, yy, z0 + 1, x0, yy, z1 - 1, stair(mat, "east"))
            self.box(x1, yy, z0 + 1, x1, yy, z1 - 1, stair(mat, "west"))
            for cx, cz, f, s in ((x0, z0, "south", "outer_left"), (x1, z0, "south", "outer_right"), (x0, z1, "north", "outer_right"), (x1, z1, "north", "outer_left")):
                self.set(cx, yy, cz, stair(mat, f, shape=s))
            x0, z0, x1, z1, i = x0 + 1, z0 + 1, x1 - 1, z1 - 1, i + 1
        return y + i

    def ring_stairs(self, cx, cz, r, y, mat, half="bottom", outward=False):
        """Stairs around a circle that climb toward the middle (or away from it)."""
        R = int(r) + 2
        for x in range(-R, R + 1):
            for z in range(-R, R + 1):
                d = math.hypot(x, z)
                if r - 0.65 < d <= r + 0.35:
                    f = ("west" if x > 0 else "east") if abs(x) > abs(z) else ("north" if z > 0 else "south")
                    if outward:
                        f = ORDER[(ORDER.index(f) + 2) % 4]
                    self.set(cx + x, y, cz + z, stair(mat, f, half))

    def spire(self, cx, cz, r, y, h, mat, tip=None, bell=0.0):
        """A round pointed roof. bell > 0 makes it a witch's hat: wide at the eaves, thin above."""
        last = None
        for i in range(h):
            t = i / h
            rr = r * ((1 - t) ** (1 + bell))
            if rr < 0.45:
                self.set(cx, y + i, cz, full(mat))
                continue
            if last is None or last - rr > 0.55:
                self.cyl(cx, cz, rr, y + i, y + i, full(mat), thick=2.2)
                self.ring_stairs(cx, cz, rr, y + i, mat)
                last = rr
            else:
                self.cyl(cx, cz, rr, y + i, y + i, full(mat), thick=1.6)
        if tip:
            for k, b in enumerate(tip if isinstance(tip, (list, tuple)) else [tip]):
                self.set(cx, y + h + k, cz, b)

    def crown(self, cx, cz, r, y, block, gap=2):
        """Battlements on a round tower."""
        n = max(8, int(2 * math.pi * r / gap / 2) * 2)
        for k in range(n):
            if k % 2 == 0:
                a = 2 * math.pi * k / n
                self.box(round(cx + math.cos(a) * r), y, round(cz + math.sin(a) * r), round(cx + math.cos(a) * r), y + 1, round(cz + math.sin(a) * r), block)

    def merlons(self, x0, z0, x1, z1, y, block):
        self.shape(x0, y, z0, x1, y, z1, lambda X, Y, Z: ((X == x0) | (X == x1) | (Z == z0) | (Z == z1)) & ((X + Z) % 2 == 0), block)

    # --- pieces of other canvases

    def stamp(self, other, x, y, z, turns=0):
        """Copies another canvas here, turned clockwise by quarter turns."""
        i, j, k = np.nonzero(other.a != EMPTY)
        v = other.a[i, j, k]
        px, pz = i - other.rx, k - other.rz
        for _ in range(turns % 4):
            px, pz = -pz, px
        if turns % 4:
            table = np.arange(len(PALETTE), dtype=np.int64)
            for u in np.unique(v):
                table[u] = idx(rot_state(PALETTE[u], turns))
            v = table[v]
        X, Y, Z = px + x, j - other.down + y, pz + z
        ok = (abs(X) <= self.rx) & (abs(Z) <= self.rz) & (Y >= -self.down) & (Y <= self.up)
        self.a[X[ok] + self.rx, Y[ok] + self.down, Z[ok] + self.rz] = v[ok]
        for (dx, dy, dz), nbt in other.data.items():
            for _ in range(turns % 4):
                dx, dz = -dz, dx
            self.data[(dx + x, dy + y, dz + z)] = nbt

    # --- small things

    def door(self, x, y, z, facing, wood="oak", hinge="left"):
        """A door whose outside is toward `facing`."""
        f = ORDER[(ORDER.index(facing) + 2) % 4]
        for h, k in (("lower", 0), ("upper", 1)):
            self.set(x, y + k, z, f"{wood}_door[facing={f},half={h},hinge={hinge},open=false,powered=false]")

    def bed(self, x, y, z, facing, color="red"):
        dx, dz = DIRS[facing]
        self.set(x, y, z, f"{color}_bed[facing={facing},occupied=false,part=foot]")
        self.set(x + dx, y, z + dz, f"{color}_bed[facing={facing},occupied=false,part=head]")

    def chest(self, x, y, z, facing="south", loot="common", block="chest"):
        prop = f"[facing={facing}]" if block != "barrel" else "[facing=up,open=false]"
        self.set(x, y, z, block + prop, {"id": f"minecraft:{block}", "LootTable": f"rpgmod:chests/{loot}"})

    def lamp(self, x, y, z, post="oak_fence", h=3, light="lantern[hanging=false]"):
        self.box(x, y, z, x, y + h - 1, z, post)
        self.set(x, y + h, z, light)

    def banner(self, x, y, z, facing, color):
        self.set(x, y, z, f"{color}_wall_banner[facing={facing}]")

    def hang(self, x, y, z, n, light=HANG, chain="iron_chain[axis=y]"):
        """A lamp on n links of chain under (x, y, z)."""
        for k in range(n):
            self.set(x, y - k, z, chain)
        self.set(x, y - n, z, light)

    def blob(self, cx, cy, cz, r, block, seed=0, squash=0.8, only="empty"):
        """A lumpy ball, for leaves and rocks."""
        def test(X, Y, Z):
            d = np.sqrt((X - cx) ** 2 + ((Y - cy) / squash) ** 2 + (Z - cz) ** 2)
            return d <= r + 0.2 - 1.3 * noise(X, Y, Z, seed) * (r > 1.5)
        self.shape(cx - r - 1, cy - r - 1, cz - r - 1, cx + r + 1, cy + r + 1, cz + r + 1, test, block, only)

    def tree(self, x, z, h, wood="oak_log", leaf=None, r=3, y=1, seed=0):
        leaf = leaf or leaves("oak")
        self.blob(x, y + h, z, r, leaf, seed)
        self.blob(x + (seed % 3 - 1), y + h - r + 1, z + (seed // 3 % 3 - 1), r - 0.6, leaf, seed + 9)
        self.box(x, y, z, x, y + h, z, log(wood))

    def pine(self, x, z, h, wood="spruce_log", leaf=None, y=1, r=3.2):
        leaf = leaf or leaves("spruce")
        for k in range(h + 2):
            t = k / (h + 1)
            if k >= 2:
                self.cyl(x, z, max(1 if k <= h else 0, r * (1 - t) * (1.0 if k % 2 else 0.6)), y + k, y + k, leaf, only="empty")
        self.box(x, y, z, x, y + h, z, log(wood))
        self.set(x, y + h + 1, z, leaf)

    def bounds(self):
        i, j, k = np.nonzero(self.a != EMPTY)
        return ((i.min() - self.rx, j.min() - self.down, k.min() - self.rz), (i.max() - self.rx, j.max() - self.down, k.max() - self.rz))


# --- buildings used in many places. They are built facing south (+z) around their own middle; stamp() turns them.

def house(w, d, h=4, *, base="cobblestone", post="oak_log", wall="white_terracotta", roof="spruce", floor="spruce_planks",
          door="oak", pane="glass_pane", light=HANG, floors=1, chimney=True, bed="red", axis="x", steep=False, inside="home", over=1):
    """A furnished house, w wide and d deep (odd numbers), with `floors` storeys of height h."""
    rx, rz = w // 2, d // 2
    c = Canvas(rx + 3, h * floors + max(w, d) * (2 if steep else 1) + 8, rz + 3, 3)
    c.box(-rx, -2, -rz, rx, 0, rz, base)
    c.box(-rx + 1, 0, -rz + 1, rx - 1, 0, rz - 1, floor)
    top = 0
    for f in range(floors):
        y0 = 1 + f * h
        top = y0 + h - 1
        c.walls(-rx, y0, -rz, rx, top, rz, wall)
        if f == 0:
            c.walls(-rx, y0, -rz, rx, y0, rz, base)
        for x in (-rx, rx):
            for z in (-rz, rz):
                c.box(x, y0, z, x, top, z, log(post) if post.endswith(("log", "stem", "wood")) or "basalt" in post or "pillar" in post else post)
        c.box(-rx + 1, y0, -rz + 1, rx - 1, top, rz - 1, "air")
        if post.endswith(("log", "stem")):
            for z in (-rz, rz):
                c.box(-rx + 1, top, z, rx - 1, top, z, log(post, "x"))
            for x in (-rx, rx):
                c.box(x, top, -rz + 1, x, top, rz - 1, log(post, "z"))
        for x in range(-rx + 2, rx - 1, 3):
            for z in (-rz, rz):
                if not (f == 0 and z == rz and abs(x) < 2):
                    c.box(x, y0 + 1, z, x, y0 + min(2, h - 2), z, pane)
        for z in range(-rz + 2, rz - 1, 3):
            for x in (-rx, rx):
                c.box(x, y0 + 1, z, x, y0 + min(2, h - 2), z, pane)
        if f:
            c.box(-rx + 1, y0 - 1, -rz + 1, rx - 1, y0 - 1, rz - 1, floor)
    if floors > 1:
        for f in range(1, floors):
            c.box(rx - 1, 1 + (f - 1) * h, 0, rx - 1, f * h, 0, "ladder[facing=west]")
            c.box(rx, 1 + (f - 1) * h, 0, rx, f * h, 0, wall)
    c.door(0, 1, rz, "south", door)
    c.set(0, 0, rz + 1, stair("cobblestone", "north"))
    if axis == "x":
        c.gable(-rx, -rz, rx, rz, top + 1, roof, over, "x", wall, steep)
    else:
        c.gable(-rx, -rz, rx, rz, top + 1, roof, over, "z", wall, steep)
    c.set(0, top, 0, light) if floors == 1 else c.set(0, h - 1, 0, light)
    c.box(-1, top + 1, 0, 1, top + 1, 0, floor, only="empty")
    if chimney:
        c.box(-rx + 1, 1, -rz + 1, -rx + 1, top + 5, -rz + 1, "bricks" if base != "cobblestone" else "cobblestone")
        c.set(-rx + 1, top + 6, -rz + 1, "campfire[lit=true,signal_fire=false]")
        c.set(-rx + 1, 1, -rz + 2, "furnace[facing=south,lit=true]") if inside == "home" else None
    if inside == "home" and w >= 7 and d >= 7:
        c.bed(rx - 1, 1, -rz + 2, "north", bed)
        c.set(rx - 2, 1, -rz + 1, "crafting_table")
        c.chest(rx - 1, 1, rz - 1, "north")
        c.set(-rx + 1, 1, rz - 1, "bookshelf")
        c.set(-1, 1, 0, "oak_fence")
        c.set(-1, 2, 0, "red_carpet")
        c.set(-2, 1, 0, stair("oak", "west"))
    elif inside == "forge":
        c.set(rx - 1, 1, -rz + 1, "blast_furnace[facing=south,lit=true]")
        c.set(rx - 2, 1, -rz + 1, "smithing_table")
        c.set(0, 1, 0, "anvil[facing=east]")
        c.set(-rx + 1, 1, 0, "grindstone[face=floor,facing=east]")
        c.chest(rx - 1, 1, rz - 1, "north", "smith")
    elif inside == "library":
        c.box(-rx + 1, 1, -rz + 1, rx - 1, min(3, h - 1), -rz + 1, "bookshelf")
        c.set(0, 1, 0, "enchanting_table")
        c.set(rx - 1, 1, 0, "lectern[facing=west]")
        c.chest(rx - 1, 1, rz - 1, "north", "arcane")
    return c


def _winding(c: Canvas, r, h, wood):
    """Half steps around the wall, starting beside the door in the south: two to each cell of the way round."""
    way = []
    for n in range(720):
        a = math.pi * .72 + math.tau * n / 720
        p = (round(math.cos(a) * r), round(math.sin(a) * r))
        if not way or p != way[-1] and p != way[0]:
            way.append(p)
    # From one cell to the next only sideways, so that nobody is stopped by a corner.
    full_way = []
    for p, q in zip(way, way[1:] + way[:1]):
        full_way.append(p)
        if p[0] != q[0] and p[1] != q[1]:
            full_way.append(max(((p[0], q[1]), (q[0], p[1])), key=lambda m: math.hypot(*m)) if math.hypot(max(abs(p[0]), abs(q[0])), max(abs(p[1]), abs(q[1]))) <= r + .8
                            else min(((p[0], q[1]), (q[0], p[1])), key=lambda m: math.hypot(*m)))
    for n in range(2 * (h - 2)):
        x, z = full_way[n % len(full_way)]
        y = 1 + n // 2
        for up in range(1, 4):
            if y + up < h:
                c.set(x, y + up, z, "air")
        c.set(x, y, z, slab(wood, "top" if n % 2 else "bottom"))


def round_tower(r, h, *, wall="stone_bricks", trim="polished_andesite", roof="dark_oak", floor="spruce_planks", storey=6, roof_h=None,
                bell=0.35, pane="glass_pane", light=HANG, door="spruce", tip=None, battlement=False, flare=1, base=None, inside=True, step="spruce", walk=False):
    """A round tower with a spiral stair, windows and either a pointed roof or battlements. The door is to the south.
    With `walk` the stair rises half a block at a time and leads through every floor without a jump."""
    roof_h = roof_h or int(r * 2.6)
    c = Canvas(r + 4, h + roof_h + 8, r + 4, 4)
    for k in range(3):
        c.cyl(0, 0, r + (flare if k < 2 else 0), -3 + k * 2, -2 + k * 2, base or wall)
    c.cyl(0, 0, r, 0, h, wall, thick=1.3)
    c.cyl(0, 0, r - 1.3, 1, h, "air")
    c.cyl(0, 0, r - 1.3, 0, 0, floor)
    for y in range(storey, h, storey):
        c.cyl(0, 0, r - 1.3, y, y, floor)
        c.cyl(0, 0, r, y, y, trim, thick=1.0)
    for y in range(3, h - 1, storey):
        for k, (dx, dz) in enumerate(DIRS.values()):
            if y < 4 and dz == 1:
                continue
            c.box(dx * r, y, dz * r, dx * r, y + 1, dz * r, pane)
            c.set(dx * r, y + 2, dz * r, trim)
    if r >= 4:
        ri = r - 2
        steps = max(8, int(2 * math.pi * ri))
        if walk:
            _winding(c, ri, h, step)
        for y in range(1, 1 if walk else h):
            a = 2 * math.pi * y / steps * 1.6
            x, z = round(math.cos(a) * ri), round(math.sin(a) * ri)
            for up in (1, 2, 3):
                if c.get(x, y + up, z) and y + up < h:
                    c.set(x, y + up, z, "air")
            c.set(x, y, z, slab(step))
    else:
        c.box(-(r - 1), 1, 0, -(r - 1), h - 1, 0, "ladder[facing=east]")
    c.door(0, 1, r, "south", door)
    c.set(0, 1, r - 1, "air")
    c.set(0, 2, r - 1, "air")
    if inside:
        c.set(0, min(storey, h) - 1, 0, light)
    if battlement:
        c.cyl(0, 0, r + 1, h, h, wall)
        c.crown(0, 0, r + 1, h + 1, wall)
        c.box(-(r - 1), h, 0, -(r - 1), h, 0, "air") if r < 4 else None
    else:
        c.cyl(0, 0, r + 1, h, h, trim, thick=1.0)
        c.spire(0, 0, r + 1.6, h + 1, roof_h, roof, tip, bell)
    return c
