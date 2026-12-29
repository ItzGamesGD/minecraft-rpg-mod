"""Dresses the outside of a town by rule, as furnish.py does the rooms.

Every door gets a way to the street and a little roof, windows get shutters and flowers, things lean against the walls,
and the ground that is left over fills up with yards (yard.py). Streets and the spots where people stand stay free:
pass those as `keep`, because npcs and waypoints are put on the highest block of their column.
"""
from __future__ import annotations

from collections import deque

import numpy as np

from kit import DIRS, EMPTY, HANG, ORDER, Canvas, Mix, idx, leaves, log, noise, slab, stair
from rooms import KINDS, name_of
from yard import BLOOMS, LAMP, POTS, TALL, flap, shelf, tall

GRASS = ("grass_block",)


def back(facing):
    return ORDER[(ORDER.index(facing) + 2) % 4]


class Outside:
    """What is street, what is free, and what has been given away. Masks are [x, z] in array indices."""

    def __init__(self, c: Canvas, street, keep=(), soil=GRASS, reach=999):
        self.c, self.soil = c, soil
        self.X, self.Z = np.indices((c.a.shape[0], c.a.shape[2]))
        self.X, self.Z = self.X - c.rx, self.Z - c.rz
        self.inside = np.hypot(self.X, self.Z) <= reach  # the rules keep to this
        self.street = self.floor(street) & self.clear(3)
        self.keep = np.zeros_like(self.street)
        for x, z, r in keep:
            self.keep |= np.hypot(self.X - x, self.Z - z) <= r + .35
        self.taken = self.keep.copy()  # by people, pieces and the ways to the doors

    # --- looking

    def at(self, x, z):
        return x + self.c.rx, z + self.c.rz

    def floor(self, names):
        return np.isin(self.c.a[:, self.c.down, :], [idx(n) for n in names])

    def clear(self, up):
        """Nothing in the first `up` layers."""
        low = self.c.a[:, self.c.down + 1:self.c.down + 1 + up, :]
        return np.isin(low, [EMPTY, idx("air")]).all(1)

    def free(self, up=4):
        return self.floor(self.soil) & self.clear(up) & ~self.taken

    def open_sky(self):
        return np.isin(self.c.a[:, self.c.down + 1:, :], [EMPTY, idx("air")]).all(1)

    def away(self, mask):
        """How many steps each cell is from the nearest one in the mask, straight over everything."""
        far = np.full(mask.shape, 999, int)
        far[mask] = 0
        front = deque(map(tuple, np.argwhere(mask)))
        while front:
            x, z = front.popleft()
            for dx, dz in DIRS.values():
                n = (x + dx, z + dz)
                if 0 <= n[0] < far.shape[0] and 0 <= n[1] < far.shape[1] and far[n] == 999:
                    far[n] = far[x, z] + 1
                    front.append(n)
        return far

    def sky(self, x, y, z):
        """Whether nothing is over that block (canvas coordinates)."""
        i, k = self.at(x, z)
        return np.isin(self.c.a[i, self.c.down + y + 1:, k], [EMPTY, idx("air")]).all()

    def empty(self, x, y, z):
        return abs(x) <= self.c.rx and abs(z) <= self.c.rz and self.c.get(x, y, z) in (None, "air")

    def full(self, x, y, z):
        """Whether a full block is there, something to hang on or lean against."""
        KINDS.refresh()
        return bool(KINDS.full[self.c.a[x + self.c.rx, y + self.c.down, z + self.c.rz]])

    # --- putting

    def fits(self, piece: Canvas, x, z, turns=0, ground=None):
        """Whether the piece's whole box is on free ground and nothing it is made of runs into something. The ground is
        soil, unless a mask of other ground is given."""
        rx, rz = (piece.rz, piece.rx) if turns % 2 else (piece.rx, piece.rz)
        i, k = self.at(x, z)
        if i - rx < 0 or k - rz < 0 or i + rx >= self.taken.shape[0] or k + rz >= self.taken.shape[1]:
            return False
        box = np.s_[i - rx:i + rx + 1, k - rz:k + rz + 1]
        if self.taken[box].any() or not (ground if ground is not None else self.floor(self.soil))[box].all():
            return False
        a = np.rot90(piece.a, turns, (0, 2))
        d, up = self.c.down, min(piece.up, self.c.up)
        there = self.c.a[box[0], d + 1:d + 1 + up, box[1]]
        mine = a[:, piece.down + 1:piece.down + 1 + up, :] != EMPTY
        return bool(np.isin(there[mine], [EMPTY, idx("air")]).all())

    def put(self, piece: Canvas, x, z, turns=0, must=True, ground=None):
        """Stamps a piece and marks its ground as taken. A piece placed by hand that does not fit is a mistake."""
        if not self.fits(piece, x, z, turns, ground):
            if must:
                raise SystemExit(f"no room for a piece of {2 * piece.rx + 1} x {2 * piece.rz + 1} at {(x, z)}: {self._why(piece, x, z, turns, ground)}")
            return False
        self.c.stamp(piece, x, 0, z, turns)
        rx, rz = (piece.rz, piece.rx) if turns % 2 else (piece.rx, piece.rz)
        i, k = self.at(x, z)
        self.taken[i - rx:i + rx + 1, k - rz:k + rz + 1] = True
        return True

    def _why(self, piece, x, z, turns, ground):
        rx, rz = (piece.rz, piece.rx) if turns % 2 else (piece.rx, piece.rz)
        soil = ground if ground is not None else self.floor(self.soil)
        cells = [(p, q) for p in range(x - rx, x + rx + 1) for q in range(z - rz, z + rz + 1)]
        return {"taken": [p for p in cells if self.taken[self.at(*p)]][:6], "not soil": [p for p in cells if not soil[self.at(*p)]][:6],
                "built": [p for p in cells if not self.clear(5)[self.at(*p)]][:6]}

    def reserve(self, x0, z0, x1, z1):
        i, k = self.at(x0, z0)
        self.taken[i:i + x1 - x0 + 1, k:k + z1 - z0 + 1] = True

    # --- doors

    def doors(self):
        """Ground floor doors that open to the outside: (x, z, the side one steps out to)."""
        a, d = self.c.a, self.c.down
        lower = [i for i in range(len(name_table())) if name_table()[i].endswith("_door") and "half=lower" in palette()[i]]
        for i, k in np.argwhere(np.isin(a[:, d + 1, :], lower)):
            out = back(palette()[a[i, d + 1, k]].split("facing=")[1].split(",")[0].rstrip("]"))
            x, z = int(i) - self.c.rx, int(k) - self.c.rz
            dx, dz = DIRS[out]
            if self.empty(x + dx, 1, z + dz) and any(self.sky(x + k * dx, 0, z + k * dz) for k in (2, 3)):
                yield x, z, out

    def ways(self, block, width=2):
        """A trodden way from each door to the street. Returns the doors that found none."""
        soft = self.clear(2)
        lost = []
        for x, z, out in list(self.doors()):
            dx, dz = DIRS[out]
            start = self.at(x + dx, z + dz)
            came, front, end = {start: None}, deque([start]), None
            while front:
                at = front.popleft()
                if self.street[at]:
                    end = at
                    break
                for step in DIRS.values():
                    n = (at[0] + step[0], at[1] + step[1])
                    if n not in came and 0 <= n[0] < soft.shape[0] and 0 <= n[1] < soft.shape[1] and soft[n]:
                        came[n] = at
                        front.append(n)
            if end is None:
                lost.append((x, z))
                continue
            while end is not None:
                for ox, oz in ((0, 0), (1, 0), (0, 1), (1, 1))[:width * 2 if width > 1 else 1]:
                    n = (end[0] + ox, end[1] + oz)
                    if soft[n]:
                        if self.floor_name(n) in self.soil:
                            self.c.put(n[0] - self.c.rx, 0, n[1] - self.c.rz, block)
                        self.taken[n] = True
                end = came[end]
        return lost

    def floor_name(self, cell):
        return name_of(self.c.a[cell[0], self.c.down, cell[1]])

    def porches(self, woods, flags=()):
        """A little roof over each door with a lamp under it, and a pot on each side."""
        c = self.c
        for n, (x, z, out) in enumerate(list(self.doors())):
            dx, dz = DIRS[out]
            sx, sz = abs(dz), abs(dx)
            wood = woods[int(noise(x, 1, z, 31) * len(woods))]
            roof = [(x + s * sx + dx, z + s * sz + dz) for s in (-1, 0, 1)]
            if not all(self.empty(p, 3, q) for p, q in roof) or not all(self.full(p - dx, 3, q - dz) for p, q in roof):
                continue
            for p, q in roof:
                c.set(p, 3, q, stair(wood, back(out)))
            side = 1 if noise(x, 2, z, 32) < .5 else -1
            p, q = x + side * sx + dx, z + side * sz + dz
            if self.empty(p, 2, q):
                c.set(p, 2, q, HANG)
            for s in (-1, 1):
                p, q = x + s * sx + dx, z + s * sz + dz
                i, k = self.at(p, q)
                if self.empty(p, 1, q) and not self.keep[i, k]:
                    c.set(p, 1, q, POTS[(n * 3 + s) % len(POTS)])
            if flags and n % 3 == 0 and self.empty(x + dx, 5, z + dz) and self.full(x, 5, z):
                c.banner(x + dx, 5, z + dz, out, flags[n // 3 % len(flags)])

    # --- walls

    def windows(self):
        """Panes with the open air in front: (x, lowest y, highest y, z, side)."""
        c = self.c
        panes = [i for i, n in enumerate(name_table()) if n == "glass_pane"]
        spots = {(int(i) - c.rx, int(j) - c.down, int(k) - c.rz) for i, j, k in np.argwhere(np.isin(c.a, panes))}
        for x, y, z in sorted(spots):
            if (x, y - 1, z) in spots or y < 1:
                continue
            top = y
            while (x, top + 1, z) in spots:
                top += 1
            for side, (dx, dz) in DIRS.items():
                if all(self.empty(x + dx, h, z + dz) for h in range(y, top + 1)) and self.empty(x + 2 * dx, y, z + 2 * dz) and self.sky(x + 3 * dx, y, z + 3 * dz) \
                        and (x + dz, y, z + dx) not in spots and (x - dz, y, z - dx) not in spots:
                    yield x, y, top, z, side

    def shutters(self, woods, boxes=.6, shut=.8, bare=("stone",)):
        """Shutters beside the windows and flowers under them, the same wood all over a house."""
        c = self.c
        for x, y, top, z, side in list(self.windows()):
            dx, dz = DIRS[side]
            sx, sz = abs(dz), abs(dx)
            if any(b in name_of(c.a[x + sx + c.rx, y + c.down, z + sz + c.rz]) for b in bare):  # towers have bare windows
                continue
            house = noise(x // 14, 3, z // 14, 33)
            wood = woods[int(house * 997) % len(woods)]
            if house * 31 % 1 < shut:
                for s in (-1, 1):
                    p, q = x + s * sx, z + s * sz
                    for h in range(y, top + 1):
                        if self.empty(p + dx, h, q + dz) and self.full(p, h, q):
                            c.set(p + dx, h, q + dz, flap(wood, side))
            p, q = x + dx, z + dz
            i, k = self.at(p, q)
            if noise(x, y, z, 34) < boxes and self.empty(p, y - 1, q) and self.full(x, y - 1, z) and not self.keep[i, k]:
                if y > 2 or not self.taken[i, k]:
                    c.set(p, y - 1, q, shelf(wood))
                    c.set(p, y, q, POTS[int(noise(x, y, z, 35) * len(POTS))])
                    self.taken[i, k] = True

    def skirts(self, wood="oak", chance=.7, hard=()):
        """Things that lean against the houses: firewood, barrels, bushes, a bench. One can still walk past."""
        c, d = self.c, self.c.down
        KINDS.refresh()
        solid = KINDS.full[c.a[:, d + 1, :]] & KINDS.full[c.a[:, d + 2, :]] & KINDS.full[c.a[:, d + 4, :]]
        open_ = self.clear(2)
        dirt = self.floor(self.soil)
        good = self.inside & open_ & ~self.taken & ~self.street & (dirt | self.floor(hard))
        above = self.open_sky()
        for side, (dx, dz) in DIRS.items():
            behind = np.roll(solid, (dx, dz), (0, 1))  # the wall is one step back
            front = np.roll(open_ & above, (-dx, -dz), (0, 1))
            line = good & behind & front
            for x, z in np.argwhere(line):
                x, z = int(x), int(z)
                ax, az = abs(dz), abs(dx)
                if not line[x, z] or noise(x, 5, z, 36) > chance:
                    continue
                run = 1
                while run < 4 and x + run * ax < line.shape[0] and z + run * az < line.shape[1] and line[x + run * ax, z + run * az]:
                    run += 1
                cells = [(x + k * ax - c.rx, z + k * az - c.rz) for k in range(run)]
                used = self._lean(cells, side, wood, bool(dirt[x, z]), noise(x, 6, z, 37))
                for k in range(min(used + 1, run)):  # and a gap after it
                    line[x + k * ax, z + k * az] = False
                    good[x + k * ax, z + k * az] = False
                    if k < used:
                        self.taken[x + k * ax, z + k * az] = True

    def _lean(self, cells, side, wood, soil, r):
        """Puts one thing along the first of the cells, and says how many it took."""
        c, n = self.c, len(cells)
        x, z = cells[0]
        along = "x" if side in ("north", "south") else "z"
        over = lambda k, y=2: self.empty(cells[k][0], y, cells[k][1])
        if n >= 3 and r < .2:  # firewood, the cut ends to the front
            for k in range(3):
                c.set(cells[k][0], 1, cells[k][1], log(f"{wood}_log", "z" if along == "x" else "x"))
                if k < 2 and over(k):
                    c.set(cells[k][0], 2, cells[k][1], log(f"{wood}_log", "z" if along == "x" else "x"))
            return 3
        if n >= 3 and r < .36:
            for k in range(3):
                c.set(cells[k][0], 1, cells[k][1], stair(wood, back(side)))
            return 3
        if n >= 2 and r < .5:
            c.set(x, 1, z, "barrel[facing=up,open=false]")
            open_top = r >= .46  # nothing can stand on a composter
            c.set(cells[1][0], 1, cells[1][1], "composter[level=4]" if open_top else f"barrel[facing={side},open=false]")
            if over(1) and not open_top:
                c.set(cells[1][0], 2, cells[1][1], LAMP if r < .43 else "potted_fern")
            return 2
        if r < .56:
            c.set(x, 1, z, "water_cauldron[level=3]")
            return 1
        if not soil:
            c.set(x, 1, z, POTS[int(r * 991) % len(POTS)] if r < .8 else f"decorated_pot[cracked=false,facing={side},waterlogged=false]")
            return 1
        if n >= 2 and r < .78 and over(0) and over(1):
            for k in range(2):
                tall(c, *cells[k], TALL[int(r * 997 + k) % len(TALL)])
            return 2
        if n >= 2 and r < .9:  # something that climbs up the wall
            leaf = leaves("flowering_azalea_leaves" if r < .84 else "oak")
            for k, h in ((0, 3), (1, 2)):
                for y in range(1, h + 1):
                    if self.empty(cells[k][0], y, cells[k][1]):
                        c.set(cells[k][0], y, cells[k][1], leaf)
            return 2
        c.set(x, 1, z, "flowering_azalea" if r < .95 else "azalea")
        return 1

    # --- ground

    def pave(self, block, wall=2, street=2):
        """Hard ground close to walls and streets, so that only the yards stay green."""
        d = self.c.down
        KINDS.refresh()
        walls = KINDS.full[self.c.a[:, d + 1, :]] & KINDS.full[self.c.a[:, d + 2, :]]
        near = (self.away(walls) <= wall) | (self.away(self.street) <= street)
        at = near & self.inside & self.floor(self.soil) & self.clear(1)
        i, k = np.nonzero(at)
        self.c.put(i - self.c.rx, 0, k - self.c.rz, block)

    def fill(self, makers, count, seed=0, margin=1, ground=None, within=None):
        """Puts up to `count` pieces on what is free, each with its front to the street and room to walk around it.

        makers: functions without arguments, taken in turn. Returns how many found a place.
        """
        done = 0
        far = self.away(self.street)
        base = self.floor(self.soil) if ground is None else ground
        for n in range(count):
            piece = makers[n % len(makers)]()
            free = base & self.inside & self.clear(4) & ~self.taken
            if within is not None:
                free &= within
            table = np.pad(free.astype(int), ((1, 0), (1, 0))).cumsum(0).cumsum(1)
            spots = []
            for w, d, turns in ((piece.rx, piece.rz, (0, 2)), (piece.rz, piece.rx, (1, 3))):
                w, d = w + margin, d + margin
                a, b = 2 * w + 1, 2 * d + 1
                if a >= table.shape[0] or b >= table.shape[1]:
                    continue
                full = table[a:, b:] - table[:-a, b:] - table[a:, :-b] + table[:-a, :-b] == a * b
                for i, k in np.argwhere(full):
                    spots.append((far[i + w, k + d] + 14 * noise(i, n, k, seed), int(i + w), int(k + d), turns))
            for _, i, k, turns in sorted(spots)[:60]:
                # The side that is closest to the street is the front.
                rx, rz = ((piece.rx, piece.rz) if turns[0] == 0 else (piece.rz, piece.rx))
                ends = {0: (0, rz + 1), 2: (0, -rz - 1), 1: (-rx - 1, 0), 3: (rx + 1, 0)}
                t = min(turns, key=lambda t: far[min(max(i + ends[t][0], 0), far.shape[0] - 1), min(max(k + ends[t][1], 0), far.shape[1] - 1)])
                if self.put(piece, i - self.c.rx, k - self.c.rz, t, must=False, ground=base):
                    done += 1
                    break
        return done

    def edging(self, chance=.3, seed=0, tall_chance=.25):
        """Flowers and bushes where grass meets hard ground."""
        rim = self.inside & self.free(2) & (self.away(~self.floor(self.soil)) <= 1)
        for i, k in np.argwhere(rim):
            r = noise(i, 8, k, 38 + seed)
            if r > chance:
                continue
            x, z = int(i) - self.c.rx, int(k) - self.c.rz
            r /= chance
            if r < tall_chance:
                tall(self.c, x, z, TALL[int(r * 991) % len(TALL)])
            elif r < tall_chance + .15:
                self.c.set(x, 1, z, "bush")
            else:
                self.c.set(x, 1, z, BLOOMS[int(r * 991) % len(BLOOMS)])


def palette():
    from kit import PALETTE
    return PALETTE


def name_table():
    return [n.split("[")[0] for n in palette()]
