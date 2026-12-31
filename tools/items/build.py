"""Turns the Blockbench files of weapons, armor and the waypoint into what the game loads. See README.md.
Usage: python tools/items/build.py

Held things become the game's own item models. Armor becomes assets/rpgmod/worn/<id>.json, in the form tools/mobs/build.py
gives a mob, which client/gear/WornArmor hangs on the body. The runes' swords are the received swords with light laid on them.
"""
import base64
import copy
import importlib.util
import io
import json
import math
from pathlib import Path

import numpy as np
from PIL import Image

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
ASSETS = ROOT / "src/main/resources/assets/rpgmod"

_spec = importlib.util.spec_from_file_location("mobs_build", ROOT / "tools/mobs/build.py")
mobs = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(mobs)

# Where a file says nothing about how it lies in a window, on the ground or in a frame.
SWORD_SEEN = {"gui": {"rotation": [8, -12, -43], "translation": [-1.9, -2.0, 0], "scale": [0.8, 0.8, 0.8]},
              "ground": {"rotation": [0, 0, -45], "translation": [0, 1, 0], "scale": [0.55, 0.55, 0.55]},
              "fixed": {"rotation": [0, 180, 45], "translation": [2.2, -2.2, 0], "scale": [0.8, 0.8, 0.8]}}
STONE_SEEN = {"gui": {"rotation": [25, 145, 0], "translation": [0, 4.6, 0], "scale": [1.25, 1.25, 1.25]},
              "ground": {"translation": [0, 4, 0], "scale": [0.6, 0.6, 0.6]}, "fixed": {"translation": [0, 4.5, 0], "scale": [1, 1, 1]},
              "thirdperson_righthand": {"rotation": [60, 0, 0], "translation": [0, 3, 2], "scale": [0.5, 0.5, 0.5]}}
STONE_SEEN["thirdperson_lefthand"] = STONE_SEEN["thirdperson_righthand"]
HELMET_SEEN = {"gui": {"rotation": [20, 205, 0], "translation": [0, 0, 0], "scale": [1.05, 1.05, 1.05]},
               "ground": {"translation": [0, 3, 0], "scale": [0.6, 0.6, 0.6]}, "fixed": {"rotation": [0, 180, 0], "scale": [1, 1, 1]},
               "thirdperson_righthand": {"rotation": [70, 0, 0], "translation": [0, 3, 1], "scale": [0.45, 0.45, 0.45]},
               "firstperson_righthand": {"rotation": [0, 200, 0], "translation": [1, 3, 0], "scale": [0.5, 0.5, 0.5]}}

# As it came, this covered too much of the view, up to the crosshair.
SMALLER = {"violet_stone": ([-3.2, 5.2, -0.7], 0.42)}

# What is held by a grip: how high the middle of the grip is, and its size in someone's hand and in one's own view.
# As they came, the fist was under the pommel or on the guard, the flat of the blade went first, and the blade stood across the body.
GRIPS = {"swordsman_sword": (4.4, 0.75, 0.62), "swordsman_sword_cracked": (4.4, 0.75, 0.6), "swordsman_sword_ascended": (3, 0.75, 0.72),
         "paladin_mace": (4.5, 0.75, 0.66)}
# How such a thing lies in the hand: where the fist is, which way the tip points and which way the edge goes (x right, y up, z
# back). In someone's hand these go with the arm: y is ahead of it and -z is on along it, which is where a chop goes.
GRIP_SEEN = {"thirdperson": ((0, -2, 1), (0, 0.985, -0.174), (0, -0.174, -0.985)), "firstperson": ((1.2, -0.3, -1), (-0.33, 0.86, -0.42), (-0.47, 0, -0.88))}

# Dark to light, from the edge of the light to its heart.
LIGHTS = {"fire": ["8f1d0c", "d8430f", "f98a1c", "ffd04a", "fff6c0"], "lightning": ["1c3a9c", "2f6fe0", "6cb4ff", "b9ecff", "ffffff"]}


def rgb(color):
    return np.array([int(color[i:i + 2], 16) for i in (0, 2, 4)], float)


