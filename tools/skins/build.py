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
    "olive": "26240f 3a3718 514d23 6a6531 847f43",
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


PEOPLE = {"royal_smith": smith, "royal_banker": royal_banker, "guild_clerk": guild_clerk, "city_guard": city_guard,
          "village_chief": village_chief, "village_farmer": village_farmer}
# Bosses and their men until models of their own are there (decisions 0038 and 0040), one folder up.
BOSSES = {"bandit_chief": bandit_chief, "bandit": bandit}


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
