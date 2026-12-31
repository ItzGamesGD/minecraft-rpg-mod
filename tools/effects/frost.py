"""Ice (decision 0103): clear shards with one bright and one dark side, dust that glitters, and cold air that hangs over the ground.

Only used by build.py. Needs numpy.
"""
from __future__ import annotations

import math

import numpy as np

from ink import CLEAR, ICE, given, inner, noise, paint, polar, rgb, sparks

# The deepest of the ice, below its darkest tone.
DEEP = "#2f78bd"


def shard(level, root, tip, half, bright=1):
    """One crystal from its root to its point, `half` as wide as that where it is widest. Its one side lies in the light."""
    h, w = level.shape
    (y0, x0), (y1, x1) = root, tip
    long = math.hypot(y1 - y0, x1 - x0)
    if long < 1:
        return
    r = int(half + 2)
    a, b, c, d = max(0, int(min(y0, y1)) - r), min(h, int(max(y0, y1)) + r + 2), max(0, int(min(x0, x1)) - r), min(w, int(max(x0, x1)) + r + 2)
    if a >= b or c >= d:
        return
    y, x = np.mgrid[a:b, c:d]
    t = ((y - y0) * (y1 - y0) + (x - x0) * (x1 - x0)) / long ** 2
    side = ((x - x0) * (y1 - y0) - (y - y0) * (x1 - x0)) / long
    wide = np.where(t < .28, half * (.55 + .45 * np.clip(t, 0, 1) / .28), half * np.clip((1 - t) / .72, 0, 1))
    on = (t >= 0) & (t <= 1) & (np.abs(side) <= wide + .3)
    lit = side * bright > wide * .1
    tone = np.where(lit, 3, 1)
    tone = np.where(np.abs(side - .1 * bright * wide) < .7, 4, tone)
    tone = np.where((np.abs(side) > wide - .9) & (half > 1.8), np.where(lit, 2, 0), tone)
    level[a:b, c:d] = np.where(on, tone, level[a:b, c:d])


def facets(shape, many, seed):
    """Cells with straight edges: which one each texel is in, and how far it is from the next."""
    r = np.random.default_rng(seed)
    y, x = np.mgrid[0:shape[0], 0:shape[1]]
    first, second, which = np.full(shape, 1e9), np.full(shape, 1e9), np.zeros(shape, int)
    for n in range(many):
        d = np.hypot(y - r.uniform(0, shape[0]), x - r.uniform(0, shape[1]))
        nearer = d < first
        second = np.where(nearer, first, np.minimum(second, d))
        which = np.where(nearer, n, which)
        first = np.where(nearer, d, first)
    return which, second - first


def icy(mask, many, seed, rim=True):
    """A body of ice: every facet has a tone of its own, and light runs along the edges between them."""
    which, edge = facets(mask.shape, many, seed)
    tone = np.random.default_rng(seed + 1).choice((1, 1, 2, 2, 3), many)
    level = np.where(mask, tone[which], CLEAR)
    level = np.where(mask & (edge < 1.3), 4, level)
    return np.where(mask & (inner(mask) <= 1), 0 if not rim else 4, level)


def dust(level, r, many, spot, tone, big=4):
    for k in range(many):
        sparks(level, [(*spot(r), 1 + (k % big == 0))], tone)


def crescent(name, frames, middle, seed):
    out = []
    shapes = given(name, frames)
    turn = 1 if name == "slash_fire" else -1
    q = np.random.default_rng(seed)
    pegs = [(int(q.integers(-180, 180)), q.uniform(13, 34), q.uniform(18, 48), q.uniform(2.4, 5.5)) for _ in range(74)]
    for i, f in enumerate(shapes):
        mask, life = f > CLEAR, i / (frames - 1)
        far, angle = polar(f.shape, middle)
        level = np.full(f.shape, CLEAR)
        if mask.any() and i < frames - 1:
            bins = np.round(np.degrees(angle)).astype(int)
            here = {a: (far[mask & (bins == a)].max(), far[mask & (bins == a)].min()) for a in np.unique(bins[mask])}
            here = {a: tuple(np.mean([here[b][k] for b in range(a - 7, a + 8) if b in here]) for k in (0, 1)) for a in here}
            body = icy(mask & (inner(mask) > 1), 260, seed + 3)
            if life > .5:
                body = np.where(noise(f.shape, 9, seed + 5) > (life - .5) * 1.7, body, CLEAR)
            # Shards stand off it, all of them laid back against the way of the blade.
            for a, long, lean, half in pegs:
                if a not in here:
                    continue
                rim, inside = here[a]
                root = rim - min(8, (rim - inside) * .6)
                b = math.radians(a + turn * lean * .35)
                long = long * (1 - .45 * life) * min(1, (rim - inside) / 10 + .3)
                b0, tip = math.radians(a), rim + long * .8
                # None of them ends beyond the picture.
                while tip > root and not (2 < middle[0] + math.sin(b) * tip < f.shape[0] - 3 and 2 < middle[1] + math.cos(b) * tip < f.shape[1] - 3):
                    tip -= 2
                shard(level, (middle[0] + math.sin(b0) * root, middle[1] + math.cos(b0) * root), (middle[0] + math.sin(b) * tip, middle[1] + math.cos(b) * tip), half * (1 - .5 * life), turn)
            level = np.where(body > CLEAR, body, level)
        r = np.random.default_rng(seed + 10 + i)
        if mask.any():
            on = np.argwhere(mask)
            ys, xs = on[r.integers(0, len(on), 46)].T
            for k, (y, x) in enumerate(zip(ys, xs)):
                push = 1 + r.uniform(-.1, .22)
                sparks(level, [(middle[0] + (y - middle[0]) * push + 5 * life, middle[1] + (x - middle[1]) * push, 1 + (k % 5 == 0))], 4 if life < .6 else 2)
        out.append(level)
    return out


