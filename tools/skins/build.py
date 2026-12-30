"""Draws the skins of the mod's own people, 64 x 64 in the game's player layout. See README.md.

    python tools/skins/build.py                    # write the textures
    python tools/skins/build.py --preview out.png  # only a picture of all of them, front and back
"""
import argparse
from pathlib import Path

import numpy as np
from PIL import Image

OUT = Path(__file__).resolve().parents[2] / "src/main/resources/assets/rpgmod/textures/entity/npc"

# Dark to light.
C = {
    "skin": "8a5a40 a9704f c4875f d99e74 e8b48b", "tan": "6e452f 8a583c a56d4a bb815a cd966d",
    "pale": "a4765c c08e70 d8a788 eabd9f f6d3b8",
    "black": "0d0c0f 17151a 221f26 302c35 403b46", "gray": "4a4a4e 67676b 86868a a5a5a8 c6c6c6",
    "brown": "2a1a10 3b2516 50331f 66442a 7d5636", "red_hair": "4a1c0e 6d2c14 903f1d b2562a cc723d",
    "leather": "2c1a0f 432918 5b3a23 754d30 8f6341", "dark_leather": "17100b 241910 332318 443021 57402d",
    "linen": "8d8069 a99b81 c4b69a d9cdb3 ebe2cc", "white": "9a9aa2 b9b9c0 d3d3d8 e8e8eb fafafa",
    "steel": "2e333a 4b525c 6d7682 929ba7 bcc4cc", "gold": "5c3512 8d5a1d c08a30 e6bb55 fff0ae",
    "green": "17261a 233a27 325136 446a47 5a865b", "blue": "131f3d 1d2f5a 2a427a 3a5899 5273b8",
    "crimson": "3c0c12 5c141c 7f1f28 a13038 c14b4d", "slate": "1b1f27 282e39 383f4c 4a5262 5f687a",
    "olive": "26240f 3a3718 514d23 6a6531 847f43", "violet": "1c1030 2c1a4a 432a6b 6a45a0 a77fe0",
}
RAMPS = {k: [tuple(int(c[i:i + 2], 16) for i in (0, 2, 4)) for c in v.split()] for k, v in C.items()}

BOXES = {  # part: corner of its layout, width, height, depth
    "head": (0, 0, 8, 8, 8), "hat": (32, 0, 8, 8, 8), "body": (16, 16, 8, 12, 4), "jacket": (16, 32, 8, 12, 4),
    "right_arm": (40, 16, 4, 12, 4), "right_sleeve": (40, 32, 4, 12, 4), "left_arm": (32, 48, 4, 12, 4), "left_sleeve": (48, 48, 4, 12, 4),
    "right_leg": (0, 16, 4, 12, 4), "right_pants": (0, 32, 4, 12, 4), "left_leg": (16, 48, 4, 12, 4), "left_pants": (0, 48, 4, 12, 4),
}
SIDES = ("right", "front", "left", "back")


