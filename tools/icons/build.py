"""Draws the skill, rune, currency and stat icons and the story's flat keepsakes. See README.md.
Usage: python tools/icons/build.py [--preview out.png]

Icons are typed in as text: each character is one pixel, a material and a step of its color ramp. They
get their dark outline at the end, in the color of what it surrounds. What has a shape comes from tools/items.
"""
import argparse
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
TEXTURES = ROOT / "src/main/resources/assets/rpgmod/textures"
ICONS = TEXTURES / "gui/sprites/icon"
ITEMS = TEXTURES / "item"

# Dark to light. The first color of a ramp is its outline. Gold, health and mana are those of tools/ui/build.py.
RAMPS = {name: [tuple(int(c[i:i + 2], 16) for i in (0, 2, 4)) for c in colors.split()] for name, colors in {
    "gold": "2b1709 5c3512 8d5a1d c08a30 e6bb55 fff0ae",
    "steel": "14171c 3a424d 5f6a78 8d99a6 bcc6ce f4f9fa",
    "stone": "1b191d 3b3840 5a5660 7c7883 a29ea8 cbc8cf",
    "leather": "1a0d07 3a2010 5c3519 83502a a8713f",
    "health": "4a0a12 8c1622 c8303a ef6a62 ffc9ba",
    "mana": "0c1c52 1c3f9c 2f6fd6 7db4f6 dcefff",
    "plus": "0f2f0c 2c7a20 58bd3a a5e86a e4ffc0",
    "slash": "12285e 2f6fd6 7db4f6 c4e2ff ffffff",
    "fire": "3d0a06 8f1d0c d8430f f98a1c ffd04a fff6c0",
    "lightning": "2e2102 6e5204 c69a08 f6d020 fff07a ffffff",
    "spark": "4a3a04 b08c06 f6cc14 fff066 ffffe0",
    "wind": "0a2c20 146348 2fa877 6fdca6 b6f7d2 f4fff8",
    "gale": "124a36 2c9a6e 6fdca6 bdf8d6 ffffff",
    "ice": "0b2547 1f5a9c 4a97dc 8fcdfa cdeeff ffffff",
    "frost": "1c4a80 3f86cc 86c6fa cdeeff ffffff",
    "sapphire": "070f40 13298a 2150d4 4a86f8 8db8ff dcebff",
    "crack": "14171c 2a0f45 8f45d8",
    "crystal": "113848 2b7a94 5cc2d8 aeeef4 ffffff",
    "paper": "3a2814 8a6c45 b59766 d2b888 e8d6ac f6ead0",
    "violet": "1f0b38 4f2090 8341d6 b277ff e3c8ff ffffff",
}.items()}


class Canvas:
    """A picture in progress: for each pixel a material and a step of its ramp."""

    def __init__(self, size):
        self.size = size
        self.y, self.x = np.mgrid[0:size, 0:size]
        self.material = np.full((size, size), "", dtype=object)
        self.step = np.zeros((size, size), dtype=int)

    def put(self, mask, material, step):
        """Step 0 is kept for outlines, so anything drawn is at least 1."""
        self.material[mask] = material
        top = len(RAMPS[material]) - 1
        self.step[mask] = np.broadcast_to(np.clip(np.rint(step), 1, top).astype(int), mask.shape)[mask]

    def outline(self):
        """One dark pixel around everything drawn so far, in the outline color of its neighbor."""
        drawn = self.material.copy()
        for dy, dx in ((0, 1), (1, 0), (0, -1), (-1, 0)):
            for y, x in np.argwhere(drawn != ""):
                if 0 <= y + dy < self.size and 0 <= x + dx < self.size and drawn[y + dy, x + dx] == "":
                    self.material[y + dy, x + dx], self.step[y + dy, x + dx] = drawn[y, x], 0
        return self

    def over(self, other):
        """Lays another picture on top."""
        here = other.material != ""
        self.material[here], self.step[here] = other.material[here], other.step[here]
        return self

    def image(self):
        out = np.zeros((self.size, self.size, 4), dtype=np.uint8)
        for y, x in np.argwhere(self.material != ""):
            out[y, x] = (*RAMPS[self.material[y, x]][self.step[y, x]], 255)
        return Image.fromarray(out)


# ---------------------------------------------------------------- icons