def num(value):
    value = round(float(value), 4)
    return int(value) if value == int(value) else value


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, separators=(",", ":"), ensure_ascii=False) + "\n", encoding="utf-8", newline="\n")


def gripped(grip, size, fist, tip, edge):
    """The display that puts the grip of an upright thing, whose edge is on its +x side, into the fist."""
    up = np.array(tip, float) / np.linalg.norm(tip)
    ahead = np.array(edge, float) - up * (up @ edge)
    ahead /= np.linalg.norm(ahead)
    turn = np.stack([ahead, up, np.cross(ahead, up)], 1)
    side = math.asin(max(-1, min(1, turn[0, 2])))
    if abs(turn[0, 2]) > 0.9999:  # then the other two turn the same way, and the first does it all
        angles = [math.atan2(turn[2, 1], turn[1, 1]), side, 0]
    else:
        angles = [math.atan2(-turn[1, 2], turn[2, 2]), side, math.atan2(-turn[0, 1], turn[0, 0])]
    place = np.array(fist) - turn @ np.array([0, grip - 8, 0]) * size
    return {"rotation": [num(round(math.degrees(a), 2)) for a in angles], "translation": [num(round(float(v), 3)) for v in place], "scale": [size] * 3}


class Held:
    """A Blockbench file on its way to an item model: elements, pictures, and how it is held."""

    def __init__(self, name):
        self.model = json.loads((HERE / "source" / (name + ".bbmodel")).read_text(encoding="utf-8"))
        self.elements = {e["uuid"]: e for e in self.model["elements"] if e.get("type", "cube") == "cube" and e.get("visibility") is not False}
        self.pictures = [Image.open(io.BytesIO(base64.b64decode(t["source"].split(",", 1)[1]))).convert("RGBA") for t in self.model["textures"]]
        self.sizes = [(t.get("uv_width") or self.model["resolution"]["width"], t.get("uv_height") or self.model["resolution"]["height"]) for t in self.model["textures"]]
        self.display = dict(self.model.get("display", {}))
        if name in SMALLER:
            place, scale = SMALLER[name]
            for hand in ("firstperson_righthand", "firstperson_lefthand"):
                self.display[hand] = {**self.display[hand], "translation": place, "scale": [scale] * 3}
        if name in GRIPS:
            grip, *sizes = GRIPS[name]
            for (view, seen), size in zip(GRIP_SEEN.items(), sizes):
                # The game mirrors it for the left hand.
                for hand in ("_righthand", "_lefthand"):
                    self.display[view + hand] = gripped(grip, size, *seen)

    def group(self, *names, but=()):
        """The elements under the groups of these names, without those under the others."""
        found = []

        def walk(node, inside):
            if isinstance(node, str):
                if inside and node in self.elements:
                    found.append(self.elements[node])
                return
            inside = node["name"] not in but and (inside or node["name"] in names)
            for child in node["children"]:
                walk(child, inside)
        for top in self.model["outliner"]:
            walk(top, False)
        return found


def element(e, sizes, move=(8, 0, 8)):
    grow = e.get("inflate") or 0
    out = {"from": [num(e["from"][i] - grow + move[i]) for i in range(3)], "to": [num(e["to"][i] + grow + move[i]) for i in range(3)], "faces": {}}
    if any(e.get("rotation", ())):
        x, y, z = e["rotation"]
        out["rotation"] = {"origin": [num(e["origin"][i] + move[i]) for i in range(3)], "x": num(x), "y": num(y), "z": num(z)}
    if e.get("light_emission"):
        out["light_emission"] = e["light_emission"]
    for side, face in e["faces"].items():
        if face.get("texture") is None:
            continue
        width, height = sizes[int(face["texture"])]
        u = face["uv"]
        out["faces"][side] = {"uv": [num(u[0] * 16 / width), num(u[1] * 16 / height), num(u[2] * 16 / width), num(u[3] * 16 / height)], "texture": "#%d" % face["texture"]}
        if face.get("rotation"):
            out["faces"][side]["rotation"] = face["rotation"]
    return out if out["faces"] else None


