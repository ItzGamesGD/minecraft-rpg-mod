"""Turns the Blockbench files of weapons, armor and the waypoint into what the game loads. See README.md.
Usage: python tools/items/build.py

Held things become the game's own item models. Armor becomes assets/rpgmod/worn/<id>.json, in the form tools/mobs/build.py
gives a mob, which client/gear/WornArmor hangs on the body. The swords of the runes are in rune_swords.py.
"""
import base64
import importlib.util
import io
import json
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image

import rune_swords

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
GRIP_SEEN = {"thirdperson": ((0, -2, 1), (0, 0.985, -0.174), (0, -0.174, -0.985)), "firstperson": ((1.13, -0.87, -0.35), (0, 0.94, 0.342), (0, 0.342, -0.94))}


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


def item_model(name, elements, held, seen, move=(8, 0, 8), pictures=None, shares=None, **more):
    """Writes models/item/<name>.json and its pictures. `shares` is another model whose pictures these are, `more` what else the model says."""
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
    write(ASSETS / "models/item" / (name + ".json"), {**more, "textures": textures, "elements": made, "display": {**seen, **held.display}})
    return len(made)


def definition(name, better=None):
    """items/<name>.json. With a better sword it takes that look from tier D on (WeaponItem says which tier it is)."""
    plain = {"type": "minecraft:model", "model": "rpgmod:item/" + name}
    if better:
        plain = {"type": "minecraft:range_dispatch", "property": "minecraft:custom_model_data", "index": 0,
                 "entries": [{"threshold": 1, "model": {"type": "minecraft:model", "model": "rpgmod:item/" + better}}], "fallback": plain}
    write(ASSETS / "items" / (name + ".json"), {"model": plain})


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
    rune_swords.build(sys.modules[__name__])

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
