"""Makes what the four boss cores look like: the ornament on whoever wears one, and the picture of it in the windows.
Usage: python tools/items/cores.py

Shapes are written here, not drawn elsewhere: boxes in the space of the game's model of a person, which is seen from the
front at -z, with y down from the neck and its right arm at -x. Writes assets/rpgmod/worn_cores/<core>.json for client/gear/WornArmor,
models/item/core_<core>.json, and the one picture they all share.
"""
import json
import math
from pathlib import Path

import numpy as np
from PIL import Image

ASSETS = Path(__file__).resolve().parents[2] / "src/main/resources/assets/rpgmod"
LIMBS = {"head": [0, 0, 0], "body": [0, 0, 0], "right_arm": [-5, 2, 0], "left_arm": [5, 2, 0], "right_leg": [-1.9, 12, 0], "left_leg": [1.9, 12, 0]}
MATERIALS = ["horn_dark", "horn", "horn_tip", "fur_dark", "iron", "iron_light", "fur", "cloth", "stone", "stone_dark", "violet", "violet_light", "gold", "iron_dark", "stone_light", "fur_light"]
COLORS = {"horn_dark": "5a4030", "horn": "a88a5e", "horn_tip": "e8dcb8", "fur_dark": "3d3833", "iron": "6d737c", "iron_light": "a9b0b8", "fur": "5f574e", "cloth": "8a2a24",
     "stone": "7b7b80", "stone_dark": "4c4b52", "violet": "8a3fe0", "violet_light": "dcb4ff", "gold": "c89a3c", "iron_dark": "41454c", "stone_light": "a3a3a8", "fur_light": "8b8276"}


def picture():
    """Sixteen materials, 16 x 16 each."""
    rng = np.random.default_rng(5)
    sheet = np.zeros((64, 64, 4), np.uint8)
    for i, name in enumerate(MATERIALS):
        color = np.array([int(COLORS[name][k:k + 2], 16) for k in (0, 2, 4)], float)
        grain = rng.normal(0, 1, (16, 16))
        if "fur" in name:
            grain = np.repeat(rng.normal(0, 2.4, (4, 16)), 4, 0) + grain * 0.8
        elif "horn" in name:
            grain = np.repeat(rng.normal(0, 1.1, (8, 1)), 2, 0).repeat(16, 1) + grain * 0.4
        elif "iron" in name:
            grain = grain * 0.45 + np.linspace(1.1, -1.1, 16)[:, None]
        elif "violet" in name:
            grain = (np.add.outer(np.arange(16), np.arange(16)) % 7 < 2) * 1.8 - 0.5 + grain * 0.3
        x, y = i % 4 * 16, i // 4 * 16
        sheet[y:y + 16, x:x + 16, :3] = np.clip(color * (1 + 0.085 * grain[..., None]), 0, 255)
        sheet[y:y + 16, x:x + 16, 3] = 255
    return Image.fromarray(sheet)


def box(a, b, mat, rot=None):
    a, b = [min(p, q) for p, q in zip(a, b)], [max(p, q) for p, q in zip(a, b)]
    return {"a": a, "b": b, "mat": mat, "rot": rot, "pivot": [(p + q) / 2 for p, q in zip(a, b)]}


def bar(p, q, wide, deep, mat, more=0.25):
    """A box from p to q and a little further."""
    p, q = np.array(p, float), np.array(q, float)
    long = np.linalg.norm(q - p)
    along = (q - p) / long
    half = np.array([wide / 2, long / 2 + more, deep / 2])
    turn = [math.degrees(math.asin(max(-1, min(1, -along[2])))), 0, math.degrees(math.atan2(along[0], -along[1]))]
    return box(list((p + q) / 2 - half), list((p + q) / 2 + half), mat, turn)


def horn(side):
    """Out of the side of the helmet, then up and a little forward."""
    at = [(4.1, -5.4, -0.5), (5.9, -5.8, -0.8), (7.6, -6.8, -1.2), (8.9, -8.4, -1.7), (9.6, -10.3, -2.4), (9.6, -12.3, -3.3), (9.0, -14.0, -4.3), (8.0, -15.4, -5.3)]
    at = [(side * x, y, z) for x, y, z in at]
    made = [bar(at[i], at[i + 1], wide, wide, mat, 0.35) for i, (wide, mat) in enumerate(zip((3.3, 3.1, 2.8, 2.4, 1.95, 1.45, 0.9), ("horn_dark", "horn_dark", "horn_dark", "horn", "horn", "horn", "horn_tip")))]
    ring = lambda i, a, b, wide, mat: bar(*[[p + (q - p) * t for p, q in zip(at[i], at[i + 1])] for t in (a, b)], wide, wide, mat, 0)
    return made + [ring(0, 0.1, 0.75, 4.0, "gold"), ring(2, 0.25, 0.6, 3.25, "horn"), ring(3, 0.45, 0.8, 2.85, "horn_dark"), ring(4, 0.45, 0.75, 2.4, "horn_dark")]