def item_model(name, elements, held, seen, move=(8, 0, 8), pictures=None, shares=None):
    """Writes models/item/<name>.json and its pictures. `shares` is another model whose pictures these are."""
    made = [m for m in (element(e, held.sizes, move) for e in elements) if m]
    used = sorted({f["texture"][1:] for m in made for f in m["faces"].values()})
    textures = {}
    for i in used:
        picture = (shares or name) + ("" if len(held.pictures) == 1 or i == "0" else "_" + i)
        textures[i] = "rpgmod:item/" + picture
        if not shares:
            path = ASSETS / "textures/item" / (picture + ".png")
            path.parent.mkdir(parents=True, exist_ok=True)
            (pictures or held.pictures)[int(i)].save(path, optimize=True)
    textures["particle"] = textures[used[0]]
    write(ASSETS / "models/item" / (name + ".json"), {"textures": textures, "elements": made, "display": {**seen, **held.display}})
    return len(made)


def definition(name, better=None, charged=None):
    """items/<name>.json. With a better sword it takes that look from tier D on (WeaponItem says which tier it is). With `charged`
    each of them has another look, whose name ends in that, while a skill waits in it for the next blow."""
    def one(which):
        plain = {"type": "minecraft:model", "model": "rpgmod:item/" + which}
        if not charged:
            return plain
        return {"type": "minecraft:condition", "property": "rpgmod:charged", "on_true": {"type": "minecraft:model", "model": f"rpgmod:item/{which}_{charged}"}, "on_false": plain}
    plain = one(name)
    if better:
        plain = {"type": "minecraft:range_dispatch", "property": "minecraft:custom_model_data", "index": 0,
                 "entries": [{"threshold": 1, "model": one(better)}], "fallback": plain}
    write(ASSETS / "items" / (name + ".json"), {"model": plain})


# ---------------------------------------------------------------- the runes' swords

FREE = (0, 98, 30)  # a corner of both swords' pictures that is empty: x, y, size
BLADES = {  # which sword: bottom and top of the blade, half its width, how far its face stands out, half its width at the point
    "swordsman_sword": (8.9, 21.5, 2.72, 0.70), "swordsman_sword_ascended": (7.2, 20.0, 1.55, 0.19)}


def light(x, y, z, half, turn=0.0, spot=2, glow=15):
    """A bar of light: its middle, half sizes, turned about z; `spot` says how bright, 0 to 4."""
    left, top, _ = FREE
    uv = [left + spot * 6 + 1, top + 1, left + spot * 6 + 5, top + 29]
    return {"from": [x - half[0], y - half[1], z - half[2]], "to": [x + half[0], y + half[1], z + half[2]], "origin": [x, y, z], "rotation": [0, 0, turn],
            "light_emission": glow, "faces": {side: {"uv": uv, "texture": 0} for side in ("north", "south", "east", "west", "up", "down")}}


def bolt(points, z, thick, spot):
    """Bars from point to point."""
    bars = []
    for (x0, y0), (x1, y1) in zip(points, points[1:]):
        long = math.hypot(x1 - x0, y1 - y0)
        bars.append(light((x0 + x1) / 2, (y0 + y1) / 2, 0, (thick, long / 2 + thick * 0.6, z), -math.degrees(math.atan2(x1 - x0, y1 - y0)), spot))
    return bars


def tongues(size, reach, tongues_of_fire):
    """A picture of fire. `reach` is what it covers (left, bottom, right, top); each tongue is where it starts, how high and
    wide it is, and how far its tip leans."""
    wide, tall = size
    left, bottom, right, top = reach
    x = left + (np.arange(wide) + 0.5) * (right - left) / wide
    y = top - (np.arange(tall) + 0.5) * (top - bottom) / tall
    x, y = np.meshgrid(x, y)
    heat = np.zeros((tall, wide))
    for x0, y0, high, half, lean in tongues_of_fire:
        t = (y - y0) / high
        middle = x0 + lean * t ** 2 + 0.16 * half * np.sin(t * 7 + x0 * 3)
        width = half * np.clip(1 - t, 0, 1) ** 0.75 * np.clip((t + 0.14) / 0.14, 0, 1)
        heat = np.maximum(heat, np.where((t > -0.14) & (t < 1), (1 - np.abs(x - middle) / np.maximum(width, 1e-6)) * (1 - 0.45 * np.clip(t, 0, 1)), 0))
    picture = np.zeros((tall, wide, 4), np.uint8)
    for step, least in enumerate((0.02, 0.2, 0.38, 0.55, 0.72)):
        picture[heat > least] = (*rgb(LIGHTS["fire"][step]).astype(int), 255)
    return picture


