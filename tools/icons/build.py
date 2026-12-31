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
    "lightning": "1d1048 4a2aa8 7f5cf0 b7a0ff e4dcff ffffff",
    "spark": "4a3206 a87a10 ecc022 ffee6a fffbd4",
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


ICON_FILES = {
    "dash_slash": dash_slash,
    "area_slash": area_slash,
    "leap_smash": leap_smash,
    "wide_sweep": wide_sweep,
    "sky_sword": sky_sword,
    **{f"{name}_{rune}": lambda draw=draw, ramp=ramp: draw(ramp) for rune, ramp in (("fire", "fire"), ("lightning", "spark"))
       for name, draw in (("dash_slash", dash_slash), ("area_slash", area_slash))},
    "rune_fire_1": lambda: rune_1("fire", "fire", FLAME_1, (5, 4)),
    "rune_fire_2": lambda: rune_2("fire", "fire", FLAME_2, (4, 2)),
    "rune_lightning_1": lambda: rune_1("lightning", "spark", BOLT_1, (5, 4)),
    "rune_lightning_2": lambda: rune_2("lightning", "spark", BOLT_2, (4, 3)),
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
