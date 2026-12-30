"""Makes the orcs of the sapphire mine (decision 0091) and the banner of their centurion. Usage: python tools/mobs/orcs.py

Stand-ins, until models of their own are there: a Blockbench file goes through build.py instead and ends in the same
place under the same name, so nothing else has to change. The space is the one of beasts.py. The bones have the names of
the oliveear goblin's, whose animations they borrow, so that both kinds of file are drawn by GoblinModel.java.
"""
import json

import numpy as np
from PIL import Image

from beasts import ASSETS, FUR, SIZE, Sheet, r

# Dark to light.
FUR |= {"moss": [(0x2C, 0x37, 0x24), (0x3D, 0x4B, 0x30), (0x51, 0x62, 0x3E), (0x67, 0x7A, 0x4E), (0x80, 0x94, 0x62)],
        "clay": [(0x3B, 0x34, 0x23), (0x50, 0x47, 0x2F), (0x68, 0x5D, 0x3E), (0x81, 0x74, 0x4F), (0x9B, 0x8D, 0x63)],
        "ash": [(0x2E, 0x33, 0x33), (0x40, 0x47, 0x46), (0x55, 0x5E, 0x5B), (0x6D, 0x77, 0x73), (0x88, 0x93, 0x8D)],
        "iron": [(0x26, 0x28, 0x2D), (0x37, 0x3A, 0x41), (0x4B, 0x4F, 0x57), (0x66, 0x6B, 0x74), (0x8D, 0x93, 0x9C)],
        "edge": [(0x6F, 0x75, 0x7D), (0x87, 0x8E, 0x96), (0xA1, 0xA8, 0xAF), (0xBD, 0xC3, 0xC9), (0xDD, 0xE1, 0xE5)],
        "hide": [(0x2A, 0x1C, 0x13), (0x3B, 0x28, 0x1B), (0x4F, 0x37, 0x25), (0x66, 0x49, 0x32), (0x80, 0x5F, 0x43)],
        "plank": [(0x3A, 0x28, 0x18), (0x4E, 0x37, 0x22), (0x65, 0x49, 0x2E), (0x7C, 0x5C, 0x3C), (0x95, 0x72, 0x4D)],
        "red": [(0x45, 0x10, 0x12), (0x62, 0x17, 0x18), (0x82, 0x20, 0x1F), (0xA0, 0x2C, 0x28), (0xBE, 0x3E, 0x36)],
        "pelt": FUR["bristle"]}
LIMBS = ("thigh", "shin", "foot")


