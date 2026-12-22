#!/usr/bin/env python3
"""Render every mcbuild blueprint under tools/structures/blueprints/.

Each `<name>/blueprint.py` is run in mcbuild's DSL sandbox (a block name that
mcbuild has to auto-correct fails the run), then written to
out/structures/<relative path>/ as render.png (four-view contact sheet),
structure.schem (Sponge Schematic v3) and report.json. A summary of all
blueprints goes to out/structures/summary.json.

Minecraft's textures and block states are not in this repository. Extract
them from a client jar first (see tools/structures/extract_assets.py).

Run from the repository root:
    python tools/structures/extract_assets.py
    uv run --project vendor/mcbuild python tools/structures/render_blueprints.py
    uv run --project vendor/mcbuild python tools/structures/render_blueprints.py examples/ancient-city/camp_1

Adapted from MoreMinecrafts-Structure-Generator's
tools/render_approved_ancient_modules.py, without its Ancient City checks.
"""
from __future__ import annotations

import ast
import json
import sys
from collections import Counter
from pathlib import Path

import nbtlib
from mcbuild.dsl.sandbox import run_blueprint
from mcbuild.export.schem import export_schem
from mcbuild.palette import get_block_by_index
from mcbuild.render.views import build_contact_sheet
from mcbuild.voxel import VoxelGrid

ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / "tools" / "structures" / "blueprints"
OUTPUT = ROOT / "out" / "structures"
ASSETS = ROOT / "vendor" / "mcbuild" / "src" / "mcbuild" / "assets"
VIEWS = [{"yaw": 0}, {"yaw": 1}, {"yaw": 2}, {"yaw": 3}]
SEED = 20261222


def find_blueprints(selected: list[str]) -> list[Path]:
    if selected:
        paths = [SOURCE / name / "blueprint.py" for name in selected]
        missing = [str(p.relative_to(ROOT)) for p in paths if not p.is_file()]
        if missing:
            raise SystemExit(f"No blueprint at: {', '.join(missing)}")
        return paths
    return sorted(SOURCE.rglob("blueprint.py"))


def render(src_path: Path) -> dict:
    name = src_path.parent.relative_to(SOURCE).as_posix()
    code = src_path.read_text(encoding="utf8")
    ast.parse(code, filename=str(src_path))
    grid = VoxelGrid()
    run_blueprint(code, grid, seed=SEED)
    if len(grid) == 0 or grid.bounds is None:
        raise AssertionError(f"{name}: blueprint placed no blocks")
    # mcbuild silently swaps a near-miss block name for the closest real one; treat that as an error
    # so the author fixes the name instead of shipping a structure with a different material.
    palette_warnings = [str(w) for w in (getattr(grid, "palette_warnings", None) or [])]
    if palette_warnings:
        raise AssertionError(f"{name}: block names were auto-corrected: " + "; ".join(palette_warnings))

    out = OUTPUT / name
    out.mkdir(parents=True, exist_ok=True)
    materials = Counter(get_block_by_index(i).mc_id for _, i in grid.items())

    image, labels, render_stats = build_contact_sheet(grid, VIEWS)
    image.save(out / "render.png")
    export_schem(grid, str(out / "structure.schem"))
    schematic = nbtlib.load(out / "structure.schem")["Schematic"]
    dims = tuple(int(schematic[axis]) for axis in ("Width", "Height", "Length"))
    bounds = grid.bounds
    expected = tuple(bounds[1][i] - bounds[0][i] + 1 for i in range(3))
    if dims != expected:
        raise AssertionError(f"{name}: schematic size {dims} does not match bounds {expected}")

    report = dict(
        blueprint=name,
        source=src_path.relative_to(ROOT).as_posix(),
        block_count=len(grid),
        bounds=bounds,
        dimensions=dims,
        materials=dict(sorted(materials.items())),
        render_views=labels,
        render_size=image.size,
        render_stats=render_stats,
        schem_version=int(schematic["Version"]),
    )
    (out / "report.json").write_text(json.dumps(report, indent=2, default=str) + "\n", encoding="utf8")
    print(f"OK {name}: {len(grid)} blocks, {dims}", flush=True)
    return report


def main(argv: list[str]) -> int:
    missing = [d for d in ("textures/block", "blockstates") if not any((ASSETS / d).glob("*"))]
    if missing:
        print(
            "Minecraft assets are missing (" + ", ".join(missing) + "). "
            "Run `python tools/structures/extract_assets.py` first.",
            flush=True,
        )
        return 1
    blueprints = find_blueprints(argv)
    if not blueprints:
        print(f"No blueprint.py files under {SOURCE.relative_to(ROOT)}", flush=True)
        return 1
    OUTPUT.mkdir(parents=True, exist_ok=True)
    failures = []
    results = []
    for path in blueprints:
        try:
            results.append(render(path))
        except Exception as exc:  # report every broken blueprint, not just the first
            failures.append(f"{path.relative_to(ROOT)}: {exc}")
            print(f"FAIL {path.relative_to(ROOT)}: {exc}", flush=True)
    (OUTPUT / "summary.json").write_text(json.dumps(results, indent=2, default=str) + "\n", encoding="utf8")
    if failures:
        print(f"{len(failures)} of {len(blueprints)} blueprints failed", flush=True)
        return 1
    print(f"Rendered {len(results)} blueprints into {OUTPUT.relative_to(ROOT)}", flush=True)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