def typed(text, own="", at=(0, 0), outline=True):
    """Reads a drawing: 1-5 are steps of the picture's own ramp, b-f of gold, B-F of steel, v-z of stone, l-o of leather."""
    c = Canvas(16)
    letters = {str(i): (own, i) for i in range(1, 6)}
    for first, material, count in (("b", "gold", 5), ("B", "steel", 5), ("v", "stone", 5), ("l", "leather", 4)):
        letters |= {chr(ord(first) + i): (material, i + 1) for i in range(count)}
    for y, row in enumerate(text.strip("\n").splitlines()):
        for x, char in enumerate(row):
            if char not in ". ":
                c.material[y + at[1], x + at[0]], c.step[y + at[1], x + at[0]] = letters[char]
    return c.outline() if outline else c


HEART = """
..333....222..
.34433..22222.
34443333222221
34433332222221
33333322222211
33333222222211
.333222222211.
..3222222211..
...22222211...
....222211....
.....2211.....
......11......
"""
DROP = """
....33....
....33....
...3322...
...3322...
..333222..
.33332222.
.33322222.
3333222221
3433222221
3443222211
3344222211
.33222211.
..222111..
"""
PLUS = """
..33..
..32..
333222
322221
..22..
..21..
"""


def stat_health():
    return typed(HEART, "health", (1, 2))


def stat_mana():
    return typed(DROP, "mana", (3, 1))


def regen(picture):
    """The same sign with a green plus at the lower right."""
    return picture.over(typed(PLUS, "plus", (9, 9)))


def stat_attack():
    """Two crossed swords, the second one the mirror image of the first."""
    sword = """
............FF
...........FED
..........FED.
.........FED..
........FED...
.......FED....
......FED.....
.....FED......
.e..FED.......
.eeFED........
..eeD.........
..ndde........
.nm..dd.......
dd............
"""
    mirrored = "\n".join(row[::-1] for row in sword.strip("\n").splitlines())
    return typed(mirrored, at=(1, 1)).over(typed(sword, at=(1, 1)))


def stat_defense():
    return typed("""
....eedd....
eeeeefddddcc
eFEEEedDDDCc
eEEEEedDDDCc
eEEEEedDDDCc
eeeeeffedddc
eEEEEfedDDCc
dEEEDedCCCBc
dDDDDedCCCBc
.dDDDedCCBc.
..dDDdcCBc..
...dDdcBc...
....dddc....
.....cc.....
""", at=(2, 1))


def coin(c, cx, cy, r):
    d = np.hypot(c.x + 0.5 - cx, c.y + 0.5 - cy)
    side = (c.x + 0.5 - cx + c.y + 0.5 - cy) / r
    c.put(d <= r, "gold", np.where(side < -0.3, 5, np.where(side < 0.7, 4, 3)))
    c.put(d <= r - 1.3, "gold", np.where(side < 0, 2, 3))
    return c


def gold():
    back, front = coin(Canvas(16), 10.5, 5.5, 4.7).outline(), coin(Canvas(16), 6, 9.5, 5)
    front.put(np.abs(front.x + 0.5 - 6) + np.abs(front.y + 0.5 - 9.5) <= 1.5, "gold", 5)
    return back.over(front.outline())


def sapphire():
    return typed("""
...55554443...
..5555444433..
.555544443333.
55554444333332
32222222222221
.443333222211.
..4433322211..
...44332211...
....433221....
.....4321.....
......21......
""", "sapphire", (1, 3))


def crystal():
    """Three separate shards, each with a lit and a dark side."""
    left = typed("""
4....
43...
4332.
44322
.4322
.4332
..432
..432
""", "crystal", (1, 6))
    right = typed("""
....4
...43
..432
.4322
.4321
4321.
4321.
432..
""", "crystal", (10, 6))
    return left.over(right).over(typed("""
...4..
..443.
.44332
.44322
.44322
.44322
.44322
.44322
.44322
.44322
.44322
.43322
..322.
...2..
""", "crystal", (4, 1)))