def orc(skin, build=1.0, hair="pelt"):
    """Taller than a man and bent forward, with arms that reach its knees: middle, half sizes, turned by, what of."""
    b = build
    bones = {
        "root": (None, (0, 24, 0), []),
        "body": ("root", (0, 11, 0), [
            ((0, .6, -1.0), (6.2 * b, 4.4, 3.7 * b), (8, 0, 0), skin), ((0, 7.0, -.2), (4.6 * b, 3.4, 3.1 * b), (0, 0, 0), skin),
            ((0, 10.6, 0), (4.9 * b, 1.3, 3.4 * b), (0, 0, 0), "hide"), ((0, 13.8, -3.0), (2.4, 2.6, .5), (0, 0, 0), "red"), ((0, 13.4, 3.0), (2.8, 2.2, .5), (0, 0, 0), "hide")]),
        "head": ("body", (0, -2.8, -2.4), [
            ((0, -6.0, -3.6), (3.3, 3.1, 3.3), (0, 0, 0), skin), ((0, -3.4, -5.2), (3.5, 1.5, 2.6), (0, 0, 0), skin), ((0, -7.2, -6.9), (3.5, .7, .6), (0, 0, 0), skin),
            ((2.3, -5.0, -7.4), (.55, 1.7, .55), (-8, 0, 8), "horn"), ((-2.3, -5.0, -7.4), (.55, 1.7, .55), (-8, 0, -8), "horn"),
            ((4.2, -6.4, -2.6), (1.5, .8, .4), (0, 24, -18), skin), ((-4.2, -6.4, -2.6), (1.5, .8, .4), (0, -24, 18), skin),
            ((0, -9.6, -2.2), (.8, 1.7, 3.0), (0, 0, 0), hair)])}
    for side, s in (("left", 1), ("right", -1)):
        x = s * 7.9 * b
        bones[f"{side}_arm"] = ("body", (s * 6.6 * b, -1.6, -1.2), [((x, 1.6, -1.2), (2.1 * b, 4.2, 2.2 * b), (0, 0, 0), skin)])
        bones[f"{side}_elbow"] = (f"{side}_arm", (x, 5.2, -1.2), [((x, 8.4, -1.2), (2.3 * b, 3.8, 2.3 * b), (0, 0, 0), skin), ((x, 10.6, -1.2), (2.45 * b, 1.0, 2.45 * b), (0, 0, 0), "hide"),
                                                                    ((x, 13.2, -1.2), (2.0 * b, 1.5, 2.0 * b), (0, 0, 0), skin)], (-14, 0, 0))
        leg = s * 2.9 * b
        for (limb, y, half, z, deep, what), of in zip((("thigh", 11.4, 3.4, 0, 2.5, "hide"), ("shin", 17.6, 2.6, .2, 2.1, skin), ("foot", 21.6, 1.3, -.8, 3.1, "hide")), ("root", "thigh", "shin")):
            bones[f"{side}_{limb}"] = (of if of == "root" else f"{side}_{of}", (leg, y, 0), [((leg, y + half - .3, z), (2.4 * b if limb == "thigh" else 2.1 * b, half, deep), (0, 0, 0), what)])
    return bones


def arm(bones, side, cubes, name="weapon"):
    """Puts something into a hand. Its shaft runs forward from the fist."""
    x = bones[f"{side}_elbow"][1][0]
    bones[name] = (f"{side}_elbow", (x, 13.2, -1.2), [((x + dx, 13.2 + dy, -1.2 + dz), half, turned, what) for (dx, dy, dz), half, turned, what in cubes])


def on(bones, bone, *cubes):
    bones[bone][2].extend(cubes)


def warrior():
    bones = orc("moss")
    arm(bones, "right", [((0, 0, -5), (.7, .7, 9), (0, 0, 0), "plank"), ((0, 0, -12.2), (.8, 2.0, 1.9), (0, 0, 0), "iron"), ((0, -3.4, -12.2), (.55, 1.8, 3.1), (0, 0, 0), "edge"), ((0, 2.8, -12.2), (.5, 1.2, 1.2), (0, 0, 0), "iron")])
    on(bones, "left_arm", ((8.2, -1.8, -1.2), (2.9, 1.7, 3.0), (0, 0, 14), "pelt"))
    on(bones, "right_arm", ((-8.2, -1.8, -1.2), (2.7, 1.5, 2.8), (0, 0, -14), "iron"), ((-9.4, -4.0, -1.2), (.6, 1.4, .6), (0, 0, -24), "horn"))
    on(bones, "body", ((0, 1.0, -4.9), (.9, 5.6, .4), (8, 0, 38), "hide"))
    return bones


def shield():
    bones = orc("clay", 1.06, "iron")
    arm(bones, "right", [((0, 0, -3), (.7, .7, 6), (0, 0, 0), "plank"), ((0, 0, -9.4), (1.7, 1.7, 1.9), (0, 0, 0), "iron"), ((0, 0, -9.4), (2.5, .5, .5), (0, 0, 0), "edge"), ((0, 0, -9.4), (.5, 2.5, .5), (0, 0, 0), "edge")])
    x = bones["left_elbow"][1][0]
    bones["shield"] = ("left_elbow", (x, 9.0, -3.8), [
        ((x - 1, 8.0, -4.6), (5.6, 8.6, .8), (0, 0, 0), "plank"), ((x - 1, .2, -4.8), (5.9, .9, 1.0), (0, 0, 0), "iron"), ((x - 1, 15.8, -4.8), (5.9, .9, 1.0), (0, 0, 0), "iron"),
        ((x - 1, 8.0, -5.6), (2.0, 2.0, .9), (0, 0, 0), "iron"), ((x - 1, 8.0, -7.0), (.6, .6, 1.0), (0, 0, 0), "edge"), ((x - 5.0, 8.0, -5.4), (.5, 7.0, .3), (0, 0, 0), "red"), ((x + 3.0, 8.0, -5.4), (.5, 7.0, .3), (0, 0, 0), "red")])
    on(bones, "head", ((0, -8.6, -3.4), (3.7, 1.5, 3.8), (0, 0, 0), "iron"), ((0, -6.2, -7.3), (.6, 2.2, .4), (0, 0, 0), "iron"))
    on(bones, "body", ((0, 1.0, -4.6), (4.6, 3.6, .8), (8, 0, 0), "iron"))
    return bones


