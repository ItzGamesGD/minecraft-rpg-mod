"""Fire as it moves in the world (decision 0103): hot air rises, curls, tears apart and cools. All of it is reckoned cell by cell
and moment by moment, and only then painted: white-yellow where it is hottest, red and half clear where it goes out.

Only used by build.py. Needs numpy.
"""
from __future__ import annotations

import numpy as np

# How hot, and what colour it has there: red, green, blue, and how much of it hides what is behind.
GLOWS = ((0, (190, 40, 4, 0)), (.06, (196, 42, 4, 40)), (.17, (212, 54, 8, 132)), (.3, (240, 88, 14, 196)), (.45, (255, 128, 26, 230)),
         (.62, (255, 174, 52, 246)), (.8, (255, 216, 108, 252)), (1, (255, 246, 196, 255)))


def painted(heat, foot=0., round_=False):
    """Heat from 0 to 1 into colours. `foot`: over so many texels it only begins to be seen, or what it stands on would cut it off
    straight. That is more towards its sides, but not of a `round_` one, which goes on there."""
    at = [g[0] for g in GLOWS]
    out = np.stack([np.interp(heat, at, [g[1][c] for g in GLOWS]) for c in range(4)], -1)
    if foot:
        h, w = heat.shape
        up, side = h - 1 - np.arange(h)[:, None], np.arange(w)[None] / (w - 1) * 2 - 1
        high = foot * (1 + .5 * np.sin(np.arange(w)[None] / w * np.pi * 22) if round_ else .7 + 2.4 * side ** 2)
        out[..., 3] *= np.clip((up + .4) / high, 0, 1) ** 1.3
    return out.round().astype(np.uint8)


