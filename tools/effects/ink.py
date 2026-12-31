"""What the pictures of strikes are drawn with: the tones of every rune, and the few shapes that all of them share.

A picture is first drawn as numbers, 0 for the darkest tone to 4 for the brightest and CLEAR where there is nothing, and then painted.
"""
from __future__ import annotations

import math
from pathlib import Path

import numpy as np
from PIL import Image

HERE = Path(__file__).resolve().parent
CLEAR = -1
# From the darkest rim to the brightest core. The fire's middle three are the given ones.
FIRE = ("#d4480f", "#ff7a1a", "#ffa62d", "#ffd24a", "#fff0a0")
LIGHTNING = ("#9a7400", "#ffc800", "#ffe32e", "#fff69a", "#ffffff")
WIND = ("#2f9c66", "#62d692", "#98efb8", "#d2ffe0", "#ffffff")
ICE = ("#4f9cd6", "#8fd0f5", "#c0e8ff", "#e6f7ff", "#ffffff")
# Fire that lies in the ground, down to what it has burnt.
MOLTEN = ("#26100a", "#98230a", "#f0600f", "#ffb02e", "#fff0a0")
COAL = ("#33241a", "#5a2a14", "#a83c10", "#f07018", "#ffb83a")


def rgb(tone):
    return tuple(int(tone[i:i + 2], 16) for i in (1, 3, 5))


def given(name, frames):
    """The frames as numbers: how bright each texel is, from 0 to 1, or CLEAR."""
    a = np.asarray(Image.open(HERE / f"given/{name}.png").convert("RGBA")).astype(float)
    w = a.shape[1] // frames
    out = []
    for i in range(frames):
        f = a[:, i * w:(i + 1) * w]
        light = (f[..., 0] * .3 + f[..., 1] * .59 + f[..., 2] * .11) / 255
        out.append(np.where(f[..., 3] > 0, light * (f[..., 3] / 255) ** .5, CLEAR))
    return out


def noise(shape, cell, seed):
    """Smooth random numbers from 0 to 1, that change over about `cell` texels."""
    r = np.random.default_rng(seed)
    h, w = shape
    g = r.random((h // cell + 3, w // cell + 3))
    y, x = np.mgrid[0:h, 0:w] / cell
    i, k = y.astype(int), x.astype(int)
    fy, fx = y - i, x - k
    fy, fx = fy * fy * (3 - 2 * fy), fx * fx * (3 - 2 * fx)
    return (g[i, k] * (1 - fy) + g[i + 1, k] * fy) * (1 - fx) + (g[i, k + 1] * (1 - fy) + g[i + 1, k + 1] * fy) * fx


def joined(levels):
    """A thin line that goes down a slope, and is not a row of single texels."""
    levels = levels.copy()
    white = levels == 4
    for a, b, one, other in ((white[:-1, :-1], white[1:, 1:], (slice(1, None), slice(None, -1)), (slice(None, -1), slice(1, None))),
                             (white[:-1, 1:], white[1:, :-1], (slice(None, -1), slice(None, -1)), (slice(1, None), slice(1, None)))):
        gap = a & b & ~white[one] & ~white[other]
        levels[one] = np.where(gap, 3, levels[one])
    return levels


def paint(levels, tones):
    """Tones 0 to 4 into colours."""
    out = np.zeros(levels.shape + (4,), np.uint8)
    for n, tone in enumerate(tones):
        out[levels == n] = rgb(tone) + (255,)
    return out


def inner(mask):
    """How many texels each one is from the nearest that is clear."""
    far = np.zeros(mask.shape, int)
    left = mask.copy()
    while left.any():
        far[left] += 1
        p = np.pad(left, 1)
        left = left & p[:-2, 1:-1] & p[2:, 1:-1] & p[1:-1, :-2] & p[1:-1, 2:]
    return far


def tones(mask, deep):
    """Bright within, dark at the rim: `deep` texels from one to the other."""
    return np.where(mask, np.minimum(4, inner(mask) * 5 // max(1, deep)), CLEAR)


def polar(size, centre=None):
    h, w = size
    cy, cx = centre or ((h - 1) / 2, (w - 1) / 2)
    y, x = np.mgrid[0:h, 0:w]
    return np.hypot(y - cy, x - cx), np.arctan2(y - cy, x - cx)


def line(levels, p, q, tone, wide=1):
    n = int(max(abs(p[0] - q[0]), abs(p[1] - q[1]))) + 1
    for t in np.linspace(0, 1, n):
        y, x = round(p[0] + (q[0] - p[0]) * t), round(p[1] + (q[1] - p[1]) * t)
        for dy in range(wide):
            for dx in range(wide):
                if 0 <= y + dy < levels.shape[0] and 0 <= x + dx < levels.shape[1]:
                    levels[y + dy, x + dx] = max(levels[y + dy, x + dx], tone)


def bolt(levels, p, q, r, bend=.22, fork=.35, wide=2):
    """A jagged line of light: blue outside, white within."""
    points = [np.array(p, float), np.array(q, float)]
    while np.hypot(*(points[1] - points[0])) > 9:
        more = []
        for a, b in zip(points, points[1:]):
            d = b - a
            more += [a, (a + b) / 2 + np.array([-d[1], d[0]]) * r.uniform(-bend, bend)]
        points = more + [points[-1]]
    for a, b in zip(points, points[1:]):
        line(levels, a - 1, b - 1, 1, wide + 2)
    for a, b in zip(points, points[1:]):
        line(levels, a, b, 4, wide)
    if fork and len(points) > 4 and r.random() < fork * 2:
        i = r.integers(1, len(points) - 2)
        d = points[-1] - points[i]
        a = r.choice((-1, 1)) * r.uniform(.5, .9)
        turned = np.array([d[0] * math.cos(a) - d[1] * math.sin(a), d[0] * math.sin(a) + d[1] * math.cos(a)]) * .5
        bolt(levels, points[i], points[i] + turned, r, bend, 0, max(1, wide - 1))


def sparks(levels, spots, tone):
    for y, x, s in spots:
        y, x = int(y), int(x)
        if 0 <= y < levels.shape[0] - s and 0 <= x < levels.shape[1] - s:
            levels[y:y + s, x:x + s] = np.maximum(levels[y:y + s, x:x + s], tone)
