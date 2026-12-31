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
LIGHTNING = ("#2a4bd0", "#4f8dff", "#7cc4ff", "#b9ecff", "#ffffff")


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
            level = np.where(mask, np.clip(((f - .52) * 8).astype(int), 0, 3), CLEAR)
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

def ring(element, frames=8, size=256):
    out = []
    c = (size - 1) / 2
    for i in range(frames):
        far, angle = polar((size, size))
        r = np.random.default_rng(880 + i)
        life = i / (frames - 1)
        edge = c * (.36 + .60 * (1 - (1 - life) ** 2.2))
        thick = 30 * (1 - life) ** .8 + 2
        turn = angle + i * .22
        wave = noise((size, size), 16, 881) * .6 + noise((size, size), 6, 882) * .4
        level = np.full((size, size), CLEAR)
        if element == "fire":
            # Tongues of all sizes that lean with the turn, the noise read around the ring so that it has no seam.
            tongue = np.zeros((size, size))
            for many, high, lean, s in ((11, 13, .012, 1), (19, 8, .016, 2), (31, 5, .02, 3)):
                q = np.random.default_rng(883 + s).random(many)
                at = ((turn - (far - edge) * lean) / math.tau * many) % many
                tooth = 1 - np.abs(at % 1 - .5) * 2
                tongue = np.maximum(tongue, tooth ** 1.6 * high * (.35 + .9 * q[at.astype(int) % many]))
            body = (far < edge - 13 + tongue) & (far > edge - 13 - thick * (.35 + .75 * wave))
            if life > .55:
                body &= wave > (life - .55) * 1.25
            level = np.where(body & (inner(body) > 7 + 4 * life), 3, tones(body, 14 - 5 * life))
            level = np.where((level == 4) & (wave < .62), 3, level)
        else:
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


def trail(element, frames=8, w=128, h=64):
    """What stands along the way of a dash for a moment, its left end meeting the right one of the next piece."""
    out = []
    y, x = np.mgrid[0:h, 0:w]
    for i in range(frames):
        life = i / (frames - 1)
        level = np.full((h, w), CLEAR)
        if element == "fire":
            # Around in x, so that the pieces join.
            base = np.zeros((h, w))
            for cell, how, up, seed in ((16, .6, 5, 890), (8, .4, 9, 891)):
                n = noise((h * 3, w + cell * 2), cell, seed)[:, :w]
                n = n * np.linspace(0, 1, w)[None] + np.roll(n, w // 2, 1) * np.linspace(1, 0, w)[None]
                base += how * np.roll(n, -i * up, 0)[:h]
            height = h * (.25, .62, .92, 1, .94, .8, .6, .35)[i]
            up = (h - 1 - y) / max(1, height)
            body = (base > .30 + .52 * up ** 1.2 + .25 * max(0, life - .5)) & (up < 1)
            round_ = np.concatenate([body[:, -20:], body, body[:, :20]], 1)  # the next piece goes on where this one ends
            round_ = np.concatenate([round_, np.repeat(round_[-1:], 20, 0)])
            level = tones(round_, 18 - 9 * life)[:h, 20:-20]
        else:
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

def thrust(element, frames=6, w=176, h=56):
    """A blade driven straight ahead, which is to the right."""
    out = []
    y, x = np.mgrid[0:h, 0:w]
    c = (h - 1) / 2
    for i in range(frames):
        r = np.random.default_rng(900 + i)
        level = np.full((h, w), CLEAR)
        tip = w * (.62, .97, 1, 1, 1, 1)[i] - 2
        tail = w * (0, .04, .12, .34, .58, .8)[i]
        along = np.clip((x - tail) / max(1, tip - tail), 0, 1)
        left = (1, 1, .85, .6, .4, .22)[i]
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
            body = (x > tail) & (x < tip) & (np.abs(y - c) < half * .42)
            level = np.minimum(tones(body, 4), 3)
            if i < frames - 1:
                bolt(level, (c, tail), (c, tip), r, .05, .3, 2)
                for k in range(2 if i < 3 else 1):
                    bolt(level, (c + r.uniform(-6, 6), tail), (c, tip), r, .3, .5, 2 if i < 3 else 1)
                if i in (1, 2, 3):  # it bursts at the point
                    for a in np.linspace(-2.4, 2.4, 6):
                        bolt(level, (c, tip - 8), (c + math.sin(a) * 22, tip - 8 + math.cos(a) * 16), r, .3, 0, 1)
        out.append(level)
    return out


def flame(frames=8, w=36, h=52):
    """One tongue of fire that burns on and on: after the last frame comes the first."""
    out = []
    y, x = np.mgrid[0:h, 0:w]
    up = (h - 1 - y) / (h - 1)
    c = (w - 1) / 2
    for i in range(frames):
        a = math.tau * i / frames
        high = .82 + .14 * math.sin(a)
        level = np.full((h, w), CLEAR)
        for x0, tall, half, turn in ((0, 1, 10.5, 0), (-9, .52, 6, 2.1), (9, .62, 6, 4.0)):
            t = up / (high * tall * (1 + .12 * math.sin(a * 2 + turn)))
            middle = c + x0 + 4.2 * np.sin(up * 6.5 - a + turn) * np.clip(t, 0, 1)
            wide = half * np.clip(1 - t, 0, 1) ** .8 * np.minimum(1, .55 + t * 3)
            level = np.maximum(level, tones((np.abs(x - middle) < wide) & (t < 1), 8))
        # And sparks that rise off it.
        for k in range(3):
            t = (i / frames + k / 3) % 1
            sparks(level, [((1 - (.55 + .45 * t)) * (h - 2), c + 9 * math.sin(k * 2.4 + 3 * t), 2 if t < .5 else 1)], 2 if t < .5 else 1)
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
            for wide, off in ((3, 5), (1, 12), (1, 12))[:3 if i < 3 else 1 if i > 3 else 2]:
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


def pictures():
    """Name -> frames in colour."""
    whole = Image.open(HERE / "given/wide_slash.png").convert("RGBA")
    made = {"wide_slash": [np.asarray(whole)]}
    colour = {"fire": FIRE, "lightning": LIGHTNING}
    for e in ("fire", "lightning"):
        for name, frames in (("wide_slash", crescent("wide_slash_fire", 8, e, (112, 112), 860)), ("slash", crescent("slash_fire", 6, e, (112, 84), 865)),
                             ("finisher", finisher_fire() if e == "fire" else finisher_lightning()), ("counter", counter(e)), ("ring", ring(e)), ("trail", trail(e))):
            made[f"{name}_{e}"] = [paint(f, colour[e]) for f in frames]
        for name, draw in (("thrust", thrust), ("blade", blade), ("burst", burst)):
            made[f"{name}_{e}"] = [paint(f, colour[e]) for f in draw(e)]
    for name, frames in (("flame_fire", flame()), ("pillar_fire", pillar()), ("bolt_lightning", beam()), ("shock_lightning", shock())):
        made[name] = [paint(f, colour[name.split("_")[1]]) for f in frames]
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