def smooth(shape, cell, r):
    """Smooth random numbers from 0 to 1 along one line."""
    g = r.random(shape // cell + 3)
    x = np.arange(shape) / cell
    i = x.astype(int)
    f = x - i
    f = f * f * (3 - 2 * f)
    return g[i] * (1 - f) + g[i + 1] * f


def patches(h, w, cell, r):
    """The same all over a picture."""
    up, along = [smooth(h, cell, r) for _ in range(w // cell + 4)], np.arange(w) / cell
    i = along.astype(int)
    f = along - i
    f = f * f * (3 - 2 * f)
    lines = np.stack(up, 1)
    return lines[:, i] * (1 - f) + lines[:, i + 1] * f


class Air:
    """Air in a box that is open at its top and sides. y grows downward, as in a picture."""

    def __init__(self, h, w, round_=False):
        self.h, self.w, self.round = h, w, round_
        self.u, self.v, self.heat, self.press = (np.zeros((h, w)) for _ in range(4))
        self.y, self.x = np.mgrid[0:h, 0:w].astype(float)
        # Beside the box it is cold.
        self.cold = 1 if round_ else np.clip(np.minimum(self.x, w - 1 - self.x) / 5, 0, 1) ** .3

    def _at(self, a, y, x):
        """What is there between the cells."""
        y = np.clip(y, 0, self.h - 1.001)
        x = x % self.w if self.round else np.clip(x, 0, self.w - 1.001)
        i, k = y.astype(int), x.astype(int)
        fy, fx = y - i, x - k
        k2 = (k + 1) % self.w
        return (a[i, k] * (1 - fx) + a[i, k2] * fx) * (1 - fy) + (a[i + 1, k] * (1 - fx) + a[i + 1, k2] * fx) * fy

    def _flows(self, a, dt):
        """Carried along by the air, and corrected once, or every curl would blur away."""
        y, x = self.y - dt * self.v, self.x - dt * self.u
        there = self._at(a, y, x)
        back = self._at(there, self.y + dt * self.v, self.x + dt * self.u)
        better = there + .5 * (a - back)
        near = [self._at(a, y + dy, x + dx) for dy, dx in ((-.5, -.5), (.5, .5), (-.5, .5), (.5, -.5))]
        return np.clip(better, np.minimum.reduce(near), np.maximum.reduce(near))

    def _side(self, a, axis, way):
        """The neighbour of every cell. Beyond the box the air is as at its edge."""
        if axis == 1 and self.round:
            return np.roll(a, way, 1)
        out = np.roll(a, way, axis)
        edge = [slice(None), slice(None)]
        edge[axis] = 0 if way == 1 else -1
        out[tuple(edge)] = a[tuple(edge)]
        return out

    def step(self, dt, lift, curl, cools, drag, rises=0., gathers=0.):
        """`cools`: how fast, in every cell. `rises`: how fast all the air goes up, and `gathers` how strongly it is drawn in from both sides, more the higher it is: that makes the tongues pointed."""
        own = self.u, self.v
        self.v = self.v - rises
        if gathers:
            self.u = self.u - gathers * (self.x - (self.w - 1) / 2) * (1.15 - self.y / self.h)
        u, v, heat = self._flows(own[0], dt), self._flows(own[1], dt), self._flows(self.heat, dt)
        # Where it turns it goes on turning.
        spin = (self._side(v, 1, -1) - self._side(v, 1, 1) - self._side(u, 0, -1) + self._side(u, 0, 1)) / 2
        size = np.abs(spin)
        gy, gx = (self._side(size, 0, -1) - self._side(size, 0, 1)) / 2, (self._side(size, 1, -1) - self._side(size, 1, 1)) / 2
        far = np.sqrt(gy * gy + gx * gx) + 1e-5
        u = (u + dt * curl * gy / far * spin) * (1 - drag)
        v = (v - dt * curl * gx / far * spin - dt * lift * heat) * (1 - drag)
        # Air does not pile up anywhere.
        div = (self._side(u, 1, -1) - self._side(u, 1, 1) + self._side(v, 0, -1) - self._side(v, 0, 1)) / 2
        p = self.press
        for _ in range(26):
            p = (self._side(p, 1, 1) + self._side(p, 1, -1) + self._side(p, 0, 1) + self._side(p, 0, -1) - div) / 4
            p[0] = 0
        self.press = p
        self.u = u - (self._side(p, 1, -1) - self._side(p, 1, 1)) / 2
        self.v = v - (self._side(p, 0, -1) - self._side(p, 0, 1)) / 2
        # What is hottest cools the fastest, and what is hardly warm goes out.
        self.heat = np.clip(heat - dt * cools * (.45 + .55 * heat), 0, 1) * self.cold


# Beside and above what is painted there is air as well.
BESIDE, ABOVE = 14, 12


def burns(h, w, spots, frames, seed, every=2, lift=.34, curl=.5, cools=.1, drag=.07, rises=.9, gathers=.012, wild=.35, first=60, round_=False, fades=None):
    """A fire that burns on and on: after its last frame comes its first again.

    `spots`: where along the ground it stands, how wide, and how hot it is there. All of it flickers by itself. `wild`: how much
    the air is stirred. `fades`: how hot it still is in each frame, for one that burns only once.
    """
    r = np.random.default_rng(seed)
    beside = 0 if round_ else BESIDE
    air = Air(h + ABOVE, w + 2 * beside, round_)
    flick, sway = [smooth(2048, 5, r) for _ in spots], [smooth(2048, 9, r) for _ in spots]
    # Here it cools sooner than there, or a dying fire would be a wall.
    rough = cools * (.45 + 1.1 * np.concatenate([patches(air.h, air.w, 9, r)] * 2))
    seen = []
    for n in range(first + 2 * frames * every):
        grain = smooth(air.w, 6, r)
        air.u += wild * (smooth(air.h, 9, r)[:, None] - .5) * (.4 + 1.2 * smooth(air.w, 11, r)[None]) * np.sign(np.sin(air.x / 7 + n * 1.7))
        gone = 1 if fades is None else np.interp((n - first) / every, range(len(fades)), fades)
        for k, (at, half, hot) in enumerate(spots):
            off = np.abs(air.x - beside - at - (sway[k][n] - .5) * half)
            if round_:
                off = np.minimum(off, w - off)
            there = np.clip(1.3 - off / (half * (.5 + .8 * flick[k][n])), 0, 1) * (air.y > air.h - 5) * hot * gone
            air.heat = np.maximum(air.heat, there * (.7 + .5 * grain))
        at = int(n * (1 + rises)) % air.h
        air.step(1, lift, curl, rough[at:at + air.h] * (1 + 2.2 * (1 - gone)), drag, rises, gathers)
        if n >= first and (n - first) % every == 0:
            seen.append(air.heat[ABOVE:, beside:beside + w].copy())
    if fades is not None:
        return seen[:frames]
    # Its end turns into its beginning.
    return [seen[i + frames] * (1 - i / frames) + seen[i] * (i / frames) for i in range(frames)]