def star(level, c, start, reach, many, half, seed, spread=.35):
    """Shards all around c, from so far out to so far."""
    q = np.random.default_rng(seed)
    for k in range(many):
        a, far, thick = math.tau * (k + q.uniform(-spread, spread)) / many, q.uniform(.6, 1), half * q.uniform(.7, 1.2)
        if reach * far <= start:
            continue
        shard(level, (c + math.sin(a) * start, c + math.cos(a) * start), (c + math.sin(a) * reach * far, c + math.cos(a) * reach * far), thick, 1 if k % 2 else -1)


def splinters(level, c, reach, life, many, seed, big=6.):
    """Pieces that have come loose and fly on outward, turning as they go."""
    q = np.random.default_rng(seed)
    for k in range(many):
        a, far, long, turn = q.uniform(0, math.tau), q.uniform(.45, 1) * reach, q.uniform(.4, 1) * big * (1.1 - .7 * life), q.uniform(0, 6) + 4 * life
        y, x = c + math.sin(a) * far, c + math.cos(a) * far + 0
        shard(level, (y - math.sin(turn) * long, x - math.cos(turn) * long), (y + math.sin(turn) * long, x + math.cos(turn) * long), long * .42, 1 if k % 2 else -1)


def finisher(frames=8, size=112):
    out = []
    c = (size - 1) / 2
    far, _ = polar((size, size))
    for i in range(frames):
        life = i / (frames - 1)
        level = np.full((size, size), CLEAR)
        if i < 5:
            star(level, c, 0, c * (.42, .82, 1, 1, .97)[i], 11, 8.5 * (1, 1, 1, .9, .6)[i], 1300)
            star(level, c, 0, c * (.3, .55, .66, .62, .5)[i], 8, 6 * (1, 1, 1, .8, .6)[i], 1301)
        if i > 2:
            splinters(level, c, c * (.5 + .5 * life), life, 24, 1302, 9)
        heart = (9, 14, 11, 6, 0, 0, 0, 0)[i]
        level = np.where(far < heart, 4, level)
        dust(level, np.random.default_rng(1305 + i), 30, lambda r: (c + r.normal(0, c * .5), c + r.normal(0, c * .5)), 4 if i < 5 else 2)
        out.append(level)
    return out


def counter(frames=7, size=96):
    out = []
    c = (size - 1) / 2
    y, x = np.mgrid[0:size, 0:size]
    for i in range(frames):
        level = np.full((size, size), CLEAR)
        for n, a in enumerate((math.pi / 4, -math.pi / 4)):
            t = i - n * .8
            if t < 0:
                continue
            left = max(0, 1 - max(0, t - 2) / 4.4)
            head, tail = 46 * min(1, .35 + t * .4), -46 if t < 3 else -46 + (t - 3) * 14
            along, across = (x - c) * math.cos(a) + (y - c) * math.sin(a), -(x - c) * math.sin(a) + (y - c) * math.cos(a)
            q = np.random.default_rng(1310 + n)
            for k in range(13):
                at, way = q.uniform(-38, 34), (-1, 1)[k % 2]
                if tail < at < head - 6:
                    p = (c + math.sin(a) * at, c + math.cos(a) * at)
                    b = a + way * q.uniform(.45, .9)
                    long = q.uniform(10, 20) * left
                    shard(level, p, (p[0] + math.sin(b) * long, p[1] + math.cos(b) * long), 3 * left, way)
            wide = 6.5 * left * np.clip(1 - (np.abs(along) / 47) ** 1.7, 0, 1)
            cut = (along > tail) & (along < head) & (np.abs(across) < wide)
            level = np.where(cut, np.where(across > 0, 3, 2), level)
            level = np.where(cut & (np.abs(across) < 1 + wide * .16), 4, level)
        dust(level, np.random.default_rng(1315 + i), 22, lambda r: (c + r.normal(0, 8 + 5 * i), c + r.normal(0, 8 + 5 * i)), 3 if i < 5 else 1)
        out.append(level)
    return out