def sheet(reach, deep, uv, texture):
    """A thin sheet with a picture on both sides."""
    left, bottom, right, top = reach
    return {"from": [left, bottom, -deep], "to": [right, top, deep], "origin": [0, 0, 0], "rotation": [0, 0, 0], "light_emission": 15,
            "faces": {"north": {"uv": [uv[2], uv[1], uv[0], uv[3]], "texture": texture}, "south": {"uv": uv, "texture": texture}}}


def fire(low, high, wide, deep, grade, letters):
    """Fire on the face of the blade, and with the second grade all around it. Returns the bars and their picture, 64 x 64."""
    picture = np.zeros((64, 64, 4), np.uint8)
    bars = []
    tall = high - low
    if not letters:
        reach = (-wide * 0.86, low, wide * 0.86, low + tall * (0.86 if grade > 1 else 0.7))
        up = reach[3] - low
        picture[:, :24] = tongues((24, 64), reach, [(0, low, up, wide * 0.5, 0.5), (-wide * 0.42, low, up * 0.62, wide * 0.36, -0.3), (wide * 0.45, low, up * 0.74, wide * 0.34, 0.25),
                                                    (wide * 0.1, low, up * 0.45, wide * 0.7, 0)])
        bars.append(sheet(reach, deep + 0.04, [0, 0, 24, 64], 1))
    if letters or grade > 1:
        out = 1.0 if grade < 2 else 2.3
        reach = (-wide - out, low - 0.4, wide + out, high + (0 if grade < 2 else 3.4))
        fires = []
        for i, up in enumerate(np.linspace(low + 0.2, high - (tall * 0.45 if grade < 2 else 1.4), 3 if grade < 2 else 5)):
            for side in (1, -1):
                size = (1.0, 0.78, 0.9)[(i + (side > 0)) % 3]
                fires.append((side * wide * 0.92, up + (0.9 if side > 0 else 0), (3.0 if grade < 2 else 3.7) * size, out * (0.62 if grade < 2 else 0.5), side * out * (0.55 if grade < 2 else 0.8) * size))
        picture[:, 24:] = tongues((40, 64), reach, fires)
        # Nothing where the blade itself is.
        inside = np.abs(reach[0] + (np.arange(40) + 0.5) * (reach[2] - reach[0]) / 40) < wide * 0.75
        picture[:, 24:][:, inside] = 0
        bars.append(sheet(reach, deep * 0.45, [24, 0, 64, 64], 1))
    return bars, Image.fromarray(picture)


def sparks(low, high, wide, deep, grade):
    """A bolt runs up the blade; with the second grade splinters of it break out over the edges."""
    ys = np.linspace(low + 0.2, high + 0.2, 8)
    path = [(wide * 0.5 * (1 if i % 2 else -1) * (0.75 + 0.25 * (i % 3)), y) for i, y in enumerate(ys)]
    path[0], path[-1] = (0, ys[0]), (0, ys[-1])
    bars = bolt(path, deep + 0.03, 0.34, 1) + bolt(path, deep + 0.06, 0.15, 4)
    if grade < 2:
        return bars
    bars += [light(side * wide, (low + high) / 2, 0, (0.13, (high - low) / 2 - 0.2, deep * 0.55), 0, 2) for side in (1, -1)]
    for i in range(1, 7):
        x, y = path[i]
        side = 1 if x > 0 else -1
        out = [(x, y), (side * (wide + 0.5), y + 0.9), (side * (wide + 0.35), y + 1.6), (side * (wide + (1.7 if i % 2 else 1.3)), y + 2.6)]
        bars += bolt(out, deep * 0.5, 0.24, 1) + bolt(out, deep * 0.55, 0.11, 4)
    return bars


