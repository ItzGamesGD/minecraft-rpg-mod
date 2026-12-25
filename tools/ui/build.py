"""Draws the mod's window sprites. See README.md. Usage: python tools/ui/build.py [--theme walnut] [--preview out.png]

Every sprite is drawn as a height map per material (metal, wood, cloth, gem). Light from the upper left turns height into
a step of that material's color ramp, so edges, rivets and scrolls are lit alike and only palette colors come out.
"""
import argparse
import json
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
SPRITES = ROOT / "src/main/resources/assets/rpgmod/textures/gui/sprites"
GAME_PICTURES = ROOT / "src/main/resources/assets/minecraft/textures/gui"

# Dark to light. The first color of a ramp is also its outline.
THEMES = {
    "walnut": {
        "metal": "2b1709 5c3512 8d5a1d c08a30 e6bb55 fff0ae",
        "wood": "130c09 21140e 2f1d14 3e281b 503524",
        "cloth": "11141c 151924 191e2b 1f2534",
        "gem": "3a0713 7c1024 c42a3c ff7a6e",
        "accent": "2c1a0c 47290f 633a14 82501c a0692a",
    },
    "dwarf": {
        "metal": "14171c 333a44 58626f 84909c b4bec6 eef4f5",
        "wood": "101113 1c1e21 292c30 383c41 4a4f55",
        "cloth": "141210 1a1714 201c18 28231e",
        "gem": "4a1a02 a64306 f08a1c ffdb74",
        "accent": "29180f 4a2413 6e3417 94491c bb6524",
    },
    "elf": {
        "metal": "10211d 2c4d43 54806c 86b195 bcdcb8 f4ffe4",
        "wood": "0a1310 11201a 1a2e25 253f32 335341",
        "cloth": "0e1717 121d1d 162424 1c2d2c",
        "gem": "062a4a 0f5f94 2fb0d8 b0f4ff",
        "accent": "0f2a20 18432f 246042 348058 4fa273",
    },
}
# Red is health (green when poisoned, black when withering), blue is mana and yellow is experience, whatever the windows look like.
for theme in THEMES.values():
    theme |= {"health": "4a0a12 8c1622 c8303a ef6a62", "mana": "0c1c52 1c3f9c 2f6fd6 7db4f6",
              "poison": "1c3308 3f6a12 6a9c24 a6d052", "wither": "0c0a0c 221c22 3c343c 6a5f6a", "experience": "3c2806 8a6410 d2a024 f8dc6c",
              "sapphire": "08184e 1846b4 3c82f0 b4dcff", "crystal": "2a4a5c 6aa6b8 b4e6ea ffffff"}


class Canvas:
    """A sprite in progress: for each pixel the material, its height, and a step added to the shade."""

    def __init__(self, width, height):
        self.y, self.x = np.mgrid[0:height, 0:width] + 0.5
        self.w, self.h = width, height
        self.material = np.full((height, width), "", dtype=object)
        self.height = np.zeros((height, width))
        self.base = np.zeros((height, width))

    def put(self, mask, material, height=0.0, base=0.0):
        self.material[mask] = material
        self.height[mask] = np.broadcast_to(height, mask.shape)[mask]
        self.base[mask] = np.broadcast_to(base, mask.shape)[mask]

    def edge(self):
        """How far each pixel is inside the nearest side: 0 for the outermost ring."""
        return np.minimum.reduce([self.x, self.y, self.w - self.x, self.h - self.y]) - 0.5

    def image(self, theme):
        padded = np.pad(self.height, 1, mode="edge")
        slope = (padded[1:-1, 2:] - padded[1:-1, :-2]) + (padded[2:, 1:-1] - padded[:-2, 1:-1])
        out = np.zeros((self.h, self.w, 4), dtype=np.uint8)
        for name, colors in theme.items():
            ramp = np.array([[int(c[i:i + 2], 16) for i in (0, 2, 4)] for c in colors.split()])
            here = self.material == name
            step = np.clip(np.rint(self.base + slope * 0.9), 0, len(ramp) - 1).astype(int)
            out[here, :3] = ramp[step[here]]
            out[here, 3] = 255
        return Image.fromarray(out)


