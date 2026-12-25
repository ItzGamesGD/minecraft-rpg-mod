"""Turns Blockbench files into what the game loads. See README.md. Usage: python tools/mobs/build.py

source/<id>.bbmodel becomes assets/rpgmod/mobs/<id>.json (bones, cubes, animations) and textures/entity/<id>.png.
Coordinates are turned into the game's entity space here (x to the other side, y down from 24), so the reader stays small.
"""
import base64
import io
import json
from pathlib import Path

import numpy as np
from PIL import Image

HERE = Path(__file__).resolve().parent
ASSETS = HERE.parents[1] / "src/main/resources/assets/rpgmod"

# Files name the same bone differently. Anything not listed keeps its name.
NAMES = {"motion_root": "root", "torso": "body", "sword_grip": "weapon", "spear_grip": "weapon",
         "upper_arm_l": "left_arm", "upper_arm_r": "right_arm", "forearm_l": "left_elbow", "forearm_r": "right_elbow",
         "thigh_l": "left_thigh", "thigh_r": "right_thigh", "shin_l": "left_shin", "shin_r": "right_shin",
         "boot_l": "left_foot", "boot_r": "right_foot"}

# A file without bones: bone -> (parent, pivot, what its cubes are called, side of x or 0).
RIGS = {
    "mossear_goblin": {
        "bones": {
            "root": (None, (0, 0, 0), (), 0),
            "body": ("root", (0, 6.55, 0), ("튜닉",), 0),
            "head": ("body", (0, 15, 0), ("머리", "코", "귀"), 0),
            "left_arm": ("body", (-4.75, 14.2, 0), ("소매", "맨팔"), -1),
            "right_arm": ("body", (4.75, 14.2, 0), ("소매", "맨팔"), 1),
            "left_thigh": ("root", (-1.9, 6.55, 0), ("다리", "부츠"), -1),
            "right_thigh": ("root", (1.9, 6.55, 0), ("다리", "부츠"), 1)},
        # It has no animations of its own and moves like this one, which is built the same way.
        "moves_like": "oliveear_goblin"},
}

# Dark to light: the violet stone of the forest story (decision 0058).
STONE = [(0x2A, 0x0F, 0x45), (0x5B, 0x23, 0x96), (0x8F, 0x45, 0xD8), (0xC0, 0x7C, 0xF5), (0xEC, 0xC8, 0xFF)]
STONE_AT = (0, 96, 16)  # a corner of the oliveear's picture that is empty: x, y, size

# Made out of another mob: id -> (whose bones, picture and animations, what grows out of its body: middle, half sizes, turned by).
FROM_OTHERS = {
    "goblin_leader": ("oliveear_goblin", [
        ((-0.2, 11.2, -2.7), (1.5, 1.5, 0.9), (0, 0, 45)), ((1.5, 12.9, -2.6), (0.7, 1.3, 0.6), (0, 0, -25)), ((-1.9, 12.6, -2.5), (0.6, 1.0, 0.5), (0, 0, 30)),
        ((3.6, 7.6, 0.2), (0.9, 2.3, 0.9), (0, 20, 28)), ((4.6, 8.9, -0.9), (0.6, 1.4, 0.6), (15, 0, 55)), ((2.6, 7.6, 1.4), (0.6, 1.6, 0.6), (-25, 0, 12)),
        ((1.4, 10.4, 2.7), (0.8, 1.9, 0.8), (-40, 0, 15)), ((-1.2, 11.8, 2.6), (0.6, 1.4, 0.6), (-50, 0, -20))]),
}


def r(v):
    v = round(float(v), 4)
    return int(v) if v == int(v) else v


def point(p):
    return [r(-p[0]), r(24 - p[1]), r(p[2])]


def angles(a):
    return [r(-a[0]), r(-a[1]), r(a[2])]


def cube(e):
    a, b = point(e["from"]), point(e["to"])
    out = {"from": [min(a[i], b[i]) for i in range(3)], "to": [max(a[i], b[i]) for i in range(3)],
           "faces": {side: [r(v) for v in f["uv"]] for side, f in e["faces"].items() if f.get("texture") is not None}}
    if any(e.get("rotation", ())):
        out["pivot"], out["rotation"] = point(e["origin"]), angles(e["rotation"])
    return out


def bones_from_groups(model):
    elements = {e["uuid"]: e for e in model["elements"]}
    bones, by_uuid = {}, {}

    def walk(group, parent):
        name = NAMES.get(group["name"], group["name"])
        inner = [c for c in group["children"] if isinstance(c, dict)]
        if parent is None and len(inner) == 1 and len(group["children"]) == 1:
            by_uuid[group["uuid"]] = "root"
            return walk(inner[0], None)  # a wrapper around the real root
        if parent is None:
            name = "root"
        assert name not in bones, name
        by_uuid[group["uuid"]] = name
        bones[name] = {"parent": parent, "pivot": point(group["origin"]), "cubes": []}
        if any(group.get("rotation", ())):
            bones[name]["rotation"] = angles(group["rotation"])
        for child in group["children"]:
            if isinstance(child, dict):
                walk(child, name)
            else:
                bones[name]["cubes"].append(cube(elements[child]))
    for top in model["outliner"]:
        walk(top, None)
    return bones, by_uuid


def bones_from_rig(model, rig):
    bones = {name: {"parent": parent, "pivot": point(pivot), "cubes": []} for name, (parent, pivot, _, _) in rig["bones"].items()}
    for e in model["elements"]:
        middle = (e["from"][0] + e["to"][0]) / 2
        fits = [name for name, (_, _, words, side) in rig["bones"].items()
                if any(w in e["name"] for w in words) and (side == 0 or side * middle > 0)]
        assert len(fits) == 1, (e["name"], fits)
        bones[fits[0]]["cubes"].append(cube(e))
    return bones