CHARGED = {("fire", 2): "hot", ("lightning", 1): "live"}  # the swords that a skill can charge, and what their other look is called


def rune_sword(base, kind, grade, charged=None):
    held = Held(base)
    held.elements = {k: copy.deepcopy(e) for k, e in held.elements.items()}
    picture = np.array(held.pictures[0])
    ramp = [rgb(c) for c in LIGHTS[kind]]
    left, top, size = FREE
    for spot in range(5):
        for row in range(size):
            wave = 0.5 + 0.5 * math.sin(row * 0.9 + spot * 2.1)
            color = ramp[spot] * (1 - 0.35 * wave) + ramp[min(4, spot + 1)] * 0.35 * wave
            picture[top + row, left + spot * 6:left + spot * 6 + 6] = (*color.astype(int), 255)
    elements = []
    letters = base.endswith("ascended")
    low, high, wide, deep = BLADES[base]
    for e in held.elements.values():
        if letters and "rune" in e["name"]:  # the dwarven letters take the light of the rune
            for face in e["faces"].values():
                face["uv"] = [left + 3 * 6 + 1, top + 1, left + 3 * 6 + 5, top + 29] if grade < 2 else [left + 4 * 6 + 1, top + 1, left + 4 * 6 + 5, top + 29]
        if any(word in e["name"] for word in ("bronze", "stud", "Gold quillon inset")):  # the stones in the guard
            for face in e["faces"].values():
                face["uv"] = [left + 2 * 6 + 1, top + 1, left + 2 * 6 + 5, top + 29]
            e["light_emission"] = 12
        if charged and min(e["from"][1], e["to"][1]) > high - 0.1:  # the point is narrower with every step, so it glows by itself
            for face in e["faces"].values():
                face["uv"] = [left + 3 * 6 + 1, top + 1, left + 3 * 6 + 5, top + 29]
            e["light_emission"] = 15
        elements.append(e)
    if kind == "fire":
        made, flames = fire(low, high, wide, deep, grade, letters)
    else:
        made = sparks(low, high, wide, deep, grade)
    if letters and kind == "lightning":  # its letters are the heart of the blade, so only what is at the edges is laid on
        made = [bar for bar in made if abs((bar["from"][0] + bar["to"][0]) / 2) > wide * 0.9]
        made += [light(side * wide * 0.97, (low + high) / 2, 0, (0.09, (high - low) / 2 - 0.1, 0.12), 0, 1 + grade) for side in (1, -1)]
    if charged:
        # The whole blade glows, whatever is drawn on it.
        half, tall = wide * 0.98, high - low
        made = [light(0, low + tall * 0.5, 0, (half, tall * 0.5, deep + 0.1), 0, 3),
            light(0, low + tall * 0.49, 0, (half * 0.42, tall * 0.45, deep + 0.16), 0, 4)] + (
            [bar for bar in made if bar["faces"]["north"]["texture"] == 1 and bar["to"][0] > wide] if kind == "fire" else sparks(low - 0.2, high + 0.6, wide * 1.12, deep + 0.18, 2))
    held.pictures = [Image.fromarray(picture)] + ([flames] if kind == "fire" else [])
    held.sizes = [held.sizes[0], (64, 64)]
    name = f"{base}_{kind}_{grade}" + (f"_{charged}" if charged else "")
    return name, item_model(name, elements + made, held, SWORD_SEEN)


# ---------------------------------------------------------------- armor

SLOTS = {"helmet": "head", "chestplate": "chest", "leggings": "legs", "boots": "feet"}
PIVOTS = {"head": (0, 24, 0), "body": (0, 24, 0), "right_arm": (5, 22, 0), "left_arm": (-5, 22, 0), "right_leg": (1.9, 12, 0), "left_leg": (-1.9, 12, 0)}
ON_ARM = ("pauldron", "vambrace", "Upper arm", "Shoulder", "Forearm", "Wrist", "Bracer")
ON_BODY = ("waist", "seat and", "tabard")