def noise(width, height, seed, stretch=1):
    """Grain that repeats at the sprite's own size, so tiled parts have no seam."""
    values = np.random.default_rng(seed).random((height, width))
    return sum(np.roll(values, i, axis=1) for i in range(stretch)) / stretch


def disc(c, cx, cy, r):
    return np.hypot(c.x - cx, c.y - cy) / r


def dome(d, height):
    return height * np.sqrt(np.clip(1 - d ** 2, 0, 1))


def cloth(c, mask):
    """Quiet cloth with a woven diamond every 16 pixels."""
    gx, gy = np.floor(c.x) % 16, np.floor(c.y) % 16
    ring = np.abs(gx - 8) + np.abs(gy - 8)
    base = 1.0 + (ring == 7) * 0.9 + (ring <= 1) * 0.9 + (noise(c.w, c.h, 3) > 0.93) * -1
    c.put(mask, "cloth", 0, base)


def wood(c, mask, vertical=None):
    along, across = noise(c.w, c.h, 5, 7), noise(c.h, c.w, 6, 7).T
    grain = along if vertical is None else np.where(vertical, across, along)
    c.put(mask, "wood", 0, 2.0 + np.clip((grain - 0.5) * 9, -1.6, 1.6))


def strand(c, points, width, height):
    """A tapering metal scroll through the points, fat at the start."""
    points = np.array(points, dtype=float)
    t = np.linspace(0, 1, 160)
    n = len(points) - 1
    from math import comb
    curve = sum(comb(n, i) * (t ** i * (1 - t) ** (n - i))[:, None] * points[i] for i in range(n + 1))
    dist = np.hypot(c.x[..., None] - curve[:, 0], c.y[..., None] - curve[:, 1])
    radius = width * (1 - 0.62 * t)
    d = (dist / radius).min(axis=-1)
    return d


def panel():
    """The window: dark rim, gold edge, wooden frame, gold inner edge, cloth. Metal corners with a gem."""
    c = Canvas(96, 96)
    e = c.edge()
    cloth(c, e >= 0)
    # Shade of the frame on the cloth.
    for ring in (13, 14):
        c.base[e == ring] = 0
    side = np.minimum(c.x, c.w - c.x) < np.minimum(c.y, c.h - c.y)
    wood(c, e < 13, side)
    c.base[(e == 3) | (e == 9)] -= 1.2
    c.put(e == 0, "metal", 0, 0)
    c.put(e == 1, "metal", 0, np.where((c.x + c.y) < 96, 4, 2))
    c.put(e == 2, "metal", 0, np.where((c.x + c.y) < 96, 2, 1))
    c.put(e == 10, "metal", 0, 0)
    c.put(e == 11, "metal", 0, np.where((c.x + c.y) < 96, 1.6, 4))
    c.put(e == 12, "metal", 0, 0)
    # Rivets along the frame, every 16 pixels.
    for i in range(40, 72, 16):
        for x, y in ((i, 6.5), (i, 89.5), (6.5, i), (89.5, i)):
            d = disc(c, x, y, 2.3)
            c.put(d <= 1.25, "metal", 0, 0)
            c.put(d <= 0.95, "metal", dome(d, 1.5), 2.8)
    for fx in (False, True):
        for fy in (False, True):
            corner(c, fx, fy)
    return c


