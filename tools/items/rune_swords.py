"""The great swords of the runes (decision 0103), which the class weapon becomes while such a rune is in it. Called by build.py.

They came as Blockbench files much larger than an item model may be: they are brought to one length here,
and what nobody can ever see of them is left out. What burns, sparks, blows and drifts along a blade
is not in the model: client/combat/fight/LivingBlade draws it, and learns from the definition where the blade is.
"""
import math

import numpy as np
from PIL import Image

LONG = 31  # an item model ends at 32
FOOT = 0.5

# name: what is left out since it moves in the game; what shines in the dark, by its name, and how much; where the hand is; how large
# the sword is in someone's hand and in one's own view; the blade: where it begins, where the point does, where it ends, half its
# width and half its thickness. All heights and widths as in the file.
SWORDS = {
    "fire": ((), {}, 9.6, (0.92, 0.6), (20.3, 55, 64.4, 4.8, 2.0)),
    "lightning": (("offshoot",), {}, 7.6, (0.92, 0.6), (17.2, 47, 56.4, 5.9, 2.2)),
    "wind": (("돌풍", "바람결"), {"stream_": 12, "rune_panel": 13, "needle_mint": 14, "needle_line": 14, "med_jade": 8, "med_core": 10, "winggem": 12, "stem_teal": 8, "pom_jade": 9}, 13, (0.84, 0.56), (25, 84, 98, 5.6, 1.7)),
    "ice": ((), {}, 12.3, (0.92, 0.6), (26, 64.8, 72.5, 4.1, 1.5)),
}
# Lit from the front in a slot. Without it a sword lying there gets 44 % of the light, with it 97 % (measured in the game).
FRONT = {"ice"}
BETTER = 1.12  # how much larger it is once the sword itself is of tier D


def turn(angles):
    """What a rotation of an element does, as a matrix: about x first, then y, then z."""
    x, y, z = (math.radians(a) for a in angles)
    cx, sx, cy, sy, cz, sz = math.cos(x), math.sin(x), math.cos(y), math.sin(y), math.cos(z), math.sin(z)
    return np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]]) @ np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]]) @ np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])


def turned(e, points):
    """Where these spots of an element are in the model."""
    if not any(e.get("rotation") or ()):
        return points
    origin = np.array(e["origin"], float)
    return (points - origin) @ turn(e["rotation"]).T + origin


SIDES = {"north": (2, 0), "south": (2, 1), "west": (0, 0), "east": (0, 1), "down": (1, 0), "up": (1, 1)}


def spots(e, side, off):
    """Some spots all over a face, a little before it."""
    axis, far = SIDES[side]
    lo, hi = np.minimum(e["from"], e["to"]).astype(float), np.maximum(e["from"], e["to"]).astype(float)
    others = [i for i in range(3) if i != axis]
    steps = np.array([0.02, 0.25, 0.5, 0.75, 0.98])
    a, b = np.meshgrid(steps, steps)
    out = np.zeros((25, 3))
    out[:, axis] = hi[axis] + off if far else lo[axis] - off
    for i, s in zip(others, (a.ravel(), b.ravel())):
        out[:, i] = lo[i] + (hi[i] - lo[i]) * s
    return turned(e, out)


def clear(face, pictures, sizes):
    """How a face is painted: 0 nowhere, 1 in part or thinly, 2 all of it."""
    picture = pictures[int(face["texture"])]
    width, height = sizes[int(face["texture"])]
    u0, v0, u1, v1 = face["uv"]
    x0, x1 = sorted((u0 * picture.shape[1] / width, u1 * picture.shape[1] / width))
    y0, y1 = sorted((v0 * picture.shape[0] / height, v1 * picture.shape[0] / height))
    alpha = picture[int(y0):max(int(y0) + 1, math.ceil(y1)), int(x0):max(int(x0) + 1, math.ceil(x1)), 3]
    return 2 if alpha.min() == 255 else 0 if alpha.max() == 0 else 1