def ring(frames=8, size=256):
    """Shards that stand up out of the ground in a ring that runs outward."""
    out = []
    c = (size - 1) / 2
    far, _ = polar((size, size))
    q = np.random.default_rng(1320)
    pegs = [(math.tau * (k + q.uniform(-.4, .4)) / 46, q.uniform(.7, 1.15), q.uniform(3, 6.5), q.uniform(-.35, .35), q.uniform(-13, 5)) for k in range(46)]
    for i in range(frames):
        life = i / (frames - 1)
        level = np.full((size, size), CLEAR)
        edge = c * (.36 + .46 * (1 - (1 - life) ** 2.2))
        left = (1, 1, 1, .95, .82, .62, .38, .16)[i]
        rime = (np.abs(far - edge) < 9 * left) & (noise((size, size), 6, 1321) > .3 + .4 * life)
        level = np.where(rime, np.where(noise((size, size), 4, 1322) > .55, 2, 1), level)
        for a, long, half, lean, off in pegs:
            root = edge + off
            tip = root + 38 * long * left
            shard(level, (c + math.sin(a) * root, c + math.cos(a) * root), (c + math.sin(a + lean * .22) * min(tip, c), c + math.cos(a + lean * .22) * min(tip, c)), half * (.4 + .6 * left), 1 if lean > 0 else -1)
        def spot(r):
            a, s = r.uniform(0, math.tau), edge + r.uniform(-10, 34)
            return c + math.sin(a) * s, c + math.cos(a) * s
        dust(level, np.random.default_rng(1325 + i), 60, spot, 4 if life < .5 else 2)
        out.append(level)
    return out


def trail(frames=8, w=128, h=64):
    """Ice that has shot up along the way of a dash, its left end meeting the right one of the next piece."""
    out = []
    q = np.random.default_rng(1330)
    pegs = sorted(((q.uniform(0, w), q.uniform(14, 42), q.uniform(2.2, 5), q.uniform(-7, 12)) for _ in range(30)), key=lambda p: -p[1])
    for i in range(frames):
        wide = np.full((h, 3 * w), CLEAR)
        up = (.6, 1, 1, .95, .8, .6, .36, .14)[i]
        for x, high, half, lean in pegs:
            for piece in range(3):
                shard(wide, (h, x + w * piece), (h - high * up, x + w * piece + lean * up), half * (.5 + .5 * up), 1 if lean > 0 else -1)
        level = wide[:, w:2 * w]
        dust(level, np.random.default_rng(1331 + i), 16, lambda r: (h - r.uniform(2, 46), r.uniform(0, w)), 4 if i < 4 else 2)
        out.append(level)
    return out


def thrust(frames=8, w=176, h=56):
    """A lance of ice straight ahead, which is to the right."""
    out = []
    c = (h - 1) / 2
    for i in range(frames):
        level = np.full((h, w), CLEAR)
        tip, tail = w * (.7, 1, 1, 1, 1, 1, 1, 1)[i] - 2, w * (0, 0, .04, .1, .2, .36, .56, .78)[i]
        left = (1, 1.1, 1.1, 1, .8, .6, .4, .2)[i]
        q = np.random.default_rng(1340)
        for k in range(18):
            at, way, long = q.uniform(.04, .8), (-1, 1)[k % 2], q.uniform(12, 24) * left
            x0 = tail + (tip - tail) * at
            # They lie along the lance, their points behind.
            shard(level, (c + way * 2, x0), (c + way * long * .85, x0 - long * 1.1), 3.4 * left, way)
        shard(level, (c, tail), (c, tip), 8.5 * left)
        if i > 3:
            for k in range(12):
                x0, y0, long = q.uniform(tail * .5, tip), c + q.normal(0, 13), q.uniform(3, 6)
                shard(level, (y0, x0), (y0 + q.uniform(-4, 4), x0 + long), 1.8, 1)
        dust(level, np.random.default_rng(1341 + i), 26, lambda r: (c + r.normal(0, 10), r.uniform(tail * .7, tip)), 4 if i < 4 else 2)
        out.append(level)
    return out


