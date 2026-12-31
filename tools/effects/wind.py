"""Wind (decision 0103): long strokes of moving air, thick where they are strong and lost at their ends, half clear all of them.

Only used by build.py. Needs numpy.
"""
from __future__ import annotations

import math

import numpy as np

from ink import CLEAR, WIND, given, inner, noise, polar, rgb

# How strong the air is for each tone; between two of them it is mixed.
AT = (0, .3, .52, .74, 1)
# In so many steps it gets clearer and clearer, the last of them nothing at all.
STEPS = 9


def painted(air):
    """How strong it is, from 0 to 1, into colours."""
    air = np.round(np.clip(air, 0, 1) * STEPS) / STEPS
    out = np.zeros(air.shape + (4,), np.uint8)
    for k in range(3):
        out[..., k] = np.interp(air, AT, [rgb(tone)[k] for tone in WIND])
    out[..., 3] = 255 * np.clip(1.45 * air, 0, 1) ** .9
    out[air <= 0] = 0
    return out


def stroke(air, way, half, strength=1., fro=0., to=1., head=.7):
    """One stroke of a brush along `way`, which gives a spot (y, x) for every t from 0 to 1. It is thickest at `head`."""
    if to <= fro:
        return
    a, b = np.array(way(fro)), np.array(way(to))
    n = int(max(12, np.hypot(*(np.array(way((fro + to) / 2)) - a)) + np.hypot(*(b - np.array(way((fro + to) / 2)))))) * 2
    h, w = air.shape
    for k in range(n + 1):
        s = k / n
        thick = half * ((s / head) ** .8 if s < head else ((1 - s) / (1 - head)) ** .7)
        y, x = way(fro + (to - fro) * s)
        r = int(thick + 2)
        y0, y1, x0, x1 = max(0, int(y) - r), min(h, int(y) + r + 2), max(0, int(x) - r), min(w, int(x) + r + 2)
        if y0 >= y1 or x0 >= x1:
            continue
        yy, xx = np.mgrid[y0:y1, x0:x1]
        near = 1.35 * (1 - np.hypot(yy - y, xx - x) / (thick + .55))
        air[y0:y1, x0:x1] = np.maximum(air[y0:y1, x0:x1], strength * np.clip(near, 0, 1))


def arc(c, far, fro, to, out=0., squash=1.):
    """Around c, from one angle to another, and `out` texels farther out at its end."""
    return lambda t: (c[0] + math.sin(fro + (to - fro) * t) * (far + out * t) * squash, c[1] + math.cos(fro + (to - fro) * t) * (far + out * t))


def smooth(values, wide):
    """Each one the mean of those around it."""
    k = np.hanning(2 * wide + 3)[1:-1]
    return np.convolve(np.pad(values, wide, mode="edge"), k / k.sum(), "valid")