def corner(c, flip_x, flip_y):
    """Metalwork over one corner, drawn for the upper left; the light stays put when it is mirrored."""
    keep_x, keep_y = c.x, c.y
    if flip_x:
        c.x = c.w - c.x
    if flip_y:
        c.y = c.h - c.y
    shapes = []
    for mirror in (False, True):
        for points, width in (
                ([(7, 7), (17, 1.5), (24, 3), (29, 8)], 2.9),
                ([(10, 9), (18, 10), (23, 17), (17, 19), (16, 15)], 2.3),
                ([(26, 5), (31, 9), (29, 12), (26, 9.5)], 1.5)):
            shapes.append((strand(c, [(b, a) if mirror else (a, b) for a, b in points], width, 2), 2.2))
    outline = np.zeros_like(c.x, dtype=bool)
    for d, _ in shapes:
        outline |= d <= 1.55
    c.put(outline, "metal", 0, 0)
    height = np.zeros_like(c.x)
    solid = np.zeros_like(c.x, dtype=bool)
    for d, tall in shapes:
        solid |= d <= 1
        height = np.maximum(height, dome(np.minimum(d, 1), tall))
    c.put(solid, "metal", height, 3)
    ring = disc(c, 8.5, 8.5, 7)
    c.put(ring <= 1.12, "metal", 0, 0)
    c.put(ring <= 1, "metal", 2 * np.clip(1 - np.abs(ring - 0.78) * 4, 0, 1), 3)
    c.put(ring <= 0.6, "metal", 0, 0)
    c.x, c.y = keep_x, keep_y
    gem(c, c.w - 8.5 if flip_x else 8.5, c.h - 8.5 if flip_y else 8.5, 3.6)


def gem(c, cx, cy, r):
    d = disc(c, cx, cy, r)
    c.put(d <= 1, "gem", 0, 1 + (c.x + c.y - cx - cy) / r * 0.7)
    c.put(disc(c, cx - r * 0.35, cy - r * 0.35, 1) <= 1, "gem", 0, 3)


def plate():
    """The title sits on this: a metal-edged plate with pointed ends, over the top edge of the window."""
    c = Canvas(96, 24)
    dx = np.minimum(c.x, c.w - c.x)
    dy = np.abs(c.y - c.h / 2)
    e = np.floor(np.minimum(dx * 0.75 + 2.5 - np.maximum(dy - 2, 0) * 0.75, c.h / 2 - 2 - dy))
    c.put(e >= 0, "metal", 0, 0)
    wood(c, e >= 3)
    lit = c.y < c.h / 2
    c.put(e == 1, "metal", 0, np.where(lit, 5, 2))
    c.put(e == 2, "metal", 0, np.where(lit, 3, 1))
    c.put(e == 3, "metal", 0, 0)
    for x in (12, c.w - 12):
        c.put(disc(c, x, 12, 4.4) <= 1, "metal", 0, 0)
        d = disc(c, x, 12, 3.6)
        c.put(d <= 1, "metal", dome(d, 1.8), 3)
        gem(c, x, 12, 1.9)
    return c


def button(fill, base, rim):
    c = Canvas(32, 24)
    cut = np.minimum(c.x, c.w - c.x) + np.minimum(c.y, c.h - c.y)
    e = np.minimum(c.edge(), np.floor(cut) - 3)
    grain = np.clip((noise(c.w, c.h, 9, 5) - 0.5) * 4, -0.6, 0.6)
    c.put(e >= 0, "metal", 0, 0)
    c.put(e == 1, "metal", 0, np.where(c.x + c.y < 28, rim + 1.4, rim))
    c.put(e == 2, fill, 0, 0)
    c.put(e >= 3, fill, 0, base + grain + (12 - c.y) * 0.09)
    c.put((e == 3) & (c.y < 5), fill, 0, base + 1.6)
    c.put((e == 3) & (c.y > c.h - 5), fill, 0, base - 1)
    return c


def inset():
    """A sunken field for text and items."""
    c = Canvas(48, 48)
    e = c.edge()
    c.put(e >= 0, "cloth", 0, 0)
    dark = c.x + c.y < 48
    c.put(e == 0, "metal", 0, np.where(dark, 0, 2))
    c.put(e == 1, "metal", 0, np.where(dark, 1, 1))
    c.put(e >= 2, "wood", 0, np.where(e < 4, 0, 0.55 + (noise(48, 48, 12, 3) > 0.72)))
    return c