class Skin:
    def __init__(self, seed):
        self.a = np.zeros((64, 64, 4), np.uint8)
        self.rng = np.random.default_rng(seed)

    def area(self, part, side):
        u, v, w, h, d = BOXES[part]
        return {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "right": (u, v + d, d, h), "front": (u + d, v + d, w, h),
                "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h)}[side]

    def dot(self, part, side, x, y, ramp, shade):
        u, v, w, h = self.area(part, side)
        if 0 <= x < w and 0 <= y < h:
            self.a[v + y, u + x] = (*RAMPS[ramp][int(np.clip(round(shade), 0, 4))], 255)

    def fill(self, part, ramp, rows=None, sides=("top", "bottom", *SIDES), shade=2.2, grain=0.55, columns=None):
        """Cloth or skin: lighter at the top and in the middle of each side, with a little grain."""
        for side in sides:
            u, v, w, h = self.area(part, side)
            upright = side in SIDES
            for y in range(h):
                if rows and upright and not rows[0] <= y <= rows[1]:
                    continue
                if rows and side == "top" and rows[0] > 0 or rows and side == "bottom" and rows[1] < h - 1 and rows[1] < 11:
                    continue
                for x in range(w):
                    if columns and not columns[0] <= x <= columns[1]:
                        continue
                    light = shade + (0.6 if side == "top" else -0.8 if side == "bottom" else 0)
                    if upright:
                        light += (0.5 - y / max(1, h - 1)) * 0.9 - (0.45 if x in (0, w - 1) else 0) - (0.35 if side == "back" else 0)
                    self.dot(part, side, x, y, ramp, light + self.rng.normal(0, grain))

    def rows(self, part, side, y, text, key):
        """Pixels from strings: each letter is a (ramp, shade) of key, a space leaves what is there."""
        for j, line in enumerate(text):
            for i, letter in enumerate(line):
                if letter != " ":
                    self.dot(part, side, i, y + j, *key[letter])

    def ring(self, part, y, ramp, shade, sides=SIDES):
        for side in sides:
            for x in range(self.area(part, side)[2]):
                self.dot(part, side, x, y, ramp, shade - (0.6 if x in (0, self.area(part, side)[2] - 1) else 0) + self.rng.normal(0, 0.3))

    def limbs(self, kind):
        return {"arm": ("right_arm", "left_arm"), "sleeve": ("right_sleeve", "left_sleeve"), "leg": ("right_leg", "left_leg"),
                "pants": ("right_pants", "left_pants")}[kind]

    def face(self, skin, eye, brow, mouth=True):
        k = {"w": ("white", 4), "e": (eye, 1.6), "b": (brow, 1), "n": (skin, 1.2), "m": (skin, 0.6), "s": (skin, 1.4)}
        self.rows("head", "front", 3, ["bbb  bbb" if brow == "gray" else " bb  bb ", " we  ew ", "   nn   ", "  s  s  ", "  mmmm  " if mouth else "        "], k)

    def boots(self, ramp, top=8):
        for leg in self.limbs("leg"):
            self.fill(leg, ramp, (top, 11), ("bottom", *SIDES), 1.9)
            self.ring(leg, top, ramp, 3.2)


def smith():
    s = Skin(1)
    s.fill("head", "tan")
    s.face("tan", "steel", "brown", False)
    # Short dark hair, thin on top; a full beard that stands out from the face.
    for side in ("right", "left", "back"):
        s.fill("head", "black", (0, 4 if side != "back" else 6), (side,), 2.0)
    s.rows("head", "front", 0, ["kkkkkkkk", "k kk  kk"], {"k": ("black", 1.8)})
    s.fill("head", "black", None, ("top",), 1.8)
    beard = {"d": ("black", 1.2), "m": ("black", 2.3), "g": ("gray", 1.4)}
    for part in ("head", "hat"):
        s.rows(part, "front", 5, ["d mmmm d", "dmgddgmd", "dmmggmmd"], beard)
        for side in ("right", "left"):
            s.rows(part, side, 5, ["    mmdd" if side == "right" else "ddmm    ", "   mmmmd" if side == "right" else "dmmmm   ", "   dmgmm" if side == "right" else "mmgmd   "], beard)
    s.fill("body", "linen", shade=1.9)
    for arm in s.limbs("arm"):
        s.fill(arm, "tan", shade=2.2)
        s.fill(arm, "linen", (0, 4), ("top", *SIDES), 2.0)
        s.ring(arm, 5, "linen", 3.4)  # rolled up
        s.fill(arm, "dark_leather", (9, 11), ("bottom", *SIDES), 2.2)
        s.ring(arm, 9, "leather", 3.4)
    for leg in s.limbs("leg"):
        s.fill(leg, "slate", shade=1.6)
    s.boots("dark_leather")
    # The apron lies over shirt and trousers, scorched at the hem.
    s.fill("jacket", "leather", (2, 11), ("front",), 2.4, columns=(1, 6))
    s.rows("jacket", "front", 0, ["l      l", "l      l"], {"l": ("leather", 1.6)})
    s.rows("jacket", "front", 2, [" hhhhhh ", " h    h "], {"h": ("leather", 3.8)})
    s.rows("jacket", "back", 0, [" l    l ", "  l  l  ", "   ll   ", "  l  l  ", " l    l "], {"l": ("leather", 2)})
    for side in SIDES:
        s.ring("jacket", 7, "dark_leather", 1.6, (side,))
    s.rows("jacket", "front", 7, ["   gg   "], {"g": ("steel", 3.4)})
    s.rows("jacket", "front", 9, [" dssss  ", " dddddd "], {"d": ("leather", 1), "s": ("steel", 3)})  # tools in the pocket
    for leg, x in zip(s.limbs("pants"), ((1, 3), (0, 2))):
        s.fill(leg, "leather", (0, 5), ("front",), 1.9, columns=x)
        for i in range(x[0], x[1] + 1):
            s.dot(leg, "front", i, 5, "black", 2 + i % 2)
    return s


def guild_clerk():
    s = Skin(12)
    s.fill("head", "skin")
    s.face("skin", "blue", "brown")
    # Long hair tied back, with a green ribbon.
    for side in ("right", "left"):
        s.fill("head", "brown", (0, 5), (side,), 2.6, columns=(0, 5) if side == "right" else (2, 7))
        s.rows("head", side, 0, ["bbbbbbbb", "bbbbbbbb"], {"b": ("brown", 2.8)})
    s.fill("head", "brown", None, ("back", "top"), 2.7)
    s.rows("head", "front", 0, ["bbbbbbbb", "bbbbb bb", "bb     b"], {"b": ("brown", 2.7)})
    s.ring("hat", 4, "green", 3.2, ("back",))
    s.fill("jacket", "brown", (0, 4), ("back",), 2.6, columns=(2, 5))
    # A white blouse under a green waistcoat with the guild's gold clasp.
    s.fill("body", "white", shade=2.8)
    s.fill("body", "green", (1, 11), ("right", "left", "back"), 2.4)
    s.rows("body", "front", 1, ["ggwwwwgg", "gggwwggg", "gggGGggg"] + ["gggddggg"] * 5, {"g": ("green", 2.4), "w": ("white", 3.2), "G": ("gold", 3.2), "d": ("green", 1.2)})
    s.ring("body", 9, "leather", 2.2)
    s.rows("body", "front", 9, ["   GG   "], {"G": ("gold", 2.8)})
    s.fill("body", "green", (10, 11), ("front",), 2.0)
    for arm in s.limbs("arm"):
        s.fill(arm, "white", shade=2.8)
        s.ring(arm, 9, "green", 2.6)
        s.fill(arm, "skin", (10, 11), ("bottom", *SIDES), 2.4)
    for leg in s.limbs("leg"):
        s.fill(leg, "dark_leather", shade=2.2)
    s.boots("leather", 8)
    return s


def city_guard():
    s = Skin(4)
    s.fill("head", "skin")
    s.face("skin", "brown", "brown")
    for side in ("right", "left", "back"):
        s.fill("head", "brown", (0, 6), (side,), 1.8)
    s.rows("head", "front", 0, ["hhhhhhhh", "hhhhhhhh"], {"h": ("brown", 1.8)})
    s.rows("head", "front", 6, ["d      d", "dd dd dd"], {"d": ("skin", 1)})  # needs a shave
    # Open helmet with a nose guard.
    s.fill("hat", "steel", None, ("top",), 2.8)
    for side in ("right", "left", "back"):
        s.fill("hat", "steel", (0, 5 if side != "back" else 6), (side,), 2.3)
        s.ring("hat", 2, "gold", 2.2, (side,))
    s.rows("hat", "right", 3, ["     xxx", "      xx", "       x"], {"x": ("steel", 1)})
    s.rows("hat", "front", 0, ["SSsSSsSS", "ssssssss", "gggSSggg", "s  SS  s", "s  SS  s", "s      s"], {"S": ("steel", 3.6), "s": ("steel", 2.4), "g": ("gold", 2.6)})
    # Chain mail under a blue tabard with a gold crown.
    s.fill("body", "steel", shade=1.6, grain=0.9)
    for arm in s.limbs("arm"):
        s.fill(arm, "steel", shade=1.6, grain=0.9)
        s.fill(arm, "leather", (8, 11), ("bottom", *SIDES), 2.0)
    for arm in s.limbs("sleeve"):
        s.fill(arm, "steel", (0, 2), ("top", *SIDES), 3.0, 0.3)
        s.ring(arm, 3, "steel", 1)
    s.fill("jacket", "blue", (0, 11), ("front", "back"), 2.4, columns=(1, 6))
    s.ring("jacket", 8, "leather", 1.8)
    s.rows("jacket", "front", 2, ["  g  g  ", "  gggg  ", "  gGGg  "], {"g": ("gold", 2.8), "G": ("gold", 3.8)})
    s.rows("jacket", "front", 8, ["   GG   "], {"G": ("gold", 3.6)})
    for leg in s.limbs("leg"):
        s.fill(leg, "slate", shade=1.6)
        s.ring(leg, 5, "steel", 2.8)
    s.boots("steel", 7)
    for leg, x in zip(s.limbs("pants"), ((1, 3), (0, 2))):
        for side in ("front", "back"):
            s.fill(leg, "blue", (0, 4), (side,), 2.1, columns=x)
            for i in range(x[0], x[1] + 1):
                s.dot(leg, side, i, 4, "gold", 2.4)
    return s


def village_chief():
    s = Skin(5)
    s.fill("head", "skin")
    s.face("skin", "olive", "white", False)
    # Bald on top, white at the sides, a long beard.
    for side in ("right", "left", "back"):
        s.fill("head", "white", (3, 6), (side,), 2.4)
    s.fill("head", "skin", None, ("top",), 3.0)
    beard = {"w": ("white", 2.4), "W": ("white", 3.4), "g": ("white", 1.2)}
    s.rows("head", "front", 6, ["wWwggwWw", "wwWWWWww"], beard)
    s.rows("hat", "front", 6, ["w wwww w", "wwwwwwww"], beard)
    s.fill("body", "linen", shade=2.4)
    for side in SIDES:
        s.fill("body", "olive", (0, 10), (side,), 2.0)
    s.rows("body", "front", 0, ["ooLLLLoo", "oowwwwoo", "oowWWwoo", "oolwwloo", "oollwloo", "ooblllbo", "oolllloo", "ooblllbo"],
           {"o": ("olive", 2.2), "L": ("linen", 3.2), "l": ("linen", 2.4), "b": ("gold", 2.6), "w": ("white", 2.4), "W": ("white", 3.4)})
    s.ring("body", 8, "leather", 1.6)
    s.rows("body", "front", 8, ["   gg   "], {"g": ("gold", 2.8)})
    for arm in s.limbs("arm"):
        s.fill(arm, "linen", shade=2.2)
        s.ring(arm, 9, "olive", 1.8)
        s.fill(arm, "skin", (10, 11), ("bottom", *SIDES), 2.4)
    for leg in s.limbs("leg"):
        s.fill(leg, "brown", shade=1.9)
    s.boots("dark_leather", 8)
    # A long open coat.
    s.fill("jacket", "olive", (0, 11), ("back",), 2.2)
    for leg, x in zip(s.limbs("pants"), ((0, 1), (2, 3))):
        s.fill(leg, "olive", (0, 5), ("back",), 1.9)
        s.fill(leg, "olive", (0, 5), ("front",), 1.9, columns=x)
    return s


def village_farmer():
    s = Skin(6)
    s.fill("head", "tan")
    s.face("tan", "brown", "brown")
    for side in ("right", "left", "back"):
        s.fill("head", "brown", (0, 7), (side,), 2.2)
    s.rows("head", "front", 0, ["hhhhhhhh", "hhh  hhh", "h      h"], {"h": ("brown", 2.4)})
    s.rows("head", "right", 3, ["     sss", "     sss", "      ss", "      ss"], {"s": ("tan", 2.4)})
    s.rows("head", "left", 3, ["sss     ", "sss     ", "ss      ", "ss      "], {"s": ("tan", 2.4)})
    # A straw hat.
    s.fill("hat", "gold", None, ("top",), 2.9)
    for side in SIDES:
        s.fill("hat", "gold", (0, 1), (side,), 2.4)
        s.ring("hat", 1, "crimson", 2.0, (side,))
        s.ring("hat", 2, "gold", 3.2, (side,))
    s.rows("jacket", "back", 0, ["  hhhh  ", "  hHhh  ", "   hh   "], {"h": ("brown", 2), "H": ("brown", 3)})
    s.fill("body", "green", shade=2.6)
    s.fill("body", "leather", (3, 11), ("front",), 2.6, columns=(1, 6))
    s.rows("body", "front", 0, [" l tt l ", " l    l ", " l    l "], {"l": ("leather", 2), "t": ("tan", 2.6)})
    s.ring("body", 8, "dark_leather", 1.8)
    s.rows("body", "front", 5, ["  dddd  ", "  llll  "], {"d": ("leather", 1), "l": ("leather", 3)})
    for arm in s.limbs("arm"):
        s.fill(arm, "green", (0, 5), ("top", *SIDES), 2.5)
        s.ring(arm, 5, "green", 3.6)
        s.fill(arm, "tan", (6, 11), ("bottom", *SIDES), 2.2)
    for leg in s.limbs("leg"):
        s.fill(leg, "brown", shade=2.3)
        s.rows(leg, "front", 3, [" pp ", " pp "], {"p": ("leather", 3)})  # patched knee
    s.boots("leather", 9)
    return s


def royal_banker():
    s = Skin(8)
    s.fill("head", "skin")
    s.face("skin", "green", "brown")
    # Combed hair and a flat cap with a gold band.
    for side in ("right", "left", "back"):
        s.fill("head", "brown", (0, 5), (side,), 1.6)
    s.rows("head", "front", 0, ["hhhhhhhh", "hhhhhhhh", "h      h"], {"h": ("brown", 1.6)})
    s.fill("hat", "crimson", None, ("top",), 2.6)
    for side in SIDES:
        s.fill("hat", "crimson", (0, 1), (side,), 2.2)
        s.ring("hat", 2, "gold", 3.0, (side,))
    # A white shirt under a red coat with gold edges, and a purse on the belt.
    s.fill("body", "linen", shade=3.0)
    s.fill("body", "crimson", (0, 11), ("right", "left", "back"), 2.2)
    s.rows("body", "front", 0, ["ccglllgc"] * 3 + ["ccglblgc", "ccgllgcc", "ccglbgcc", "ccgllgcc", "cccggccc"],
           {"c": ("crimson", 2.2), "g": ("gold", 2.8), "l": ("linen", 3.2), "b": ("gold", 1.8)})
    s.ring("body", 8, "dark_leather", 1.8)
    s.rows("jacket", "front", 8, ["     pp ", "     pP ", "     pp "], {"p": ("leather", 2.6), "P": ("gold", 3.4)})
    for arm in s.limbs("arm"):
        s.fill(arm, "crimson", shade=2.2)
        s.ring(arm, 8, "gold", 2.8)
        s.ring(arm, 9, "linen", 3.4)
        s.fill(arm, "skin", (10, 11), ("bottom", *SIDES), 2.4)
    for leg in s.limbs("leg"):
        s.fill(leg, "slate", shade=1.8)
    s.boots("dark_leather", 9)
    for leg, x in zip(s.limbs("pants"), ((0, 1), (2, 3))):
        s.fill(leg, "crimson", (0, 4), ("back",), 1.9)
        s.fill(leg, "crimson", (0, 4), ("front",), 1.9, columns=x)
    return s


def bandit_chief():
    s = Skin(9)
    s.fill("head", "tan")
    s.face("tan", "gold", "black", False)
    # Shaved at the sides, a red band, a scar, and a scarf over the mouth.
    s.fill("head", "black", None, ("top",), 1.6)
    s.rows("head", "front", 0, ["kkkkkkkk", "kkkkkkkk"], {"k": ("black", 1.6)})
    for side in ("right", "left", "back"):
        s.fill("head", "black", (0, 5), (side,), 1.4)
    for side in SIDES:
        s.ring("hat", 2, "crimson", 3.0, (side,))
        s.fill("hat", "crimson", (6, 7), (side,), 1.8)
    s.rows("hat", "back", 3, ["   cc   ", "   cc   ", "    c   "], {"c": ("crimson", 2.4)})
    s.rows("head", "front", 3, ["      r ", "        ", "      r "], {"r": ("red_hair", 3)})
    # Studded leather, open over a dark shirt, with a fur collar.
    s.fill("body", "black", shade=1.6)
    s.fill("jacket", "dark_leather", (0, 11), ("front", "back", "right", "left"), 2.4)
    s.rows("jacket", "front", 2, ["llkkkkll", "llkkkkll", "lskkkksl", "llkkkkll", "lskkkksl"], {"l": ("leather", 2), "k": ("black", 1.6), "s": ("steel", 3.4)})
    for side in SIDES:
        s.fill("jacket", "gray", (0, 1), (side,), 1.8, 1.0)
    s.ring("jacket", 8, "leather", 3.4)
    s.rows("jacket", "front", 8, ["   gg   "], {"g": ("gold", 3)})
    for arm in s.limbs("arm"):
        s.fill(arm, "tan", shade=2.0)
        s.fill(arm, "dark_leather", (7, 11), ("bottom", *SIDES), 2.2)
        s.ring(arm, 8, "steel", 3)
    for arm in s.limbs("sleeve"):
        s.fill(arm, "gray", (0, 2), ("top", *SIDES), 1.8, 1.0)
        s.ring(arm, 3, "steel", 2.4)
    for leg in s.limbs("leg"):
        s.fill(leg, "brown", shade=1.4)
        s.ring(leg, 5, "steel", 2.4)
    s.boots("black", 7)
    return s


def bandit():
    s = Skin(10)
    s.fill("head", "skin")
    s.face("skin", "brown", "brown")
    for side in ("right", "left", "back"):
        s.fill("head", "brown", (0, 6), (side,), 1.6)
    # A green rag over the head and a scarf over the mouth.
    s.fill("hat", "olive", None, ("top",), 2.4)
    for side in SIDES:
        s.fill("hat", "olive", (0, 1), (side,), 2.2)
        s.fill("hat", "olive", (6, 7), (side,), 1.6)
    s.fill("body", "linen", shade=1.4)
    s.fill("jacket", "leather", (0, 11), ("front", "back"), 2.2, columns=(1, 6))
    s.rows("jacket", "front", 0, ["   ll   ", "   ll   "], {"l": ("linen", 1.6)})
    s.ring("jacket", 8, "dark_leather", 2.0)
    for arm in s.limbs("arm"):
        s.fill(arm, "linen", shade=1.4)
        s.fill(arm, "skin", (7, 11), ("bottom", *SIDES), 2.0)
        s.ring(arm, 7, "linen", 2.8)
    for leg in s.limbs("leg"):
        s.fill(leg, "brown", shade=1.8)
    s.boots("dark_leather", 8)
    return s


def bandit_deputy():
    """The chief's right hand (decision 0071): a big bald man with a gray beard and an axe."""
    s = Skin(70)
    s.fill("head", "skin")
    s.face("skin", "red_hair", "gray", False)
    s.rows("head", "front", 5, ["gggggggg", "gggggggg", "gggggggg"], {"g": ("gray", 1.8)})
    s.rows("head", "front", 6, ["  kkkk  "], {"k": ("dark_leather", 1.2)})
    for side in ("right", "left"):
        s.fill("head", "gray", (5, 7), (side,), 1.8)
    # A black rag over one eye.
    for side in SIDES:
        s.ring("hat", 2, "black", 1.8, (side,))
    s.rows("hat", "front", 3, [" kkk    ", " kkk    "], {"k": ("black", 1.4)})
    # Chain under a crimson coat, crossed by a strap.
    s.fill("body", "steel", shade=1.6)
    s.fill("jacket", "crimson", (0, 11), ("front", "back"), 1.5, columns=(0, 7))
    s.fill("jacket", "crimson", (0, 11), ("right", "left"), 1.4)
    s.rows("jacket", "front", 0, ["  l     ", "   l    ", "   ll   ", "    l   ", "    ll  ", "     l  ", "     ll "], {"l": ("leather", 2.6)})
    s.ring("jacket", 8, "black", 2.2)
    s.rows("jacket", "front", 8, ["   ss   "], {"s": ("steel", 3.4)})
    for arm in s.limbs("arm"):
        s.fill(arm, "skin", shade=2.0)
        s.fill(arm, "black", (8, 11), ("bottom", *SIDES), 1.8)
        s.ring(arm, 7, "steel", 2.6)
    for arm in s.limbs("sleeve"):
        s.fill(arm, "steel", (0, 2), ("top", *SIDES), 2.6, 1.0)
        s.ring(arm, 3, "crimson", 1.6)
    for leg in s.limbs("leg"):
        s.fill(leg, "dark_leather", shade=1.8)
        s.ring(leg, 4, "steel", 2.2)
    s.boots("black", 7)
    return s


def citizen(seed, top, legs, skin="skin", hair="brown", eye="brown", style="short", beard=None, apron=None, dress=False, hat=None, belt="dark_leather", vest=None, sleeves=9):
    """One of the people without a name (decision 0061): the same cut, in cloth of their own.

    style: short, long, bun or bald; hat: a ramp for a cap, or straw or hood; sleeves: the row down to which the arm is covered.
    """
    s = Skin(seed)
    s.fill("head", skin)
    s.face(skin, eye, "gray" if hair in ("white", "gray") else hair, beard is None)
    down = {"short": 4, "long": 7, "bun": 5, "bald": 6}[style]
    for side in ("right", "left", "back"):
        s.fill("head", hair, (3 if style == "bald" else 0, down + (side == "back") * (style != "bald")), (side,), 2.1)
    if style != "bald":
        s.fill("head", hair, None, ("top",), 2.6)
        s.rows("head", "front", 0, ["hhhhhhhh", "hhh hhhh" if style == "short" else "hhh  hhh", "h      h"], {"h": (hair, 2.3)})
    if style == "long":
        s.rows("hat", "front", 2, ["h      h"] * 6, {"h": (hair, 1.8)})
        s.rows("jacket", "back", 0, ["  hhhh  ", "  hHhh  ", "  hhHh  ", "   hh   "], {"h": (hair, 1.9), "H": (hair, 3)})
    if style == "bun":
        s.rows("hat", "back", 1, ["  hHHh  ", "  hHhh  ", "   hh   "], {"h": (hair, 1.6), "H": (hair, 3)})
    if beard:
        k = {"d": (beard, 1.4), "m": (beard, 2.6)}
        for part in ("head", "hat"):
            s.rows(part, "front", 5, ["d      d", "dmmmmmmd", "dmmmmmmd"], k)
    if hat == "hood":
        s.fill("hat", top, None, ("top",), 2.4)
        for side in ("right", "left", "back"):
            s.fill("hat", top, (0, 7), (side,), 2.0)
        s.rows("hat", "front", 0, ["hhhhhhhh", "h      h", "h      h", "h      h", "h      h", "h      h", "h      h", "hh    hh"], {"h": (top, 1.8)})
    elif hat:
        ramp, band = ("gold", "leather") if hat == "straw" else (hat, hat)
        s.fill("hat", ramp, None, ("top",), 2.9)
        for side in SIDES:
            s.fill("hat", ramp, (0, 1), (side,), 2.4)
            s.ring("hat", 2, band, 1.6, (side,))
    s.fill("body", top, shade=2.3)
    s.rows("body", "front", 0, ["  tsst  ", "   tt   "], {"s": (skin, 2.4), "t": (top, 1.0)})
    s.ring("body", 8, belt, 1.8)
    if vest:
        s.fill("jacket", vest, (0, 7), ("back", "right", "left"), 2.2)
        s.fill("jacket", vest, (0, 7), ("front",), 2.2, columns=(0, 2))
        s.fill("jacket", vest, (0, 7), ("front",), 2.2, columns=(5, 7))
    for arm in s.limbs("arm"):
        s.fill(arm, skin, shade=2.3)
        s.fill(arm, top, (0, sleeves), ("top", *SIDES), 2.2)
        s.ring(arm, sleeves, top, 3.4)
    for leg in s.limbs("leg"):
        s.fill(leg, legs, shade=2.0)
    s.boots("dark_leather" if legs != "dark_leather" else "leather", 9)
    if dress:
        # A skirt down to the ankles, over both layers so that it is wider than the legs.
        for part in ("leg", "pants"):
            for leg in s.limbs(part):
                s.fill(leg, top, (0, 9), SIDES, 2.1)
                s.ring(leg, 9, top, 3.3)
        s.fill("jacket", top, (9, 11), SIDES, 2.2)
    if apron:
        s.fill("jacket", apron, (3, 11), ("front",), 2.8, columns=(1, 6))
        s.rows("jacket", "front", 1, [" a    a ", " a    a "], {"a": (apron, 2)})
        s.ring("jacket", 8, apron, 1.6)
        for leg, x in zip(s.limbs("pants"), ((1, 3), (0, 2))):
            s.fill(leg, apron, (0, 5), ("front",), 2.6, columns=x)
    return s


def priest():
    s = citizen(31, "white", "linen", "pale", "gray", "blue", "bald", dress=True, belt="gold", sleeves=10)
    s.rows("jacket", "front", 0, ["  b  b  "] * 8 + ["  g  g  "], {"b": ("blue", 3), "g": ("gold", 3)})
    for leg, x in zip(s.limbs("pants"), (2, 1)):
        s.fill(leg, "blue", (0, 3), ("front",), 3, columns=(x, x))
    s.rows("body", "front", 2, ["   gg   ", "  gggg  ", "   gg   "], {"g": ("gold", 3.4)})
    return s


def knight():
    """Plate from the neck down, a red surcoat with a gold lion's worth of trim, and grey at the temples."""
    s = Skin(32)
    s.fill("head", "skin")
    s.face("skin", "blue", "black", False)
    for side in ("right", "left", "back"):
        s.fill("head", "black", (0, 4 if side != "back" else 6), (side,), 1.9)
        s.rows("head", side, 4, ["gg      " if side == "left" else "      gg" if side == "right" else "        "], {"g": ("gray", 2)})
    s.fill("head", "black", None, ("top",), 2.2)
    s.rows("head", "front", 0, ["kkkkkkkk", "kkk kkkk", "k      k"], {"k": ("black", 2.0)})
    s.rows("head", "front", 5, ["k      k", "k kkkk k", " kk  kk "], {"k": ("black", 2.0)})
    s.fill("body", "steel", shade=2.4)
    s.fill("jacket", "crimson", (1, 11), ("front", "back"), 2.3, columns=(1, 6))
    for side in ("front", "back"):
        s.rows("jacket", side, 1, ["gccccccg", "gccggccg", "gcggggcg", "gccggccg", "gccggccg", "gccccccg"], {"c": ("crimson", 2.4), "g": ("gold", 2.8)})
    s.ring("jacket", 8, "dark_leather", 2.0)
    s.rows("jacket", "front", 8, ["   gg   "], {"g": ("gold", 3.4)})
    for arm in s.limbs("arm"):
        s.fill(arm, "steel", shade=2.2)
        s.ring(arm, 6, "steel", 0.8)
    for arm in s.limbs("sleeve"):
        s.fill(arm, "steel", (0, 3), ("top", *SIDES), 3.0)
        s.ring(arm, 3, "gold", 2.8)
        s.fill(arm, "steel", (8, 11), ("bottom", *SIDES), 2.6)
    for leg in s.limbs("leg"):
        s.fill(leg, "steel", shade=2.0)
        s.ring(leg, 5, "steel", 3.8)
        s.ring(leg, 6, "steel", 0.8)
    s.boots("steel", 8)
    for leg, x in zip(s.limbs("pants"), ((1, 3), (0, 2))):
        s.fill(leg, "crimson", (0, 3), ("front", "back"), 2.0, columns=x)
    return s


def stone_buyer():
    """Whoever buys the violet stones (decision 0072): a long cloak, a hood with nothing but a shadow in it, and the mark on the back."""
    s = Skin(72)
    s.fill("head", "black", shade=.5)
    s.rows("head", "front", 4, [" v    v "], {"v": ("violet", 4)})
    s.fill("hat", "violet", None, ("top",), 1.5)
    for side in ("right", "left", "back"):
        s.fill("hat", "violet", (0, 7), (side,), 1.2)
    s.rows("hat", "front", 0, ["vvvvvvvv", "vVVVVVVv", "vd    dv", "v      v", "v      v", "v      v", "vv    vv", "vvvvvvvv"], {"v": ("violet", 1.2), "V": ("violet", 1.9), "d": ("violet", .6)})
    s.fill("body", "black", shade=1.6)
    s.ring("body", 8, "dark_leather", 2)
    for side in ("right", "left", "back"):
        s.fill("jacket", "violet", (0, 11), (side,), 1.3)
    s.fill("jacket", "violet", (0, 11), ("front",), 1.3, columns=(0, 1))
    s.fill("jacket", "violet", (0, 11), ("front",), 1.3, columns=(6, 7))
    s.rows("jacket", "front", 0, ["vvgGgvvv"], {"v": ("violet", 1.7), "g": ("gold", 2), "G": ("gold", 3.6)})
    # An eye in a ring of rays, the same as in the ledger.
    s.rows("jacket", "back", 2, ["g  gg  g", "  gvvg  ", " gvGGvg ", "  gvvg  ", "g  gg  g"], {"g": ("gold", 2.6), "G": ("gold", 4), "v": ("violet", 3.4)})
    for arm in s.limbs("arm"):
        s.fill(arm, "black", shade=1.8)
    for arm in s.limbs("sleeve"):
        s.fill(arm, "violet", (0, 8), ("top", *SIDES), 1.4)
        s.ring(arm, 8, "gold", 2.4)
    for part in ("leg", "pants"):
        for leg in s.limbs(part):
            s.fill(leg, "violet", (0, 10), SIDES, 1.2)
            s.ring(leg, 10, "gold", 2)
    return s


def stone_mercenary():
    """Whom the buyer paid to come along (decision 0072): dark plate over mail, a cropped head and a scar."""
    s = Skin(73)
    s.fill("head", "tan")
    s.face("tan", "gray", "black", False)
    for side in ("right", "left", "back"):
        s.fill("head", "black", (0, 4), (side,), 1.5)
    s.fill("head", "black", None, ("top",), 1.8)
    s.rows("head", "front", 0, ["kkkkkkkk", "k      k"], {"k": ("black", 1.6)})
    s.rows("head", "front", 2, ["     r  ", "     r  ", "        ", "     r  "], {"r": ("red_hair", 3)})
    s.rows("head", "front", 6, [" kkkkkk ", "kkkkkkkk"], {"k": ("black", 1.9)})
    s.fill("body", "gray", shade=1.0)
    s.fill("jacket", "slate", (0, 6), SIDES, 2.4)
    s.ring("jacket", 0, "steel", 3.0)
    s.rows("jacket", "front", 1, ["  s  s  ", "   ss   ", "   ss   ", "  s  s  "], {"s": ("steel", 3.2)})
    s.ring("jacket", 7, "dark_leather", 2.4)
    s.rows("jacket", "front", 7, ["   gg   "], {"g": ("gold", 2.8)})
    s.fill("jacket", "crimson", (8, 11), ("front", "back"), 1.4, columns=(2, 5))
    for arm in s.limbs("arm"):
        s.fill(arm, "gray", shade=1.1)
        s.fill(arm, "black", (9, 11), ("bottom", *SIDES), 1.8)
    for arm in s.limbs("sleeve"):
        s.fill(arm, "slate", (0, 3), ("top", *SIDES), 2.8)
        s.ring(arm, 3, "steel", 3.2)
        s.fill(arm, "slate", (7, 9), SIDES, 2.4)
    for leg in s.limbs("leg"):
        s.fill(leg, "gray", shade=1.0)
    for leg in s.limbs("pants"):
        s.fill(leg, "slate", (4, 9), SIDES, 2.4)
        s.ring(leg, 4, "steel", 3.0)
    s.boots("black", 9)
    return s


def bandage(s, head=True, arm="left"):
    """White cloth around the head and one arm, not quite clean any more."""
    if head:
        for side in SIDES:
            s.ring("hat", 1, "white", 3.4, (side,))
            s.ring("hat", 2, "white", 2.6, (side,))
        s.rows("hat", "front", 1, ["     cc ", "      c "], {"c": ("crimson", 3)})
    s.fill(f"{arm}_sleeve", "white", (3, 8), SIDES, 3.0)
    s.ring(f"{arm}_sleeve", 5, "white", 1.4)
    s.rows(f"{arm}_sleeve", "front", 4, [" c  ", " cc "], {"c": ("crimson", 3)})
    return s


def hunter(hurt=False):
    """Who hunts in the wood (decision 0081): green and leather, and a quiver on the back."""
    s = citizen(90 + hurt, "olive", "dark_leather", skin="tan", hair="brown", beard="brown" if hurt else None, eye="green", vest="leather", hat=None if hurt else "green", belt="leather", sleeves=7)
    s.rows("jacket", "back", 0, ["     wrw", "     lll", "    lll ", "    lll ", "   lll  ", "   lll  ", "  lll   "], {"w": ("white", 3.4), "r": ("crimson", 3), "l": ("dark_leather", 2.4)})
    s.rows("jacket", "front", 0, ["l       ", " l      ", "  l     ", "   l    ", "    l   ", "     l  ", "      l "], {"l": ("dark_leather", 1.6)})
    return bandage(s) if hurt else s


def patrolman_hurt():
    """Whose shield the axe has split (decision 0071)."""
    s = city_guard()
    for side in ("top", "bottom", *SIDES):
        u, v, w, h = s.area("hat", side)
        s.a[v:v + h, u:u + w] = 0
    return bandage(s)


def courier():
    s = citizen(93, "blue", "linen", hair="gold", eye="blue", hat="blue", belt="gold", sleeves=9)
    # A bag at the side, on a strap across the chest.
    s.rows("jacket", "front", 0, ["l       ", " l      ", "  l     ", "   l    ", "    l   ", "     l  ", "      l ", "       l"], {"l": ("leather", 2.8)})
    s.rows("jacket", "back", 0, ["       l", "      l ", "     l  ", "    l   ", "   l    ", "  l     ", " l      ", "l       "], {"l": ("leather", 2.4)})
    s.fill("jacket", "leather", (7, 11), ("left",), 2.6)
    s.rows("jacket", "left", 8, [" gg "], {"g": ("gold", 3.2)})
    return s


def peddler(robbed=False):
    """Who lost all he had to the bandits, and gets it back (decision 0081)."""
    s = citizen(94, "linen", "brown", hair="black", beard="black", eye="brown", vest=None if robbed else "olive", hat=None if robbed else "olive", belt="leather" if robbed else "gold", sleeves=8)
    if robbed:
        s.rows("body", "front", 4, ["  s     ", " ss     ", "      s ", "        ", "    ss  "], {"s": ("skin", 2.2)})
        s.rows("head", "front", 5, ["      c "], {"c": ("crimson", 2.4)})
        s.rows("left_leg", "front", 4, [" ss ", "  s "], {"s": ("skin", 2.2)})
        for arm in s.limbs("arm"):
            s.fill(arm, "skin", (6, 8), SIDES, 2.2)
    return s


def child(seed, costume, **looks):
    """One of the children who play at beating the demon king (decision 0085). They dress up with whatever there is at home."""
    s = citizen(seed, legs="brown", sleeves=5, **looks)
    if costume == "elf":
        # A cloak, a wreath of leaves and ears of paper.
        s.fill("jacket", "green", (0, 10), ("back", "right", "left"), 2.6)
        s.rows("jacket", "front", 0, ["gg    gg", "g GGGG g", "g      g"], {"g": ("green", 2.8), "G": ("green", 3.6)})
        for side in SIDES:
            s.rows("hat", side, 0, ["g gg g g", "GgGGgGgG", " G  G  G"], {"g": ("green", 4), "G": ("green", 3)})
        for side in ("right", "left"):
            s.rows("hat", side, 2, ["  w     ", "  ww    ", "  www   ", "   ww   "] if side == "right" else ["     w  ", "    ww  ", "   www  ", "   ww   "], {"w": ("pale", 4)})
    elif costume == "dwarf":
        # A cooking pot for a helmet and a beard of wool.
        s.fill("hat", "steel", None, ("top",), 3.0)
        for side in SIDES:
            s.fill("hat", "steel", (0, 1), (side,), 2.6)
            s.ring("hat", 2, "steel", 3.8, (side,))
        beard = {"w": ("white", 3.2), "W": ("white", 4), "g": ("gray", 3)}
        s.rows("hat", "front", 5, ["w wwww w", "wwWggWww", "wWwwwwWw"], beard)
        s.rows("jacket", "front", 0, [" wWwwWw ", " wwWWww ", "  wWWw  ", "  gwwg  ", "   wg   "], beard)
        s.ring("jacket", 8, "leather", 2.6)
        s.rows("jacket", "front", 8, ["   GG   "], {"G": ("gold", 3.6)})
    elif costume == "demon":
        # Mother's dark shawl, horns of paper and a frown drawn with coal.
        for side in ("back", "right", "left"):
            s.fill("jacket", "violet", (0, 11), (side,), 1.8)
        s.rows("jacket", "front", 0, ["vvvvvvvv", "v      v", "v      v"], {"v": ("violet", 2.4)})
        for leg in s.limbs("pants"):
            s.fill(leg, "violet", (0, 4), ("back",), 1.5)
        for side in SIDES:
            s.ring("hat", 1, "violet", 2.6, (side,))
        s.rows("hat", "front", 0, ["wW    Ww", "vWv  vWv", " w    w "], {"w": ("white", 2.6), "W": ("white", 4), "v": ("violet", 2.6)})
        s.rows("head", "front", 3, [" k    k ", "  k  k  "], {"k": ("black", 1)})
    else:
        # Everybody's hero: a red cape and a band around the head.
        s.fill("jacket", "crimson", (0, 11), ("back",), 2.8)
        s.rows("jacket", "front", 0, ["cc    cc", " c    c "], {"c": ("crimson", 3)})
        for leg in s.limbs("pants"):
            s.fill(leg, "crimson", (0, 3), ("back",), 2.4)
        for side in SIDES:
            s.ring("hat", 2, "gold", 3.2, (side,))
        s.rows("hat", "front", 2, ["   GG   "], {"G": ("blue", 4)})
        s.rows("jacket", "front", 3, ["  ssss  ", "  sSSs  ", "  ssss  ", "   ss   "], {"s": ("steel", 2.6), "S": ("gold", 3.4)})
    return s


RED, BUN, SMALL = (dict(top="olive", hair="red_hair", eye="green"), dict(top="blue", hair="black", eye="brown", style="bun", dress=True), dict(top="gray", hair="brown", eye="brown", skin="tan"))


def elf_watcher():
    """Whoever looks out from between the trees and is gone (decision 0085)."""
    s = citizen(97, "green", "dark_leather", skin="pale", hair="gold", eye="green", style="long", hat="hood", belt="leather", sleeves=10)
    # The face lies in the shade of the hood, with fair hair on both sides of it.
    s.rows("head", "front", 0, ["ssssssss", "ssssssss", "hsssssh "], {"s": ("pale", 0.4), "h": ("gold", 2)})
    s.rows("hat", "front", 0, ["gggggggg", "gGGGGGGg", "g      g", "gh    hg", "gh    hg", "gh    hg", "gh    hg", "ggh  hgg"], {"g": ("green", 1.6), "G": ("green", 2.4), "h": ("gold", 3)})
    for side in ("right", "left", "back"):
        s.fill("jacket", "green", (0, 11), (side,), 1.8)
    s.rows("jacket", "front", 0, ["gghGGhgg", "gGhssGgg", "gg h  gg", "gg    gg", "gg    gg", "gg    gg", "gg    gg", "gg    gg", "gg    gg", "gg    gg", "gg    gg", "gg    gg"],
           {"g": ("green", 1.8), "G": ("green", 2.8), "h": ("gold", 2.6), "s": ("steel", 4)})
    for leg, x in zip(s.limbs("pants"), ((0, 1), (2, 3))):
        s.fill(leg, "green", (0, 10), ("back", "right", "left"), 1.6)
        s.fill(leg, "green", (0, 10), ("front",), 1.6, columns=x)
        s.ring(leg, 10, "olive", 2.6)
    # Leaves sewn onto it.
    for side, x, y in (("back", 2, 3), ("back", 5, 5), ("back", 3, 8), ("right", 1, 4), ("left", 2, 7), ("back", 6, 9)):
        s.dot("jacket", side, x, y, "green", 4)
        s.dot("jacket", side, x, y + 1, "olive", 3)
    return s


def bandit_bound():
    """One of those the patrol has caught (decision 0085)."""
    s = bandit()
    for y in (4, 6):
        s.ring("jacket", y, "linen", 3.4 if y == 4 else 2.8)
        for arm in s.limbs("sleeve"):
            s.ring(arm, y, "linen", 3.4 if y == 4 else 2.8)
    return s



def foreman():
    """Who has dug in the sapphire mine for twenty years (decision 0091): a kerchief, rolled sleeves and dust on everything."""
    s = citizen(120, "slate", "dark_leather", skin="tan", hair="red_hair", style="bun", eye="green", apron="leather", belt="gold", sleeves=5)
    for side in SIDES:
        s.ring("hat", 0, "crimson", 3.2, (side,))
        s.ring("hat", 1, "crimson", 2.6, (side,))
        s.ring("hat", 2, "crimson", 2.0, (side,))
    s.fill("hat", "crimson", None, ("top",), 2.8)
    s.rows("hat", "back", 3, ["   cc   ", "  c  c  "], {"c": ("crimson", 2.4)})
    # Dust of the stone, blue in one place.
    s.rows("jacket", "front", 5, ["  g     ", "      g ", " b   g  "], {"g": ("gray", 2.6), "b": ("blue", 3.6)})
    s.rows("head", "front", 5, ["g       ", " g      "], {"g": ("gray", 1.8)})
    for arm in s.limbs("arm"):
        s.fill(arm, "dark_leather", (9, 11), ("bottom", *SIDES), 2.2)
        s.ring(arm, 9, "leather", 3.4)
    return s


def miner_boy():
    """The youngest of the mine: a helmet with a candle, too big for him."""
    s = citizen(121, "linen", "slate", skin="skin", hair="brown", eye="blue", vest="leather", belt="dark_leather", sleeves=6)
    s.fill("hat", "steel", None, ("top",), 2.6)
    for side in SIDES:
        s.fill("hat", "steel", (0, 1), (side,), 2.2)
        s.ring("hat", 2, "steel", 3.6, (side,))
    s.rows("hat", "front", 0, ["   oo   ", "   ww   "], {"o": ("gold", 4), "w": ("white", 3.6)})
    s.rows("head", "front", 5, ["      g ", " g      "], {"g": ("gray", 1.4)})
    return s


PEOPLE = {"royal_smith": smith, "royal_banker": royal_banker, "guild_clerk": guild_clerk, "city_guard": city_guard,
          "village_chief": village_chief, "village_farmer": village_farmer, "knight": knight, "priest": priest}
# The chief's son (decision 0057), who was out for wood.
PEOPLE["young_man"] = lambda: citizen(60, "linen", "brown", hair="brown", eye="green", vest="green", belt="leather", sleeves=6)
# Who brings steel and what the village sends to the kingdom (decision 0071).
PEOPLE["merchant"] = lambda: citizen(71, "white", "slate", hair="brown", beard="brown", eye="green", vest="blue", hat="crimson", belt="gold", sleeves=9)
PEOPLE |= {"stone_buyer": stone_buyer, "stone_mercenary": stone_mercenary}
# Who sells potions on the kingdom's plaza (decision 0077).
PEOPLE["potion_seller"] = lambda: citizen(77, "green", "linen", hair="black", style="long", eye="olive", hat="crimson", apron="linen", belt="gold", dress=True, sleeves=7)
# Whom the story sends into the world (decision 0081).
PEOPLE |= {"hunter": hunter, "hunter_hurt": lambda: hunter(True), "patrolman_hurt": patrolman_hurt, "courier": courier, "peddler": peddler, "peddler_robbed": lambda: peddler(True)}
PEOPLE["surveyor"] = lambda: citizen(92, "linen", "dark_leather", skin="pale", hair="black", eye="olive", vest="green", hat="green", belt="gold", sleeves=8)
# Whom one gets to know by a favor (decision 0085): three children, each as whatever they are playing, and who is looking for them.
PEOPLE |= {"child_elf": lambda: child(100, "elf", **RED), "child_dwarf": lambda: child(101, "dwarf", **BUN), "child_demon": lambda: child(102, "demon", **SMALL),
           "child_elf_small": lambda: child(102, "elf", **SMALL), "child_demon_red": lambda: child(100, "demon", **RED), "child_human": lambda: child(100, "human", **RED),
           "mother": lambda: citizen(95, "slate", "linen", hair="brown", style="bun", eye="brown", vest="crimson", apron="linen", dress=True, sleeves=6),
           "elf_watcher": elf_watcher, "bandit_bound": bandit_bound}
# Who lives in the mage tower (decision 0088): robes of blue with gold, the older the darker.
PEOPLE |= {"mage_apprentice": lambda: citizen(110, "blue", "slate", hair="brown", eye="brown", dress=True, belt="gold", vest="slate", sleeves=10),
           "mage_apprentice_girl": lambda: citizen(111, "blue", "slate", skin="pale", hair="red_hair", style="long", eye="green", dress=True, belt="gold", hat="slate", sleeves=10),
           "mage_gardener": lambda: citizen(112, "blue", "slate", skin="tan", hair="black", style="bun", eye="olive", dress=True, apron="linen", belt="gold", sleeves=6),
           "mage_elder": lambda: citizen(113, "slate", "slate", hair="white", beard="white", eye="blue", dress=True, belt="gold", vest="blue", hat="blue", sleeves=10),
           "mage_elder_woman": lambda: citizen(114, "slate", "slate", skin="pale", hair="white", style="long", eye="blue", dress=True, belt="gold", hat="hood", sleeves=10),
           # Who puts enchants on blades, on the third floor (decision 0090).
           "mage_master": lambda: citizen(115, "blue", "blue", skin="tan", hair="gray", beard="gray", eye="blue", dress=True, belt="gold", vest="slate", sleeves=10)}
# Whom the orcs drove from the sapphire mine (decision 0091).
PEOPLE |= {"foreman": foreman, "miner_boy": miner_boy,
           "farmer_woman": lambda: citizen(122, "olive", "brown", skin="tan", hair="brown", style="long", eye="brown", hat="straw", apron="linen", dress=True, sleeves=6)}
# Those without a name (decision 0061).
PEOPLE |= {f"townsfolk_{name}": lambda look=look: citizen(**look) for name, look in {
    "baker": dict(seed=40, top="linen", legs="brown", hair="red_hair", apron="white", hat="white", sleeves=5),
    "fishmonger": dict(seed=41, top="blue", legs="slate", skin="tan", hair="black", beard="black", apron="dark_leather", sleeves=5),
    "grocer": dict(seed=42, top="green", legs="brown", hair="brown", style="bun", apron="linen", dress=True, eye="green", sleeves=6),
    "weaver": dict(seed=43, top="crimson", legs="linen", skin="pale", hair="black", style="long", dress=True, belt="gold", eye="olive"),
    "gardener": dict(seed=44, top="olive", legs="leather", skin="tan", hair="gray", beard="gray", hat="straw", vest="leather", sleeves=6),
    "worker": dict(seed=45, top="gray", legs="dark_leather", skin="tan", hair="brown", apron="leather", sleeves=4),
    "man_blue": dict(seed=46, top="linen", legs="slate", hair="brown", vest="blue", eye="blue"),
    "man_red": dict(seed=47, top="white", legs="brown", skin="tan", hair="black", beard="black", vest="crimson", hat="crimson"),
    "man_green": dict(seed=48, top="green", legs="dark_leather", skin="pale", hair="red_hair", eye="green", hat="green"),
    "woman_blue": dict(seed=49, top="blue", legs="linen", hair="gold", style="long", dress=True, eye="blue"),
    "woman_green": dict(seed=50, top="green", legs="linen", skin="tan", hair="black", style="bun", dress=True, vest="linen"),
    "woman_red": dict(seed=51, top="linen", legs="crimson", skin="pale", hair="red_hair", style="long", vest="crimson", dress=True, eye="green"),
    "old_man": dict(seed=52, top="gray", legs="brown", skin="pale", hair="white", style="bald", beard="white", vest="olive", eye="gray"),
    "old_woman": dict(seed=53, top="slate", legs="linen", hair="white", style="bun", dress=True, apron="linen", eye="gray"),
    "traveller": dict(seed=54, top="brown", legs="slate", skin="tan", hair="brown", hat="hood", belt="leather"),
    "boy": dict(seed=55, top="olive", legs="brown", hair="gold", sleeves=5, eye="blue"),
    "girl": dict(seed=56, top="crimson", legs="linen", hair="brown", style="long", dress=True, sleeves=5, eye="green"),
}.items()}
# Bosses and their men until models of their own are there (decisions 0038 and 0040), one folder up.
BOSSES = {"bandit_chief": bandit_chief, "bandit": bandit, "bandit_deputy": bandit_deputy}


def look(skin, back=False):
    """The figure from the front or the back, both layers."""
    s, out = skin, Image.new("RGBA", (18, 34))
    img = Image.fromarray(s.a)
    order = [("head", 5, 1), ("body", 5, 9), ("right_arm", 1, 9), ("left_arm", 13, 9), ("right_leg", 5, 21), ("left_leg", 9, 21)]
    over = {"head": "hat", "body": "jacket", "right_arm": "right_sleeve", "left_arm": "left_sleeve", "right_leg": "right_pants", "left_leg": "left_pants"}
    for part, x, y in order:
        w = BOXES[part][2]
        at = (18 - x - w if back else x, y)
        for name in (part, over[part]):
            u, v, w2, h = s.area(name, "back" if back else "front")
            piece = img.crop((u, v, u + w2, v + h))
            out.alpha_composite(piece, at)
    return out


def main():
    options = argparse.ArgumentParser()
    options.add_argument("--preview")
    args = options.parse_args()
    made = {name: draw() for name, draw in (PEOPLE | BOSSES).items()}
    if args.preview:
        sheet = Image.new("RGBA", (len(made) * 40, 36), (96, 116, 100, 255))
        for i, skin in enumerate(made.values()):
            sheet.alpha_composite(look(skin), (i * 40 + 1, 1))
            sheet.alpha_composite(look(skin, True), (i * 40 + 20, 1))
        sheet.resize((sheet.width * 9, sheet.height * 9), Image.NEAREST).save(args.preview)
        return
    OUT.mkdir(parents=True, exist_ok=True)
    for name, skin in made.items():
        Image.fromarray(skin.a).save((OUT.parent if name in BOSSES else OUT) / f"{name}.png", optimize=True)
    print(len(made), "skins")


if __name__ == "__main__":
    main()