def pauldron():
    # One broad plate over the shoulder, two narrower ones down the arm, short spikes along the outside, fur at the neck
    o = [box((2.9, -2.9, -3.7), (8.6, .3, 3.7), "iron", [0, 0, 14]), box((7.2, -1.9, -3.4), (9.6, 1.9, 3.4), "iron", [0, 0, 14]),
         box((2.7, -.2, -3.95), (9.5, .6, 3.95), "iron_light", [0, 0, 14]), box((4.3, -3.25, -2.4), (7.6, -2.5, 2.4), "iron_dark", [0, 0, 14]),
         box((4.0, 1.0, -3.3), (9.3, 3.5, 3.3), "iron", [0, 0, 6]), box((3.9, 3.0, -3.45), (9.4, 3.7, 3.45), "iron_light", [0, 0, 6]),
         box((4.1, 3.5, -3.1), (9.0, 5.6, 3.1), "iron_dark", [0, 0, 2]),
         box((5.0, 5.2, -2.7), (8.8, 8.9, 2.9), "cloth", [0, 0, -2]), box((5.4, 8.6, -1.1), (8.7, 10.1, 2.7), "cloth", [0, 0, -2])]
    for z in (-2.3, 0, 2.3):
        o += [bar((8.6, -1.4, z), (10.6, -2.6, z), 1.5, 1.5, "iron_light", .1), bar((10.5, -2.55, z), (11.7, -3.25, z), .8, .8, "horn_tip", .1)]
    # Fur along the inner rim: small tufts that lean every way, three deep, and longer ones that hang down before and behind.
    for i in range(24):
        row, z = i % 3, -3.7 + i // 3 * 1.02 + (0, 0.35, -0.3)[i % 3]
        x, up = (3.7, 4.6, 5.5)[row], (3.2, 3.9, 3.3)[row] + (0.3, -0.2, 0.5, 0)[i % 4]
        lean = [(-22, 14, -6, 24, 3)[i % 5], (20, -15, 35, 0)[i % 4], (-16, 8, 34)[row] + (6, -7, 0, 9)[i % 4]]
        o.append(box((x - 0.55, -up, z - 0.5), (x + 0.55, -1.9, z + 0.5), ("fur", "fur_light", "fur_dark", "fur_light", "fur")[i % 5], lean))
    for side in (-1, 1):
        for i in range(6):
            x, long = 3.0 + i * 0.7, (2.4, 3.3, 2.6, 3.0, 1.9, 1.4)[i]
            o.append(box((x - 0.45, -2.7 + i * 0.17, side * 3.6), (x + 0.45, -2.7 + i * 0.17 + long, side * 4.6), ("fur_light", "fur_dark", "fur")[i % 3], [side * (-8, -14, -4)[i % 3], 0, (9, -5, 12, -8)[i % 4]]))
    return o


def heart():
    z = -3.35
    o = [box((-3.1, .9, z - .9), (3.1, 7.1, z + .5), "stone"), box((-3.1, .9, z - .85), (3.1, 7.1, z + .45), "stone_dark", [0, 0, 45]),
         box((-2.1, 1.9, z - 1.3), (2.1, 6.1, z), "stone_dark"),
         box((-4.6, -.6, z - .5), (-2.0, 1.9, z + .5), "stone_light", [0, 0, 14]), box((2.2, -.2, z - .6), (4.7, 1.7, z + .5), "stone", [0, 0, -18]),
         box((2.6, 5.9, z - .5), (4.7, 8.3, z + .5), "stone_light", [0, 0, 20]), box((-4.5, 6.3, z - .6), (-2.3, 8.0, z + .5), "stone", [0, 0, -24]), box((-1.2, 7.4, z - .4), (1.5, 9.3, z + .4), "stone", [0, 0, 8])]
    for s in (-1, 1):
        o += [box((s * 5.2, -2.7, -2.4), (s * 9.0, -.6, 1.4), "stone", [6, 0, s * 14]), box((s * 6.6, -4.3, -1.2), (s * 8.6, -2.0, .9), "stone_light", [-8, 0, s * 24])]
    g = [box((-1.35, 2.65, z - 2.0), (1.35, 5.35, z - .6), "violet", [0, 0, 45]), box((-.75, 3.25, z - 2.35), (.75, 4.75, z - .9), "violet_light", [0, 0, 45])]
    for a, b in (((-1.7, 2.7), (-4.0, .4)), ((1.8, 2.7), (4.0, .5)), ((1.7, 5.6), (3.9, 7.6)), ((-1.8, 5.7), (-3.7, 7.6)), ((0, 6), (.3, 8.9))):
        g.append(bar((*a, z - .95), (*b, z - .62), .55, .5, "violet", .1))
    return o, g