def slot():
    c = Canvas(24, 24)
    e = c.edge()
    lit = c.x + c.y < 24
    c.put(e == 0, "metal", 0, 0)
    c.put(e == 1, "metal", 0, np.where(lit, 4, 2))
    c.put(e == 2, "metal", 0, 0)
    c.put(e >= 3, "wood", 0, np.where((c.x < 5) | (c.y < 5), 0, 1))
    for x in (1.5, 22.5):
        for y in (1.5, 22.5):
            c.put((np.abs(c.x - x) < 1.6) & (np.abs(c.y - y) < 1.6), "metal", 0, 1.5)
            c.put((np.abs(c.x - x) < 0.6) & (np.abs(c.y - y) < 0.6), "metal", 0, 5)
    return c


def pip(full):
    c = Canvas(11, 11)
    d = np.abs(c.x - 5.5) + np.abs(c.y - 5.5)
    c.put(d <= 5, "metal", 0, 0)
    c.put(d <= 4, "metal", 0, np.where(c.x + c.y < 11, 4, 2))
    c.put(d <= 3, "metal", 0, 0)
    if full:
        c.put(d <= 3, "gem", 0, np.where(c.y < 5.5, np.where(c.x < 5.5, 3, 2), np.where(c.x < 5.5, 2, 1)))
    return c


def arrow():
    c = Canvas(22, 15)
    dy = np.abs(c.y - 7.5)
    shape = ((c.x < 13) & (dy < 2.6)) | ((c.x >= 12) & (dy < (21 - c.x) * 0.85))
    grown = ((c.x < 14) & (dy < 3.6)) | ((c.x >= 11) & (dy < (22.6 - c.x) * 0.85))
    c.put(grown, "metal", 0, 0)
    c.put(shape & (c.x > 1), "metal", 0, np.where(c.y < 7, 5, np.where(c.y < 9, 3.4, 2)))
    return c


def bar():
    """The empty bar at the bottom of the screen: ten high, eight of them to fill."""
    c = Canvas(16, 10)
    e = c.edge()
    c.put(e == 0, "metal", 0, 0)
    c.put(e >= 1, "cloth", 0, np.where(c.y < 3, 0, 1))
    corner = (np.minimum(c.x, c.w - c.x) < 1) & (np.minimum(c.y, c.h - c.y) < 1)
    c.material[corner] = ""
    return c


def fill(material):
    c = Canvas(8, 8)
    c.put(c.edge() >= 0, material, 0, np.array([2, 3, 2, 2, 2, 1.5, 1, 0])[np.floor(c.y).astype(int)])
    return c


def coin_small():
    c = Canvas(9, 9)
    d = disc(c, 4.5, 4.5, 4.4)
    c.put(d <= 1.05, "metal", 0, 0)
    c.put(d <= 0.8, "metal", 0, np.where(c.x + c.y < 9, 4, 3))
    c.put((np.abs(c.x - 4.5) < 0.6) & (np.abs(c.y - 4.5) < 1.7), "metal", 0, 1)
    return c


def sapphire_small():
    """A cut stone: a flat top, and facets that come together below."""
    c = Canvas(9, 9)
    x, y = (c.x - 4.5) / 9 * 16, (c.y - 4.5) / 9 * 16
    grow = 1.4
    stone = lambda s: (np.abs(x) <= 6.6 * s) & (y >= -5.4 * s) & (np.abs(x) <= 9.4 * s + y) & (np.abs(x) + y * 0.95 <= 6.2 * s)
    c.put(stone(grow), "sapphire", 0, 0)
    c.put(stone(grow * 0.78), "sapphire", 0, np.where(y < -1.4, np.where(x < 0, 3, 2.4), np.where(x < -2, 2, np.where(x < 2, 2.5, 1))))
    return c


