#!/usr/bin/env python3
"""Writes the RPG world's structures into the mod (decision 0015): .nbt templates, structure files and structure sets.

    python3 build.py                       write everything
    python3 build.py --check               fail if the files in the mod are not what the builders make now
    python3 build.py --preview DIR [--textures DIR] [id ...]   only draw pictures

Needs numpy, and Pillow for pictures. The builders are deterministic, so building twice gives the same bytes.
"""
from __future__ import annotations

import argparse
import gzip
import io
import json
import shutil
import struct
import sys
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

import numpy as np

import kit
from furnish import furnish
from registry import ROOMS, SHELVED, SITES
import grounds  # noqa: F401  (registers the hunting grounds and dungeon rooms)
import places  # noqa: F401  (registers the reserved places)
import capital  # noqa: F401  (registers the inner city of the capital)
import kingdom  # noqa: F401  (registers the outer city of the capital)
import magetower  # noqa: F401  (registers the mage tower and the resting place on the way there)
import mine  # noqa: F401  (registers the sapphire mine)
import ruin  # noqa: F401  (registers the rooms under the old temple)
import wild  # noqa: F401  (registers the scattered structures)

DATA = Path(__file__).resolve().parents[3] / "src/main/resources/data/rpgmod"
DATA_VERSION = 5023  # Minecraft 26.3
TILE = 48
SPACING, SEPARATION, SALT = 12, 7, 26122301


# --- NBT, only what a template needs

def _s(v: str) -> bytes:
    b = v.encode()
    return struct.pack(">H", len(b)) + b


def _tag(v) -> tuple[int, bytes]:
    if isinstance(v, int):
        return 3, struct.pack(">i", v)
    if isinstance(v, str):
        return 8, _s(v)
    if isinstance(v, dict):
        out = b"".join(bytes([t]) + _s(k) + b for k, (t, b) in ((k, _tag(x)) for k, x in v.items()))
        return 10, out + b"\0"
    if isinstance(v, list):
        items = [_tag(x) for x in v]
        return 9, bytes([items[0][0] if items else 0]) + struct.pack(">i", len(items)) + b"".join(b for _, b in items)
    raise TypeError(type(v))


def _state(block: str) -> dict:
    name, _, props = block.partition("[")
    out = {"id": "minecraft:" + name}
    if props:
        out["properties"] = dict(p.split("=") for p in props[:-1].split(","))
    return out


def template(cells, size) -> bytes:
    """cells: list of (x, y, z, block, nbt or None)."""
    palette: dict[str, int] = {}
    raw = io.BytesIO()
    for x, y, z, block, nbt in cells:
        i = palette.setdefault(block, len(palette))
        raw.write(b"\x09" + _s("pos") + b"\x03" + struct.pack(">iiii", 3, x, y, z))
        raw.write(b"\x03" + _s("state") + struct.pack(">i", i))
        if nbt:
            t, b = _tag(nbt)
            raw.write(bytes([t]) + _s("nbt") + b)
        raw.write(b"\0")
    body = b"\x0a" + _s("")
    body += b"\x09" + _s("size") + _tag(list(size))[1]
    body += b"\x09" + _s("palette") + _tag([_state(b) for b in palette])[1]
    body += b"\x09" + _s("blocks") + b"\x0a" + struct.pack(">i", len(cells)) + raw.getvalue()
    body += b"\x09" + _s("entities") + _tag([])[1]
    body += b"\x03" + _s("DataVersion") + struct.pack(">i", DATA_VERSION) + b"\0"
    return gzip.compress(body, 9, mtime=0)


# --- sites

