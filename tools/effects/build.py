#!/usr/bin/env python3
"""Draws the pictures of strikes into the mod (decision 0087): src/main/resources/assets/rpgmod/textures/effect/<name>.png,
all frames of one side by side.

    python3 build.py            write them
    python3 build.py --check    fail if the pictures in the mod are not what this draws now
    python3 build.py --sheet F  one picture of all of them, to look at

`given/` holds what the owner had made elsewhere, frame by frame as it came. `wide_slash` goes into the game untouched. Of the
others the shape is kept where it was good, and everything is drawn in the same way: five flat tones, hard edges, and about 34
texels to a block, so that a blow with fire and one with lightning look like the same hand drew them. Needs numpy and Pillow.
"""
from __future__ import annotations

import io
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image

HERE = Path(__file__).resolve().parent
OUT = HERE.parents[1] / "src/main/resources/assets/rpgmod/textures/effect"
CLEAR = -1
# From the darkest rim to the brightest core. The fire's middle three are the given ones.
FIRE = ("#d4480f", "#ff7a1a", "#ffa62d", "#ffd24a", "#fff0a0")
LIGHTNING = ("#9a7400", "#ffc800", "#ffe32e", "#fff69a", "#ffffff")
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


# --- crescents: the given shape, with flames that lick off its outer rim or with bolts that jump along it