def crystal_small():
    """Two splinters of ice, one behind the other."""
    c = Canvas(9, 9)
    x, y = (c.x - 4.5) / 9 * 16, (c.y - 4.5) / 9 * 16
    grow = 1.3
    for cx, top, low, wide in ((3, -2.5, 6, 2.6), (-1.6, -6.8, 6.8, 3.4)):
        d = np.abs(x - cx)
        splinter = lambda s: (d <= wide * s) & (d * 1.1 <= y - top + s) & (d * 0.8 <= low - y + s)
        c.put(splinter(grow), "crystal", 0, 0)
        c.put(splinter(grow * 0.62), "crystal", 0, np.where(x < cx - 0.4, 3, np.where(x < cx + 1, 2, 1.2)))
    return c


def hud_plate():
    """What stays on the screen during play: dark wood with a thin gold edge and cut corners."""
    c = Canvas(48, 32)
    cut = np.minimum(c.x, c.w - c.x) + np.minimum(c.y, c.h - c.y)
    e = np.minimum(c.edge(), np.floor(cut) - 3)
    lit = c.x + c.y < 40
    c.put(e >= 0, "metal", 0, 0)
    c.put(e == 1, "metal", 0, np.where(lit, 3.4, 1.8))
    c.put(e == 2, "metal", 0, 0)
    c.put(e >= 3, "wood", 0, 0.7 + (noise(c.w, c.h, 14, 5) > 0.6) * 0.7)
    for x in (5.5, c.w - 5.5):
        for y in (5.5, c.h - 5.5):
            d = np.abs(c.x - x) + np.abs(c.y - y)
            c.put(d <= 1.5, "metal", 0, np.where(d < 0.6, 5, 3))
    return c


def banner():
    """News in the middle of the screen: a long plate that tapers to a gem at either end."""
    c = Canvas(120, 40)
    dx = np.minimum(c.x, c.w - c.x)
    dy = np.abs(c.y - c.h / 2)
    # Straight above and below, and a point at each side.
    e = np.floor(np.minimum(c.h / 2 - 3 - dy, (dx - 9) * 0.9 - np.maximum(dy - 5, 0) * 0.75 + 3))
    lit = c.y < c.h / 2
    c.put(e >= 0, "metal", 0, 0)
    c.put(e >= 5, "cloth", 0, 0.6 + (noise(c.w, c.h, 21) > 0.9) * 0.6)
    for ring, shade in ((1, (5, 2)), (2, (3, 1)), (4, (1.4, 2.6))):
        c.put(e == ring, "metal", 0, np.where(lit, *shade))
    c.put(e == 3, "wood", 0, 1.4)
    for x in (11, c.w - 11):
        out = -1 if x < 60 else 1
        for up in (-1, 1):
            d = strand(c, [(x, 20), (x + out * 1, 20 + up * 10), (x - out * 8, 20 + up * 17), (x - out * 17, 20 + up * 16.5)], 2.6, 2)
            c.put(d <= 1.5, "metal", 0, 0)
            c.put(d <= 1, "metal", dome(np.minimum(d, 1), 1.8), 3)
        c.put(disc(c, x, 20, 7.2) <= 1, "metal", 0, 0)
        d = disc(c, x, 20, 6.3)
        c.put(d <= 1, "metal", 2 * np.clip(1 - np.abs(d - 0.78) * 4, 0, 1), 3)
        c.put(d <= 0.62, "metal", 0, 0)
        gem(c, x, 20, 3.4)
    return c


def ring(lit):
    """Around a skill: 30 wide, with room for a picture of 16 in the middle. The brighter one is ready."""
    c = Canvas(30, 30)
    d = np.hypot(c.x - 15, c.y - 15)
    c.put(d <= 15, "metal", 0, 0)
    c.put(d <= 14.1, "metal", 1.8 * np.clip(1 - np.abs(d - 13.1) / 1.4, 0, 1), 3.2 if lit else 1.2)
    c.put(d <= 12.2, "metal", 0, 0)
    c.put(d <= 11.6, "wood", 0, 0.6 + (c.y > 15) * 0.5)
    if lit:
        for x, y in ((15, 1.8), (15, 28.2), (1.8, 15), (28.2, 15)):
            away = np.abs(c.x - x) + np.abs(c.y - y)
            c.put(away <= 2.4, "metal", 0, 0)
            c.put(away <= 1.5, "metal", 0, 5)
    return c