def site_files(site) -> dict[str, bytes]:
    c = site.build()
    furnish(site.id, c)
    a = c.a.copy()
    air = kit.idx("air")
    _hold_up(site.id, a)
    # Air only has to clear the ground a structure stands in. The ground at the reserved places is already flat.
    high = c.down + 1 + (3 if site.place else 9)
    a[:, high:, :][a[:, high:, :] == air] = kit.EMPTY
    if site.place:
        _drop_plain_ground(a, c.down)
    i, j, k = np.nonzero(a != kit.EMPTY)
    lo = np.array([i.min(), j.min(), k.min()])
    hi = np.array([i.max(), j.max(), k.max()])
    origin = lo - np.array([c.rx, c.down, c.rz])  # low corner, seen from the middle of the ground layer
    size = hi - lo + 1
    files, parts = {}, []
    base = f"structure/site/{site.id}"
    # Bottom up, and by name within a layer: palette numbers depend on what else this process has built.
    rank = np.empty(len(kit.PALETTE), int)
    rank[sorted(range(len(kit.PALETTE)), key=lambda n: kit.PALETTE[n] or "")] = np.arange(len(kit.PALETTE))
    order = np.lexsort((i, k, rank[a[i, j, k]], j))
    i, j, k = i[order], j[order], k[order]
    tx, tz = (i - lo[0]) // TILE, (k - lo[2]) // TILE
    for ux in range(tx.max() + 1):
        for uz in range(tz.max() + 1):
            m = (tx == ux) & (tz == uz)
            if not m.any():
                continue
            ox, oz = ux * TILE, uz * TILE
            cells = [(int(x - lo[0] - ox), int(y - lo[1]), int(z - lo[2] - oz), kit.PALETTE[a[x, y, z]],
                      c.data.get((int(x - c.rx), int(y - c.down), int(z - c.rz)))) for x, y, z in zip(i[m], j[m], k[m])]
            cells = [(x, y, z, b, n if n and n["id"][10:] in b else None) for x, y, z, b, n in cells]
            part_size = tuple(max(q[d] for q in cells) + 1 for d in range(3))
            files[f"{base}/{ux}_{uz}.nbt"] = template(cells, part_size)
            parts.append({"template": f"rpgmod:site/{site.id}/{ux}_{uz}", "offset": [int(origin[0] + ox), int(origin[1]), int(origin[2] + oz)]})
    # One block under every column that reaches the ground. The game carries these down to solid ground.
    filled = a != kit.EMPTY
    low = np.argmax(filled, axis=1)
    x, z = np.nonzero(filled.any(axis=1) & (low <= c.down) & (np.take_along_axis(a, low[:, None, :], 1)[:, 0, :] != air))
    y = low[x, z] - 1
    y0 = int(y.min())
    under = [(int(p - lo[0]), int(q - y0), int(r - lo[2]), site.foundation, None) for p, q, r in zip(x, y, z)]
    files[f"{base}/foundation.nbt"] = template(under, (int(size[0]), int(y.max() - y0 + 1), int(size[2])))
    data = {
        "type": "rpgmod:site",
        "biomes": "#minecraft:is_overworld",
        "spawn_overrides": {"monster": {"bounding_box": "full", "spawns": [
            {"type": mob, "weight": weight, "count": few if few == most else {"type": "minecraft:uniform", "min_inclusive": few, "max_inclusive": most}}
            for mob, weight, few, most in site.mobs]}} if site.mobs else {},
        "step": "vegetal_decoration",  # after the ores, which would grow into the walls
        "terrain_adaptation": "beard_thin",
        "regions": list(site.regions),
        "min": [int(v) for v in origin],
        "size": [int(v) for v in size],
        "parts": parts,
        "foundation": {"template": f"rpgmod:site/{site.id}/foundation", "offset": [int(origin[0]), y0 - c.down, int(origin[2])], "block": f"minecraft:{site.foundation}"},
    }
    if site.place:
        data["place"] = site.place
        if site.offset != (0, 0):
            data["offset"] = list(site.offset)
    else:
        data["max_slope"] = site.slope
    files[f"worldgen/structure/{site.id}.json"] = _json(data)
    return files