def simplify(keys, tolerance):
    """Leaves out keys that lie on the straight line between their neighbours."""
    if len(keys) < 3:
        return keys
    (t0, *a), (t1, *b) = keys[0], keys[-1]
    worst, at = 0, 0
    for i in range(1, len(keys) - 1):
        t, *p = keys[i]
        f = (t - t0) / (t1 - t0) if t1 > t0 else 0
        off = max(abs(p[k] - (a[k] + (b[k] - a[k]) * f)) for k in range(3))
        if off > worst:
            worst, at = off, i
    if worst <= tolerance:
        return [keys[0], keys[-1]]
    return simplify(keys[:at + 1], tolerance)[:-1] + simplify(keys[at:], tolerance)


def animations(model, by_uuid):
    out = {}
    for a in model["animations"]:
        bones = {}
        for uuid, animator in a["animators"].items():
            channels = {}
            for k in animator["keyframes"]:
                channels.setdefault(k["channel"], []).append(k)
            for channel, keys in channels.items():
                keys.sort(key=lambda k: k["time"])
                smooth = keys[0]["interpolation"] == "catmullrom"
                assert all((k["interpolation"] == "catmullrom") == smooth and k["interpolation"] in ("linear", "catmullrom") for k in keys)
                # The game's keyframes use the same numbers as Blockbench's.
                line = [[r(k["time"])] + [r(k["data_points"][0][c]) for c in "xyz"] for k in keys]
                line = [k for i, k in enumerate(line) if i == 0 or k[0] > line[i - 1][0]]
                if not smooth:
                    line = simplify(line, 0.04 if channel == "position" else 0.6)
                bones.setdefault(by_uuid[uuid], {})[channel] = {"smooth": smooth, "keys": line}
        out[a["name"]] = {"length": r(a["length"]), "loop": a["loop"] == "loop", "bones": bones}
    return out


def stone():
    """A square of the violet stone: facets that catch the light, brightest along their edges."""
    size = STONE_AT[2]
    y, x = np.mgrid[0:size, 0:size]
    a, b = (x + y) % 8, (x - y) % 8
    step = np.select([(a == 0) | (b == 0), a + b < 6, a + b < 10], [4, 3, 2], 1)
    return np.array(STONE, dtype=np.uint8)[step]


def picture_of(model):
    return base64.b64decode(model["textures"][0]["source"].split(",", 1)[1])


def from_other(name, done, pictures):
    """The other mob, its skin darker and grown through with stone. The stone also gets a picture of its own, which glows."""
    like, shards = FROM_OTHERS[name]
    model = json.loads(json.dumps(done[like]))
    x, y, size = STONE_AT
    for middle, half, turned in shards:
        out = {"from": [r(m - h) for m, h in zip(middle, half)], "to": [r(m + h) for m, h in zip(middle, half)],
               "faces": {side: [x, y, x + size, y + size] for side in ("north", "south", "east", "west", "up", "down")}}
        model["bones"]["body"]["cubes"].append(out | {"pivot": list(middle), "rotation": list(turned)})
    skin = np.array(Image.open(io.BytesIO(pictures[like])).convert("RGBA"))
    color = skin[..., :3].astype(float)
    green, brown = color[..., 1] > color[..., 0], color[..., 0] > color[..., 2] + 20
    color = np.where(green[..., None], color * (0.72, 0.66, 0.95), np.where(brown[..., None], color * (0.8, 0.5, 0.62), color * 0.75))
    skin[..., :3] = np.clip(color, 0, 255)
    glow = np.zeros_like(skin)
    for image in (skin, glow):
        image[y:y + size, x:x + size, :3], image[y:y + size, x:x + size, 3] = stone(), 255
    # Added on top of what is there, so it has to be dim.
    glow[..., :3] //= 2
    return model, {name: skin, f"{name}_glow": glow}


def main():
    done = {}
    pictures = {}
    for path in sorted((HERE / "source").glob("*.bbmodel"), key=lambda p: p.stem in RIGS):
        model = json.loads(path.read_text(encoding="utf-8"))
        rig = RIGS.get(path.stem)
        if rig:
            bones = bones_from_rig(model, rig)
            like = done[rig["moves_like"]]["animations"]
            moves = {name: {**a, "bones": {b: c for b, c in a["bones"].items() if b in bones}} for name, a in like.items()}
        else:
            bones, by_uuid = bones_from_groups(model)
            moves = animations(model, by_uuid)
        size = model["resolution"]
        done[path.stem] = {"texture": [size["width"], size["height"]], "bones": bones, "animations": moves}
        out = ASSETS / "mobs" / f"{path.stem}.json"
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(json.dumps(done[path.stem], ensure_ascii=False, separators=(",", ":")) + "\n", encoding="utf-8")
        picture = ASSETS / "textures/entity" / f"{path.stem}.png"
        picture.parent.mkdir(parents=True, exist_ok=True)
        pictures[path.stem] = picture_of(model)
        picture.write_bytes(pictures[path.stem])
        print(path.stem, len(model["elements"]), "cubes", len(bones), "bones", {n: a["length"] for n, a in moves.items()}, out.stat().st_size, "bytes")
    for name in FROM_OTHERS:
        model, images = from_other(name, done, pictures)
        (ASSETS / "mobs" / f"{name}.json").write_text(json.dumps(model, ensure_ascii=False, separators=(",", ":")) + "\n", encoding="utf-8")
        for file, image in images.items():
            Image.fromarray(image).save(ASSETS / "textures/entity" / f"{file}.png", optimize=True)
        print(name, "from", FROM_OTHERS[name][0])


if __name__ == "__main__":
    main()