def shards():
    g = []
    for ang, r0, l, w in ((-72, 3.6, 7.5, 1.9), (-40, 4.6, 10.5, 2.3), (-10, 6.2, 5.0, 1.5), (18, 5.2, 7.0, 1.8), (47, 4.6, 11.5, 2.4), (80, 3.8, 6.3, 1.8)):
        s, c = math.sin(math.radians(ang)), math.cos(math.radians(ang))
        z = 5.2 + (abs(ang) % 3) * .5
        at = lambda r, dz=0: (s * r, 4.5 - c * r, z + dz)
        # Wider and then to a point, with a light vein that shows on both sides.
        ends = [(-0.12, 0.10, 0.55), (0.08, 0.5, 1.0), (0.48, 0.74, 0.76), (0.72, 0.9, 0.5), (0.88, 1.0, 0.24)]
        g += [bar(at(r0 + l * a), at(r0 + l * b), w * wide, w * wide * .7, "violet", 0) for a, b, wide in ends]
        g.append(bar(at(r0 - l * .06), at(r0 + l * .68), w * .3, w * .86, "violet_light", 0))
    o = [box((-1.7, 2.8, 3.0), (1.7, 6.2, 4.3), "gold", [0, 0, 45]), box((-1.2, 3.3, 3.6), (1.2, 5.7, 5.2), "stone_dark", [0, 0, 45])]
    g += [box((-.75, 3.75, 4.4), (.75, 5.25, 5.7), "violet_light", [0, 0, 45])]
    return o, g


def faces(b):
    i = MATERIALS.index(b["mat"])
    x, y = i % 4 * 16, i // 4 * 16
    w, h, d = [min(16, max(1, (q - p) * 2)) for p, q in zip(b["a"], b["b"])]
    return {side: [x, y, x + across, y + down] for side, across, down in (("north", w, h), ("south", w, h), ("east", d, h), ("west", d, h), ("up", w, d), ("down", w, d))}


def short(values):
    return [round(float(v), 3) for v in values]


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, separators=(",", ":")) + "\n", encoding="utf-8", newline="\n")


def bones(limb, boxes):
    made = {"root": {"parent": None, "pivot": [0, 0, 0], "cubes": []}}
    for name, pivot in LIMBS.items():
        cubes = []
        for b in boxes if name == limb else []:
            cube = {"from": short(b["a"]), "to": short(b["b"]), "faces": faces(b)}
            if b["rot"]:
                cube.update(pivot=short(b["pivot"]), rotation=short(b["rot"]))
            cubes.append(cube)
        made[name] = {"parent": "root", "pivot": pivot, "cubes": cubes}
    return {"texture": [64, 64], "bones": made}


def item(name, plain, glowing, middle, scale, turn):
    """The same boxes as the game wants them for an item: y up, and the person's front towards +z turned to the one who looks."""
    def point(p):
        return [8 - (p[0] - middle[0]), 8 - (p[1] - middle[1]), 8 + p[2] - middle[2]]

    elements = []
    for b, glows in [(b, False) for b in plain] + [(b, True) for b in glowing]:
        ends = np.array([point(b["a"]), point(b["b"])])
        element = {"from": short(ends.min(0)), "to": short(ends.max(0)), "faces": {side: {"uv": [v / 4 for v in uv], "texture": "#0"} for side, uv in faces(b).items()}}
        if b["rot"]:
            element["rotation"] = {"origin": short(point(b["pivot"])), "x": round(-b["rot"][0], 3), "y": round(-b["rot"][1], 3), "z": round(b["rot"][2], 3)}
        if glows:
            element["light_emission"] = 15
        elements.append(element)
    seen = {"rotation": turn, "translation": [0, 0, 0], "scale": [scale] * 3}
    write(ASSETS / "models/item" / (name + ".json"), {"gui_light": "front", "textures": {"0": "rpgmod:item/cores", "particle": "rpgmod:item/cores"}, "elements": elements,
                                                     "display": {view: seen for view in ("gui", "fixed", "ground")}})
    write(ASSETS / "items" / (name + ".json"), {"model": {"type": "minecraft:model", "model": "rpgmod:item/" + name}})


def main():
    stone, light = heart()
    socket, violet = shards()
    # The core: the limb it moves with, its boxes, those that are as bright in the dark, and what of it is seen how in a window.
    for name, limb, plain, glowing, shown, *seen in (
            ("goblin_horn", "head", horn(1) + horn(-1), [], horn(1), (6.8, -10.4, -2.6), 1.3, [10, 205, 0]),
            ("bandit_pauldron", "left_arm", pauldron(), [], pauldron(), (6.2, 2.4, 0), 1.0, [15, 215, 0]),
            ("stone_heart", "body", stone, light, stone[:8], (0, 4.2, -3.6), 1.35, [12, 200, 0]),
            ("broken_stone", "body", socket, violet, socket, (0, 2.2, 4.8), 0.72, [8, 15, 0])):
        write(ASSETS / "worn_cores" / (name + ".json"), {"plain": bones(limb, plain), **({"glowing": bones(limb, glowing)} if glowing else {})})
        item("core_" + name, shown, glowing, *seen)
        print(name, len(plain) + len(glowing))
    sheet = picture()
    for path in ("textures/item/cores.png", "textures/entity/worn/cores.png"):
        (ASSETS / path).parent.mkdir(parents=True, exist_ok=True)
        sheet.save(ASSETS / path, optimize=True)


if __name__ == "__main__":
    main()