def crescent(name, frames, element, middle, seed):
    """`middle`: around what the crescent runs, in texels."""
    out = []
    r0 = np.random.default_rng(seed)
    embers = [(r0.uniform(0, 1), r0.uniform(.85, 1.02), r0.uniform(.01, .045), int(r0.integers(1, 4)), r0.uniform(0, .6)) for _ in range(70)]
    shapes = given(name, frames)
    seen = np.concatenate([f[f > CLEAR] for f in shapes])
    tone = np.unique(seen)  # the five tones it came in, from dark to bright
    cuts = [(a + b) / 2 for a, b in zip(tone, tone[1:])]
    for i, f in enumerate(shapes):
        mask = f > CLEAR
        far, angle = polar(f.shape, middle)
        life = i / (frames - 1)
        if element == "fire":
            # Tongues: the rim pushed outward and back against the way of the blade, more where the noise is high.
            # Every tongue is a hook: it leaves the rim nearly along it, and ends in a point.
            level = np.where(mask, np.searchsorted(cuts, f), CLEAR)
            if mask.any() and i < frames - 1:
                r = np.random.default_rng(seed)
                bins = np.round(np.degrees(angle)).astype(int)
                here = {a: far[mask & (bins == a)].max() for a in np.unique(bins[mask])}
                turn = 1 if name == "slash_fire" else -1  # against the way of the blade
                for a in range(-180, 180, 7):
                    a = a + int(r.integers(0, 5))
                    long, lean, flick = r.uniform(9, 24), r.uniform(9, 15), r.uniform(.6, 1)
                    if a not in here:
                        continue
                    long *= flick ** (i % 2) * (1 - .6 * life)
                    n = int(long * 2)
                    for t in range(n):
                        t = t / n
                        b = math.radians(a + turn * lean * t)
                        d = here[a] - 3 + long * t ** 1.3
                        wide = 5.5 * (1 - t) ** 1.2 * (1 - .4 * life) + .6
                        y0, x0 = middle[0] + math.sin(b) * d, middle[1] + math.cos(b) * d
                        lo = np.s_[max(0, int(y0 - 7)):int(y0 + 8), max(0, int(x0 - 7)):int(x0 + 8)]
                        yy, xx = np.mgrid[0:f.shape[0], 0:f.shape[1]][:, lo[0], lo[1]]
                        near = np.hypot(yy - y0, xx - x0)
                        tone = 2 if t < .35 else 1 if t < .75 else 0
                        level[lo] = np.where((near <= wide * .55), np.maximum(level[lo], tone), np.where(near <= wide, np.maximum(level[lo], min(tone, 1) if t < .5 else 0), level[lo]))
            level = np.where((level > 0) & (inner(level > CLEAR) <= 1), np.minimum(level, 1 if i < 4 else 0), level)
        else:
            r = np.random.default_rng(seed + i)
            level = np.where(mask, np.clip(((f - .52) * 8).astype(int) + 1, 1, 3), CLEAR)
            deep = inner(mask)
            level = np.where(mask & (deep <= 1), 0, level)
            if mask.any() and i < frames - 1:
                on = np.argwhere(deep >= max(1, deep.max() - 2))
                on = on[np.argsort(np.arctan2(on[:, 0] - middle[0], on[:, 1] - middle[1]))]
                picks = [on[int(k)] for k in np.linspace(0, len(on) - 1, 6)]
                for a, b in zip(picks, picks[1:]):
                    bolt(level, a, b, r, .3, .5)
                for k in range(4):  # and off the rim into the air
                    p = on[r.integers(len(on))]
                    way = (p - np.array(middle)) / max(1, np.hypot(*(p - np.array(middle))))
                    bolt(level, p, p + way * r.uniform(12, 24) + r.uniform(-9, 9, 2), r, .35, .2, 1)
        if mask.any() or i:
            ref = shapes[min(i, frames // 2)] > CLEAR
            whole = shapes[frames // 2] > CLEAR
            spots = np.argwhere(whole & (far >= np.percentile(far[whole], 70)))
            for at, out_, speed, size, late in embers:
                if life < late or life > late + .55:
                    continue
                y, x = spots[int(at * (len(spots) - 1))]
                push = out_ + speed * (life - late) * 9
                sparks(level, [(middle[0] + (y - middle[0]) * push - (life - late) * 14 * (element == "fire"), middle[1] + (x - middle[1]) * push, size if life < late + .3 else 1)],
                       3 if life < late + .25 else 1)
        out.append(level)
    return out


# --- bursts, flat on the screen

def finisher_fire():
    """The given star: its light sorted into five tones, and a dark rim around it."""
    out = []
    for i, f in enumerate(given("finisher_fire", 8)):
        mask = f > (.26 if i < 7 else .2)
        level = np.where(mask, np.clip(((f - .30) * 7.2).astype(int), 0, 4), CLEAR)
        out.append(np.where(mask & (inner(mask) <= 1) & (level < 3), 0, level))
    return out


def finisher_lightning():
    out = []
    for i in range(8):
        r = np.random.default_rng(870 + i // 2)
        level = np.full((112, 112), CLEAR)
        far, angle = polar(level.shape)
        grow = (.18, .45, .8, 1, 1, .95, .8, .6)[i]
        rays = 9
        for k in range(rays):
            a = math.tau * k / rays + .3 + r.uniform(-.15, .15)
            reach = 53 * grow * (1 if k % 2 else .72)
            start = 0 if i < 5 else reach * (.35, .55, .75)[i - 5]
            bolt(level, (56 + math.sin(a) * start, 56 + math.cos(a) * start), (56 + math.sin(a) * reach, 56 + math.cos(a) * reach), r, .28, .45 if i in (2, 3, 4) else 0, 2 if i < 6 else 1)
        heart = (6, 13, 17, 15, 11, 6, 0, 0)[i]
        jag = heart * (1 + .28 * np.cos(angle * 7 + i))
        level = np.where(far < jag, 4, np.where(far < jag * 1.3 + (heart > 0), np.maximum(level, 2), level))
        out.append(level)
    return out


def counter(element):
    """Two cuts across each other, the second a moment after the first."""
    out = []
    size, c = 96, 47.5
    y, x = np.mgrid[0:size, 0:size]
    for i in range(7):
        level = np.full((size, size), CLEAR)
        r = np.random.default_rng(875 + i)
        for n, a in enumerate((math.pi / 4, -math.pi / 4)):
            t = i - n * .8
            if t < 0:
                continue
            head = 46 * min(1, .35 + t * .4)
            tail = -46 if t < 3 else -46 + (t - 3) * 14
            along = (x - c) * math.cos(a) + (y - c) * math.sin(a)
            across = -(x - c) * math.sin(a) + (y - c) * math.cos(a)
            left = max(0, 1 - max(0, t - 2) / 4.4)
            wide = 7.5 * left * np.clip(1 - (np.abs(along) / 47) ** 1.7, 0, 1)
            inside = (along > max(tail, -46)) & (along < head)
            if element == "fire":
                licks = noise(level.shape, 7, 876 + n)
                up = np.clip(licks - .35, 0, 1) * 17 * left
                blade = inside & (across < wide) & (across > -wide - up * (np.abs(along) < 42))
                level = np.maximum(level, tones(blade, 7))
            else:
                blade = inside & (np.abs(across) < wide * .8)
                level = np.maximum(level, np.minimum(tones(blade, 5), 3))
                if blade.any() and i < 6:
                    lo, hi = along[blade].min(), along[blade].max()
                    spot = lambda s: (c + math.sin(a) * s, c + math.cos(a) * s)
                    bolt(level, spot(lo), spot(hi), r, .16, .6)
        flash = (0, 15, 11, 7, 0, 0, 0)[i]
        if flash:
            star = np.abs(x - c) ** .6 + np.abs(y - c) ** .6
            level = np.where(star < flash ** .6 * 1.5, 4, level)
        for k in range(16):
            a, speed = r.uniform(0, math.tau), r.uniform(.4, 1)
            if 1 < i:
                sparks(level, [(c + math.sin(a) * speed * i * 8, c + math.cos(a) * speed * i * 8, 1 + (k % 3 == 0 and i < 5))], 2)
        out.append(level)
    return out


# --- a ring that runs outward over the ground, and what a dash leaves behind

def lightning_ring(frames=8, size=256):
    out = []
    c = (size - 1) / 2
    for i in range(frames):
        far, angle = polar((size, size))
        r = np.random.default_rng(880 + i)
        life = i / (frames - 1)
        edge = c * (.36 + .60 * (1 - (1 - life) ** 2.2))
        thick = 30 * (1 - life) ** .8 + 2
        wave = noise((size, size), 16, 881) * .6 + noise((size, size), 6, 882) * .4
        level = np.full((size, size), CLEAR)
        body = (far < edge) & (far > edge - max(2, thick * .35))
        if life > .6:
            body &= wave > (life - .6) * 1.6
        level = np.minimum(tones(body, 5), 3)
        if i < frames - 1:
            n = 14
            for k in range(n):
                a, b = math.tau * k / n + i * .3, math.tau * (k + 1) / n + i * .3
                e = edge - thick * .15
                bolt(level, (c + math.sin(a) * e, c + math.cos(a) * e), (c + math.sin(b) * e, c + math.cos(b) * e), r, .3, .35, 2 if life < .6 else 1)
            for k in range(8):
                a = r.uniform(0, math.tau)
                bolt(level, (c + math.sin(a) * edge * .35, c + math.cos(a) * edge * .35), (c + math.sin(a + .3) * edge, c + math.cos(a + .3) * edge), r, .3, .3, 1)
        for k in range(46):
            a, s = r.uniform(0, math.tau), r.uniform(.86, 1.02) * (edge + 3)
            sparks(level, [(c + math.sin(a) * s, c + math.cos(a) * s, 1 + int(k % 4 == 0))], 3 if life < .5 else 1)
        out.append(level)
    return out


def lightning_trail(frames=8, w=128, h=64):
    """What stands along the way of a dash for a moment, its left end meeting the right one of the next piece."""
    out = []
    for i in range(frames):
        level = np.full((h, w), CLEAR)
        r = np.random.default_rng(895 + i)
        if i < frames - 1:
            strands = (3, 4, 4, 4, 3, 2, 1)[i]
            for k in range(strands):
                high = h * (.25 + .5 * (k + .5) / strands)
                points = [high] + [high + r.uniform(-9, 9) for _ in range(3)] + [high]
                for n in range(4):
                    bolt(level, (points[n], n * w / 4), (points[n + 1], (n + 1) * w / 4), r, .25, .4 if i < 4 else 0, 2 if i < 4 else 1)
        out.append(level)
    return out


# --- the runes' own skills (decision 0102)

def thrust(element, frames=8, w=176, h=56):
    """A blade driven straight ahead, which is to the right."""
    out = []
    y, x = np.mgrid[0:h, 0:w]
    c = (h - 1) / 2
    for i in range(frames):
        r = np.random.default_rng(900 + i)
        level = np.full((h, w), CLEAR)
        tip = w * (.7, 1, 1, 1, 1, 1, 1, 1)[i] - 2
        tail = w * (0, .02, .06, .14, .28, .46, .66, .84)[i]
        along = np.clip((x - tail) / max(1, tip - tail), 0, 1)
        left = (1.1, 1.25, 1.2, 1, .8, .6, .4, .22)[i]
        half = 13 * left * np.minimum(1, (1 - along) * 5) ** .8 * np.minimum(1, along * 1.6) ** .7
        if element == "fire":
            # A spear of fire, and tongues that are swept back off it. Each is a hook that ends in a point.
            body = (x > tail) & (x < tip) & (np.abs(y - c) < half * .72)
            q = np.random.default_rng(901)
            for k in range(22):
                at, way, long = q.uniform(.02, .86), (-1, 1)[k % 2], q.uniform(9, 19) * left * (.8 + .2 * math.sin(k + i * 2))
                x0 = tail + (tip - tail) * at
                y0 = c + way * 11 * left * min(1, (1 - at) * 5) ** .8 * min(1, at * 1.6) ** .7 * .5
                for t in np.linspace(0, 1, 26):
                    body |= np.hypot(x - (x0 - 2.1 * long * t), y - (y0 + way * long * .8 * t ** 1.7)) < 4.2 * left * (1 - t) ** 1.1 + .5
            level = tones(body, 8 * left + 2)
            for k in range(26):
                sparks(level, [(c + r.normal(0, 9), r.uniform(tail * .7, tip), 1 + (k % 4 == 0))], 3 if i < 3 else 1)
        else:
            body = (x > tail) & (x < tip) & (np.abs(y - c) < half * .55)
            level = np.minimum(tones(body, 4), 3)
            if i < frames - 1:
                bolt(level, (c, tail), (c, tip), r, .05, .3, 2)
                for k in range(3 if i < 4 else 1):
                    bolt(level, (c + r.uniform(-9, 9), tail), (c, tip), r, .3, .5, 2 if i < 3 else 1)
                if i in (1, 2, 3, 4):  # it bursts at the point
                    for a in np.linspace(-2.4, 2.4, 6):
                        bolt(level, (c, tip - 8), (c + math.sin(a) * 22, tip - 8 + math.cos(a) * 16), r, .3, 0, 1)
        out.append(level)
    return out


def pillar(frames=10, w=64, h=168):
    """Fire that shoots up out of a crack and falls apart."""
    out = []
    y, x = np.mgrid[0:h, 0:w]
    up = (h - 1 - y) / (h - 1)
    c = (w - 1) / 2
    n1, n2 = noise((h * 3, w), 13, 910), noise((h * 3, w), 6, 911)
    for i in range(frames):
        high = (.35, .78, .98, 1, .97, .9, .82, .72, .6, .45)[i]
        left = 1 - i / frames
        roll = i * 22
        n = .62 * np.roll(n1, -roll, 0)[:h] + .38 * np.roll(n2, -int(roll * 1.4), 0)[:h]
        t = up / high
        wide = (15 + 6 * np.exp(-up * 9)) * (.45 + .55 * left) * np.clip(1 - t, 0, 1) ** .45
        sway = 3.5 * np.sin(up * 8 - i * .9)
        body = (np.abs(x - c - sway) < wide * (.55 + .95 * n)) & (t < 1)
        if i > 5:
            body &= n > .28 + .07 * (i - 5)
        level = tones(body, 12 - 6 * (1 - left))
        r = np.random.default_rng(912 + i)
        for k in range(16):
            sparks(level, [((1 - min(.99, high * r.uniform(.3, 1.08))) * (h - 2), c + r.normal(0, 14), 1 + (k % 3 == 0))], 3 if i < 5 else 1)
        out.append(level)
    return out


def beam(frames=6, w=128, h=40):
    """Lightning from one to another: its left end meets the right one of the next piece."""
    out = []
    c = h / 2
    for i in range(frames):
        r = np.random.default_rng(920 + i)
        level = np.full((h, w), CLEAR)
        if i < frames - 1:
            for wide, off in ((2, 5), (1, 12), (1, 12))[:3 if i < 3 else 1 if i > 3 else 2]:
                points = [c] + [c + r.uniform(-off, off) for _ in range(3)] + [c]
                for k in range(4):
                    bolt(level, (points[k], k * w / 4), (points[k + 1], (k + 1) * w / 4), r, .24, .45 if i < 3 else 0, wide if i < 3 else 1)
        else:
            for k in range(9):
                sparks(level, [(c + r.uniform(-7, 7), r.uniform(0, w), 1)], 2)
        out.append(level)
    return out


def blade(element, frames=3, w=144, h=72):
    """What a blade has thrown off, its middle ahead, which is up. Every tick there is a new one, and the others are what is left of it."""
    out = []
    y, x = np.mgrid[0:h, 0:w]
    c = (w - 1) / 2
    for i in range(frames):
        r = np.random.default_rng(930 + i)
        side = np.abs(x - c) / (w / 2)
        front = 5 + 50 * side ** 2 + i * 3
        thick = np.clip(1 - side ** 2.4, 0, 1) * (18, 11, 6)[i]
        body = (y > front) & (y < front + thick)
        if element == "fire":
            n = noise((h, w), 8, 931)
            body |= (y >= front) & (y < front + thick + np.clip(n - .3, 0, 1) * (70, 48, 26)[i] * np.clip(1 - side ** 2, 0, 1))
            if i:
                body &= n > .2 + .16 * i
            level = tones(body, 12 - 3 * i)
        else:
            level = np.minimum(tones(body, 5), 3 - i)
            for k in range((4, 3, 2)[i]):
                spots = [(5 + 50 * (abs(q) ** 2) + i * 4 + r.uniform(0, 12 + 5 * k), c + q * w / 2 * .94) for q in np.linspace(-1, 1, 6)]
                for a, b in zip(spots, spots[1:]):
                    bolt(level, a, b, r, .3, .5 if i < 2 else 0, 2 if k < 1 and i < 2 else 1)
        out.append(level)
    return out


def burst(element, frames=7, size=96):
    """What comes of the blow of a sword that has waited for it."""
    out = []
    c = (size - 1) / 2
    far, angle = polar((size, size))
    for i in range(frames):
        r = np.random.default_rng(940 + i // 2)
        level = np.full((size, size), CLEAR)
        grow = (.3, .66, .88, 1, 1, .98, .95)[i]
        if element == "fire":
            q = np.random.default_rng(941)
            edge = np.zeros((size, size))
            for many in (7, 11):
                high = q.uniform(.5, 1, many)
                at = (angle / math.tau * many + many * .13 + (far / size) * .6) % many
                tooth = 1 - np.abs(at % 1 - .5) * 2
                edge = np.maximum(edge, tooth ** 1.3 * high[at.astype(int) % many])
            n = noise((size, size), 9, 942)
            body = (far < c * grow * (.42 + .56 * edge)) & (far > c * (0, 0, .1, .3, .48, .62, .74)[i] * (.6 + .7 * n))
            level = tones(body, 13 - 1.4 * i)
        else:
            for k in range(7):
                a = math.tau * k / 7 + r.uniform(-.2, .2)
                start, end = c * (0, 0, .1, .25, .45, .62, .8)[i], c * grow * (1 if k % 2 else .7)
                bolt(level, (c + math.sin(a) * start, c + math.cos(a) * start), (c + math.sin(a) * end, c + math.cos(a) * end), r, .3, .4 if i in (1, 2, 3) else 0, 2 if i < 4 else 1)
            heart = (7, 12, 10, 5, 0, 0, 0)[i]
            level = np.where(far < heart, 4, np.where(far < heart * 1.35, np.maximum(level, 2), level))
        q = np.random.default_rng(943)
        for k in range(20):
            a, s = q.uniform(0, math.tau), q.uniform(.5, 1.05) * c * grow
            if i > 0:
                sparks(level, [(c + math.sin(a) * s, c + math.cos(a) * s, 1 + (k % 4 == 0 and i < 5))], 3 if i < 4 else 1)
        out.append(level)
    return out


def shock(frames=6, size=72):
    """Lightning that crawls over somebody."""
    out = []
    for i in range(frames):
        r = np.random.default_rng(950 + i)
        level = np.full((size, size), CLEAR)
        for k in range(3):
            a = r.uniform(0, math.tau)
            p = (size / 2 + math.sin(a) * r.uniform(18, 30), size / 2 + math.cos(a) * r.uniform(12, 24))
            b = a + r.choice((-1, 1)) * r.uniform(1.2, 2.2)
            bolt(level, p, (size / 2 + math.sin(b) * r.uniform(18, 30), size / 2 + math.cos(b) * r.uniform(12, 24)), r, .4, .3, 2 if k == 0 else 1)
        for k in range(6):
            sparks(level, [(r.uniform(8, size - 8), r.uniform(14, size - 14), 1 + (k == 0))], 3)
        out.append(level)
    return out


# --- on the ground, seen from above

def veins(size, many, seed, reach=.96, step=(13, 24), fork=.55, bends=(.25, .8)):
    """Jagged ways from the middle outward, as pieces: from, to, how far out each end is along its way from 0 to 1."""
    r = np.random.default_rng(seed)
    c, full, pieces = (size - 1) / 2, size / 2 * reach, []

    def run(p, way, gone, long, deep):
        turn, anchor = r.choice((-1, 1)), way
        while gone < long:
            n = min(r.uniform(*step) * (1 if deep == 0 else .75), long - gone + 2)
            # To one side and to the other, but on the whole straight on.
            way = anchor + turn * r.uniform(*bends)
            turn = -turn
            q = (p[0] + math.sin(way) * n, p[1] + math.cos(way) * n)
            if math.hypot(q[0] - c, q[1] - c) > full:
                return
            pieces.append((p, q, gone / full, (gone + n) / full, deep))
            if deep < 2 and gone > 14 and r.random() < fork:
                run(q, way + r.choice((-1, 1)) * r.uniform(.7, 1.2), gone + n, gone + n + (long - gone) * r.uniform(.35, .7), deep + 1)
            p, gone = q, gone + n

    for k in range(many):
        run((c, c), math.tau * (k + r.uniform(-.2, .2)) / many, 0, full * r.uniform(.72, 1.05), 0)
    return pieces


def widened(size, pieces, wide):
    """How deep within the veins each texel lies, in texels, and how far out it is along them."""
    y, x = np.mgrid[0:size, 0:size]
    deep, along = np.full((size, size), -99.), np.ones((size, size))
    for p, q, a, b, level in pieces:
        d = (q[0] - p[0], q[1] - p[1])
        t = np.clip(((y - p[0]) * d[0] + (x - p[1]) * d[1]) / (d[0] ** 2 + d[1] ** 2), 0, 1)
        far = np.hypot(y - p[0] - t * d[0], x - p[1] - t * d[1])
        at = a + (b - a) * t
        here = wide(at, level) - far
        along = np.where(here > deep, at, along)
        deep = np.maximum(deep, here)
    return deep, along


def cracks(frames=9, size=320):
    """The ground breaks open, what is molten below shines up, and it cools again."""
    pieces = veins(size, 9, 960, fork=.42)
    # Between two of them the ground breaks across as well.
    r, c = np.random.default_rng(961), (size - 1) / 2
    joints = [q for p, q, a, b, level in pieces if level == 0]
    for far in (.2, .38, .6):
        ring_ = sorted((q for q in joints if abs(math.hypot(q[0] - c, q[1] - c) / (size / 2) - far) < .07), key=lambda q: math.atan2(q[0] - c, q[1] - c))
        for p, q in zip(ring_, ring_[1:]):
            if r.random() < .6 and 12 < math.hypot(p[0] - q[0], p[1] - q[1]) < 62:
                m = ((p[0] + q[0]) / 2 + r.uniform(-9, 9), (p[1] + q[1]) / 2 + r.uniform(-9, 9))
                pieces += [(p, m, far, far + .06, 2), (m, q, far + .06, far, 2)]
    ragged = noise((size, size), 5, 962) * 2.6 - 1.3
    deep, along = widened(size, pieces, lambda at, level: (5.4, 3.4, 2.5)[level] * np.clip(1.08 - at, .16, 1) + .5)
    deep = deep + ragged * np.clip(deep / 3, 0, 1)
    flow = noise((size, size), 14, 963)
    out = []
    for i in range(frames):
        head = (.34, .74, 1.1)[i] if i < 3 else 1.1
        heat = (4.4, 4.4, 4.2, 3.8, 3.3, 2.5, 1.7, .9, .2)[i]
        there = (deep > 0) & (along < head)
        # In the end it closes again, from its thin ends inward.
        shut = max(0, i - 5) * .75
        there &= (deep > shut) & (along < 1.15 - .16 * max(0, i - 5))
        glow = np.clip(np.floor((deep - shut) * .95 + (flow - .5) * 2.4 + heat - 3.1 - along * 1.1), 1, 4)
        level = np.where(there, np.minimum(glow, math.ceil(heat)), CLEAR)
        level = np.where(there & (deep - shut <= 1.25), 0, level)
        out.append(level.astype(int))
    return out


def web(frames=8, size=320):
    """Lightning that runs out over the ground: every moment it takes another way."""
    out = []
    c = (size - 1) / 2
    for i in range(frames):
        level = np.full((size, size), CLEAR)
        r = np.random.default_rng(970 + i)
        pieces = veins(size, 9, 975 + i, .97, (9, 19), .24, (.1, .95))
        head = (.45, .85, 1.1)[i] if i < 3 else 1.1
        tail = max(0, (i - 3) / (frames - 3)) ** 1.3
        pieces = [one for one in pieces if one[2] <= head and one[3] >= tail and (i <= 3 or r.random() >= (i - 3) * .09)]
        for halo in (True, False):
            for p, q, a, b, deep in pieces:
                wide = 2 if deep == 0 and a < .5 and 0 < i < 5 else 1
                if halo:
                    line(level, (p[0] - 1, p[1] - 1), (q[0] - 1, q[1] - 1), 1, wide + 2)
                else:
                    line(level, p, q, 4 if deep == 0 or i < 4 else 3, wide)
        for k in range(26):
            a, s = r.uniform(0, math.tau), r.uniform(.2, 1) * c * min(1, head)
            sparks(level, [(c + math.sin(a) * s, c + math.cos(a) * s, 1 + (k % 5 == 0))], 3)
        out.append(level)
    return out


def embers(kinds=4, frames=4, size=52):
    """Burnt ground: crumbs of coal that lie the closer the nearer to its middle, and what still glows between them."""
    out = []
    far, angle = polar((size, size))
    for k in range(kinds):
        r = np.random.default_rng(980 + k)
        n = noise((size, size), 10, 984 + k)
        edge = size / 2 * (.5 + .16 * np.sin(angle * 2 + r.uniform(0, 6)) + .5 * n)
        # In crumbs of two texels.
        crumbs = np.kron(r.random((size // 2, size // 2)), np.ones((2, 2)))
        body = (crumbs < .95 - .95 * far / edge) & (far < size / 2 - 1)
        lines = np.abs(noise((size, size), 7, 992 + k) - .5)
        heat = np.clip(1.15 - far / edge, 0, 1)
        for i in range(frames):
            pulse = .5 + .5 * np.sin(math.tau * (i / frames + n * 1.7))
            glow = heat * (.3 + .75 * pulse) - lines * 4
            level = np.where(body, np.clip(np.floor(glow * 5.2 + 1), 0, 4), CLEAR).astype(int)
            out.append(level)
    return out


# --- fire that burns on

def rising(h, w, period, cell, narrow, seed, round_=False):
    """Noise that comes back to itself after `period` texels upwards, and with `round_` sideways after its whole width. It changes
    over `cell` texels upwards and `narrow` sideways."""
    r = np.random.default_rng(seed)
    gh, gw = period // cell, w // narrow
    g = r.random((gh, gw + 3))
    if round_:
        g[:, gw:] = g[:, :3]
    y, x = np.mgrid[0:period, 0:w]
    y, x = y / cell, x / narrow
    i, k = y.astype(int), x.astype(int)
    fy, fx = y - i, x - k
    fy, fx = fy * fy * (3 - 2 * fy), fx * fx * (3 - 2 * fx)
    n = (g[i % gh, k] * (1 - fy) + g[(i + 1) % gh, k] * fy) * (1 - fx) + (g[i % gh, k + 1] * (1 - fy) + g[(i + 1) % gh, k + 1] * fy) * fx
    return lambda up: np.take(n, (np.arange(h) + int(round(up))) % period, 0)


def licks(h, w, humps, i, frames, seed, strength=1., round_=False):
    """One moment of a fire: `humps` are where it stands, how wide and how high. What rises off it tears away from it."""
    y, x = np.mgrid[0:h, 0:w]
    up = (h - 1 - y) / (h - 1)
    big, small = rising(h, w, 64, 16, 8, seed, round_), rising(h, w, 64, 8, 4, seed + 1, round_)
    n = .6 * big(64 * i / frames) + .4 * small(128 * i / frames)
    high = np.zeros((h, w))
    for at, half, tall, turn in humps:
        sway = 2.6 * np.sin(up * 5 - math.tau * i / frames + turn) * up
        off = (x - at - sway + w / 2) % w - w / 2 if round_ else x - at - sway
        # Narrower where it stands than a little above.
        high = np.maximum(high, tall * np.exp(-(off / (half * np.minimum(1, .62 + up * 3.2))) ** 2 * (1 + 1.6 * up)))
    v = high * (.3 + 1.35 * n) * strength - up - .06 - (.1 if round_ else .55) * np.clip(1 - up * 6.5, 0, 1) ** 1.6
    body = (v > 0) & (high > .12)
    level = np.where(body, np.clip((v * 7.6 + .15).astype(int), 0, 4), CLEAR)
    around = np.pad(np.pad(body, ((0, 6), (0, 0)), "edge"), ((0, 0), (4, 4)), "wrap" if round_ else "constant")
    return np.where(body & (inner(around)[:h, 4:-4] <= 1), np.minimum(level, 1), level)


def flame(frames=8, w=44, h=56):
    """Three small fires, and each burns on and on: after its last frame comes its first again."""
    kinds = (((21, 9, .95, 0), (12, 6, .55, 2), (31, 7, .62, 4)),
             ((15, 7, .7, 1), (27, 8, .9, 3), (35, 5, .4, 5)),
             ((13, 7, .55, 0), (22, 8, .62, 2), (32, 7, .5, 4)))
    return [licks(h, w, humps, i, frames, 1000 + 7 * k) for k, humps in enumerate(kinds) for i in range(frames)]


def fire_trail(frames=8, w=128, h=64):
    """The same fire along the way of a dash, its left end meeting the right one of the next piece."""
    r = np.random.default_rng(1030)
    humps = [(w * (k + r.uniform(-.2, .2)) / 9, r.uniform(8, 13), r.uniform(.6, 1), r.uniform(0, 6)) for k in range(9)]
    return [licks(h, w, humps, i, frames, 1031, s, True) for i, s in enumerate((.75, 1.05, 1.1, 1, .85, .66, .45, .27))]


# --- a dash that drives a blade home

def rush(element, frames=8, w=176, h=40):
    """Streaks of speed beside somebody who shoots ahead, which is to the right."""
    out = []
    q = np.random.default_rng(1040)
    lanes = [(q.uniform(.12, .88) * h, q.uniform(0, .35), q.uniform(.5, .95), q.uniform(.8, 1.5)) for _ in range(9)] + [(h * .5, 0, 1, 4.2)]
    y, x = np.mgrid[0:h, 0:w]
    for i in range(frames):
        r = np.random.default_rng(1041 + i)
        level = np.full((h, w), CLEAR)
        gone = i / (frames - 1)
        for k, (at, a, b, half) in enumerate(lanes):
            head, tail = w * min(b, .45 + a + .3 * i), w * (a + (b - a) * max(0, gone - .22) * 1.28)
            if head - tail < 4:
                continue
            t = (x - tail) / (head - tail)
            wave = 1.4 * np.sin(x / 11 + k * 2 - i) if element == "fire" else 0
            thick = half * (1 - .5 * gone) * np.clip(t * 3, 0, 1) ** .6 * np.clip((1 - t) * 6, 0, 1) ** .7
            near = np.abs(y - at - wave)
            on = (t >= 0) & (t <= 1)
            level = np.where(on & (near < thick + 1), np.maximum(level, 1 if half > 2 or i < 5 else 0), level)
            level = np.where(on & (near < thick), np.maximum(level, 3), level)
            level = np.where(on & (near < thick * .5), np.maximum(level, 4), level)
        if element == "fire":
            n = noise((h, w + 200), 7, 1042)[:, 20 * i:20 * i + w]
            licked = (level > CLEAR) | (np.roll(level, -5, 1) > CLEAR) & (n > .55)
            level = np.where(licked & (level == CLEAR), 1, level)
        elif i < frames - 2:
            for k in range(3 if i < 4 else 1):
                points = [(h * r.uniform(.25, .75), w * s) for s in np.linspace(max(.02, gone - .2), 1, 5)]
                for p, p2 in zip(points, points[1:]):
                    bolt(level, p, p2, r, .22, .4, 2 if i < 3 and k == 0 else 1)
        for k in range(14):
            sparks(level, [(r.uniform(2, h - 3), r.uniform(gone * .6, 1) * w, 1 + (k % 4 == 0))], 3 if i < 4 else 1)
        out.append(level)
    return out


def pierce(frames=8, size=144):
    """The air bursts apart around the blade, seen from where it comes from. With fire it is the ring that runs around somebody."""
    out = []
    far, _ = polar((size, size))
    c = (size - 1) / 2
    for i in range(frames):
        r, q = np.random.default_rng(1050 + i), np.random.default_rng(1051)
        gone = i / (frames - 1)
        edge = c * (.3 + .62 * (1 - (1 - gone) ** 2.4))
        body = np.abs(far - edge) < 3.2 * (1 - gone) + .6
        if gone > .55:
            body &= noise((size, size), 9, 1052) > (gone - .55) * 1.5
        level = np.minimum(tones(body, 3), 3)
        for k in range(10):
            a = math.tau * (k + q.uniform(-.3, .3)) / 10
            start, end = edge * (.96 if i < 5 else 1.05), min(c * .99, edge + c * q.uniform(.25, .5) * (1 - .4 * gone))
            if i < 7:
                bolt(level, (c + math.sin(a) * start, c + math.cos(a) * start), (c + math.sin(a) * end, c + math.cos(a) * end), r, .3, .4 if i in (1, 2, 3) else 0, 2 if i < 4 else 1)
        for k in range(22):
            a, s = q.uniform(0, math.tau), q.uniform(.9, 1.35) * edge
            if s < c:
                sparks(level, [(c + math.sin(a) * s, c + math.cos(a) * s, 1 + (k % 4 == 0))], 3 if i < 5 else 1)
        out.append(level)
    return out


def fire_ring(frames=8, size=256):
    """Three blades of fire that chase each other around, thin at their tails."""
    out = []
    c = (size - 1) / 2
    far, angle = polar((size, size))
    for i in range(frames):
        gone = i / (frames - 1)
        edge = c * (.42 + .53 * (1 - (1 - gone) ** 2.2))
        level = np.full((size, size), CLEAR)
        n = noise((size, size), 8, 1060)
        for arm in range(3):
            head = arm * math.tau / 3 + i * .55
            t = ((head - angle) % math.tau) / 2.35  # 0 at its head, 1 where its tail ends
            for off, half, start in ((0, 11, 0), (17, 3.2, .16), (-12, 2.4, .3)):
                s = (t - start) / (1 - start)
                thick = half * (1 - .72 * gone) * np.clip(s * 9, 0, 1) ** .6 * np.clip(1 - s, 0, 1) ** .9
                mid = edge - off * (1 - .3 * gone) - 16 * s * (1 - gone)
                near = np.abs(far - mid) + (n - .5) * 5 * (off == 0)
                on = (s > 0) & (s < 1)
                if gone > .55:
                    on &= n > (gone - .55) * 1.35
                for tone, share in ((0, 1.18), (1, .95), (2, .7), (3, .46), (4, .2)):
                    level = np.where(on & (near < thick * share), np.maximum(level, tone), level)
            # Hooks that leave its outer rim.
            q = np.random.default_rng(1061 + arm)
            for k in range(13):
                at, long, lean = q.uniform(.04, .85), q.uniform(9, 21) * (1 - .6 * gone), q.uniform(.12, .24)
                if gone > .8:
                    continue
                for u in np.linspace(0, 1, 24):
                    b = head - at * 2.35 - lean * u
                    d = edge - 16 * at * (1 - gone) + 5 * (1 - at) + long * u ** 1.4
                    y0, x0, wide = c + math.sin(b) * d, c + math.cos(b) * d, 3.6 * (1 - u) ** 1.1 * (1 - .4 * gone) + .5
                    a0, b0 = max(0, int(y0) - 5), max(0, int(x0) - 5)
                    yy, xx = np.mgrid[a0:min(size, int(y0) + 6), b0:min(size, int(x0) + 6)]
                    spot = level[a0:a0 + yy.shape[0], b0:b0 + yy.shape[1]]
                    spot[:] = np.where(np.hypot(yy - y0, xx - x0) < wide, np.maximum(spot, 2 if u < .3 else 1 if u < .7 else 0), spot)
        r = np.random.default_rng(1065 + i)
        for k in range(40):
            a, s = r.uniform(0, math.tau), r.uniform(.86, 1.03) * (edge + 3)
            if s < c - 2:
                sparks(level, [(c + math.sin(a) * s, c + math.cos(a) * s, 1 + int(k % 4 == 0))], 3 if gone < .5 else 1)
        out.append(level)
    return out


def pictures():
    """Name -> frames in colour."""
    whole = Image.open(HERE / "given/wide_slash.png").convert("RGBA")
    made = {"wide_slash": [np.asarray(whole)]}
    def light(levels, element):
        return paint(levels, FIRE) if element == "fire" else paint(joined(levels), LIGHTNING)

    for e in ("fire", "lightning"):
        for name, frames in (("wide_slash", crescent("wide_slash_fire", 8, e, (112, 112), 860)), ("slash", crescent("slash_fire", 6, e, (112, 84), 865)),
                             ("finisher", finisher_fire() if e == "fire" else finisher_lightning()), ("counter", counter(e)), ("ring", fire_ring() if e == "fire" else lightning_ring()), ("trail", fire_trail() if e == "fire" else lightning_trail())):
            made[f"{name}_{e}"] = [light(f, e) for f in frames]
        for name, draw in (("thrust", thrust), ("rush", rush), ("blade", blade), ("burst", burst)):
            made[f"{name}_{e}"] = [light(f, e) for f in draw(e)]
    for name, frames in (("flame_fire", flame()), ("pillar_fire", pillar()), ("bolt_lightning", beam()), ("shock_lightning", shock()), ("web_lightning", web()), ("pierce_lightning", pierce())):
        made[name] = [light(f, name.split("_")[1]) for f in frames]
    made["cracks_fire"] = [paint(f, MOLTEN) for f in cracks()]
    made["embers_fire"] = [paint(f, COAL) for f in embers()]
    return {name: Image.fromarray(np.concatenate(frames, 1)) for name, frames in made.items()}


def main() -> int:
    made = pictures()
    if "--sheet" in sys.argv:
        ims = list(made.values())
        sheet = Image.new("RGB", (max(i.width for i in ims), sum(i.height + 6 for i in ims)), (62, 84, 62))
        y = 0
        for im in ims:
            sheet.paste(im, (0, y), im)
            y += im.height + 6
        sheet.save(sys.argv[sys.argv.index("--sheet") + 1])
        return 0
    bad = [n for n, im in made.items() if not (OUT / f"{n}.png").exists() or np.asarray(Image.open(OUT / f"{n}.png").convert("RGBA")).tobytes() != np.asarray(im).tobytes()]
    if "--check" in sys.argv:
        print("\n".join(f"differs: {n}" for n in bad) or f"{len(made)} pictures match")
        return 1 if bad else 0
    OUT.mkdir(parents=True, exist_ok=True)
    for name, im in made.items():
        data = io.BytesIO()
        im.save(data, "PNG", optimize=True)
        (OUT / f"{name}.png").write_bytes(data.getvalue())
    print(f"{len(made)} pictures, {sum((OUT / f'{n}.png').stat().st_size for n in made) // 1024} KiB")
    return 0


if __name__ == "__main__":
    sys.exit(main())
