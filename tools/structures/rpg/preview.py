"""A quick isometric picture of a Canvas, colored with the average color of each block's texture (from a client jar)."""
from __future__ import annotations

import colorsys
from functools import lru_cache
from pathlib import Path

import numpy as np
from PIL import Image

import kit

TEXTURES: Path | None = None
TINT = {"grass_block": (0x7C, 0xBD, 0x6B), "short_grass": (0x7C, 0xBD, 0x6B), "fern": (0x7C, 0xBD, 0x6B), "vine": (0x5C, 0x9A, 0x3B),
        "water": (0x3F, 0x76, 0xE4), "lava": (0xE8, 0x6A, 0x10), "lily_pad": (0x20, 0x80, 0x30)}


ALIAS = {"snow_block": "snow", "smooth_quartz": "quartz_block_bottom", "quartz_block": "quartz_block_side", "smooth_sandstone": "sandstone_top",
         "smooth_red_sandstone": "red_sandstone_top", "moss_carpet": "moss_block", "magma_block": "magma", "iron_chain": "chain", "campfire": "campfire_fire",
         "soul_campfire": "soul_campfire_fire", "cut_sandstone": "cut_sandstone", "skeleton_skull": "bone_block_side", "wither_skeleton_skull": "coal_block"}


@lru_cache(None)
def color(name: str):
    if name.endswith(("_slab", "_stairs", "_wall")):
        base = name.rsplit("_", 1)[0]
        if base in ("smooth_quartz", "quartz", "smooth_sandstone", "smooth_red_sandstone"):
            name = base if base != "quartz" else "quartz_block"
    if name.endswith(("_wood", "_hyphae")):
        name = name.replace("_wood", "_log").replace("_hyphae", "_stem")
        t = TEXTURES / f"{name}.png" if TEXTURES else None
        if t and t.is_file():
            return tuple(np.asarray(Image.open(t).convert("RGB"), dtype=float).reshape(-1, 3).mean(0))
    name = ALIAS.get(name, name)
    if name in TINT:
        return TINT[name]
    tries = [name + "_top", name, name + "_side", name + "_front", name + "_block"]
    for cut in ("_stairs", "_slab", "_wall", "_fence_gate", "_fence", "_wall_banner", "_carpet", "_bed", "_door", "_pane", "_trapdoor", "_wood", "_hyphae"):
        if name.endswith(cut):
            b = name[: -len(cut)].replace("waxed_", "")
            tries += [b + "_planks", b + "s", b, b + "_top", b + "_wool", b + "_block_side", b + "_log", b + "_stem", b + "_block_top"]
    tries += [name.replace("waxed_", ""), name.replace("waxed_", "") + "_top"]
    for t in tries:
        p = TEXTURES / f"{t}.png" if TEXTURES else None
        if p and p.is_file():
            im = np.asarray(Image.open(p).convert("RGBA"), dtype=float).reshape(-1, 4)
            im = im[im[:, 3] > 40]
            if len(im):
                c = im[:, :3].mean(0)
                if name.endswith("_leaves") and name.split("_")[0] in ("oak", "dark", "jungle", "acacia", "mangrove", "spruce", "birch"):
                    c = c * np.array([0.42, 0.78, 0.30])
                return tuple(c)
    h = (hash(name) % 360) / 360
    return tuple(255 * v for v in colorsys.hsv_to_rgb(h, 0.4, 0.7))


def render(c: kit.Canvas, turns=0, s=4, below=False) -> Image.Image:
    a = c.a
    air = [kit.idx("air")]
    solid = (a != kit.EMPTY) & ~np.isin(a, air)
    if not below:
        solid[:, : c.down, :] = False
    if turns:
        a, solid = np.rot90(a, turns, (0, 2)), np.rot90(solid, turns, (0, 2))
    i, j, k = np.nonzero(solid)
    if not len(i):
        return Image.new("RGB", (8, 8))
    hidden = np.ones(len(i), bool)
    for d in ((1, 0, 0), (0, 1, 0), (0, 0, 1)):
        n = [np.minimum(v + o, m - 1) for v, o, m in zip((i, j, k), d, a.shape)]
        edge = (i + d[0] >= a.shape[0]) | (j + d[1] >= a.shape[1]) | (k + d[2] >= a.shape[2])
        hidden &= solid[n[0], n[1], n[2]] & ~edge
    i, j, k = i[~hidden], j[~hidden], k[~hidden]
    names = [n.split("[")[0] for n in kit.PALETTE]
    half = np.array(["_slab[type=bottom" in n or "carpet" in n for n in kit.PALETTE])
    cols = np.array([color(n) if n != "air" else (0, 0, 0) for n in names])
    v = a[i, j, k]
    base = cols[v] * (0.93 + 0.14 * kit.noise(i, j, k, 3))[:, None]
    px = (i - k) * s
    py = ((i + k) * s) // 2 - j * s
    px, py = px - px.min(), py - py.min()
    W, H = px.max() + 2 * s + 2, py.max() + 2 * s + 2
    img = np.full((H, W, 3), (214, 226, 238), dtype=float)
    order = np.argsort(i + j + k, kind="stable")
    depth = (i + j + k)[order]
    cuts = np.flatnonzero(np.diff(depth)) + 1
    stamps = []
    for ox in range(2 * s):
        off = abs(ox - s + 0.5)
        top0, top1 = int(off / 2), int(s - off / 2)
        for oy in range(2 * s):
            if top0 <= oy < top1:
                stamps.append((ox, oy, 1.08))
            elif top1 <= oy < top1 + s:
                stamps.append((ox, oy, 0.80 if ox < s else 0.62))
    fog = np.clip(0.82 + 0.18 * (j - j.min()) / max(1, j.max() - j.min()), 0, 1)
    for part in np.split(order, cuts):
        p = part[~half[v[part]]]
        q = part[half[v[part]]]
        for ox, oy, l in stamps:
            img[py[p] + oy, px[p] + ox] = base[p] * l * fog[p, None]
            if len(q):
                img[np.minimum(py[q] + oy // 2 + s // 2, H - 1), px[q] + ox] = base[q] * l * fog[q, None]
    return Image.fromarray(np.clip(img, 0, 255).astype(np.uint8))