def rush(frames=8, w=176, h=40):
    out = []
    q = np.random.default_rng(1350)
    lanes = [(q.uniform(.12, .88) * h, q.uniform(0, .4), q.uniform(.55, .98), q.uniform(1, 2.4)) for _ in range(11)] + [(h * .5, 0, 1, 4.6)]
    for i in range(frames):
        gone = i / (frames - 1)
        level = np.full((h, w), CLEAR)
        for at, a, b, half in lanes:
            head, tail = w * min(b, .45 + a + .3 * i), w * (a + (b - a) * max(0, gone - .22) * 1.28)
            if head - tail > 5:
                shard(level, (at, tail), (at, head), half * (1 - .5 * gone))
        dust(level, np.random.default_rng(1351 + i), 20, lambda r: (r.uniform(2, h - 3), r.uniform(gone * .6, 1) * w), 4 if i < 4 else 2)
        out.append(level)
    return out


def blade(frames=3, w=144, h=72):
    """A crescent of ice that flies ahead, which is up."""
    out = []
    y, x = np.mgrid[0:h, 0:w]
    c = (w - 1) / 2
    for i in range(frames):
        side = np.abs(x - c) / (w / 2)
        front, thick = 5 + 50 * side ** 2 + 3 * i, np.clip(1 - side ** 2.4, 0, 1) * (17, 11, 6)[i]
        level = np.full((h, w), CLEAR)
        q = np.random.default_rng(1360)
        for k in range(26):
            s = q.uniform(-.86, .86)
            y0, x0, long = 5 + 50 * s ** 2 + (12, 8, 5)[i], c + s * w / 2, q.uniform(10, 26) * (1, .7, .45)[i]
            shard(level, (y0, x0), (y0 + long, x0 + s * 10 + q.uniform(-4, 4)), q.uniform(2, 4) * (1, .8, .6)[i], 1 if s > 0 else -1)
        body = (y > front) & (y < front + thick)
        if i:
            body &= noise((h, w), 8, 1361) > .2 + .16 * i
        ice = icy(body, 70, 1362)
        level = np.where(ice > CLEAR, ice, level)
        dust(level, np.random.default_rng(1364 + i), 16, lambda r: (r.uniform(6, h - 4), r.uniform(4, w - 6)), 3)
        out.append(level)
    return out


def burst(frames=7, size=96):
    out = []
    c = (size - 1) / 2
    far, _ = polar((size, size))
    for i in range(frames):
        life = i / (frames - 1)
        level = np.full((size, size), CLEAR)
        if i < 3:
            star(level, c, 0, c * (.4, .72, .8)[i], 9, 6.5 * (1, 1, .7)[i], 1370)
        if i > 0:
            splinters(level, c, c * (.4 + .56 * life), life, 26, 1371, 7.5)
        if i < 2:
            level = np.where(far < (7, 10)[i], 4, level)
        dust(level, np.random.default_rng(1372 + i), 24, lambda r: (c + r.normal(0, c * .4 * (1 + life)), c + r.normal(0, c * .4 * (1 + life))), 4 if i < 4 else 2)
        out.append(level)
    return out


def clear(level, clears):
    """Painted, and so much of each tone hides what is behind it."""
    out = paint(level, ICE)
    for tone, how in enumerate(clears):
        out[level == tone, 3] = how
    return out


def crystal(kinds=3, w=24, h=64):
    """The skin of one side of a spike of ice, from its foot below to its point: rime below, clear and deep above, light along its edges."""
    out = []
    tones = np.array([rgb(DEEP)] + [rgb(t) for t in ICE], float)
    for k in range(kinds):
        which, edge = facets((h, w), 9, 1380 + 3 * k)
        shade = np.random.default_rng(1381 + 3 * k).uniform(-.7, .9, 9)[which]
        y, x = np.mgrid[0:h, 0:w]
        up = 1 - y / (h - 1)
        n = noise((h, w), 4, 1382 + 3 * k)
        # Brightest at its foot, where it is rime, and again at its point.
        v = 1.6 + shade + 2.6 * np.clip(1 - up * 4.2, 0, 1) + 2.2 * np.clip(up - .72, 0, 1) / .28 + (n - .5) * .8
        v = np.where(edge < 1.1, v + 1.5, v)
        v = np.where((x < 1) | (x > w - 2), np.maximum(v, 4.4), v)
        level = np.clip(np.round(v), 0, 5).astype(int)
        picture = np.zeros((h, w, 4), np.uint8)
        picture[..., :3] = tones[level]
        picture[..., 3] = np.choose(level, (205, 212, 220, 232, 245, 255))
        out.append(picture)
    return out