def room_files(site) -> dict[str, bytes]:
    c = site.build()
    furnish(site.id, c)
    i, j, k = np.nonzero(c.a != kit.EMPTY)
    lo = np.array([i.min(), j.min(), k.min()])
    size = np.array([i.max(), j.max(), k.max()]) - lo + 1
    if lo[1] != c.down - 1 or any(size[d] % 2 == 0 or lo[d] + size[d] // 2 != r for d, r in ((0, c.rx), (2, c.rz))):
        raise SystemExit(f"{site.id} must begin a layer below its floor and lie even around its middle")
    order = sorted(range(len(i)), key=lambda n: (j[n], kit.PALETTE[c.a[i[n], j[n], k[n]]], i[n], k[n]))
    cells = [(int(i[n] - lo[0]), int(j[n] - lo[1]), int(k[n] - lo[2]), kit.PALETTE[c.a[i[n], j[n], k[n]]], None) for n in order]
    return {f"structure/room/{site.id}.nbt": template(cells, tuple(int(v) for v in size))}


def _drop_plain_ground(a, ground: int) -> None:
    """The reserved places stand on flat solid ground, so layers of earth two or more blocks down need not be written."""
    earth = [kit.idx(b) for b in ("dirt", "stone", "deepslate", "sandstone", "basalt", "blackstone", "packed_ice")]
    loose = [kit.EMPTY, kit.idx("air"), kit.idx("water"), kit.idx("lava")]
    solid = np.ones((a.shape[0], a.shape[2]), bool)
    for y in range(ground, -1, -1):
        if y <= ground - 2:
            a[:, y, :][solid & np.isin(a[:, y, :], earth)] = kit.EMPTY
        solid &= ~np.isin(a[:, y, :], loose) | (y <= ground - 2)


SIDES = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}
THIN = ("air", "slab", "stairs", "fence", "wall", "pane", "bars", "leaves", "chain", "lantern", "ladder", "door", "carpet",
        "snow", "water", "vine", "torch", "candle", "skull", "banner", "sign", "chest", "bed", "button", "rod", "sprouts")


def _hold_up(site: str, a) -> None:
    """The game drops what hangs on nothing. Lamps get a chain or a branch to hang on, doors firm ground and mushrooms podzol, snow is
    taken off ice, and ladders get a wall behind them or end where the wall does."""
    air, wood, dirt, chain, podzol = (kit.idx(b) for b in ("air", "oak_wood", "coarse_dirt", "iron_chain[axis=y]", "podzol"))
    names = [b.split("[")[0] for b in kit.PALETTE]
    leaf = {i for i, n in enumerate(names) if n.endswith("leaves")}
    soft = {i for i, n in enumerate(names) if n in ("dirt_path", "farmland")}
    earth = {i for i, n in enumerate(names) if n in ("grass_block", "dirt", "coarse_dirt", "moss_block", "rooted_dirt", "mud")}
    ice = {i for i, n in enumerate(names) if n in ("ice", "packed_ice")}
    thin = {i for i, n in enumerate(names) if n.endswith(THIN)} | {kit.EMPTY}
    for i, block in sorted(enumerate(kit.PALETTE), key=lambda e: e[1] or ""):
        if block.endswith("lantern[hanging=true]"):
            for x, y, z in np.argwhere(a == i):
                if a[x, y + 1, z] in leaf:
                    a[x, y + 1, z] = wood
                elif a[x, y + 1, z] in (air, kit.EMPTY):
                    roof = next((r for r in range(y + 2, min(y + 12, a.shape[1])) if a[x, r, z] not in (air, kit.EMPTY)), None)
                    if roof is None:
                        raise SystemExit(f"{site}: a lantern hangs on nothing at array index {(int(x), int(y), int(z))}")
                    a[x, y + 1:roof, z] = chain
                    if a[x, roof, z] in leaf:
                        a[x, roof, z] = wood
        elif names[i].endswith("_door") and "half=lower" in block:
            for x, y, z in np.argwhere(a == i):
                if a[x, y - 1, z] in soft:
                    a[x, y - 1, z] = dirt
        elif names[i] in ("red_mushroom", "brown_mushroom"):  # these only bear daylight on podzol or mycelium
            for x, y, z in np.argwhere(a == i):
                if a[x, y - 1, z] in earth:
                    a[x, y - 1, z] = podzol
        elif names[i].endswith("carpet"):
            for x, y, z in np.argwhere(a == i):
                if a[x, y - 1, z] in (air, kit.EMPTY):
                    a[x, y, z] = a[x, y - 1, z]
        elif names[i] == "snow":
            for x, y, z in np.argwhere(a == i):
                if y and a[x, y - 1, z] in ice:
                    a[x, y, z] = air
        elif names[i] == "ladder":
            dx, dz = SIDES[block.split("facing=")[1].split("]")[0].split(",")[0]]
            for x, y, z in np.argwhere(a == i)[::-1]:  # from the top down, so a gap has its upper neighbour settled
                if a[x - dx, y, z - dz] not in thin:
                    continue
                climbed = y + 1 < a.shape[1] and a[x, y + 1, z] == i
                if climbed:
                    a[x - dx, y, z - dz] = a[x - dx, y + 1, z - dz]
                else:
                    a[x, y, z] = air