def crescent(name, frames, middle, seed):
    """As large as the given shape at each moment, but made of streaks of air that run along the way of the blade and part from it."""
    out = []
    shapes = given(name, frames)
    turn = 1 if name == "slash_fire" else -1  # against the way of the blade
    r = np.random.default_rng(seed)
    grain = np.clip(noise((512, 720), 3, seed) * .6 + noise((512, 720), 7, seed + 1) * .6 - .1, 0, 1)
    parts = [(r.random(), r.uniform(26, 70), r.uniform(-1, .25), r.uniform(1, 2.3), r.uniform(.6, 1)) for _ in range(16)]
    last = None
    for i, f in enumerate(shapes):
        mask, life = f > CLEAR, i / (frames - 1)
        far, angle = polar(f.shape, middle)
        degrees = np.degrees(angle)
        bins = np.round(degrees).astype(int)
        here = np.array([a for a in range(-180, 181) if (mask & (bins == a)).sum() > 2])
        # Its last moment is too little to go by.
        if i == frames - 1 and last is not None:
            here, rim, root = last
        else:
            rim = smooth(np.array([far[mask & (bins == a)].max() for a in here]), 12)
            root = smooth(np.array([far[mask & (bins == a)].min() for a in here]), 12)
            last = here, rim, root
        lo, hi = here.min(), here.max()
        # 0 where the blade is now, 1 where it began.
        along = np.clip((degrees - lo) / (hi - lo), 0, 1) if turn == 1 else np.clip((hi - degrees) / (hi - lo), 0, 1)
        within = (degrees >= lo) & (degrees <= hi)
        outer, inside = np.interp(degrees, here, rim) - 1, np.interp(degrees, here, root)
        deep = (outer - far) / np.maximum(1.15 * (outer - inside), 6)
        left = 1 - .75 * life ** 1.6
        # The nearer to its rim the thicker, and at both ends it runs out into a point.
        ends = np.clip(along / .07, 0, 1) ** .7 * np.clip((1 - along) / (.45 + .3 * life), 0, 1) ** .8
        streaks = grain[np.clip(far * 2.1, 0, 511).astype(int), np.clip((degrees + 180) * .32, 0, 719).astype(int)]
        body = np.clip(1.08 - deep, 0, 1) ** (.55 + 1.2 * life) * (.42 + 1.05 * np.clip(streaks - .2 - .3 * life, 0, 1))
        air = np.where(within & (deep >= 0) & (deep <= 1), .95 * body * ends * left, 0)
        # The edge itself.
        edge = np.clip(1.5 - np.abs(far - outer + 1) / (1.15 * (1 - .4 * life)), 0, 1)
        air = np.maximum(air, np.where(within, edge * np.clip(ends * 1.6, 0, 1) * (1 - life ** 2.4), 0))
        for at, long, off, half, strength in parts:
            a = lo + (hi - lo) * at if turn == 1 else hi - (hi - lo) * at
            if at > .8 or life == 1:
                continue
            until = min(long, abs((hi if turn == 1 else lo) - a) + 14)
            begins = np.interp(a, here, rim) - 2 if off > -.4 else np.interp(a, here, rim) * .5 + np.interp(a, here, root) * .5
            stroke(air, arc(middle, begins, math.radians(a), math.radians(a + turn * until), off * (13 + 12 * life) if off < 0 else off * 14), half * (1 - .45 * life), strength * (1 - .75 * life), head=.25)
        y, x = np.mgrid[0:f.shape[0], 0:f.shape[1]]
        out.append(air * np.clip(np.minimum(np.minimum(x, f.shape[1] - 1 - x), np.minimum(y, f.shape[0] - 1 - y)) / 7, 0, 1))
    return out


def swirl(air, c, reach, turned, arms, half, long, strength, start=.35, squash=1.):
    """Arms that wind outward around c."""
    for k in range(arms):
        a = turned + math.tau * k / arms
        stroke(air, arc(c, reach * start, a - long, a, reach * (1 - start), squash), half, strength, head=.72)


def finisher(frames=8, size=112):
    out = []
    c = ((size - 1) / 2,) * 2
    for i in range(frames):
        life = i / (frames - 1)
        air = np.zeros((size, size))
        reach = size / 2 * (.35 + .6 * (1 - (1 - life) ** 2.4)) - 2
        left = 1 - life ** 2.2
        swirl(air, c, reach, .55 * i, 3, 7.5 * left + .8, 2.1, 1 * left + .15, .2 + .5 * life)
        swirl(air, c, reach * .82, .55 * i + .8, 4, 3 * left + .6, 1.5, .9 * left + .1, .3 + .45 * life)
        if i < 3:
            far, _ = polar((size, size))
            air = np.maximum(air, np.clip(1.5 * (1 - far / (15 - 4 * i)), 0, 1))
        out.append(air)
    return out


def counter(frames=7, size=96):
    out = []
    c = (size - 1) / 2
    for i in range(frames):
        air = np.zeros((size, size))
        for n, a in enumerate((math.pi / 4, -math.pi / 4)):
            t = i - n * .8
            if t < 0:
                continue
            head, tail, left = min(1, .6 + .3 * t), max(0, (t - 2) / 5), max(.1, 1 - max(0, t - 1.5) / 4.6)
            for off, half, bend in ((0, 5, 5), (-6, 2.2, 9), (6, 1.8, 2), (-11, 1.2, 12)):
                def way(s, a=a, off=off, bend=bend):
                    along, across = (s - .5) * 92, off - bend * math.cos((s - .5) * math.pi) + bend / 2
                    return c + math.sin(a) * along + math.cos(a) * across, c + math.cos(a) * along - math.sin(a) * across
                stroke(air, way, half * left, left if off == 0 else .8 * left, tail, head, .6)
        out.append(air)
    return out


