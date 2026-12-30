"""Makes the ruin keeper and the fallen elf of the old ruin (decision 0093). Usage: python tools/mobs/ruins.py

Stand-ins, until models of their own are there: a Blockbench file goes through build.py instead and ends in the same
place under the same name. The space is the one of beasts.py: x to the left hand, y down with the ground at 24, z
backwards. The keeper has the bones that GoblinModel.java looks for and three animations of its own; the elf is moved by
ElfModel.java alone. The goblin wrapped in stone is made in build.py, out of the oliveear.
"""
import json

import numpy as np
from PIL import Image

from beasts import ASSETS, FUR, Sheet, r

# Dark to light.
FUR |= {"granite": [(0x35, 0x3B, 0x38), (0x48, 0x50, 0x4B), (0x5D, 0x66, 0x5F), (0x74, 0x7E, 0x75), (0x90, 0x9A, 0x8E)],
        "cut": [(0x4C, 0x52, 0x4C), (0x64, 0x6B, 0x62), (0x7D, 0x85, 0x79), (0x98, 0xA0, 0x92), (0xB5, 0xBC, 0xAC)],
        "mossy": [(0x2C, 0x3B, 0x22), (0x3B, 0x50, 0x2B), (0x4E, 0x67, 0x36), (0x64, 0x80, 0x45), (0x7D, 0x99, 0x58)],
        "robe": [(0x17, 0x14, 0x22), (0x22, 0x1D, 0x31), (0x2F, 0x28, 0x42), (0x3E, 0x35, 0x55), (0x50, 0x46, 0x6B)],
        "lining": [(0x1E, 0x2E, 0x26), (0x2A, 0x3F, 0x33), (0x38, 0x53, 0x43), (0x4A, 0x69, 0x55), (0x60, 0x82, 0x6B)],
        "trim": [(0x5E, 0x4F, 0x2C), (0x7A, 0x68, 0x3B), (0x98, 0x83, 0x4E), (0xB5, 0x9F, 0x66), (0xD0, 0xBD, 0x88)],
        "pale": [(0x8D, 0x77, 0x78), (0xA9, 0x92, 0x90), (0xC3, 0xAE, 0xA9), (0xD8, 0xC6, 0xBF), (0xE9, 0xDB, 0xD4)],
        "silver": [(0x6E, 0x73, 0x80), (0x8A, 0x90, 0x9D), (0xA6, 0xAC, 0xB8), (0xC1, 0xC7, 0xD0), (0xDC, 0xE1, 0xE8)],
        "wood": [(0x23, 0x1B, 0x18), (0x33, 0x28, 0x22), (0x45, 0x37, 0x2E), (0x59, 0x48, 0x3B), (0x70, 0x5C, 0x4B)]}
ROCKS = ("granite", "cut", "mossy")


