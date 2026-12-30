#!/usr/bin/env python3
"""Composes Rune Forge comparison sheets, animation sequences, resolution grids, and GIFs from captured screenshots.

Usage:
    python3 -B tools/vfx/compose.py <screenshots_dir> <output_dir>
"""
from __future__ import annotations

import sys
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

HERE = Path(__file__).resolve().parent
REF_R1 = HERE / "ref_r1.jpg"


def load_font(size: int) -> ImageFont.ImageFont:
    for candidate in (
        "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
        "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
    ):
        if Path(candidate).is_file():
            try:
                return ImageFont.truetype(candidate, size)
            except OSError:
                pass
    return ImageFont.load_default()


def fit_tile(path: Path, tw: int, th: int) -> Image.Image:
    if not path.is_file():
        tile = Image.new("RGB", (tw, th), (28, 22, 34))
        d = ImageDraw.Draw(tile)
        d.text((12, th // 2 - 8), f"MISSING: {path.name}", fill=(255, 110, 110))
        return tile
    img = Image.open(path).convert("RGB")
    img.thumbnail((tw, th), Image.Resampling.LANCZOS)
    canvas = Image.new("RGB", (tw, th), (12, 10, 18))
    canvas.paste(img, ((tw - img.width) // 2, (th - img.height) // 2))
    return canvas


def build_grid(title: str, rows: list[list[tuple[str, Path]]], tw: int, th: int, out_path: Path) -> None:
    cols = max(len(r) for r in rows)
    pad = 14
    label_h = 26
    header_h = 46
    w = pad + cols * (tw + pad)
    h = header_h + len(rows) * (th + label_h + pad) + pad
    sheet = Image.new("RGB", (w, h), (16, 13, 24))
    draw = ImageDraw.Draw(sheet)
    title_font = load_font(22)
    label_font = load_font(15)
    draw.text((pad, 10), title, fill=(248, 226, 170), font=title_font)

    for r_idx, row in enumerate(rows):
        ry = header_h + r_idx * (th + label_h + pad)
        for c_idx, (caption, path) in enumerate(row):
            cx = pad + c_idx * (tw + pad)
            draw.rectangle([cx - 2, ry + label_h - 2, cx + tw + 2, ry + label_h + th + 2], outline=(98, 82, 126), width=2)
            draw.text((cx + 2, ry + 4), caption, fill=(226, 218, 242), font=label_font)
            sheet.paste(fit_tile(path, tw, th), (cx, ry + label_h))

    out_path.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(out_path, optimize=True)
    print(f"Wrote {out_path} ({w}x{h})")


def build_gif(frames_paths: list[Path], out_path: Path, size: tuple[int, int] = (640, 360), duration_ms: int = 260) -> None:
    frames = [fit_tile(p, size[0], size[1]) for p in frames_paths if p.is_file()]
    if not frames:
        return
    out_path.parent.mkdir(parents=True, exist_ok=True)
    frames[0].save(
        out_path,
        save_all=True,
        append_images=frames[1:],
        duration=duration_ms,
        loop=0,
        optimize=True,
    )
    print(f"Wrote {out_path} ({len(frames)} frames)")


def main(argv: list[str]) -> int:
    if len(argv) < 2:
        print("Usage: compose.py <screenshots_dir> <output_dir>", file=sys.stderr)
        return 2
    src = Path(argv[0])
    out = Path(argv[1])
    out.mkdir(parents=True, exist_ok=True)

    # 1. Mockup R1 vs In-Game Rune Forge comparison sheet (side-by-side + key highlights)
    build_grid(
        "Rune Forge: Target Mockup R1 vs Real In-Game Render",
        [
            [
                ("Target Mockup R1 (Reference)", REF_R1),
                ("In-Game: Rune Forge Ready (1280x720)", src / "growth-forge-02-ready.png"),
                ("In-Game: S-Grade Full Radiance", src / "growth-forge-11-grade-s.png"),
            ],
            [
                ("Before: Old Compact Smithing Panel", src / "growth-forge-old.png"),
                ("In-Game: Enhance Impact (+4 -> +5)", src / "growth-forge-05-enhance-f1.png"),
                ("In-Game: Breakthrough Pillar (E -> D)", src / "growth-forge-07-breakthrough-f2.png"),
            ],
        ],
        600, 338,
        out / "mockup_vs_ingame.png",
    )

    # 2. Enhance 4-step & Breakthrough 4-step sequences
    build_grid(
        "Rune Forge Animation Sequences (Enhance 4-Step / Breakthrough 4-Step)",
        [
            [
                ("Enhance 1: Hammer Swing", src / "growth-forge-05-enhance-f0.png"),
                ("Enhance 2: Impact Sparks & Flash", src / "growth-forge-05-enhance-f1.png"),
                ("Enhance 3: Ring Ripple & Gem Lit", src / "growth-forge-05-enhance-f3.png"),
                ("Enhance 4: +5 Drop Callout", src / "growth-forge-05-enhance-f4.png"),
            ],
            [
                ("Breakthrough 1: 3-Ring Ignition", src / "growth-forge-07-breakthrough-f0.png"),
                ("Breakthrough 2: Light Pillar Rise", src / "growth-forge-07-breakthrough-f1.png"),
                ("Breakthrough 3: Crest Shatter & Peak", src / "growth-forge-07-breakthrough-f2.png"),
                ("Breakthrough 4: D-Grade Reveal", src / "growth-forge-07-breakthrough-f4.png"),
            ],
        ],
        440, 248,
        out / "sequences_sheet.png",
    )

    # 3. States & E / C / S Grade richness progression
    build_grid(
        "Rune Forge States (Ready / Lacking / Hover / Open) & Grade Progression (E / C / S / Max)",
        [
            [
                ("Ready (Materials Enough)", src / "growth-forge-02-ready.png"),
                ("Lacking Materials (Disabled / Red)", src / "growth-forge-01-lacking.png"),
                ("Button Hover Glow", src / "growth-forge-03-hover.png"),
                ("Opening Sequence Mid (R5)", src / "growth-forge-04-open-mid.png"),
            ],
            [
                ("Grade E (Subdued, 1 Ring)", src / "growth-forge-09-grade-e.png"),
                ("Grade C (Sapphire, 2 Rings)", src / "growth-forge-10-grade-c.png"),
                ("Grade S (Full 3 Rings + Runes)", src / "growth-forge-11-grade-s.png"),
                ("Max Level (+10) / Breakthrough Ready", src / "growth-forge-06-break-ready.png"),
            ],
        ],
        440, 248,
        out / "states_and_grades.png",
    )

    # 4. Resolutions (Small 854x480@scale3 & Large 2560x1440) + Unchanged RpgScreens + Growth VFX
    build_grid(
        "Responsive Resolutions (854x480@3 / 2560x1440) & Unchanged Screens / Growth VFX",
        [
            [
                ("Small Screen: 854x480 (GUI Scale 3 = 285x160)", src / "growth-forge-res-small-854x480.png"),
                ("Large Screen: 2560x1440 (GUI Scale 3)", src / "growth-forge-res-large-2560x1440.png"),
                ("Unchanged StatusScreen (RpgScreen)", src / "growth-other-status.png"),
            ],
            [
                ("Unchanged RuneScreen (RpgScreen)", src / "growth-other-rune.png"),
                ("Rune Equip / Combine Glow", src / "growth-rune-combine-glow.png"),
                ("World Growth VFX (Breakthrough)", src / "growth-world-breakthrough.png"),
            ],
        ],
        540, 304,
        out / "resolutions_and_checks.png",
    )

    # 5. Animated GIFs for Enhance & Breakthrough
    build_gif([src / f"growth-forge-05-enhance-f{i}.png" for i in range(6)], out / "forge-enhance.gif")
    build_gif([src / f"growth-forge-07-breakthrough-f{i}.png" for i in range(6)], out / "forge-breakthrough.gif")

    # 6. Compact JPEG comparison sheet for inline PR embedding (< 350KB)
    comp_png = out / "mockup_vs_ingame.png"
    if comp_png.is_file():
        im = Image.open(comp_png).convert("RGB")
        im.thumbnail((1560, 960), Image.Resampling.LANCZOS)
        im.save(out / "rune_forge_pr_compare.jpg", quality=88, optimize=True)
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