FLAME_1 = """
...3...
...33..
..343..
.34443.
.34543.
3445443
3455443
.34543.
"""
BOLT_1 = """
....33
...33.
..33..
.3333.
...33.
..33..
.33...
.3....
"""
SWIRL_1 = """
..3444..
.44..44.
.4....45
......45
3444455.
........
.344443.
.....33.
"""
CRYSTAL_1 = """
...4....
..344...
..345.3.
4.3454.4
344545.4
34454544
.3443443
..33.33.
"""
TABLET = """
..yyyyyyxx..
.yzyyyyyxxw.
yyxxxxxxxxww
yx11111111xw
yx11111111xw
yx11111111xw
yx11111111xv
yx11111111xv
yx11111111xv
yx11111111xv
xx11111111wv
xxxxxxxwwwwv
.xxwwwwwwwv.
..wwwvvvvv..
"""


def chief_letter():
    """Folded and sealed with wax."""
    return typed("""
44444444444444
45555555555543
43555555555323
44355555553243
44435555532443
44443555324443
44444333244443
44443444424443
44434444442443
44344444444243
43333333333323
33333333333332
""", "paper", (1, 2)).over(typed("""
.33.
3432
3322
.21.
""", "health", (6, 6)))


def bandit_ledger():
    """Bound in leather, with the violet stone's sign on it."""
    book = typed("""
.onnnnnnnnnn
onmmmmmmmmml
onmmmmmmmmml
onmmmmmmmmml
onmmmmmmmmml
onmmmmmmmmml
onmmmmmmmmml
onmmmmmmmmml
onmmmmmmmmml
onmmmmmmmmml
onllllllllll
n44444444443
.33333333332
""", "paper", (2, 1))
    return book.over(typed("""
..3..
.343.
34543
.343.
..3..
""", "violet", (6, 4))).over(typed("""
e
e
d
""", at=(12, 5), outline=False))


def armor_shard():
    """A corner broken off a breastplate of stone."""
    return typed("""
..zzy.......
.zyyyx......
zyyxxyx.....
yyx4xxyx....
yxx34xxxw...
yxxx33xxxw..
xxxxx32xxww.
.xxxx3xxwwv.
.wxx32xwwwv.
..wwx2wwwv..
..wwwwwvv...
...wwvvv....
....vv......
""", "violet", (2, 1))


def rune_1(own, glyph_ramp, glyph, at):
    return typed(TABLET, own, (2, 1)).over(typed(glyph, glyph_ramp, at, outline=False))


FLAME_2 = """
...3....
...33...
..343.3.
3.3443.3
33444433
34455443
34555543
34555543
.345543.
"""
BOLT_2 = """
.....33
....33.
...33..
..33...
.333333
...33..
..33...
.33....
33.....
"""
SWIRL_2 = """
...3444..
..44..45.
..4....45
.......45
33444455.
.........
344444444
.......45
...4..45.
...4445..
"""
CRYSTAL_2 = """
....4....
...445...
.3.445...
.4344544.
.4434545.
3443454553
.4334454.
..343443.
...3.33..
"""
MEDAL = """
c.....fe.....c
.fe..feed..dc.
.eeeeeeddddcc.
..e11111111c..
..e11111111c..
.fe11111111dc.
fee11111111dcb
eed11111111ccb
.ed11111111cb.
..d11111111b..
..d11111111b..
.ddddddccccbb.
.dc..dccb..cb.
c.....cb.....b
"""


def rune_2(own, glyph_ramp, glyph, at):
    return typed(MEDAL, own, (1, 1)).over(typed(glyph, glyph_ramp, at))


def dash_slash(ramp="slash"):
    """The sword flies to the upper right, with lines trailing behind it. The lower right is left for the key."""
    trail = typed("""
.......3......
......33......
.....32.......
....22........
...21.........
..11..........
.11..........3
.1..........33
...........32.
..........22..
.........21...
........11....
.......11.....
.......1......
""", ramp, (1, 1))
    return trail.over(typed("""
............FF
...........FED
..........FED.
.........FED..
........FED...
....e..FED....
....feFED.....
.....eeD......
......ed......
.....nmdc.....
....nm..c.....
...nm.........
..ed..........
..d...........
""", at=(1, 1)))


