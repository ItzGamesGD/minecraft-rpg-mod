#!/usr/bin/env python3
"""Composes smithing proposal comparison sheets and animation GIFs from GrowthVfxClientTest screenshots.

Usage:
    python3 -B tools/vfx/compose.py <screenshots_dir> <output_dir>
"""
from __future__ import annotations

import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

PROPOSALS = [
    ("a", "A. Forge Anvil"),
    ("b", "B. Rune Circle"),
    ("c", "C. Star Path"),
    ("d", "D. Furnace & Cast"),
    ("e", "E. Stage Showcase"),
]


def load_crop(path: Path, box_ratio: tuple[float, float, float, float] | None = None) -> Image.Image | None:
    if not path.is_file():
        return None
    img = Image.open(path).convert("RGB")
    if box_ratio is not None:
        w, h = img.size
        x0, y0, x1, y1 = box_ratio
        img = img.crop((int(w * x0), int(h * y0), int(w * x1), int(h * y1)))
    return img


def make_grid(
    rows: list[tuple[str, list[Image.Image | None]]],
    col_headers: list[str],
    cell_w: int,
    cell_h: int,
    title: str,
) -> Image.Image:
    pad = 12
    header_h = 34
    label_w = 152
    title_h = 36
    cols = len(col_headers)
    width = label_w + cols * cell_w + (cols + 1) * pad
    height = title_h + header_h + len(rows) * (cell_h + pad) + pad

    sheet = Image.new("RGB", (width, height), (14, 16, 24))
    draw = ImageDraw.Draw(sheet)
    font = ImageFont.load_default()

    draw.rectangle([0, 0, width, title_h], fill=(22, 26, 38))
    draw.text((pad, 11), title, fill=(255, 211, 107), font=font)

    for c, col_title in enumerate(col_headers):
        cx = label_w + pad + c * (cell_w + pad)
        draw.text((cx + 4, title_h + 10), col_title, fill=(220, 226, 238), font=font)

    for r, (row_label, images) in enumerate(rows):
        ry = title_h + header_h + r * (cell_h + pad)
        draw.rectangle([pad, ry, label_w - 4, ry + cell_h], fill=(22, 25, 36), outline=(58, 66, 88))
        draw.text((pad + 8, ry + cell_h // 2 - 6), row_label, fill=(245, 238, 220), font=font)
        for c, img in enumerate(images):
            cx = label_w + pad + c * (cell_w + pad)
            if img is None:
                draw.rectangle([cx, ry, cx + cell_w, ry + cell_h], fill=(32, 22, 24), outline=(120, 56, 56))
                draw.text((cx + 12, ry + cell_h // 2 - 6), "MISSING", fill=(255, 130, 120), font=font)
            else:
                resized = img.resize((cell_w, cell_h), Image.Resampling.LANCZOS)
                sheet.paste(resized, (cx, ry))
                draw.rectangle([cx, ry, cx + cell_w - 1, ry + cell_h - 1], outline=(76, 84, 110))
    return sheet


def make_gif(frames: list[Image.Image], out_path: Path, duration_ms: int = 320) -> None:
    if not frames:
        return
    resized = [f.resize((460, 340), Image.Resampling.LANCZOS) for f in frames]
    resized[0].save(
        out_path,
        save_all=True,
        append_images=resized[1:],
        duration=duration_ms,
        loop=0,
        optimize=True,
    )


def main(argv: list[str]) -> int:
    if len(argv) != 2:
        print("Usage: compose.py <screenshots_dir> <output_dir>", file=sys.stderr)
        return 2
    src = Path(argv[0])
    out = Path(argv[1])
    out.mkdir(parents=True, exist_ok=True)
    gifs = out / "gifs"
    gifs.mkdir(parents=True, exist_ok=True)

    # Crop centered around the smithing panel in a 1280x720 window.
    panel_crop = (0.20, 0.04, 0.80, 0.96)

    missing: list[str] = []

    def require_crop(name: str, box: tuple[float, float, float, float] | None = None) -> Image.Image | None:
        img = load_crop(src / name, box)
        if img is None:
            missing.append(name)
        return img

    # 1. Core comparison sheet: 5 proposals x 3 core scenes (Ready, Enhance Climax, Breakthrough Climax).
    core_rows = []
    for pid, label in PROPOSALS:
        ready = require_crop(f"growth-p{pid}-02-ready.png", panel_crop)
        enhance = require_crop(f"growth-p{pid}-04-enhance-f3.png", panel_crop)
        breakthrough = require_crop(f"growth-p{pid}-05-breakthrough-f3.png", panel_crop)
        core_rows.append((label, [ready, enhance, breakthrough]))
    make_grid(
        core_rows,
        ["1. Ready (E +2)", "2. Enhance (+2 -> +3)", "3. Breakthrough (E -> D)"],
        380,
        290,
        "Smithing UI Proposals Comparison (5 Proposals x 3 Core Scenes)",
    ).save(out / "comparison_sheet.png", optimize=True)

    # 2. Extended sheet: Lacking, Hover, Max, Grade S contrast across all 5 proposals.
    ext_rows = []
    for pid, label in PROPOSALS:
        lacking = require_crop(f"growth-p{pid}-01-lacking.png", panel_crop)
        hover = require_crop(f"growth-p{pid}-03-hover.png", panel_crop)
        maxed = require_crop(f"growth-p{pid}-06-max.png", panel_crop)
        grade_s = require_crop(f"growth-p{pid}-07-grade-s.png", panel_crop)
        ext_rows.append((label, [lacking, hover, maxed, grade_s]))
    make_grid(
        ext_rows,
        ["Lacking Materials (E)", "Button Hover (E)", "Max Level (D +10)", "High Grade (S +9)"],
        320,
        245,
        "Smithing UI Proposals: States & E vs S Grade Contrast",
    ).save(out / "states_and_grades_sheet.png", optimize=True)

    # 3. Growth VFX & Before/Rune sheet.
    vfx_rows = [
        ("Before & Rune UI", [
            require_crop("growth-default-ready.png", panel_crop),
            require_crop("growth-rune-equip-glow.png", panel_crop),
            require_crop("growth-rune-combine-glow.png", panel_crop),
        ]),
        ("World VFX (1/2)", [
            require_crop("growth-world-enhance.png"),
            require_crop("growth-world-breakthrough.png"),
            require_crop("growth-world-level-up.png"),
        ]),
        ("World VFX (2/2)", [
            require_crop("growth-world-rune-fire.png"),
            require_crop("growth-world-rune-lightning.png"),
            require_crop("growth-pa-07-grade-s.png", panel_crop),
        ]),
    ]
    make_grid(
        vfx_rows,
        ["Default / Enhance / Fire Rune", "Rune Equip Glow / Breakthrough / Lightning", "Rune Combine Glow / Level Up / S-Grade"],
        380,
        250,
        "Growth Moment VFX & Rune UI Glows",
    ).save(out / "growth_vfx_sheet.png", optimize=True)

    # 4. Frame GIFs for every proposal (enhance & breakthrough).
    for pid, _ in PROPOSALS:
        enh_frames = [img for i in range(6) if (img := require_crop(f"growth-p{pid}-04-enhance-f{i}.png", panel_crop)) is not None]
        bt_frames = [img for i in range(6) if (img := require_crop(f"growth-p{pid}-05-breakthrough-f{i}.png", panel_crop)) is not None]
        make_gif(enh_frames, gifs / f"proposal-{pid}-enhance.gif", duration_ms=310)
        make_gif(bt_frames, gifs / f"proposal-{pid}-breakthrough.gif", duration_ms=380)

    if missing:
        print("Missing expected screenshots:", ", ".join(missing), file=sys.stderr)
        return 1
    print(f"Composed 3 comparison sheets and 10 animation GIFs into {out} (0 missing screenshots).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