def key():
    """A small cap with the name of a key on it."""
    c = Canvas(16, 11)
    e = c.edge()
    c.put(e >= 0, "metal", 0, 0)
    c.put(e >= 1, "wood", 0, np.where(c.y < 3, 4, np.where(c.y > 8, 1, 2.2)))
    c.material[(np.minimum(c.x, c.w - c.x) < 1) & (np.minimum(c.y, c.h - c.y) < 1)] = ""
    return c


def dot():
    """There is something to spend."""
    c = Canvas(9, 9)
    d = disc(c, 4.5, 4.5, 4.4)
    c.put(d <= 1.05, "metal", 0, 0)
    c.put(d <= 0.8, "poison", 0, np.where(c.x + c.y < 9, 3, 2))
    c.put((np.abs(c.x - 4.5) < 0.6) & (np.abs(c.y - 4.5) < 2.1) | (np.abs(c.y - 4.5) < 0.6) & (np.abs(c.x - 4.5) < 2.1), "poison", 0, 0)
    return c


# ---- the game's own pictures, under its names and in its sizes

def hotbar():
    """Nine slots, 20 apart, in one frame."""
    c = Canvas(182, 22)
    e = c.edge()
    lit = c.y < 11
    c.put(e >= 0, "metal", 0, 0)
    c.put(e == 1, "metal", 0, np.where(lit, 3.6, 1.8))
    c.put(e >= 2, "metal", 0, 0)
    at = (c.x - 1) % 20
    field = (e >= 3) & (at > 1.9) & (at < 18.1)
    c.put(field, "wood", 0, np.where((c.y < 4) | (at < 3), 0, 0.9 + (noise(c.w, c.h, 31, 3) > 0.7) * 0.5))
    wall = (e >= 2) & ((at < 1) | (at > 19))
    c.put(wall, "metal", 0, np.where(at < 1, 2.6, 1.2))
    for i in range(10):
        x = 1 + i * 20
        for y in (1.5, 20.5):
            d = np.abs(c.x - np.clip(x, 1.5, 180.5)) + np.abs(c.y - y)
            c.put(d <= 1.3, "metal", 0, 5)
    return c


def hotbar_selection():
    c = Canvas(24, 23)
    e = c.edge()
    lit = c.x + c.y < 24
    c.put(e == 0, "metal", 0, 0)
    c.put(e == 1, "metal", 0, np.where(lit, 5, 3))
    c.put(e == 2, "metal", 0, np.where(lit, 4, 5))
    c.put(e == 3, "metal", 0, 0)
    for x in (2, 22):
        for y in (2, 21):
            gem(c, x, y, 1.9)
    return c


def hotbar_offhand(left):
    """The slot of the other hand, 22 wide, on this side of a sprite of 29."""
    c = Canvas(29, 24)
    x = c.x if left else c.x - 7
    e = np.floor(np.minimum.reduce([x, c.y - 1, 22 - x, 23 - c.y]))
    c.put(e >= 0, "metal", 0, 0)
    c.put(e == 1, "metal", 0, np.where(c.y < 12, 3.6, 1.8))
    c.put(e >= 3, "wood", 0, np.where((e == 3) & (c.y < 6), 0, 0.9))
    return c


def field(c, x, y, w, h):
    """A sunken field with a thin metal edge, on a larger sheet."""
    e = np.floor(np.minimum.reduce([c.x - x, c.y - y, x + w - c.x, y + h - c.y]))
    dark = (c.x - x < 2) | (c.y - y < 2)
    c.put(e == 0, "metal", 0, np.where((c.x - x) * h + (c.y - y) * w < w * h, 1, 2.4))
    c.put(e >= 1, "wood", 0, np.where(dark, 0, 0.9 + (noise(c.w, c.h, 41, 3) > 0.7) * 0.5))