def area_slash(ramp="slash"):
    """Two sweeps chasing each other around the sword."""
    c = Canvas(16)
    dx, dy = c.x + 0.5 - 8, c.y + 0.5 - 8
    r = np.hypot(dx, dy)
    # Each half turn against the clock from the sword's tip (upper right): 0 where a sweep starts, 1 where it ends.
    turn = ((np.arctan2(-dy, dx) - np.pi / 4) / np.pi) % 1
    c.put((r <= 7.2) & (r >= 4.6 + 2.4 * turn) & (turn > 0.06) & (turn < 0.94), ramp, 4.4 - 3 * turn)
    return c.outline().over(typed("""
.........FE
........FED
.......FED.
......FED..
.....FED...
.e..FED....
..eFED.....
...ed......
..nmde.....
.nm........
nd.........
""", at=(3, 2)))


def falling(sword, at, marks):
    """A sword that points straight down, and what comes of it."""
    return typed(marks, "slash", (0, 0)).over(typed(sword, at=at))


def leap_smash():
    """Down on the ground, which bursts to both sides."""
    return falling("""
...nm...
...nm...
.edddde.
...FE...
...FE...
...FE...
...FE...
...FE...
...FE...
....E...
""", (4, 1), """
................
................
....2......2....
....3......3....
....3......3....
....2......2....
....1......1....
................
................
..2..........2..
...3...  ...3...
....3......3....
1....4....4....1
.22...4444...22.
..3334444443333.
....12222221....
""".replace(" ", "."))


def wide_sweep():
    """One broad sweep ahead, the sword at its end."""
    c = Canvas(16)
    dx, dy = c.x + 0.5 - 8, c.y + 0.5 - 13
    r = np.hypot(dx, dy)
    turn = np.arctan2(-dy, dx) / np.pi
    c.put((r <= 11.4) & (r >= 5.6 + 5.0 * np.abs(turn - 0.55) ** 1.1 * 1.6) & (turn > 0.02) & (turn < 0.98), "slash", 4.2 - 5.5 * np.abs(turn - 0.42))
    return c.outline().over(typed("""
F.......
FE......
.FED....
..FED...
...FEDe.
....Fed.
.....dmn
......nn
""", at=(1, 7)))


def sky_sword():
    """A great one out of the sky, with light beside it and a ring where it lands."""
    return falling("""
...nm...
.ednmde.
.edddde.
..FFED..
..FFED..
..FFED..
..FFED..
..FFED..
..FFED..
..FFED..
...FE...
...FE...
""", (4, 1), """
..2..........2..
..2.3......3.2..
..3.3......3.3..
..3.4......4.3..
..3.4......4.3..
....4......4....
....3......3....
....2......2....
................
................
...12......21...
.123........321.
12..........  21
123..........321
.12334444443321.
...1112222111...
""".replace(" ", "."))


def shone(text, ramp, at=(0, 0), outline=True):
    """A drawing of light in steps from 1 to 5, whether the ramp has that many or one less."""
    return typed(text if len(RAMPS[ramp]) > 5 else text.translate(str.maketrans("12345", "11234")), ramp, at, outline)


def rune_thrust(ramp):
    """The sword driven to the right, and light that is swept back off its point."""
    return shone("""
................
...1.2..........
....1.33........
.1...2.344......
..22..3.4455....
....33.44.555...
......44...555..
................
................
......44...555..
....33.44.555...
..22..3.4455....
.1...2.344......
....1.33........
...1.2..........
""", ramp).over(typed("""
...e...........
...d...........
nmmdFFFFFFFFFE.
nccdDDDDDDDDDDE
...d...........
...e...........
""", at=(0, 5)))


def rune_fan(ramp, burning):
    """A fan ahead; one that stays has tongues of fire standing on it."""
    c = Canvas(16)
    dx, dy = c.x + 0.5 - 8, c.y + 0.5 - 15
    r, a = np.hypot(dx, dy), np.arctan2(-dy, dx)
    inside = (a > 0.42) & (a < np.pi - 0.42)
    if burning:
        edge = 9.5 + 3.8 * np.abs(np.cos(a * 4.5)) ** 0.7
        c.put(inside & (r < edge) & (r > 3), ramp, 5 - (r / edge) * 3.2 - 0.9 * (np.sin(r * 1.7 + 5 * a) > 0.45))
    else:
        c.put(inside & (r < 13.5) & (r > 8.2 + 2.2 * np.abs(np.cos(a))), ramp, 4.6 - np.abs(r - 11.4) * 0.8)
        c.put(inside & (r < 7) & (r > 5.6) & (np.sin(a * 9) > -0.2), ramp, 2.5)
    return c.outline()


