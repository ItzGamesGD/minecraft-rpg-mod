"""Finds the rooms of a finished Canvas: roofed floor that walls close in (decision 0030)."""
from __future__ import annotations

from dataclasses import dataclass, field

import numpy as np

import kit

# Blocks that are not a full cube: nothing stands on them or leans against them.
NOT_FULL = ("air", "slab", "stairs", "fence", "fence_gate", "wall", "pane", "bars", "chain", "lantern", "ladder", "door", "trapdoor", "carpet",
            "snow", "water", "lava", "vine", "vines", "torch", "candle", "skull", "head", "banner", "sign", "chest", "bed", "button", "rod", "sprouts",
            "campfire", "anvil", "grindstone", "lectern", "stand", "cauldron", "table", "stonecutter", "plate", "rail", "web", "cluster", "bud",
            "dripstone", "leaves", "azalea", "hopper", "bell", "scaffolding", "pot", "egg", "cake", "pad", "grass", "fern", "bush", "pickle",
            "fire", "mushroom", "fungus", "roots", "shelf", "path", "farmland", "berries", "plant", "conduit", "coral", "petals", "ice", "bamboo",
            "spike", "wart", "crop", "wheat", "carrots", "potatoes", "beetroots", "decorated_pot", "composter", "tnt", "sensor", "shrieker", "vein",
            "poppy", "daisy", "bluet", "allium", "cornflower", "orchid", "valley", "rose", "tulip", "eyeblossom", "lichen", "moss_carpet", "kelp",
            "seagrass", "cactus", "cane", "stem", "flower", "gateway", "portal", "beacon", "bookshelf_", "clump", "litter", "resin_clump")
# Of those, what a person walks through.
SOFT = ("air", "carpet", "torch", "vine", "vines", "banner", "sign", "button", "sprouts", "grass", "fern", "bush", "roots", "rail", "plate", "petals",
        "poppy", "daisy", "bluet", "allium", "cornflower", "orchid", "valley", "tulip", "fungus", "mushroom", "lichen", "vein", "ladder", "litter")
# Bright enough to see a room by; candles and furnaces are not.
LIGHT = ("lantern", "torch", "campfire", "glowstone", "shroomlight", "froglight", "beacon", "end_rod", "redstone_lamp", "lava")
FURNITURE = ("bookshelf", "table", "barrel", "furnace", "smoker", "composter", "loom", "chest", "anvil", "stand", "lectern", "bed", "grindstone",
             "cauldron", "campfire", "fence", "pot", "hay_block")
SIDES = {"south": (0, 1), "west": (-1, 0), "north": (0, -1), "east": (1, 0)}


def name_of(i: int) -> str:
    return kit.PALETTE[i].split("[")[0] if i != kit.EMPTY else ""


def _full(name: str) -> bool:
    if name in ("grass_block", "mushroom_stem", "brown_mushroom_block", "red_mushroom_block", "packed_ice", "blue_ice", "snow_block", "bookshelf",
                "crafting_table", "cartography_table", "fletching_table", "smithing_table", "purpur_block", "purpur_pillar", "crimson_stem", "warped_stem"):
        return True
    if name.endswith(("_stem", "_hyphae")) and ("crimson" in name or "warped" in name):
        return True
    return bool(name) and not any(name == n or name.endswith("_" + n) or name.endswith(n) and n in ("leaves", "slab", "stairs") for n in NOT_FULL)


def _soft(name: str) -> bool:
    return not name or any(name == n or name.endswith("_" + n) for n in SOFT)


class Kinds:
    """What each palette entry is; grows with the palette."""

    def __init__(self):
        self.full = np.zeros(0, bool)
        self.soft = np.zeros(0, bool)
        self.light = np.zeros(0, bool)
        self.refresh()

    def refresh(self):
        n = len(kit.PALETTE)
        if len(self.full) == n + 1:
            return
        names = [name_of(i) for i in range(n)]
        # One more at the end, so that index -1 (nothing set) reads as open world.
        self.full = np.array([_full(x) for x in names] + [False])
        self.soft = np.array([_soft(x) for x in names] + [True])
        self.light = np.array([any(w in b for w in LIGHT) for b in kit.PALETTE] + [False])

    def is_soft(self, block: str) -> bool:
        i = kit.idx(block)  # may be new to the palette
        self.refresh()
        return bool(self.soft[i])


KINDS = Kinds()


@dataclass
class Room:
    """Cells are (x, z) in array indices; y is the array index of the layer one stands in."""
    y: int
    cells: set
    height: dict  # cell -> free layers up to the ceiling
    keep: set = field(default_factory=set)  # doorways and the foot of stairs: stays empty
    things: dict = field(default_factory=dict)  # furniture that is already there -> the cells one can use it from

    @property
    def area(self):
        return len(self.cells)

    def middle(self):
        xs, zs = zip(*self.cells)
        return (sum(xs) / len(xs), sum(zs) / len(zs))


def rooms(c: kit.Canvas, smallest=6, highest=16) -> list[Room]:
    KINDS.refresh()
    a, air = c.a, kit.idx("air")
    KINDS.refresh()
    free = a == air
    solid = ~KINDS.soft[a]
    nx, ny, nz = a.shape
    # Free layers above each cell until something solid; 99 where the sky is.
    up = np.full(a.shape, 99, np.int16)
    gap = np.full((nx, nz), 99, np.int16)
    for y in range(ny - 1, -1, -1):
        up[:, y, :] = gap
        gap = np.where(solid[:, y, :], 0, np.minimum(gap + 1, 99))
    found = []
    for y in range(1, ny - 2):
        stand = free[:, y, :] & free[:, y + 1, :] & KINDS.full[a[:, y - 1, :]] & (up[:, y, :] >= 1) & (up[:, y, :] <= highest)
        todo = {(int(x), int(z)) for x, z in np.argwhere(stand)}
        while todo:
            start = min(todo)
            todo.discard(start)
            cells, front = {start}, [start]
            while front:
                x, z = front.pop()
                for dx, dz in SIDES.values():
                    n = (x + dx, z + dz)
                    if n in todo:
                        todo.discard(n)
                        cells.add(n)
                        front.append(n)
            if len(cells) < smallest:
                continue
            room = _look_around(c, y, cells, up)
            if room:
                found.append(room)
    return found


def _look_around(c, y, cells, up) -> Room | None:
    a = c.a
    closed = opened = 0
    things: dict = {}
    keep = set()
    for x, z in cells:
        for dx, dz in SIDES.values():
            n = (x + dx, z + dz)
            if n in cells:
                continue
            if not (0 <= n[0] < a.shape[0] and 0 <= n[1] < a.shape[2]):
                opened += 1
                continue
            low, over = a[n[0], y, n[1]], a[n[0], y + 1, n[1]]
            name = name_of(low)
            if KINDS.soft[low] and KINDS.soft[over]:
                opened += 1
                keep |= {(x, z), (x - dx, z - dz)}
            else:
                closed += 1
                if name.endswith("_door") or name.endswith(("_stairs", "_slab", "ladder")) and KINDS.soft[over] or name.endswith("ladder"):
                    keep |= {(x, z), (x - dx, z - dz)}
                if name.endswith(FURNITURE):
                    things.setdefault(n, set()).add((x, z))
        # A way up or down through the ceiling, and lamps at head height.
        if up[x, y, z] >= 2 and name_of(a[x, y + 2, z]).endswith("ladder"):
            keep.add((x, z))
    if closed + opened == 0 or opened / (closed + opened) > 0.28:
        return None
    return Room(y, cells, {(x, z): int(up[x, y, z]) + 1 for x, z in cells}, keep & cells, things)