class RuinSheet(Sheet):
    def face(self, wide, high, what, side):
        out = super().face(wide, high, what, side)
        if what in ROCKS:  # no hairs: rough, lit along its upper edges, cracked here and there
            x0, y0, x1, y1 = out
            h, w = y1 - y0, x1 - x0
            shade = 2 + self.random.integers(-1, 2, (h, w)) * .7 + {"up": .8, "down": -1}.get(side, 0)
            shade[0] += 1.1
            shade[:, 0] += .5
            shade[-1] -= 1
            shade[:, -1] -= .6
            for _ in range(w * h // 90):
                x, y = self.random.integers(0, w), self.random.integers(0, h)
                for _ in range(5):
                    shade[y % h, x % w] = 0
                    x, y = x + self.random.integers(-1, 2), y + 1
            self.image[y0:y1, x0:x1, :3] = np.array(FUR[what], np.uint8)[np.clip(np.round(shade), 0, 4).astype(int)]
        return out


def keeper():
    """A statue of the elves, as wide as a door. Smooth in front; its back has burst open and is full of violet stone."""
    bones = {
        "root": (None, (0, 24, 0), []),
        "body": ("root", (0, 10, 0), [
            ((0, -1.4, -.2), (8.6, 6.4, 4.6), (0, 0, 0), "granite"), ((0, 7.4, 0), (5.4, 2.8, 3.9), (0, 0, 0), "granite"), ((0, 5.4, -.2), (6.4, 1.0, 4.3), (0, 0, 0), "cut"),
            ((0, -2.6, -5.0), (6.0, 4.4, .7), (0, 0, 0), "cut"), ((0, -2.6, -5.9), (.7, 3.2, .4), (0, 0, 0), "granite"), ((2.3, -4.2, -5.8), (2.0, .6, .4), (0, 0, -28), "granite"), ((-2.3, -4.2, -5.8), (2.0, .6, .4), (0, 0, 28), "granite"),
            ((0, 9.4, -4.2), (2.4, 3.6, .5), (0, 0, 0), "mossy"),
            # what has burst out of its back
            ((0, -2.4, 4.6), (3.6, 3.8, .6), (0, 0, 0), "stone"), ((0, -3.2, 6.4), (1.3, 1.3, 3.0), (18, 0, 0), "stone"), ((2.7, -.6, 5.8), (1.0, 1.0, 2.4), (-14, 26, 0), "stone"), ((-2.6, -4.6, 5.8), (1.0, 1.0, 2.3), (24, -24, 0), "stone"),
            ((-2.2, .4, 5.6), (.8, .8, 1.9), (-22, -18, 0), "stone"), ((2.4, -5.4, 5.6), (.8, .8, 1.8), (30, 18, 0), "stone"),
            ((-6.6, -1.8, 4.7), (1.6, 4.8, .7), (0, 0, 6), "granite"), ((6.6, -2.6, 4.7), (1.6, 4.2, .7), (0, 0, -8), "granite"), ((1.6, 4.0, 4.7), (4.2, 1.0, .6), (0, 0, 8), "granite")]),
        "head": ("body", (0, -7.8, -.8), [
            ((0, -11.2, -1.2), (3.5, 3.4, 3.4), (0, 0, 0), "cut"), ((0, -13.2, -4.6), (3.9, .9, .8), (0, 0, 0), "granite"), ((0, -9.4, -4.9), (.8, 1.8, .5), (0, 0, 0), "granite"),
            ((4.2, -12.4, -.2), (.7, 1.3, 2.6), (24, 0, 0), "cut"), ((-4.2, -12.4, -.2), (.7, 1.3, 2.6), (24, 0, 0), "cut"), ((0, -14.8, -1.0), (2.6, .6, 2.6), (0, 0, 0), "mossy")])}
    for side, s in (("left", 1), ("right", -1)):
        x = s * 11.6
        bones[f"{side}_arm"] = ("body", (s * 10.0, -5.0, 0), [((x, -5.2, 0), (3.5, 3.2, 3.8), (0, 0, s * 8), "granite"), ((x, .6, 0), (2.5, 3.4, 2.7), (0, 0, 0), "granite")])
        bones[f"{side}_elbow"] = (f"{side}_arm", (x, 4.0, 0), [((x, 8.6, 0), (3.3, 4.6, 3.3), (0, 0, 0), "granite"), ((x, 6.0, 0), (3.6, .8, 3.6), (0, 0, 0), "cut"), ((x, 14.6, -.2), (3.0, 1.9, 3.0), (0, 0, 0), "granite")])
        leg = s * 4.0
        bones[f"{side}_thigh"] = ("root", (leg, 11.0, 0), [((leg, 13.8, 0), (3.0, 3.4, 3.2), (0, 0, 0), "granite")])
        bones[f"{side}_shin"] = (f"{side}_thigh", (leg, 16.8, 0), [((leg, 20.4, 0), (3.5, 3.6, 3.6), (0, 0, 0), "granite"), ((leg, 23.0, -1.0), (3.7, 1.0, 4.4), (0, 0, 0), "cut")])
    # The door it once kept, on its left arm.
    bones["left_elbow"][2].extend([((12.0, 7.4, -4.9), (6.4, 10.4, 1.3), (0, 0, 0), "granite"), ((12.0, 7.4, -6.4), (5.0, 8.8, .4), (0, 0, 0), "cut"), ((12.0, 7.4, -7.0), (.6, 7.0, .4), (0, 0, 0), "granite"),
                                   ((13.9, 4.2, -7.0), (2.2, .6, .4), (0, 0, -34), "granite"), ((10.1, 4.2, -7.0), (2.2, .6, .4), (0, 0, 34), "granite"), ((14.6, -2.6, -5.2), (3.2, .8, 1.7), (0, 0, 0), "mossy")])
    return bones


def moves():
    """Times in seconds, turns in degrees. The blow falls at 0.36, where GoblinModel.java expects it."""
    def turn(*keys):
        return {"rotation": {"smooth": True, "keys": [list(k) for k in keys]}}

    def legs(side):
        flip = 0 if side == "left" else .7
        there = lambda t: (t + flip) % 1.4
        thigh = sorted((there(t), x) for t, x in ((0, -24), (.35, -4), (.7, 16), (.95, 2), (1.15, -26)))
        shin = sorted((there(t), x) for t, x in ((0, 6), (.35, 4), (.7, 14), (.95, 38), (1.15, 30)))
        close = lambda keys: ([[0, keys[0][1] if keys[0][0] == 0 else round((keys[0][1] + keys[-1][1]) / 2, 2), 0, 0]] + [[round(t, 3), x, 0, 0] for t, x in keys if t > 0]
                              + [[1.4, keys[0][1] if keys[0][0] == 0 else round((keys[0][1] + keys[-1][1]) / 2, 2), 0, 0]])
        return close(thigh), close(shin)

    run = {"root": {"position": {"smooth": True, "keys": [[0, 0, -.9, 0], [.35, 0, .3, 0], [.7, 0, -.9, 0], [1.05, 0, .3, 0], [1.4, 0, -.9, 0]]}},
           "body": turn((0, 5, -5, 3), (.35, 3, 0, 0), (.7, 5, 5, -3), (1.05, 3, 0, 0), (1.4, 5, -5, 3)),
           "head": turn((0, -4, 5, -3), (.7, -4, -5, 3), (1.4, -4, 5, -3)),
           "right_arm": turn((0, -14, 0, 4), (.7, 14, 0, 4), (1.4, -14, 0, 4)), "right_elbow": turn((0, -20, 0, 0), (.7, -8, 0, 0), (1.4, -20, 0, 0)),
           "left_arm": turn((0, 4, 0, -4), (.7, -4, 0, -4), (1.4, 4, 0, -4))}
    for side in ("left", "right"):
        thigh, shin = legs(side)
        run[f"{side}_thigh"], run[f"{side}_shin"] = turn(*thigh), turn(*shin)
    # It leans back and turns away, the fist high behind its head; then its whole weight goes down with it.
    attack = {"body": turn((0, 0, 0, 0), (.22, -12, 24, 0), (.29, -10, 26, 0), (.36, 20, -18, 0), (.5, 24, -20, 0), (.87, 0, 0, 0)),
              "head": turn((0, 0, 0, 0), (.22, 8, -20, 0), (.36, -12, 14, 0), (.5, -12, 14, 0), (.87, 0, 0, 0)),
              "right_arm": turn((0, 0, 0, 0), (.22, -168, 0, 12), (.29, -172, 0, 12), (.36, -62, 0, 0), (.5, -48, 0, 0), (.87, 0, 0, 0)),
              "right_elbow": turn((0, 0, 0, 0), (.22, -62, 0, 0), (.29, -66, 0, 0), (.36, -8, 0, 0), (.5, -6, 0, 0), (.87, 0, 0, 0)),
              "left_arm": turn((0, 0, 0, 0), (.22, -12, 0, 0), (.36, 26, 0, 0), (.5, 26, 0, 0), (.87, 0, 0, 0)),
              "right_thigh": turn((0, 0, 0, 0), (.22, 12, 0, 0), (.36, -22, 0, 0), (.5, -22, 0, 0), (.87, 0, 0, 0)), "right_shin": turn((0, 0, 0, 0), (.22, 6, 0, 0), (.36, 26, 0, 0), (.5, 26, 0, 0), (.87, 0, 0, 0)),
              "left_thigh": turn((0, 0, 0, 0), (.36, 14, 0, 0), (.5, 14, 0, 0), (.87, 0, 0, 0))}
    return {"run": {"length": 1.4, "loop": True, "bones": run}, "attack": {"length": .87, "loop": False, "bones": attack}, "jump": {"length": .5, "loop": False, "bones": {}}}


def elf():
    """Tall and thin, in a hooded robe, with long ears, a staff, and three violet stones grown into the body."""
    bones = {
        "root": (None, (0, 24, 0), []),
        "body": ("root", (0, 11, 0), [
            ((0, 4.6, 0), (3.6, 4.6, 2.0), (0, 0, 0), "robe"), ((0, 10.0, 0), (3.2, 1.6, 2.0), (0, 0, 0), "robe"), ((0, 9.2, 0), (3.4, .6, 2.2), (0, 0, 0), "trim"),
            ((0, .6, 0), (4.6, .9, 2.5), (0, 0, 0), "robe"), ((0, 4.2, -2.1), (.7, 4.2, .3), (0, 0, 0), "lining")]),
        "head": ("body", (0, -.4, 0), [
            ((0, -4.2, -.2), (2.9, 3.4, 2.9), (0, 0, 0), "pale"), ((3.9, -4.4, .2), (2.2, .75, .35), (0, 22, -20), "pale"), ((-3.9, -4.4, .2), (2.2, .75, .35), (0, -22, 20), "pale"),
            ((0, -7.2, .2), (3.2, .9, 3.2), (0, 0, 0), "silver"), ((0, -3.0, 2.8), (3.1, 4.6, .7), (0, 0, 0), "silver"), ((2.9, -2.4, -1.6), (.5, 4.4, .7), (0, 0, 0), "silver"), ((-2.9, -2.4, -1.6), (.5, 4.4, .7), (0, 0, 0), "silver")]),
        "hood": ("head", (0, -.4, 0), [
            ((0, -8.2, .6), (3.8, .7, 3.9), (-6, 0, 0), "robe"), ((3.5, -4.2, 1.2), (.6, 4.0, 3.0), (0, 0, 0), "robe"), ((-3.5, -4.2, 1.2), (.6, 4.0, 3.0), (0, 0, 0), "robe"), ((0, -4.0, 4.0), (3.8, 4.2, .6), (0, 0, 0), "robe"),
            ((0, -7.8, 4.6), (2.2, 1.4, 1.2), (24, 0, 0), "robe"), ((0, -7.6, -3.2), (3.4, .5, .5), (0, 0, 0), "trim")]),
        "cloak": ("body", (0, .4, 2.4), [((0, 9.6, 2.9), (4.6, 9.4, .5), (2, 0, 0), "robe"), ((0, 18.4, 3.4), (5.0, 1.0, .6), (2, 0, 0), "trim")]),
        "skirt_front": ("body", (0, 10.4, -1.6), [((0, 16.4, -1.9), (3.7, 6.2, .5), (0, 0, 0), "robe"), ((0, 16.4, -2.3), (1.1, 6.2, .3), (0, 0, 0), "lining"), ((0, 22.2, -2.1), (3.8, .5, .6), (0, 0, 0), "trim")]),
        "skirt_back": ("body", (0, 10.4, 1.6), [((0, 16.4, 1.9), (3.7, 6.2, .5), (0, 0, 0), "robe"), ((0, 22.2, 1.9), (3.8, .5, .6), (0, 0, 0), "trim")])}
    for side, s in (("left", 1), ("right", -1)):
        x = s * 5.0
        bones[f"{side}_arm"] = ("body", (s * 4.4, 1.0, 0), [((x, 3.6, 0), (1.5, 3.4, 1.6), (0, 0, 0), "robe")])
        bones[f"{side}_elbow"] = (f"{side}_arm", (x, 6.6, 0), [((x, 9.0, .3), (1.9, 2.8, 2.1), (0, 0, 0), "robe"), ((x, 11.6, .3), (2.0, .4, 2.2), (0, 0, 0), "trim"), ((x, 12.8, 0), (1.0, 1.3, 1.0), (0, 0, 0), "pale")])
        leg = s * 1.8
        bones[f"{side}_thigh"] = ("root", (leg, 11.4, 0), [((leg, 14.4, 0), (1.6, 3.2, 1.7), (0, 0, 0), "robe")])
        bones[f"{side}_shin"] = (f"{side}_thigh", (leg, 17.4, 0), [((leg, 20.4, 0), (1.4, 3.2, 1.5), (0, 0, 0), "robe"), ((leg, 23.3, -.6), (1.5, .7, 2.1), (0, 0, 0), "wood")])
        bones[f"skirt_{side}"] = ("body", (s * 3.2, 10.4, 0), [((s * 3.6, 16.4, 0), (.5, 6.2, 2.0), (0, 0, 0), "robe")])
    # The staff goes through the right fist, its head forward when the arm hangs.
    bones["staff"] = ("right_elbow", (-5.0, 13.0, 0), [((-5.0, 13.0, -1.0), (.55, .55, 14.0), (0, 0, 0), "wood"), ((-5.0, 13.0, -9.0), (.75, .75, .8), (0, 0, 0), "trim"),
                                                       ((-5.0, 11.6, -16.0), (.5, .6, 2.6), (-24, 0, 0), "wood"), ((-5.0, 14.4, -16.0), (.5, .6, 2.6), (24, 0, 0), "wood"), ((-5.0, 13.0, -17.4), (1.0, 1.0, 1.9), (0, 0, 45), "stone")])
    # What keeps it going. They break in this order, the one over its heart last.
    bones["stone_3"] = ("right_arm", (-5.4, .6, 0), [((-6.0, -.6, 0), (1.3, 2.6, 1.3), (0, 20, -34), "stone"), ((-6.6, 1.6, -.8), (.8, 1.7, .8), (20, 0, -58), "stone"), ((-5.0, -1.0, 1.4), (.8, 1.8, .8), (-30, 0, -12), "stone")])
    bones["stone_2"] = ("left_elbow", (5.4, 9.0, 0), [((7.0, 8.6, 0), (1.1, 2.3, 1.1), (0, 15, 42), "stone"), ((6.6, 10.6, -1.4), (.7, 1.5, .7), (30, 0, 50), "stone"), ((6.8, 7.0, 1.2), (.7, 1.5, .7), (-26, 0, 24), "stone")])
    bones["stone_1"] = ("body", (0, 3.6, -2.4), [((0, 3.6, -2.7), (1.7, 1.7, 1.0), (0, 0, 45), "stone"), ((1.9, 2.0, -2.8), (.7, 1.5, .7), (14, 0, 40), "stone"), ((-1.9, 2.2, -2.8), (.7, 1.4, .7), (14, 0, -46), "stone"), ((.6, 6.0, -2.7), (.6, 1.3, .6), (10, 0, 168), "stone")])
    return bones


def make(name, bones, eye, slit, animations):
    """slit: whether it has one long eye instead of two."""
    sheet = RuinSheet(sum(map(ord, name)), 256)
    out = {}
    for bone, (parent, pivot, cubes) in bones.items():
        made = []
        for middle, half, turn, what in cubes:
            x, y, z = (2 * h for h in half)
            faces = {side: sheet.face(w, h, what, side) for side, w, h in (("north", x, y), ("south", x, y), ("east", z, y), ("west", z, y), ("up", x, z), ("down", x, z))}
            if bone == "head" and not made:
                x0, y0, x1, y1 = faces["north"]
                for image, color in ((sheet.image, eye), (sheet.glow, eye)):
                    if slit:
                        image[y0 + 2, x0 + 1:x1 - 1, :3], image[y0 + 2, x0 + 1:x1 - 1, 3] = color, 255
                    else:
                        for at in (x0 + 1, x1 - 2):
                            image[y0 + 3, at] = (*color, 255)
            made.append({"from": [r(m - h) for m, h in zip(middle, half)], "to": [r(m + h) for m, h in zip(middle, half)], "faces": faces}
                        | ({"pivot": [r(v) for v in middle], "rotation": list(turn)} if any(turn) else {}))
        out[bone] = {"parent": parent, "pivot": [r(v) for v in pivot], "cubes": made}
    (ASSETS / "mobs" / f"{name}.json").write_text(json.dumps({"texture": [sheet.size, sheet.size], "bones": out, "animations": animations}, separators=(",", ":")) + "\n", encoding="utf-8")
    for file, image in ((name, sheet.image), (f"{name}_glow", sheet.glow)):
        Image.fromarray(image).save(ASSETS / "textures/entity" / f"{file}.png", optimize=True)
    print(name, sum(len(b["cubes"]) for b in out.values()), "cubes", len(out), "bones, picture filled down to", sheet.y + sheet.row)


if __name__ == "__main__":
    make("ruin_keeper", keeper(), (0xD0, 0x8C, 0xFF), True, moves())
    make("fallen_elf", elf(), (0xC9, 0x84, 0xFF), False, {})