def rune_whirl(ramp):
    """Arms of fire that run around."""
    c = Canvas(16)
    dx, dy = c.x + 0.5 - 8, c.y + 0.5 - 8
    r, a = np.hypot(dx, dy), np.arctan2(-dy, dx)
    turn = (a / (2 * np.pi) * 3 + r * 0.17) % 1
    c.put((r < 7.7) & (r > 2.2) & (turn < 0.62 - 0.03 * r), ramp, 5.2 - r * 0.45 - turn * 2)
    c.put(r < 1.7, ramp, 5)
    return c.outline()


def rune_blade(ramp, lightning):
    """The sword upright, and what is in it breaks out of its edges."""
    c = Canvas(16)
    x, y = c.x + 0.5 - 8, c.y + 0.5
    if lightning:
        glow = shone("""
................
...4........3...
..44.......33...
..4........44...
.44.........44..
..33.......44...
...3.......3....
..33.......33...
..3.........3...
..33.......22...
...2.......2....
................
................
................
................
................
""", ramp)
    else:
        wide = 5.6 * np.clip(y / 5, 0, 1) ** 0.6 * np.clip((13 - y) / 4, 0, 1) * (0.72 + 0.28 * np.cos(y * 2.2 + (x > 0) * 2.4))
        c.put(np.abs(x) < wide, ramp, 4.4 - np.abs(x) * 0.62)
        glow = c.outline()
    return glow.over(shone("""
..5...
.555..
.5555.
.5555.
.5555.
.5555.
.5555.
.5555.
.5555.
.4554.
""", ramp, (5, 0), False)).over(typed("""
.eddddde.
...nm....
...nm....
...dd....
""", at=(4, 11)))


def rune_plant(ramp, pillars):
    """The sword in the ground, and what comes up around it."""
    if pillars:
        c = Canvas(16)
        for x0, high, half in ((2.2, 9, 1.9), (13.8, 9, 1.9), (5, 5.5, 1.5), (11, 5.5, 1.5)):
            t = (15 - (c.y + 0.5)) / high
            c.put((np.abs(c.x + 0.5 - x0 - 0.5 * np.sin(t * 7)) < half * np.clip(1.1 - t, 0, 1) ** 0.6) & (t < 1.05) & (t > -0.1), ramp, 4.8 - 2.6 * np.clip(t, 0, 1) - 0.7 * np.abs(c.x + 0.5 - x0))
        under = c.outline()
    else:
        under = shone("""
................
................
.3...........3..
.33.........33..
..3..........3..
..33........33..
...3........3...
..33........33..
..3..........3..
.33..........33.
...44......44...
.33..4....4..33.
3...4444444....3
3..44....444...3
.33..........33.
...3333333333...
""", ramp)
    return under.over(typed("""
...nm...
...nm...
.edddde.
...FE...
...FE...
...FE...
...FE...
...FE...
...FE...
....E...
""", at=(4, 2)))


def rune_double(ramp):
    """Two cuts across each other, the second over the first."""
    return shone("""
3..............
.33............
..344..........
...3444........
....34444......
.....344444....
......3444444..
.......3444444.
........3444443
.........344443
...........3333
""", ramp, (0, 3)).over(shone("""
..............4
............44.
..........455..
........4555...
......45555....
....455555.....
..4555555......
.4555555.......
45555554.......
4555554........
44444..........
""", ramp, (1, 2)))


def rune_trident(ramp):
    """Three bolts that part from one another."""
    side = """
4.....
55....
.555..
..55..
.5555.
...555
....55
.....5
"""
    left = shone(side, ramp, (1, 4))
    right = shone("\n".join(row[::-1] for row in side.strip("\n").splitlines()), ramp, (9, 4))
    return left.over(right).over(shone("""
...5..
..55..
..55..
.555..
.5555.
..555.
...55.
..555.
.555..
.5555.
...55.
..55..
..5...
""", ramp, (5, 1)))


def rune_storm(ramp):
    """Rings around the middle, each wider than the last, broken where the blade is."""
    return shone("""
.....333333....
...33......33..
..3...4444...3.
.3..44....4....
.3.4...55..4...
3..4..5..5..4..
3.4..5....5.4.3
3.4..5.55.5.4.3
3.4..5....5.4.3
3..4..5....4..3
....4..555.4.3.
...4......4..3.
.3...44444..3..
..33......33...
....333333.....
""", ramp)