def sheet(kinds=4, frames=3, size=64):
    """Ice on the ground, seen from above: clear in the middle, cracked, with a rim of rime. Now and then it glitters."""
    out = []
    far, angle = polar((size, size))
    for k in range(kinds):
        r = np.random.default_rng(1400 + 10 * k)
        edge = size / 2 * (.74 + .13 * np.sin(angle * 3 + r.uniform(0, 6)) + .3 * (noise((size, size), 9, 1401 + 10 * k) - .5))
        which, crack = facets((size, size), 11, 1402 + 10 * k)
        body = far < np.minimum(edge, size / 2 - 1)
        deep = edge - far
        shade = r.uniform(0, 1, 11)[which]
        glints = [(r.uniform(.2, .8) * size, r.uniform(.2, .8) * size, int(r.integers(0, frames))) for _ in range(9)]
        for i in range(frames):
            level = np.where(body, np.where(shade > .6, 1, 0), CLEAR)
            level = np.where(body & (crack < 1.2), 3, level)
            level = np.where(body & (deep < 3 + 4 * noise((size, size), 4, 1403 + 10 * k)), 2, level)
            level = np.where(body & (deep < 1.6), 4, level)
            for y, x, when in glints:
                if when == i:
                    for dy, dx in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)):
                        if body[int(y + dy), int(x + dx)]:
                            level[int(y + dy), int(x + dx)] = 4
            out.append(clear(level, (105, 130, 175, 200, 235)))
    return out


def mist(kinds=4, w=32, h=20):
    """Puffs of cold air, in steps of clearness."""
    out = []
    y, x = np.mgrid[0:h, 0:w]
    for k in range(kinds):
        r = np.random.default_rng(1140 + k)
        body = np.zeros((h, w))
        for _ in range(6):
            cx, cy, s = r.uniform(8, w - 8), r.uniform(7, h - 6), r.uniform(3.5, 6.5)
            body = np.maximum(body, 1 - np.hypot((x - cx) / 1.5, y - cy) / s)
        body *= .75 + .5 * noise((h, w), 5, 1144 + k)
        picture = np.zeros((h, w, 4), np.uint8)
        for least, tone, how in ((.06, 1, 55), (.26, 2, 95), (.48, 3, 140), (.7, 4, 175)):
            picture[body > least] = rgb(ICE[tone]) + (how,)
        out.append(picture)
    return out


def glint(frames=5, size=15):
    """Light that flashes up on ice."""
    out = []
    c = size // 2
    y, x = np.mgrid[0:size, 0:size]
    for i in range(frames):
        long = (2, 5, 7, 4, 1)[i]
        level = np.full((size, size), CLEAR)
        for reach, tone in ((long, 1), (long * .7, 3), (long * .45, 4)):
            level = np.where(((x == c) & (np.abs(y - c) <= reach)) | ((y == c) & (np.abs(x - c) <= reach)), tone, level)
        level = np.where((np.abs(x - c) + np.abs(y - c) <= (0, 1, 2, 1, 0)[i]) & (level < 3), 2, level)
        out.append(level)
    return out


def flake(size=13):
    """Three snowflakes."""
    out = []
    for arms in (((6, 4), (3, 2)), ((5, 5), (3, 3)), ((6, 3), (4, 2))):
        level = np.full((size, size), CLEAR)
        c = size // 2
        for k in range(8):
            dy, dx = ((0, 1), (1, 1), (1, 0), (1, -1), (0, -1), (-1, -1), (-1, 0), (-1, 1))[k]
            for n in range(1, arms[k % 2][0] + 1 - 2 * (k % 2)):
                level[c + dy * n, c + dx * n] = 2 if n > 3 else 3
            if k % 2 == 0:
                n = arms[1][0]
                for way in (-1, 1):
                    level[c + dy * n + dx * way, c + dx * n + dy * way] = 1
        level[c, c] = 4
        out.append(level)
    return out


def pictures():
    drawn = {"wide_slash": crescent("wide_slash_fire", 8, (112, 112), 1290), "slash": crescent("slash_fire", 6, (112, 84), 1295), "finisher": finisher(), "counter": counter(), "ring": ring(),
             "trail": trail(), "thrust": thrust(), "rush": rush(), "blade": blade(), "burst": burst(), "glint": glint(), "flake": flake()}
    return {f"{name}_ice": [paint(level, ICE) for level in frames] for name, frames in drawn.items()} | {"mist_ice": mist(), "crystal_ice": crystal(), "sheet_ice": sheet()}