def _site_files_of(id: str) -> dict[str, bytes]:
    return site_files(SITES[id])


def _json(data) -> bytes:
    return (json.dumps(data, indent=2, ensure_ascii=False) + "\n").encode()


def set_files() -> dict[str, bytes]:
    fixed = [s for s in SITES.values() if s.place]
    free = [s for s in SITES.values() if not s.place]
    entry = lambda s, w: {"structure": f"rpgmod:{s.id}", "weight": w}
    return {
        "worldgen/structure_set/places.json": _json({"placement": {"type": "rpgmod:every_chunk"}, "structures": [entry(s, 1) for s in fixed]}),
        "worldgen/structure_set/wild.json": _json({
            "placement": {"type": "minecraft:random_spread", "spacing": SPACING, "separation": SEPARATION, "salt": SALT,
                          "exclusion_zone": {"other_set": "minecraft:villages", "chunk_count": 5}},
            "structures": [entry(s, s.weight) for s in free]}),
    }


def loot_files() -> dict[str, bytes]:
    from loot import TABLES
    return {f"loot_table/chests/{name}.json": _json(table) for name, table in TABLES.items()}


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("ids", nargs="*")
    ap.add_argument("--check", action="store_true")
    ap.add_argument("--preview", type=Path)
    ap.add_argument("--textures", type=Path, help="assets/minecraft/textures/block of a client jar; never commit it")
    args = ap.parse_args()
    if args.preview:
        import preview
        preview.TEXTURES = args.textures
        args.preview.mkdir(parents=True, exist_ok=True)
        for s in (*SITES.values(), *ROOMS.values(), *SHELVED.values()):  # those that stand nowhere only when asked for
            if s.id in args.ids or not args.ids and s.id in SITES:
                c = s.build()
                furnish(s.id, c)
                preview.render(c).save(args.preview / f"{s.id}.png")
        return 0
    files: dict[str, bytes] = {}
    with ProcessPoolExecutor() as pool:
        for made in pool.map(_site_files_of, SITES):
            files.update(made)
    for site in ROOMS.values():
        files.update(room_files(site))
    files.update(set_files())
    files.update(loot_files())
    roots = [DATA / "structure/site", DATA / "structure/room", DATA / "worldgen/structure", DATA / "worldgen/structure_set", DATA / "loot_table/chests"]
    if args.check:
        have = {str(p.relative_to(DATA)): p for r in roots if r.exists() for p in r.rglob("*") if p.is_file()}
        bad = sorted(set(have) ^ set(files)) + sorted(n for n in set(have) & set(files) if not same(have[n].read_bytes(), files[n], n))
        print("\n".join(f"differs: {n}" for n in bad) or f"{len(files)} files match the builders")
        return 1 if bad else 0
    for r in roots:
        shutil.rmtree(r, ignore_errors=True)
    for name, data in files.items():
        p = DATA / name
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_bytes(data)
    print(f"{len(SITES)} structures, {len(ROOMS)} rooms, {len(files)} files, {sum(map(len, files.values())) / 1024:.0f} KiB")
    return 0


def same(a: bytes, b: bytes, name: str) -> bool:
    """Compares what is inside, because another zlib may pack the same template differently."""
    return gzip.decompress(a) == gzip.decompress(b) if name.endswith(".nbt") else a == b


if __name__ == "__main__":
    sys.exit(main())