def javelin():
    bones = orc("moss", .88, "red")
    arm(bones, "right", [((0, 0, -4), (.5, .5, 12), (0, 0, 0), "plank"), ((0, 0, -17.4), (.9, .35, 1.8), (0, 0, 0), "edge")])
    on(bones, "body", ((1.6, 1.0, 4.6), (1.9, 5.0, 1.3), (0, 0, -20), "hide"))
    for dx, h in ((-1.1, 6.2), (0, 7.6), (1.1, 5.8)):  # up the quiver, which leans to one side
        for far, half, what in ((h, (.35, 3.2, .35), "plank"), (h + 3.8, (.65, .9, .3), "edge")):
            on(bones, "body", ((1.6 + .94 * dx - .34 * far, 1.0 - .34 * dx - .94 * far, 4.6), half, (0, 0, -20), what))
    on(bones, "head", ((0, -4.2, -7.9), (2.6, .5, .3), (0, 0, 0), "red"))
    return bones


def centurion():
    bones = orc("ash", 1.12, "red")
    arm(bones, "right", [((0, 0, -6), (.8, .8, 11), (0, 0, 0), "plank"), ((0, 0, -15.0), (1.0, 2.2, 2.2), (0, 0, 0), "iron"),
                         ((0, -4.0, -15.0), (.6, 2.2, 3.8), (0, 0, 0), "edge"), ((0, 4.0, -15.0), (.6, 2.2, 3.8), (0, 0, 0), "edge"), ((0, 0, -18.4), (.5, .5, 1.6), (0, 0, 0), "edge")])
    for s, side in ((1, "left"), (-1, "right")):
        on(bones, f"{side}_arm", ((s * 9.2, -2.0, -1.2), (3.3, 2.0, 3.5), (0, 0, s * 12), "iron"), ((s * 10.6, -4.8, -1.2), (.7, 1.8, .7), (0, 0, s * 22), "horn"), ((s * 8.2, -4.4, -1.2), (.6, 1.4, .6), (0, 0, s * 8), "horn"))
        on(bones, "head", ((s * 4.3, -9.4, -3.4), (1.6, .8, .8), (0, 0, s * -20), "horn"), ((s * 6.1, -11.6, -3.4), (.7, 2.0, .7), (0, 0, s * 12), "horn"))
    on(bones, "head", ((0, -8.4, -3.4), (3.8, 1.7, 3.9), (0, 0, 0), "iron"), ((0, -9.6, -7.2), (.7, 1.4, .5), (0, 0, 0), "stone"))
    on(bones, "body", ((0, .8, -4.9), (5.4, 4.0, .8), (8, 0, 0), "iron"), ((0, .6, -5.8), (1.3, 1.3, .4), (8, 0, 0), "stone"), ((0, 6.6, 4.6), (5.6, 8.4, .5), (6, 0, 0), "red"))
    return bones