def seen(elements, pictures, sizes):
    """Leaves out every face that is painted nowhere or lies within others. Returns how many are left."""
    solid = [e for e in elements if all(f.get("texture") is not None and clear(f, pictures, sizes) == 2 for f in e["faces"].values()) and len(e["faces"]) == 6]
    lo = np.array([np.minimum(e["from"], e["to"]) for e in solid]) - 1e-4
    hi = np.array([np.maximum(e["from"], e["to"]) for e in solid]) + 1e-4
    turns = np.array([turn(e.get("rotation") or (0, 0, 0)) for e in solid])
    origins = np.array([e.get("origin") or (0, 0, 0) for e in solid], float)
    left = 0
    for e in elements:
        for side in [side for side, face in e["faces"].items() if face.get("texture") is None or clear(face, pictures, sizes) == 0]:
            del e["faces"][side]
        sides = list(e["faces"])
        if not sides:
            continue
        points = np.concatenate([spots(e, side, 0.01) for side in sides])
        # All of them, seen from every one of the others.
        there = np.einsum("nkj,nji->nki", points[None] - origins[:, None], turns) + origins[:, None]
        inside = ((there > lo[:, None]) & (there < hi[:, None])).all(2)
        for i, other in enumerate(solid):
            if other is e:
                inside[i] = False
        hidden = inside.any(0).reshape(len(sides), -1).all(1)
        for side, gone in zip(sides, hidden):
            if gone:
                del e["faces"][side]
        left += len(sides) - int(hidden.sum())
    return left


def smaller(e, k, foot):
    for key in ("from", "to", "origin"):
        if key in e:
            e[key] = [e[key][0] * k, FOOT + (e[key][1] - foot) * k, e[key][2] * k]


def window(high, scale):
    """How it lies in a window, on the ground and in a frame: its middle in the middle."""
    def put(rotation, scale, lift=0):
        # A display turns about its own x first, then y, then z.
        how = turn((rotation[0], 0, 0)) @ turn((0, rotation[1], 0)) @ turn((0, 0, rotation[2]))
        x, y, _ = how @ np.array([0, FOOT + high / 2 - 8, 0]) * scale
        return {"rotation": list(rotation), "translation": [round(-x, 3), round(lift - y, 3), 0], "scale": [round(scale, 3)] * 3}
    return {"gui": put((8, -12, -43), 0.74 * scale), "ground": put((0, 0, -45), 0.5 * scale, 2), "fixed": put((0, 180, 45), 0.66 * scale)}


def build(tools):
    """`tools` is build.py, whose way of reading and writing models this uses."""
    for kind, (moving, shining, grip, sizes, blade) in SWORDS.items():
        name = "rune_sword_" + kind
        held = tools.Held(name)
        elements = [e for e in held.elements.values() if not any(word in e["name"] for word in moving)]
        for e in elements:
            for word, light in shining.items():
                if word in e["name"]:
                    e["light_emission"] = light
        faces = sum(len(e["faces"]) for e in elements)
        left = seen(elements, [np.asarray(p) for p in held.pictures], held.sizes)
        low = min(min(e["from"][1], e["to"][1]) for e in elements)
        k = LONG / (max(max(e["from"][1], e["to"][1]) for e in elements) - low)
        for e in elements:
            smaller(e, k, low)
        for hand in ("thirdperson", "firstperson"):
            for side in ("_righthand", "_lefthand"):
                held.display[hand + side] = tools.gripped(FOOT + (grip - low) * k, sizes[hand == "firstperson"], *tools.GRIP_SEEN[hand])
        made = tools.item_model(name, elements, held, window(LONG, 1), **({"gui_light": "front"} if kind in FRONT else {}))
        # The better one is the same, only larger.
        larger = {hand + side: tools.gripped(FOOT + (grip - low) * k, round(sizes[hand == "firstperson"] * BETTER, 3), *tools.GRIP_SEEN[hand])
                  for hand in ("thirdperson", "firstperson") for side in ("_righthand", "_lefthand")}
        tools.write(tools.ASSETS / "models/item" / (name + "_ascended.json"), {"parent": "rpgmod:item/" + name, "display": larger})
        begins, point, ends, wide, deep = blade
        where = [round(v, 3) for v in (FOOT + (begins - low) * k, FOOT + (point - low) * k, FOOT + (ends - low) * k, wide * k, deep * k)]
        for grade in (1, 2):
            definition(tools, f"swordsman_sword_{kind}_{grade}", name, kind, grade, where)
        print(name, made, "elements,", left, "of", faces, "faces")


def definition(tools, name, model, kind, grade, blade):
    """items/<name>.json: the sword, and what lives on its blade. From tier D of the sword on it takes the larger one."""
    def one(which):
        return {"type": "minecraft:composite", "models": [{"type": "minecraft:model", "model": "rpgmod:item/" + which},
                {"type": "rpgmod:living_blade", "base": "rpgmod:item/" + which, "look": kind, "grade": grade, "blade": blade}]}
    tools.write(tools.ASSETS / "items" / (name + ".json"), {"model": {"type": "minecraft:range_dispatch", "property": "minecraft:custom_model_data", "index": 0,
                "entries": [{"threshold": 1, "model": one(model + "_ascended")}], "fallback": one(model)}})