def ring(frames=8, size=256):
    out = []
    c = ((size - 1) / 2,) * 2
    r = np.random.default_rng(1200)
    arms = [(r.uniform(0, math.tau), r.uniform(.8, 1.9), r.uniform(-24, 0), r.uniform(1.6, 6.5), r.uniform(.6, 1)) for _ in range(26)]
    for i in range(frames):
        life = i / (frames - 1)
        air = np.zeros((size, size))
        edge = size / 2 * (.4 + .54 * (1 - (1 - life) ** 2.2))
        left = 1 - .85 * life ** 1.5
        for a, long, off, half, strength in arms:
            stroke(air, arc(c, edge + off * (1 - .3 * life) - 12, a + .5 * i - long, a + .5 * i, 11), half * left + .4, strength * left, head=.7)
        out.append(air)
    return out


def trail(frames=8, w=128, h=64):
    """Threads of air along the way of a dash, the left end of a piece meeting the right one of the next."""
    out = []
    r = np.random.default_rng(1210)
    threads = [(r.uniform(.14, .86) * h, r.uniform(0, w), r.uniform(50, 105), r.uniform(1, 3.4), r.uniform(1.5, 5), r.uniform(0, math.tau), r.uniform(.55, 1)) for _ in range(15)]
    for i in range(frames):
        wide = np.zeros((h, 3 * w))
        left = (.7, 1, 1, .9, .72, .52, .32, .12)[i]
        for at, x0, long, half, waves, off, strength in threads:
            for piece in range(4):
                stroke(wide, lambda t, at=at, x=x0 + w * (piece - .5) + 6 * i, long=long, waves=waves, off=off: (at + waves * math.sin(4 * t + off), x + long * t), half * (.5 + .5 * left), strength * left, head=.6)
        out.append(wide[:, w:2 * w])
    return out


def rush(frames=8, w=176, h=40):
    out = []
    r = np.random.default_rng(1220)
    lanes = [(r.uniform(.12, .88) * h, r.uniform(0, .3), r.uniform(.6, .98), r.uniform(1.2, 2.6), r.uniform(1, 3), r.uniform(0, math.tau)) for _ in range(10)] + [(h / 2, 0, 1, 4.6, .8, 0)]
    for i in range(frames):
        gone = i / (frames - 1)
        air = np.zeros((h, w))
        for at, a, b, half, wave, off in lanes:
            stroke(air, lambda t, at=at, wave=wave, off=off: (at + wave * math.sin(7 * t + off - .8 * i), t * (w - 2)), half * (1 - .5 * gone), 1 - .55 * gone, a + (b - a) * max(0, gone - .2) * 1.2, min(b, .5 + a + .3 * i), .65)
        out.append(air)
    return out


