#!/usr/bin/env python3
"""Prints where to stand to see the rooms of some structures, for RoomViewClientTest (decision 0030).

    python3 views.py imperial_capital:8 oasis_city:4     the biggest rooms of each kind first, at most that many
"""
import math
import sys

import places  # noqa: F401
import wild  # noqa: F401
from furnish import furnish
from kit import EMPTY, idx
from registry import SITES


def views(id: str, most: int) -> str:
    c, report = SITES[id].build(), []
    furnish(id, c, report)
    kinds: dict[str, list] = {}
    for room, use, _ in sorted(report, key=lambda r: -r[0].area):
        kinds.setdefault(use, []).append(room)
    turn = [room for group in zip(*[iter(sum(zip(*[g + [None] * (most - len(g)) for g in kinds.values()]), ()))]) for room in group if room][:most]
    out = []
    for room in turn:
        mx, mz = room.middle()
        # A free corner, as far from the middle as one can stand, looking back over the room.
        free = [p for p in room.cells if c.a[p[0], room.y, p[1]] in (EMPTY, idx("air")) or "carpet" in _name(c, p, room.y)]
        around = lambda p: sum((p[0] + dx, p[1] + dz) in room.cells for dx in (-1, 0, 1) for dz in (-1, 0, 1))
        open_ = [p for p in free if around(p) >= 6] or free  # not inside a window
        x, z = max(open_, key=lambda p: (min(math.hypot(p[0] - mx, p[1] - mz), 11), p))
        yaw = math.degrees(math.atan2(-(mx - x), mz - z))
        high = min(room.height[(x, z)] - 2, 1) if room.area > 40 else 0
        out.append(f"{x - c.rx},{room.y - c.down + high * 0.6:.1f},{z - c.rz},{yaw:.0f},22")
    return f"{id}@" + ";".join(out)


def _name(c, p, y):
    from rooms import name_of
    return name_of(c.a[p[0], y, p[1]])


if __name__ == "__main__":
    shown = (views(a.split(":")[0], int((a.split(":") + ["6"])[1])) for a in sys.argv[1:])
    print("+".join(v for v in shown if not v.endswith("@")))  # some have no rooms
