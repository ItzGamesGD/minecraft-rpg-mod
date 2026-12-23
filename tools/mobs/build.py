"""Turns Blockbench files into what the game loads. See README.md. Usage: python tools/mobs/build.py

source/<id>.bbmodel becomes assets/rpgmod/mobs/<id>.json (bones, cubes, animations) and textures/entity/<id>.png.
Coordinates are turned into the game's entity space here (x to the other side, y down from 24), so the reader stays small.
"""
import base64
import json
from pathlib import Path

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


def main():
    done = {}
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
        picture.write_bytes(base64.b64decode(model["textures"][0]["source"].split(",", 1)[1]))
        print(path.stem, len(model["elements"]), "cubes", len(bones), "bones", {n: a["length"] for n, a in moves.items()}, out.stat().st_size, "bytes")


if __name__ == "__main__":
    main()