def bows(c, ramp, *each):
    """Crescents of air: where the middle of its circle is, how large it is, where on it the bow goes and how thick it is."""
    for x0, y0, size, middle, half, thick, step in each:
        dx, dy = c.x + 0.5 - x0, c.y + 0.5 - y0
        off = np.abs((np.degrees(np.arctan2(-dy, dx)) - middle + 180) % 360 - 180) / half
        wide = thick * np.clip(1 - off ** 2, 0, 1)
        out = size - np.hypot(dx, dy)
        c.put((out > -0.3) & (out < wide) & (off < 1), ramp, step + 1 - 1.6 * out / np.maximum(wide, 0.5))
    return c


def rune_triple(ramp):
    """Three quick cuts, one beside the other."""
    cut = """
33..........
.443........
..4543......
...45543....
....455543..
.....4455543
.......44443
"""
    c = shone(cut, ramp, (2, 0))
    for at in ((1, 4), (2, 9)):
        c = c.over(shone(cut, ramp, at))
    return c


def rune_blades(ramp):
    """Three crescents that fly apart."""
    left = """
....344
...455.
..455..
.355...
.45....
345....
44.....
4......
"""
    c = shone(left, ramp, (0, 7)).over(shone("\n".join(row.ljust(7, ".")[::-1] for row in left.strip("\n").splitlines()), ramp, (9, 7)))
    return c.over(shone("""
...455554...
.4555555554.
455544445554
45.......354
4..........4
""", ramp, (2, 1)))


def rune_dive(ramp):
    """The sword comes down out of the sky, point first, and the air is thrown aside where it lands."""
    c = Canvas(16)
    bows(c, ramp, (8, 9.5, 6.4, 205, 62, 2.2, 3.6), (8, 9.5, 6.4, 335, 62, 2.2, 3.6), (8, 5.5, 6.6, 200, 40, 1.6, 2.6), (8, 5.5, 6.6, 340, 40, 1.6, 2.6))
    return c.outline().over(typed("""
..nm..
..nm..
edddde
..FE..
..FE..
..FE..
..FE..
..FE..
..FE..
..FE..
..FE..
...E..
""", at=(5, 1)))


def rune_scoop(ramp):
    """A cut from below up into the air."""
    c = Canvas(16)
    bows(c, ramp, (4.5, 6.5, 9.6, 322, 82, 3.6, 4.6), (4, 6, 5.6, 318, 74, 1.8, 2.8))
    for x0, y0 in ((4, 4), (8, 2.5)):
        c.put((np.abs(c.x + 0.5 - x0) < 0.4 + np.clip(c.y + 0.5 - y0, 0, 1.6)) & (c.y + 0.5 > y0) & (c.y + 0.5 < y0 + 2.2), ramp, 4)
        c.put((np.abs(c.x + 0.5 - x0) < 0.6) & (c.y + 0.5 > y0 + 2) & (c.y + 0.5 < y0 + 5), ramp, 3)
    return c.outline()


def rune_vacuum(ramp):
    """Air that runs in to one spot from all sides, and the cut through it."""
    c = Canvas(16)
    dx, dy = c.x + 0.5 - 8, c.y + 0.5 - 8
    r, a = np.hypot(dx, dy), np.arctan2(-dy, dx)
    turn = (a / (2 * np.pi) * 4 - r * 0.13) % 1
    c.put((r < 7.8) & (r > 1.6) & (turn < 0.5 - 0.035 * r + 0.1), ramp, 4.4 - r * 0.32)
    c.put(r < 2, ramp, 5)
    return c.outline().over(shone("""
.............45
...........4554
.........45554.
.......455554..
.....4555544...
...4555444.....
.45554.........
4554...........
44.............
""", ramp, (0, 4)))


def rune_cyclone(ramp):
    """A whirlwind, narrow below."""
    return shone("""
...3333333333..
.33444444455533
3445......44553
.3444555555533.
...333333333...
....3445554....
..33444445553..
...333333333...
.....34555.....
....334445533..
.....333333....
......3454.....
.....33443.....
.......34......
""", ramp, (0, 1))


