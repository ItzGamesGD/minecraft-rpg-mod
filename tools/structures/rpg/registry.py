"""What each structure is and where it may stand. build.py reads this."""
from __future__ import annotations

from dataclasses import dataclass
from typing import Callable

SITES: dict[str, "Site"] = {}
SHELVED: dict[str, "Site"] = {}  # finished, but not put into the mod for now
ROOMS: dict[str, "Site"] = {}  # of dungeons; the game puts them up itself


@dataclass
class Site:
    id: str
    name: str
    build: Callable
    regions: tuple[str, ...]
    weight: int = 0
    slope: int = 7
    foundation: str = "stone"
    place: str | None = None
    mobs: tuple[tuple[str, int, int, int], ...] = ()  # id, weight, fewest, most: what appears here instead of the region's monsters
    offset: tuple[int, int] = (0, 0)  # from the middle of its place, when one structure is too wide for it


def wild(id, name, *regions, weight=2, slope=9, foundation="stone", mobs=()):
    """A structure scattered over the named regions."""
    def add(f):
        # Little of the winter region is level, so its structures put up with more.
        SITES[id] = Site(id, name, f, regions, weight, max(slope, 13) if regions[0] == "winter" else slope, foundation, mobs=mobs)
        return f
    return add


def room(id, name):
    """A room of a dungeon (decision 0055): one template, its second layer the floor, with the air inside."""
    def add(f):
        ROOMS[id] = Site(id, name, f, ())
        return f
    return add


def place(id, name, slot, foundation="stone", shelved=False, offset=(0, 0), region=None):
    """The one structure built on a place slot of the region layout. A shelved one leaves its slot empty.
    region: where the slot lies, if its name does not begin with it."""
    def add(f):
        (SHELVED if shelved else SITES)[id] = Site(id, name, f, (region or slot.split("_")[0],), 0, 99, foundation, slot, offset=offset)
        return f
    return add