def window(w, h):
    """A sheet of 256 with an empty window in its corner, as the game keeps them."""
    c = Canvas(256, 256)
    e = np.floor(np.minimum.reduce([c.x, c.y, w - c.x, h - c.y]))
    lit = c.x * h + c.y * w < w * h
    cloth(c, e >= 0)
    wood(c, (e >= 0) & (e < 5), np.minimum(c.x, w - c.x) < np.minimum(c.y, h - c.y))
    c.put(e == 0, "metal", 0, 0)
    c.put(e == 1, "metal", 0, np.where(lit, 4, 2))
    c.put(e == 5, "metal", 0, np.where(lit, 1.6, 3.6))
    c.base[e == 6] = 0
    for x in (4, w - 4):
        for y in (4, h - 4):
            c.put(disc(c, x, y, 4.4) <= 1, "metal", 0, 0)
            d = disc(c, x, y, 3.7)
            c.put(d <= 1, "metal", dome(d, 1.5), 3)
            gem(c, x, y, 1.9)
    return c


def slots(c, x, y, columns, rows):
    for row in range(rows):
        for i in range(columns):
            field(c, x + 18 * i, y + 18 * row, 18, 18)


def belongings(c, y):
    """The player's own slots, which every window has at its bottom."""
    slots(c, 7, y, 9, 3)
    slots(c, 7, y + 58, 9, 1)


def makes(c, x, y):
    """An arrow from the parts to what they make."""
    x, y = c.x - x, np.abs(c.y - y)
    c.put((x > -1) & (x < 17.4) & (y < np.where(x < 8, 2.6, 17.4 - x)), "metal", 0, 0)
    return (x > 0) & (x < 16) & (y < np.where(x < 9, 1.6, 16 - x))


def inventory():
    """The window of one's own belongings, with every slot where the game has it."""
    c = window(176, 166)
    slots(c, 7, 7, 1, 4)
    field(c, 25, 7, 51, 72)
    field(c, 76, 61, 18, 18)
    slots(c, 97, 17, 2, 2)
    field(c, 153, 27, 18, 18)
    c.put(makes(c, 134, 36), "metal", 0, np.where(c.y < 36, 4, 2.6))
    belongings(c, 83)
    return c


def chest():
    """Six rows. For fewer the game leaves out some between the upper part and the lower one, which begins at 126."""
    c = window(176, 222)
    slots(c, 7, 17, 9, 6)
    belongings(c, 138)
    return c


def crafting_table():
    c = window(176, 166)
    slots(c, 29, 16, 3, 3)
    field(c, 119, 30, 26, 26)
    c.put(makes(c, 94, 43), "metal", 0, np.where(c.y < 43, 4, 2.6))
    belongings(c, 83)
    return c


# name: (drawing, border that is kept when stretched, or None for a fixed size)
PIECES = {
    "panel": (panel, 32),
    "title": (plate, {"left": 20, "right": 20, "top": 8, "bottom": 8}),
    "button": (lambda: button("wood", 2.2, 2), 6),
    "button_hover": (lambda: button("wood", 3.2, 3.6), 6),
    "button_off": (lambda: button("wood", 0.9, 1), 6),
    "button_main": (lambda: button("accent", 2, 3), 6),
    "button_main_hover": (lambda: button("accent", 3, 4), 6),
    "inset": (inset, 6),
    "slot": (slot, None),
    "pip": (lambda: pip(False), None),
    "pip_full": (lambda: pip(True), None),
    "arrow": (arrow, None),
    "icon/gold_small": (coin_small, None),
    "icon/sapphire_small": (sapphire_small, None),
    "icon/crystal_small": (crystal_small, None),
    "bar": (bar, 2),
    "bar_health": (lambda: fill("health"), 1),
    "bar_mana": (lambda: fill("mana"), 1),
    "bar_experience": (lambda: fill("experience"), 1),
    "bar_poison": (lambda: fill("poison"), 1),
    "bar_wither": (lambda: fill("wither"), 1),
    "hud_plate": (hud_plate, 9),
    "banner": (banner, {"left": 40, "right": 40, "top": 19, "bottom": 19}),
    "ring": (lambda: ring(False), None),
    "ring_ready": (lambda: ring(True), None),
    "key": (key, 3),
    "dot": (dot, None),
}
# These take the place of the game's.
GAME_PIECES = {
    "sprites/hud/hotbar": hotbar,
    "sprites/hud/hotbar_selection": hotbar_selection,
    "sprites/hud/hotbar_offhand_left": lambda: hotbar_offhand(True),
    "sprites/hud/hotbar_offhand_right": lambda: hotbar_offhand(False),
    "container/inventory": inventory,
    "container/generic_54": chest,
    "container/crafting_table": crafting_table,
}