def spikes(c, ramp, *each):
    """Crystals, each from its foot to its point, with one bright and one dark side."""
    for x0, y0, x1, y1, half in each:
        long = np.hypot(x1 - x0, y1 - y0)
        t = ((c.x + 0.5 - x0) * (x1 - x0) + (c.y + 0.5 - y0) * (y1 - y0)) / long ** 2
        side = ((c.x + 0.5 - x0) * (y1 - y0) - (c.y + 0.5 - y0) * (x1 - x0)) / long
        wide = half * np.where(t < 0.3, 0.7 + t, np.clip((1.04 - t) / 0.74, 0, 1))
        c.put((t > -0.02) & (t < 1.02) & (np.abs(side) < wide), ramp, np.where(side > 0.1 * half, 4.7, np.where(side > -0.35 * half, 3.4, 2)))
    return c


def rune_chill(ramp):
    """Cold that is blown out ahead, with shards in it."""
    c = Canvas(16)
    for turned in (-52, -26, 26, 52, 0):
        a = np.radians(90 - turned)
        spikes(c, ramp, (8 + 4 * np.cos(a), 15 - 4 * np.sin(a), 8 + (14.4 - 0.035 * abs(turned)) * np.cos(a), 15 - (14.4 - 0.035 * abs(turned)) * np.sin(a), 1.7))
    c.outline()
    return c.over(shone("""
.34443.
3455543
.34543.
""", ramp, (5, 13)))


def rune_mist(ramp):
    """A flake of snow over a bank of mist."""
    c = Canvas(16)
    for x0, y0, r in ((3.4, 12, 2.7), (7.4, 11, 3.3), (12, 11.8, 3), (9.6, 13, 2.4), (5, 13.4, 2)):
        d = np.hypot(c.x + 0.5 - x0, (c.y + 0.5 - y0) * 1.15)
        c.put(d < r, ramp, 4.8 - 0.75 * (c.y + 0.5 - y0 + r) / r * 1.6)
    return c.outline().over(shone("""
....4....
..4.5.4..
...454...
.44555444
...454...
..4.5.4..
....4....
""", ramp, (3, 0)))


def rune_spike(ramp):
    """Ice that shoots up out of one spot."""
    c = Canvas(16)
    return spikes(c, ramp, (4.6, 15, 1.6, 7, 1.8), (11.4, 15, 14.4, 7.4, 1.8), (6, 15.4, 4.6, 3.8, 1.9), (10.4, 15.4, 12, 5, 1.8), (8, 15.6, 8.3, 0.8, 2.6)).outline()


def rune_sheet(ramp):
    """The ground is frozen, and small spikes stand on it."""
    under = shone("""
...3333333333...
..345444443454..
.34454444344543.
3444544334444543
2333353344445333
.22233335333322.
...2222222222...
""", ramp, (0, 9))
    c = Canvas(16)
    return under.over(spikes(c, ramp, (4, 12.4, 2.8, 5.2, 1.5), (12, 12.4, 13.2, 6, 1.5), (8, 13, 8.2, 2, 2)).outline())


def rune_ring_of_spikes(ramp):
    c = Canvas(16)
    for k in range(8):
        a = np.pi * (k + 0.5) / 4
        spikes(c, ramp, (8 + 2.9 * np.cos(a), 8 + 2.9 * np.sin(a), 8 + 8.1 * np.cos(a), 8 + 8.1 * np.sin(a), 1.75))
    return c.outline()