def banner():
    """What the centurion rams into the ground: a pole with a crossbeam, a torn red cloth and a skull on top."""
    cloth = [((0, -15.0 + 3.0 * k, -1.3), (6.6 - .5 * (k % 2), 1.6, .35), (0, 0, 0), "red") for k in range(6)]
    return {"root": (None, (0, 24, 0), []),
            "pole": ("root", (0, 24, 0), [((0, 0, 0), (.9, 24.5, .9), (0, 0, 0), "plank"), ((0, -17.6, -.6), (8.0, .8, .8), (0, 0, 0), "plank"), ((0, -25.6, 0), (2.2, 2.2, 2.2), (0, 0, 0), "horn"),
                                          ((0, -23.2, -1.4), (1.5, .7, .9), (0, 0, 0), "horn"), ((0, 23.0, 0), (2.6, 1.2, 2.6), (0, 45, 0), "hide")]),
            "cloth": ("pole", (0, -17.6, -1.3), cloth + [((-3.6, 4.0, -1.3), (2.0, 2.0, .35), (0, 0, 0), "red"), ((2.4, 3.4, -1.3), (1.2, 1.4, .35), (0, 0, 0), "red"),
                                                         ((0, -8.4, -1.8), (2.6, .7, .3), (0, 0, 32), "horn"), ((0, -8.4, -1.8), (2.6, .7, .3), (0, 0, -32), "horn")])}


def borrowed(bones):
    """The oliveear goblin's animations for the bones that are here too. An orc is heavier: it bobs and sways less."""
    out = json.loads((ASSETS / "mobs/oliveear_goblin.json").read_text(encoding="utf-8"))["animations"]
    for name, animation in out.items():
        animation["bones"] = {bone: channels for bone, channels in animation["bones"].items() if bone in bones}
        if name == "run":
            animation["length"] = r(animation["length"] * 1.35)
        for bone, channels in animation["bones"].items():
            for channel, data in channels.items():
                calm = (.55 if bone in ("root", "body", "head") else .8) if name == "run" else 1
                data["keys"] = [[r(k[0] * 1.35) if name == "run" else k[0], *(r(v * calm) for v in k[1:])] for k in data["keys"]]
    return out


def make(name, bones, eye=None):
    sheet = Sheet(sum(map(ord, name)))
    out = {}
    for bone, (parent, pivot, cubes, *turned) in bones.items():
        made = []
        for middle, half, turn, what in cubes:
            x, y, z = (2 * h for h in half)
            faces = {side: sheet.face(w, h, what, side) for side, w, h in
                     (("north", x, y), ("south", x, y), ("east", z, y), ("west", z, y), ("up", x, z), ("down", x, z))}
            if bone == "head" and not made and eye:
                x0, y0, x1, y1 = faces["north"]
                for at, side in ((x0 + 1, 1), (x1 - 2, -1)):
                    sheet.image[y0 + 3, min(at, at + side):max(at, at + side) + 1] = (*eye, 255)
                    sheet.image[y0 + 2, at - 1:at + 2] = (*FUR[what][0], 255)
            made.append({"from": [r(m - h) for m, h in zip(middle, half)], "to": [r(m + h) for m, h in zip(middle, half)], "faces": faces}
                        | ({"pivot": [r(v) for v in middle], "rotation": list(turn)} if any(turn) else {}))
        out[bone] = {"parent": parent, "pivot": [r(v) for v in pivot], "cubes": made} | ({"rotation": list(turned[0])} if turned else {})
    animations = borrowed(bones) if "head" in bones else {}
    (ASSETS / "mobs" / f"{name}.json").write_text(json.dumps({"texture": [SIZE, SIZE], "bones": out, "animations": animations}, separators=(",", ":")) + "\n", encoding="utf-8")
    Image.fromarray(sheet.image).save(ASSETS / "textures/entity" / f"{name}.png", optimize=True)
    print(name, sum(len(b["cubes"]) for b in out.values()), "cubes", len(out), "bones, picture filled down to", sheet.y + sheet.row)


ORCS = {"orc_warrior": (warrior(), (0xF2, 0x9A, 0x2E)), "orc_shield": (shield(), (0xF2, 0x9A, 0x2E)), "orc_javelin": (javelin(), (0xF6, 0xC8, 0x3A)),
        "orc_centurion": (centurion(), (0xFF, 0x4A, 0x2A)), "orc_banner": (banner(), None)}

if __name__ == "__main__":
    for orcs, of in ORCS.items():
        make(orcs, *of)