def blade(frames=3, w=144, h=72):
    """A crescent of air that flies ahead, which is up: sharp in front, and torn into threads behind."""
    out = []
    c = (w - 1) / 2
    y, x = np.mgrid[0:h, 0:w]
    s = (x - c) / (w / 2 - 3)
    r = np.random.default_rng(1235)
    grain = noise((64, w + 8), 4, 1236)
    threads = [(r.choice((-1, 1)), r.uniform(.05, .5), r.uniform(.7, 1.1), r.uniform(7, 24), r.uniform(1, 2.4), r.uniform(.5, .9)) for _ in range(13)]
    for i in range(frames):
        left = (1, .72, .4)[i]
        front = 4 + 3 * i + 44 * np.abs(s) ** 2.2
        thick = (19 + 3 * i) * np.clip(1 - s ** 2, 0, 1) ** .75 + .1
        deep = (y - front) / thick
        torn = grain[np.clip(deep * 20, 0, 60).astype(int), x]
        air = np.where((np.abs(s) < 1) & (deep >= 0) & (deep <= 1), left * np.clip(1.05 - deep, 0, 1) ** 1.2 * (.55 + .6 * torn), 0)
        air = np.maximum(air, np.where(np.abs(s) < 1, np.clip(1.6 - np.abs(y - front - 1) / 1.5, 0, 1) * min(1, 1.15 * left) * np.clip((1 - np.abs(s)) / .12, 0, 1), 0))
        for side, fro, to, off, half, strength in threads:
            # Along the front, farther and farther behind it.
            stroke(air, lambda t: (4 + 3 * i + 44 * (fro + (to - fro) * t) ** 2.2 + 3 + off * (1 - t) + 4 * i, c + side * (fro + (to - fro) * t) * (w / 2 - 4)), half * left, strength * left, head=.4)
        out.append(air * np.clip((h - 1 - y) / 8, 0, 1))
    return out


def burst(frames=7, size=96):
    out = []
    c = ((size - 1) / 2,) * 2
    for i in range(frames):
        life = i / (frames - 1)
        air = np.zeros((size, size))
        reach, left = size / 2 * (.35 + .6 * (1 - (1 - life) ** 2.2)) - 1, 1 - life ** 1.6
        swirl(air, c, reach, 1 + .4 * i, 6, 4.2 * left + .6, 1.1, left + .12, .25 + .5 * life)
        swirl(air, c, reach * .7, .4 * i, 5, 2 * left + .5, .9, .8 * left + .1, .4 + .3 * life)
        out.append(air)
    return out


def gust(kinds=3, w=256, h=32):
    """Threads of moving air, one kind under the other, each meeting itself at its ends."""
    out = []
    y, x = np.mgrid[0:h, 0:w]
    for k in range(kinds):
        r = np.random.default_rng(1130 + k)
        air = np.zeros((h, w))

        def wavy(turns):
            """From -1 to 1, the same at both ends."""
            return sum(np.sin(math.tau * int(n) * x / w + r.uniform(0, math.tau)) / n ** .6 for n in turns) / sum(n ** -.6 for n in turns)

        # A haze that is torn along its way, and in it a few thin strands that swell and break off.
        fine = noise((h * 3, w + 48), 5, 1140 + k)
        rows = fine[::3, :]
        haze = np.where(x >= w - 48, rows[:, :w] * (w - x) / 48 + np.pad(rows[:, :48], ((0, 0), (w - 48, 0))) * (x - w + 48) / 48, rows[:, :w])
        middle = h * .5 + 2 * wavy((1, 2))
        air = np.clip(1 - np.abs(y - middle) / (h * .4), 0, 1) ** 1.2 * (.1 + .5 * haze) * (.75 + .25 * wavy((1, 3)))
        for at, half, strength in ((r.uniform(.4, .6), 3.4, 1), (r.uniform(.22, .36), 1.7, .85), (r.uniform(.64, .78), 1.9, .8), (r.uniform(.3, .7), 1.2, .95), (r.uniform(.15, .85), .9, .7)):
            swells = np.clip(.42 + .75 * wavy(r.choice((1, 2, 3, 4, 5), 2, replace=False)), 0, 1)
            mid = h * at + 2.6 * wavy((1, 2, 3))
            air = np.maximum(air, strength * swells ** .5 * np.clip(1.25 * (1 - np.abs(y - mid) / np.maximum(half * swells, .01)), 0, 1))
        out.append(painted(air * np.clip(np.minimum(y + 1, h - y) / 3, 0, 1)))
    return [np.concatenate(out, 0)]


def pictures():
    drawn = {"wide_slash": crescent("wide_slash_fire", 8, (112, 112), 1190), "slash": crescent("slash_fire", 6, (112, 84), 1195), "finisher": finisher(), "counter": counter(), "ring": ring(),
             "trail": trail(), "rush": rush(), "blade": blade(), "burst": burst()}
    return {f"{name}_wind": [painted(air) for air in frames] for name, frames in drawn.items()} | {"gust_wind": gust()}