def limb(slot, e):
    """Which part of the body a piece moves with. The character's right is at +x."""
    x = (e["from"][0] + e["to"][0]) / 2
    side = "right_" if x > 0 else "left_"
    if slot == "head":
        return "head"
    if slot == "chest":
        return side + "arm" if any(word in e["name"] for word in ON_ARM) and "shoulder" not in e["name"] else "body"
    if slot == "legs" and any(word in e["name"] for word in ON_BODY):
        return "body"
    return side + "leg"


def worn(name, slots, move=(0, 0, 0)):
    held = Held(name)
    out = {"texture": list(held.sizes[0]), "slots": {}}
    for group, slot in slots.items():
        bones = {"root": {"parent": None, "pivot": [0, 0, 0], "cubes": []}}
        for part, pivot in PIVOTS.items():
            bones[part] = {"parent": "root", "pivot": mobs.point(pivot), "cubes": []}
        for e in held.group(group):
            e = {**e, **{k: [e[k][i] + move[i] for i in range(3)] for k in ("from", "to", "origin")}}
            grow = e.get("inflate") or 0
            e["from"], e["to"] = [v - grow for v in e["from"]], [v + grow for v in e["to"]]
            bones[limb(slot, e)]["cubes"].append(mobs.cube(e))
        out["slots"][slot] = {"texture": out["texture"], "bones": bones}
    write(ASSETS / "worn" / (name + ".json"), out)
    path = ASSETS / "textures/entity/worn" / (name + ".png")
    path.parent.mkdir(parents=True, exist_ok=True)
    held.pictures[0].save(path, optimize=True)
    return {slot: sum(len(b["cubes"]) for b in s["bones"].values()) for slot, s in out["slots"].items()}


def main():
    for name, seen in (("swordsman_sword", SWORD_SEEN), ("swordsman_sword_cracked", SWORD_SEEN), ("swordsman_sword_ascended", SWORD_SEEN),
                       ("paladin_mace", SWORD_SEEN), ("paladin_shield", SWORD_SEEN), ("violet_stone", STONE_SEEN)):
        held = Held(name)
        print(name, item_model(name, held.elements.values(), held, seen))
        if name != "swordsman_sword_ascended":
            definition(name, "swordsman_sword_ascended" if name == "swordsman_sword" else None)
    for kind in LIGHTS:
        for grade in (1, 2):
            names = [rune_sword(base, kind, grade) for base in BLADES]
            print(*names)
            charged = CHARGED.get((kind, grade))
            if charged:
                print(*(rune_sword(base, kind, grade, charged) for base in BLADES))
            definition(names[0][0], names[1][0], charged)

    print("knight", worn("knight", {"root": "head"}, (0, 23.2, 0)))
    for name, groups in (("paladin", ("Helmet", "Chestplate", "Leggings", "Boots")), ("rogue", ("helmet", "chestplate", "leggings", "boots"))):
        print(name, worn(name, {g: SLOTS[g.lower()] for g in groups}))
    helmet = Held("knight")
    print("knight_helmet", item_model("knight_helmet", helmet.elements.values(), helmet, HELMET_SEEN, (8, 3, 8)))
    definition("knight_helmet")

    # The crystal's middle is at the item's middle, so that it and its rings turn in place.
    stone = Held("waypoint")
    for part, groups, but, move in (("base", ("pedestal",), (), (8, 0, 8)), ("crystal", ("crystal",), ("rings", "core"), (8, -15, 8)), ("core", ("core",), (), (8, -15, 8)),
                                    ("ring_inner", ("ring_inner",), (), (8, -15, 8)), ("ring_outer", ("ring_outer",), (), (8, -15, 8))):
        name = "waypoint_" + part
        print(name, item_model(name, stone.group(*groups, but=but), stone, {}, move, shares=None if part == "base" else "waypoint_base"))
        definition(name)


if __name__ == "__main__":
    main()