ICON_FILES = {
    "dash_slash": dash_slash,
    "area_slash": area_slash,
    "leap_smash": leap_smash,
    "wide_sweep": wide_sweep,
    "sky_sword": sky_sword,
    "fire_1_thrust": lambda: rune_thrust("fire"),
    "fire_1_fan": lambda: rune_fan("fire", False),
    "fire_1_whirl": lambda: rune_whirl("fire"),
    "fire_2_blade": lambda: rune_blade("fire", False),
    "fire_2_fan": lambda: rune_fan("fire", True),
    "fire_2_eruption": lambda: rune_plant("fire", True),
    "lightning_1_thrust": lambda: rune_thrust("spark"),
    "lightning_1_charge": lambda: rune_blade("spark", True),
    "lightning_1_burst": lambda: rune_plant("spark", False),
    "lightning_2_flash": lambda: rune_double("spark"),
    "lightning_2_trident": lambda: rune_trident("spark"),
    "lightning_2_storm": lambda: rune_storm("spark"),
    "wind_1_triple": lambda: rune_triple("gale"),
    "wind_1_blades": lambda: rune_blades("gale"),
    "wind_1_dive": lambda: rune_dive("gale"),
    "wind_2_scoop": lambda: rune_scoop("gale"),
    "wind_2_vacuum": lambda: rune_vacuum("gale"),
    "wind_2_cyclone": lambda: rune_cyclone("gale"),
    "ice_1_thrust": lambda: rune_thrust("frost"),
    "ice_1_fan": lambda: rune_chill("frost"),
    "ice_1_mist": lambda: rune_mist("frost"),
    "ice_2_spike": lambda: rune_spike("frost"),
    "ice_2_sheet": lambda: rune_sheet("frost"),
    "ice_2_ring": lambda: rune_ring_of_spikes("frost"),
    **{f"{name}_{rune}": lambda draw=draw, ramp=ramp: draw(ramp) for rune, ramp in (("fire", "fire"), ("lightning", "spark"))
       for name, draw in (("dash_slash", dash_slash), ("area_slash", area_slash))},
    "rune_fire_1": lambda: rune_1("fire", "fire", FLAME_1, (5, 4)),
    "rune_fire_2": lambda: rune_2("fire", "fire", FLAME_2, (4, 2)),
    "rune_lightning_1": lambda: rune_1("lightning", "spark", BOLT_1, (5, 4)),
    "rune_lightning_2": lambda: rune_2("lightning", "spark", BOLT_2, (4, 3)),
    "rune_wind_1": lambda: rune_1("wind", "wind", SWIRL_1, (5, 4)),
    "rune_wind_2": lambda: rune_2("wind", "wind", SWIRL_2, (3, 3)),
    "rune_ice_1": lambda: rune_1("ice", "ice", CRYSTAL_1, (5, 4)),
    "rune_ice_2": lambda: rune_2("ice", "ice", CRYSTAL_2, (4, 3)),
    "gold": gold,
    "sapphire": sapphire,
    "crystal": crystal,
    "stat_health": stat_health,
    "stat_health_regen": lambda: regen(stat_health()),
    "stat_attack": stat_attack,
    "stat_defense": stat_defense,
    "stat_mana": stat_mana,
    "stat_mana_regen": lambda: regen(stat_mana()),
}
KEEPSAKE_FILES = {
    "chief_letter": chief_letter,
    "bandit_ledger": bandit_ledger,
    "armor_shard": armor_shard,
}


def pictures():
    icons = {ICONS / f"{name}.png": draw().image() for name, draw in ICON_FILES.items()}
    return icons | {ITEMS / f"{name}.png": draw().image() for name, draw in KEEPSAKE_FILES.items()}


def preview(path):
    """Everything enlarged; below that at the game's own sizes, in the window's slots and over grass and sky."""
    icons = [draw().image() for draw in (*ICON_FILES.values(), *KEEPSAKE_FILES.values())]
    slot = Image.open(TEXTURES / "gui/sprites/slot.png").convert("RGBA")
    sheet = Image.new("RGB", (1280, 590), (30, 22, 17))

    def put(image, x, y, zoom):
        big = image.resize((image.width * zoom, image.height * zoom), Image.NEAREST)
        sheet.paste(big, (x, y), big)

    for i, icon in enumerate(icons):
        put(icon, 24 + i % 10 * 124, 20 + i // 10 * 150, 7)
    y = 330
    for zoom in (1, 2, 3):
        for i, icon in enumerate(icons):
            x = 24 + i * (24 * zoom + (4 if zoom < 3 else -6))
            put(slot, x, y, zoom)
            put(icon, x + 4 * zoom, y + 4 * zoom, zoom)
        y += 24 * zoom + 10
    sheet.save(path, quality=92, subsampling=0)


def main():
    options = argparse.ArgumentParser()
    options.add_argument("--preview", help="only save a picture of everything here")
    args = options.parse_args()
    if args.preview:
        preview(args.preview)
        return
    for path, image in pictures().items():
        path.parent.mkdir(parents=True, exist_ok=True)
        image.save(path, optimize=True)
    print(f"{len(ICON_FILES)} icons, {len(KEEPSAKE_FILES)} keepsakes")


if __name__ == "__main__":
    main()