def sprites(theme):
    return {name: draw().image(THEMES[theme]) for name, (draw, _) in PIECES.items()}


def stretch(image, border, width, height):
    """The game's nine-slice: corners as they are, edges and middle repeated."""
    b = border if isinstance(border, dict) else dict.fromkeys(("left", "right", "top", "bottom"), border)

    def pick(size, low, high, target):
        i = np.arange(target)
        inner = size - low - high
        return np.where(i < low, i, np.where(i >= target - high, i - target + size, low + (i - low) % inner))

    a = np.array(image)
    return Image.fromarray(a[pick(a.shape[0], b["top"], b["bottom"], height)][:, pick(a.shape[1], b["left"], b["right"], width)])


def preview(themes, path, zoom=3):
    """One sample window per theme, put together the way the game does it, with a small bag to show slots."""
    sheet = Image.new("RGB", (len(themes) * 236, 214), (92, 116, 92))
    for i, theme in enumerate(themes):
        s = sprites(theme)

        def put(name, x, y, w=None, h=None):
            piece = s[name] if w is None else stretch(s[name], PIECES[name][1], w, h)
            sheet.paste(piece, (i * 236 + x, y), piece)

        put("panel", 8, 14, 220, 190)
        put("title", 48, 6, 140, 24)
        put("inset", 26, 38, 184, 52)
        put("slot", 50, 46)
        put("arrow", 107, 51)
        put("slot", 162, 46)
        for n in range(10):
            put("pip_full" if n < 4 else "pip", 58 + n * 12, 74)
        for n in range(14):
            put("slot", 34 + n % 7 * 24, 96 + n // 7 * 24)
        put("button_main", 26, 154, 90, 24)
        put("button", 120, 154, 42, 24)
        put("button_off", 166, 154, 44, 24)
    sheet.resize((sheet.width * zoom, sheet.height * zoom), Image.NEAREST).save(path)


def main():
    options = argparse.ArgumentParser()
    options.add_argument("--theme", choices=THEMES, default="walnut")
    options.add_argument("--preview", help="only save a picture of all themes here")
    args = options.parse_args()
    if args.preview:
        preview(list(THEMES), args.preview)
        return
    SPRITES.mkdir(parents=True, exist_ok=True)
    for name, image in sprites(args.theme).items():
        image.save(SPRITES / f"{name}.png", optimize=True)
        border = PIECES[name][1]
        if border is not None:
            scaling = {"type": "nine_slice", "width": image.width, "height": image.height, "border": border}
            (SPRITES / f"{name}.png.mcmeta").write_text(json.dumps({"gui": {"scaling": scaling}}, indent=2) + "\n")
    for name, draw in GAME_PIECES.items():
        path = GAME_PICTURES / f"{name}.png"
        path.parent.mkdir(parents=True, exist_ok=True)
        draw().image(THEMES[args.theme]).save(path, optimize=True)
    print(f"{len(PIECES) + len(GAME_PIECES)} sprites, theme {args.theme}")


if __name__ == "__main__":
    main()
