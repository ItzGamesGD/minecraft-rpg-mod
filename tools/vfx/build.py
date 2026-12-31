#!/usr/bin/env python3
"""Generates temporary growth VFX assets (particles, 3D effect models, and smithing UI sprites).

Usage:
    python3 -B tools/vfx/build.py          write all assets
    python3 -B tools/vfx/build.py --check  fail if any generated asset differs from disk

Uses only Python stdlib + Pillow (no vanilla/Mojang assets). Deterministic output.
"""
from __future__ import annotations

import io
import json
import math
import sys
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
ASSETS = ROOT / "src/main/resources/assets/rpgmod"
PARTICLES_JSON = ASSETS / "particles"
PARTICLES_TEX = ASSETS / "textures/particle"
VFX_MODELS = ASSETS / "vfx"
VFX_TEX = ASSETS / "textures/vfx"
UI_VFX_SPRITES = ASSETS / "textures/gui/sprites/vfx"
FORGE_ADDITIVE = ASSETS / "textures/gui/forge"

# Five-tone ramps matching the mod's drawn-effect style (decision 0087).
FIRE_RAMP = ((212, 72, 15), (255, 122, 26), (255, 166, 45), (255, 210, 74), (255, 240, 160))
LIGHTNING_RAMP = ((154, 116, 0), (255, 200, 0), (255, 227, 46), (255, 246, 154), (255, 255, 255))
WIND_RAMP = ((47, 156, 102), (98, 214, 146), (152, 239, 184), (210, 255, 224), (255, 255, 255))
ICE_RAMP = ((79, 156, 214), (143, 208, 245), (192, 232, 255), (230, 247, 255), (255, 255, 255))
GOLD_RAMP = ((168, 102, 18), (218, 148, 32), (255, 196, 68), (255, 230, 132), (255, 252, 224))
VIOLET_RAMP = ((96, 36, 156), (146, 68, 220), (192, 123, 255), (226, 182, 255), (252, 238, 255))
WHITE_RAMP = ((148, 156, 174), (188, 196, 212), (220, 226, 236), (242, 246, 252), (255, 255, 255))


def clamp(v: float, lo: float = 0.0, hi: float = 1.0) -> float:
    return lo if v < lo else hi if v > hi else v


def lerp(a: float, b: float, t: float) -> float:
    return a + (b - a) * t


def blend_rgb(c0: tuple[int, int, int], c1: tuple[int, int, int], t: float) -> tuple[int, int, int]:
    t = clamp(t)
    return (
        int(round(lerp(c0[0], c1[0], t))),
        int(round(lerp(c0[1], c1[1], t))),
        int(round(lerp(c0[2], c1[2], t))),
    )


def sample_ramp(ramp: tuple[tuple[int, int, int], ...], t: float) -> tuple[int, int, int]:
    t = clamp(t)
    pos = t * (len(ramp) - 1)
    idx = min(len(ramp) - 2, int(pos))
    return blend_rgb(ramp[idx], ramp[idx + 1], pos - idx)


def png_bytes(img: Image.Image) -> bytes:
    buf = io.BytesIO()
    img.save(buf, format="PNG", optimize=True)
    return buf.getvalue()


def json_bytes(data: object) -> bytes:
    return (json.dumps(data, indent=2, ensure_ascii=False) + "\n").encode("utf-8")


def particle_def(name: str, frames: int) -> bytes:
    return json_bytes({"textures": [f"rpgmod:{name}_{i}" for i in range(frames)]})


# ---------------------------------------------------------------------------
# Particle frame generators
# ---------------------------------------------------------------------------

def make_enhance_spark_frames() -> list[Image.Image]:
    """6 frames (16x16): crisp forge spark expanding into a 4-point star then cooling."""
    frames: list[Image.Image] = []
    for f in range(6):
        img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        px = img.load()
        t = f / 5.0
        radius = 2.4 + 4.8 * math.sin(t * math.pi * 0.85)
        alpha_scale = 1.0 - 0.72 * (t ** 1.7)
        cx = 7.5
        cy = 7.5 - t * 1.4
        for y in range(16):
            for x in range(16):
                dx = x - cx
                dy = y - cy
                d = math.hypot(dx, dy)
                # Crisp diamond + cross star metric
                star = min(abs(dx) + abs(dy) * 0.55, abs(dy) + abs(dx) * 0.55)
                score = max(0.0, 1.0 - d / max(1.0, radius))
                spike = max(0.0, 1.0 - star / max(1.0, radius * 1.25))
                v = max(score, spike * 0.92)
                if v > 0.14:
                    tone = clamp((v - 0.14) / 0.86)
                    r, g, b = sample_ramp(GOLD_RAMP if f < 4 else FIRE_RAMP, tone)
                    a = int(round(clamp(v * 1.35 * alpha_scale) * 255))
                    px[x, y] = (r, g, b, a)
        # Orbiting hot ember pixel specks on mid frames
        if 1 <= f <= 4:
            for k in range(3):
                ang = k * 2.1 + f * 0.9
                ex = int(round(cx + math.cos(ang) * (3.2 + f * 0.9)))
                ey = int(round(cy + math.sin(ang) * (3.2 + f * 0.9)))
                if 0 <= ex < 16 and 0 <= ey < 16:
                    r, g, b = GOLD_RAMP[min(4, 5 - f)]
                    px[ex, ey] = (r, g, b, int(230 * alpha_scale))
        frames.append(img)
    return frames


def make_breakthrough_ring_frames() -> list[Image.Image]:
    """6 frames (32x32): violet-gold breakthrough shockwave shard & ring flare."""
    frames: list[Image.Image] = []
    for f in range(6):
        img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
        px = img.load()
        t = f / 5.0
        cx = cy = 15.5
        ring_r = 4.0 + t * 9.5
        ring_w = 2.6 - t * 1.2
        fade = 1.0 - 0.78 * (t ** 1.6)
        for y in range(32):
            for x in range(32):
                dx, dy = x - cx, y - cy
                d = math.hypot(dx, dy)
                ang = math.atan2(dy, dx)
                ring_v = max(0.0, 1.0 - abs(d - ring_r) / max(0.8, ring_w))
                # 6-point crystal flare inside the ring
                petal = 0.5 + 0.5 * math.cos(ang * 6.0 + t * 1.2)
                core_v = max(0.0, 1.0 - d / (7.5 - t * 2.0)) * (0.65 + 0.35 * petal)
                v = max(ring_v, core_v * (1.0 - t * 0.55))
                if v > 0.16:
                    tone = clamp((v - 0.16) / 0.84)
                    # Core shifts toward gold while rim stays arcane violet
                    ramp = GOLD_RAMP if (d < ring_r * 0.55 and tone > 0.55) else VIOLET_RAMP
                    r, g, b = sample_ramp(ramp, tone)
                    a = int(round(clamp(v * 1.3 * fade) * 255))
                    px[x, y] = (r, g, b, a)
        frames.append(img)
    return frames


def make_rune_infuse_frames(variant: str) -> list[Image.Image]:
    """6 frames (16x16): rune infusion spark (default white-tintable, or of the rune's own element)."""
    frames: list[Image.Image] = []
    for f in range(6):
        img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        px = img.load()
        t = f / 5.0
        fade = 1.0 - 0.75 * (t ** 1.5)
        cx = 7.5
        cy = 7.5 - t * 1.2
        if variant == "fire":
            for y in range(16):
                for x in range(16):
                    dx = (x - cx) * (1.15 + 0.2 * t)
                    dy = (y - cy) * 0.82
                    wobble = math.sin(y * 0.65 + f * 1.4) * 0.9
                    d = math.hypot(dx + wobble, dy)
                    # Teardrop flame profile
                    scale = 5.4 - t * 1.4 + max(0.0, -dy) * 0.22
                    v = max(0.0, 1.0 - d / max(1.0, scale))
                    if v > 0.18:
                        tone = clamp((v - 0.18) / 0.82)
                        r, g, b = sample_ramp(FIRE_RAMP, tone)
                        px[x, y] = (r, g, b, int(round(clamp(v * 1.4 * fade) * 255)))
        elif variant == "lightning":
            # Crisp jagged bolt + electric diamond spark
            draw = ImageDraw.Draw(img)
            pts = [
                (7.5 - t * 1.5, 2.0),
                (9.8 - f * 0.4, 5.5),
                (6.0 + f * 0.35, 8.2),
                (9.4 - t * 1.2, 11.2),
                (7.2, 14.0),
            ]
            alpha = int(round(255 * fade))
            c_outer = LIGHTNING_RAMP[1] + (int(alpha * 0.85),)
            c_inner = LIGHTNING_RAMP[4] + (alpha,)
            draw.line(pts, fill=c_outer, width=3)
            draw.line(pts, fill=c_inner, width=1)
            for k in range(4):
                ang = k * math.pi / 2 + t * 0.7
                r_dist = 2.6 + t * 3.0
                sx = int(round(cx + math.cos(ang) * r_dist))
                sy = int(round(cy + math.sin(ang) * r_dist))
                if 0 <= sx < 16 and 0 <= sy < 16:
                    px[sx, sy] = LIGHTNING_RAMP[3] + (alpha,)
        elif variant == "wind":
            # Three curls of air that wind outward
            for k in range(3):
                for step in range(60):
                    s = step / 59.0
                    ang = k * math.tau / 3 + t * 2.2 + s * 2.3
                    r_dist = 1.0 + s * (3.6 + 3.0 * t)
                    x = int(round(cx + math.cos(ang) * r_dist))
                    y = int(round(7.5 + math.sin(ang) * r_dist))
                    if 0 <= x < 16 and 0 <= y < 16:
                        px[x, y] = WIND_RAMP[3 if s > 0.7 else 2 if s > 0.35 else 1] + (int(round(255 * fade * (0.45 + 0.55 * s))),)
        elif variant == "ice":
            # A flake with six arms that grows and turns a little
            arm = 3.6 + 3.2 * math.sin(clamp(t * 1.2, 0, 1) * math.pi / 2)
            alpha = int(round(255 * fade))
            for k in range(6):
                ang = k * math.pi / 3 + 0.26 * t
                for step in range(20):
                    r_dist = arm * step / 19.0
                    for side in (0, 1, -1) if step == 12 else (0,):
                        reach = 1.7 if side else 0.0
                        x = int(round(cx + math.cos(ang) * r_dist + math.cos(ang + side * 1.05) * reach))
                        y = int(round(7.5 + math.sin(ang) * r_dist + math.sin(ang + side * 1.05) * reach))
                        if 0 <= x < 16 and 0 <= y < 16:
                            px[x, y] = ICE_RAMP[4 if step < 8 else 3 if step < 15 else 2] + (alpha,)
        else:
            # Neutral white-luminance runic diamond + halo (color-multiplied in game)
            rot = t * 0.8
            cr, sr = math.cos(rot), math.sin(rot)
            size = 4.5 + math.sin(t * math.pi) * 2.1
            for y in range(16):
                for x in range(16):
                    dx, dy = x - cx, y - cy
                    rx = abs(dx * cr - dy * sr)
                    ry = abs(dx * sr + dy * cr)
                    diamond = (rx + ry) / max(1.0, size)
                    ring = abs(math.hypot(dx, dy) - (3.5 + t * 2.6)) / 1.4
                    v = max(max(0.0, 1.0 - diamond), max(0.0, 1.0 - ring) * 0.75)
                    if v > 0.16:
                        tone = clamp((v - 0.16) / 0.84)
                        r, g, b = sample_ramp(WHITE_RAMP, tone)
                        px[x, y] = (r, g, b, int(round(clamp(v * 1.4 * fade) * 255)))
        frames.append(img)
    return frames


def make_level_up_frames() -> list[Image.Image]:
    """6 frames (16x16): golden ascending cross-star twinkle."""
    frames: list[Image.Image] = []
    for f in range(6):
        img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        px = img.load()
        t = f / 5.0
        fade = math.sin(clamp(t, 0.05, 0.95) * math.pi) ** 0.55
        cx, cy = 7.5, 7.5
        arm = 3.6 + 3.2 * math.sin(t * math.pi)
        for y in range(16):
            for x in range(16):
                dx, dy = abs(x - cx), abs(y - cy)
                cross = min(dx * 2.2 + dy * 0.55, dy * 2.2 + dx * 0.55)
                glow = math.hypot(dx, dy)
                v = max(max(0.0, 1.0 - cross / max(1.0, arm)), max(0.0, 1.0 - glow / (arm * 0.65)))
                if v > 0.15:
                    tone = clamp((v - 0.15) / 0.85)
                    r, g, b = sample_ramp(GOLD_RAMP, tone)
                    px[x, y] = (r, g, b, int(round(clamp(v * 1.35 * fade) * 255)))
        frames.append(img)
    return frames


# ---------------------------------------------------------------------------
# 3D Effect Models (MobModelFile format, decision 0092) + Textures
# ---------------------------------------------------------------------------

def _box_faces(u0: float, v0: float, u1: float, v1: float) -> dict[str, list[float]]:
    uv = [u0, v0, u1, v1]
    return {"north": uv, "south": uv, "east": uv, "west": uv, "up": uv, "down": uv}


def make_breakthrough_ring_model() -> tuple[dict, Image.Image]:
    """3D model with outer runic ring, counter-rotating inner ring, and floating crystal shards."""
    outer_cubes = []
    segments = 12
    radius = 19.0
    for i in range(segments):
        deg = i * (360.0 / segments)
        rad = math.radians(deg)
        x = math.cos(rad) * radius
        z = math.sin(rad) * radius
        outer_cubes.append({
            "from": [round(x - 5.2, 3), -1.2, round(z - 1.1, 3)],
            "to": [round(x + 5.2, 3), 1.2, round(z + 1.1, 3)],
            "pivot": [round(x, 3), 0.0, round(z, 3)],
            "rotation": [0.0, round(-deg + 90.0, 2), 0.0],
            "faces": _box_faces(0, 0, 32, 16),
        })

    inner_cubes = []
    inner_r = 12.5
    for i in range(8):
        deg = i * 45.0
        rad = math.radians(deg)
        x = math.cos(rad) * inner_r
        z = math.sin(rad) * inner_r
        inner_cubes.append({
            "from": [round(x - 4.4, 3), -0.9, round(z - 0.8, 3)],
            "to": [round(x + 4.4, 3), 0.9, round(z + 0.8, 3)],
            "pivot": [round(x, 3), 0.0, round(z, 3)],
            "rotation": [0.0, round(-deg + 90.0, 2), 0.0],
            "faces": _box_faces(0, 18, 32, 32),
        })

    shard_cubes = []
    for i in range(6):
        deg = i * 60.0
        rad = math.radians(deg)
        x = math.cos(rad) * 15.5
        z = math.sin(rad) * 15.5
        shard_cubes.append({
            "from": [round(x - 1.2, 3), -5.0, round(z - 1.2, 3)],
            "to": [round(x + 1.2, 3), 5.0, round(z + 1.2, 3)],
            "pivot": [round(x, 3), 0.0, round(z, 3)],
            "rotation": [12.0, round(-deg, 2), 12.0],
            "faces": _box_faces(34, 0, 56, 32),
        })

    model = {
        "texture": [64, 64],
        "bones": {
            "root": {"parent": None, "pivot": [0, 0, 0], "cubes": []},
            "outer_ring": {"parent": "root", "pivot": [0, 0, 0], "cubes": outer_cubes},
            "inner_ring": {"parent": "root", "pivot": [0, 0, 0], "cubes": inner_cubes},
            "shards": {"parent": "root", "pivot": [0, 0, 0], "cubes": shard_cubes},
        },
    }

    # 64x64 luminous texture: top-left = violet runic band, mid-left = golden inner band, right = prism shards
    tex = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    px = tex.load()
    for y in range(16):
        for x in range(32):
            edge = min(y, 15 - y) / 7.5
            glyph = 1.0 if ((x % 8 in (2, 5) and 4 <= y <= 11) or (y in (5, 10) and x % 8 in (3, 4))) else 0.0
            tone = clamp(0.25 + edge * 0.55 + glyph * 0.45)
            r, g, b = sample_ramp(GOLD_RAMP if glyph > 0.5 else VIOLET_RAMP, tone)
            px[x, y] = (r, g, b, 235 if edge > 0.1 else 160)
    for y in range(18, 32):
        for x in range(32):
            edge = min(y - 18, 31 - y) / 6.5
            dash = 1.0 if (x % 6 < 4 and 22 <= y <= 27) else 0.0
            tone = clamp(0.35 + edge * 0.45 + dash * 0.35)
            r, g, b = sample_ramp(GOLD_RAMP, tone)
            px[x, y] = (r, g, b, 240 if edge > 0.15 else 150)
    for y in range(32):
        for x in range(34, 56):
            cx, cy = 44.5, 15.5
            dist = abs(x - cx) / 10.0 + abs(y - cy) / 15.0
            tone = clamp(1.0 - dist * 0.8)
            r, g, b = sample_ramp(VIOLET_RAMP if dist > 0.4 else GOLD_RAMP, tone)
            px[x, y] = (r, g, b, 245)
    return model, tex


def make_level_up_model() -> tuple[dict, Image.Image]:
    """3D model with ascending golden light ribbons and a floating crown halo."""
    ribbon_cubes = []
    for i in range(6):
        deg = i * 60.0
        rad = math.radians(deg)
        r = 12.5
        x = math.cos(rad) * r
        z = math.sin(rad) * r
        ribbon_cubes.append({
            "from": [round(x - 2.0, 3), -20.0, round(z - 0.5, 3)],
            "to": [round(x + 2.0, 3), 2.0, round(z + 0.5, 3)],
            "pivot": [round(x, 3), -9.0, round(z, 3)],
            "rotation": [0.0, round(-deg + 90.0, 2), 14.0],
            "faces": _box_faces(0, 0, 24, 48),
        })

    halo_cubes = []
    for i in range(10):
        deg = i * 36.0
        rad = math.radians(deg)
        r = 11.0
        x = math.cos(rad) * r
        z = math.sin(rad) * r
        halo_cubes.append({
            "from": [round(x - 3.6, 3), -1.1, round(z - 0.8, 3)],
            "to": [round(x + 3.6, 3), 1.1, round(z + 0.8, 3)],
            "pivot": [round(x, 3), 0.0, round(z, 3)],
            "rotation": [0.0, round(-deg + 90.0, 2), 0.0],
            "faces": _box_faces(28, 0, 60, 16),
        })

    model = {
        "texture": [64, 64],
        "bones": {
            "root": {"parent": None, "pivot": [0, 0, 0], "cubes": []},
            "ribbons": {"parent": "root", "pivot": [0, 0, 0], "cubes": ribbon_cubes},
            "halo": {"parent": "root", "pivot": [0, -24, 0], "cubes": halo_cubes},
        },
    }

    tex = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    px = tex.load()
    for y in range(48):
        v_fade = math.sin((y / 47.0) * math.pi) ** 0.7
        for x in range(24):
            h_core = 1.0 - abs(x - 11.5) / 11.5
            tone = clamp(0.25 + h_core * 0.75)
            r, g, b = sample_ramp(GOLD_RAMP, tone)
            a = int(round(clamp(v_fade * (0.35 + 0.65 * h_core)) * 235))
            px[x, y] = (r, g, b, a)
    for y in range(16):
        v_core = 1.0 - abs(y - 7.5) / 7.5
        for x in range(28, 60):
            pulse = 0.75 + 0.25 * math.cos((x - 28) * 0.5)
            tone = clamp(0.4 + v_core * 0.6)
            r, g, b = sample_ramp(GOLD_RAMP, tone)
            px[x, y] = (r, g, b, int(round(clamp(v_core * pulse * 1.2) * 245)))
    return model, tex


# ---------------------------------------------------------------------------
# UI VFX & Smithing Proposal Sprites
# ---------------------------------------------------------------------------

def make_ui_slot_glow() -> Image.Image:
    """32x32 white-luminance radiant slot border with corner glints (tinted per color in code)."""
    img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    px = img.load()
    for y in range(32):
        for x in range(32):
            # Distance from the 24x24 inner slot frame centered at (15.5, 15.5)
            ax, ay = abs(x - 15.5), abs(y - 15.5)
            border_dist = abs(max(ax, ay) - 12.0)
            glow = max(0.0, 1.0 - border_dist / 3.8)
            # Corner sparkle accents
            corner = max(0.0, 1.0 - math.hypot(ax - 12.0, ay - 12.0) / 4.2)
            v = clamp(max(glow, corner * 1.15))
            if v > 0.04:
                c = int(round(215 + 40 * v))
                px[x, y] = (c, c, 255, int(round((v ** 1.25) * 245)))
    return img


def make_ui_combine_flash() -> Image.Image:
    """48x48 localized 8-point starburst + soft ring bloom (white-core, tinted in code)."""
    img = Image.new("RGBA", (48, 48), (0, 0, 0, 0))
    px = img.load()
    cx = cy = 23.5
    for y in range(48):
        for x in range(48):
            dx, dy = x - cx, y - cy
            d = math.hypot(dx, dy)
            ang = math.atan2(dy, dx)
            rays = (0.5 + 0.5 * math.cos(ang * 4.0)) ** 3.2
            diag = (0.5 + 0.5 * math.cos(ang * 4.0 + math.pi)) ** 4.0
            star = max(0.0, 1.0 - d / (10.0 + rays * 13.5 + diag * 6.0))
            ring = max(0.0, 1.0 - abs(d - 16.0) / 2.6) * 0.72
            core = max(0.0, 1.0 - d / 9.5)
            v = clamp(max(star * 0.9, ring, core))
            if v > 0.03:
                c = int(round(210 + 45 * v))
                px[x, y] = (255, c, c, int(round((v ** 1.15) * 240)))
    return img


# ---------------------------------------------------------------------------
# High-resolution temporary additive Rune Forge VFX textures (pure black bg)
# Marked "임시" in docs/design/ASSETS.md (512x512 / 128x128, 2x supersampled)
# ---------------------------------------------------------------------------

def _add_bloom(core: Image.Image, radii: tuple[tuple[float, float], ...], tint: tuple[float, float, float]) -> Image.Image:
    """Adds multi-radius Gaussian bloom over crisp core RGB linework on pure black."""
    base = core.convert("RGB")
    out = base.copy()
    for radius, gain in radii:
        blurred = base.filter(ImageFilter.GaussianBlur(radius=radius))
        tinted = blurred.point(lambda v: min(255, int(v * gain)))
        r, g, b = tinted.split()
        r = r.point(lambda v: min(255, int(v * tint[0])))
        g = g.point(lambda v: min(255, int(v * tint[1])))
        b = b.point(lambda v: min(255, int(v * tint[2])))
        out = ImageChops.add(out, Image.merge("RGB", (r, g, b)))
    return out


def _to_additive_rgba(img: Image.Image) -> Image.Image:
    """Converts pure-black additive RGB artwork to RGBA with A = max(R, G, B) so black is transparent in PiP."""
    rgb = img.convert("RGB")
    r, g, b = rgb.split()
    a = ImageChops.lighter(ImageChops.lighter(r, g), b)
    return Image.merge("RGBA", (r, g, b, a))


def _radial_fade_black(img: Image.Image, inner: float = 0.88) -> Image.Image:
    w, h = img.size
    cx, cy = (w - 1) * 0.5, (h - 1) * 0.5
    max_r = min(cx, cy)
    px = img.load()
    for y in range(h):
        for x in range(w):
            d = math.hypot(x - cx, y - cy) / max_r
            if d > inner:
                f = clamp(1.0 - (d - inner) / max(0.01, 1.0 - inner))
                r, g, b = px[x, y]
                px[x, y] = (int(r * f), int(g * f), int(b * f))
    return _to_additive_rgba(img)


def make_forge_ring3() -> Image.Image:
    """512x512 grand outer celestial filigree ring (pure black bg, additive)."""
    s = 1024
    cx = cy = s * 0.5
    core = Image.new("RGB", (s, s), (0, 0, 0))
    draw = ImageDraw.Draw(core)
    white = (242, 238, 255)
    soft = (182, 174, 224)

    # Outer double-rim & inner filigree rail
    for rad, w, col in ((452, 5, white), (440, 2, soft), (402, 4, white), (388, 2, soft)):
        draw.ellipse([cx - rad, cy - rad, cx + rad, cy + rad], outline=col, width=w)

    # 24 fine constellation dividers + alternating diamond stars & rune glyphs
    for i in range(24):
        ang = i * (2.0 * math.pi / 24.0)
        ca, sa = math.cos(ang), math.sin(ang)
        if i % 6 == 0:
            # 4 cardinal grand spear crests
            p0 = (cx + ca * 364, cy + sa * 364)
            p1 = (cx + ca * 474, cy + sa * 474)
            nx, ny = -sa, ca
            left = (cx + ca * 422 + nx * 24, cy + sa * 422 + ny * 24)
            right = (cx + ca * 422 - nx * 24, cy + sa * 422 - ny * 24)
            draw.polygon([p0, left, p1, right], outline=white, width=4)
            inner_l = (cx + ca * 422 + nx * 11, cy + sa * 422 + ny * 11)
            inner_r = (cx + ca * 422 - nx * 11, cy + sa * 422 - ny * 11)
            draw.polygon([(cx + ca * 390, cy + sa * 390), inner_l, (cx + ca * 456, cy + sa * 456), inner_r], fill=white)
        elif i % 3 == 0:
            # 4 intercardinal crescent filigree nodes
            mx, my = cx + ca * 422, cy + sa * 422
            draw.ellipse([mx - 18, my - 18, mx + 18, my + 18], outline=white, width=3)
            draw.ellipse([mx - 7, my - 7, mx + 7, my + 7], fill=white)
            draw.line([(cx + ca * 388, cy + sa * 388), (cx + ca * 454, cy + sa * 454)], fill=soft, width=2)
        else:
            # Fine radial tick & geometric chevron between bands
            draw.line([(cx + ca * 402, cy + sa * 402), (cx + ca * 440, cy + sa * 440)], fill=soft, width=2)
            mid_ang = ang + math.pi / 24.0
            mc, ms = math.cos(mid_ang), math.sin(mid_ang)
            nx, ny = -ms, mc
            # Tiny angular rune stroke inside the band
            a0 = (cx + mc * 412 + nx * 6, cy + ms * 412 + ny * 6)
            a1 = (cx + mc * 430, cy + ms * 430)
            a2 = (cx + mc * 412 - nx * 6, cy + ms * 412 - ny * 6)
            draw.line([a0, a1, a2], fill=white, width=3)

    # Scalloped delicate outer wave arcs connecting cardinal points
    for i in range(48):
        a0 = i * (2.0 * math.pi / 48.0)
        a1 = (i + 1) * (2.0 * math.pi / 48.0)
        r0 = 452 + (14 if i % 2 == 0 else 0)
        r1 = 452 + (14 if (i + 1) % 2 == 0 else 0)
        draw.line([(cx + math.cos(a0) * r0, cy + math.sin(a0) * r0),
                   (cx + math.cos(a1) * r1, cy + math.sin(a1) * r1)], fill=soft, width=2)

    bloomed = _add_bloom(core, ((4.0, 0.72), (14.0, 0.52), (32.0, 0.28)), (0.90, 0.86, 1.05))
    return _radial_fade_black(bloomed.resize((512, 512), Image.Resampling.LANCZOS), 0.90)


def make_forge_circle_core() -> Image.Image:
    """512x512 central sacred-geometry arcane sigil medallion (pure black bg, additive)."""
    s = 1024
    cx = cy = s * 0.5
    core = Image.new("RGB", (s, s), (0, 0, 0))
    draw = ImageDraw.Draw(core)
    white = (248, 244, 255)
    soft = (188, 178, 232)

    # Concentric precision circles
    for rad, w, col in ((336, 5, white), (318, 2, soft), (234, 4, white), (124, 3, soft)):
        draw.ellipse([cx - rad, cy - rad, cx + rad, cy + rad], outline=col, width=w)

    # Two interlocked equilateral triangles (hexagram) + rotated hexagram = 12-point arcane seal
    for rot_deg, rad, col, w in ((0, 318, white, 4), (60, 318, white, 4), (30, 290, soft, 2), (90, 290, soft, 2)):
        pts = []
        for k in range(3):
            a = math.radians(rot_deg + k * 120 - 90)
            pts.append((cx + math.cos(a) * rad, cy + math.sin(a) * rad))
        draw.polygon(pts, outline=col, width=w)

    # 12 slender star rays + central diamond anvil crest
    for k in range(12):
        a = k * (math.pi / 6.0)
        ca, sa = math.cos(a), math.sin(a)
        nx, ny = -sa, ca
        r_tip = 358 if k % 2 == 0 else 258
        draw.polygon([
            (cx + ca * 42, cy + sa * 42),
            (cx + ca * 116 + nx * 9, cy + sa * 116 + ny * 9),
            (cx + ca * r_tip, cy + sa * r_tip),
            (cx + ca * 116 - nx * 9, cy + sa * 116 - ny * 9),
        ], outline=white if k % 2 == 0 else soft, width=2)

    # Radiant center star core
    draw.polygon([(cx, cy - 92), (cx + 26, cy - 26), (cx + 92, cy), (cx + 26, cy + 26),
                  (cx, cy + 92), (cx - 26, cy + 26), (cx - 92, cy), (cx - 26, cy - 26)], fill=white)

    # Add smooth harmonic radial glow at center
    glow = Image.new("RGB", (512, 512), (0, 0, 0))
    gpx = glow.load()
    for y in range(512):
        for x in range(512):
            dx, dy = (x - 255.5) / 220.0, (y - 255.5) / 220.0
            d = math.hypot(dx, dy)
            if d < 1.0:
                ang = math.atan2(dy, dx)
                wave = 0.90 + 0.10 * math.cos(ang * 6.0)
                v = ((1.0 - d) ** 2.6) * wave * 0.65
                gpx[x, y] = (int(225 * v), int(210 * v), int(255 * v))

    bloomed = _add_bloom(core, ((5.0, 0.78), (18.0, 0.56), (40.0, 0.32)), (0.94, 0.88, 1.08))
    combined = ImageChops.add(bloomed.resize((512, 512), Image.Resampling.LANCZOS), glow)
    return _radial_fade_black(combined, 0.86)


def make_forge_vfx_sparks() -> Image.Image:
    """512x512 molten forge spark radial burst (pure black bg, additive)."""
    s = 1024
    cx = cy = s * 0.5
    core = Image.new("RGB", (s, s), (0, 0, 0))
    draw = ImageDraw.Draw(core)

    def hash_f(seed: int) -> float:
        x = math.sin(seed * 12.9898 + 78.233) * 43758.5453
        return x - math.floor(x)

    # 56 tapered golden-white anvil spark streaks radiating outward
    for i in range(56):
        ang = (i / 56.0) * math.tau + (hash_f(i * 7 + 1) - 0.5) * 0.14
        r0 = 42.0 + hash_f(i * 11 + 3) * 145.0
        length = 72.0 + hash_f(i * 17 + 5) * 190.0
        r1 = min(430.0, r0 + length)
        ca, sa = math.cos(ang), math.sin(ang)
        nx, ny = -sa, ca
        w_tip = 4.2 + hash_f(i * 19 + 9) * 4.5
        # Outer warm amber tail
        p_tail = (cx + ca * r0, cy + sa * r0)
        p_mid = (cx + ca * (r0 + (r1 - r0) * 0.78), cy + sa * (r0 + (r1 - r0) * 0.78))
        p_head = (cx + ca * r1, cy + sa * r1)
        tail_col = (255, 138, 34) if i % 3 else (255, 178, 66)
        draw.polygon([
            p_tail,
            (p_mid[0] + nx * w_tip, p_mid[1] + ny * w_tip),
            p_head,
            (p_mid[0] - nx * w_tip, p_mid[1] - ny * w_tip),
        ], fill=tail_col)
        # White-hot leading spark core
        w_core = w_tip * 0.45
        p_c0 = (cx + ca * (r0 + (r1 - r0) * 0.45), cy + sa * (r0 + (r1 - r0) * 0.45))
        draw.polygon([
            p_c0,
            (p_mid[0] + nx * w_core, p_mid[1] + ny * w_core),
            p_head,
            (p_mid[0] - nx * w_core, p_mid[1] - ny * w_core),
        ], fill=(255, 248, 224))

    # 96 tiny pinpoint embers scattered throughout
    for i in range(96):
        ang = hash_f(i * 23 + 31) * math.tau
        rad = 36.0 + (hash_f(i * 29 + 37) ** 0.72) * 395.0
        ex = cx + math.cos(ang) * rad
        ey = cy + math.sin(ang) * rad
        er = 2.0 + hash_f(i * 41 + 43) * 5.0
        col = (255, 232, 165) if i % 2 == 0 else (255, 152, 48)
        draw.ellipse([ex - er, ey - er, ex + er, ey + er], fill=col)

    bloomed = _add_bloom(core, ((4.0, 0.75), (14.0, 0.55), (34.0, 0.30)), (1.12, 0.85, 0.58))
    return _radial_fade_black(bloomed.resize((512, 512), Image.Resampling.LANCZOS), 0.86)


def make_forge_vfx_flash() -> Image.Image:
    """512x512 localized celestial 8-ray impact flash & halo (pure black bg, additive)."""
    size = 512
    cx = cy = (size - 1) * 0.5
    img = Image.new("RGB", (size, size), (0, 0, 0))
    px = img.load()
    for y in range(size):
        for x in range(size):
            dx = (x - cx) / 240.0
            dy = (y - cy) / 240.0
            d = math.hypot(dx, dy)
            if d >= 1.0:
                continue
            ang = math.atan2(dy, dx)
            # Clean primary 4-point cross + secondary 4-point diagonal rays + soft radial core
            primary = (abs(math.cos(ang * 2.0)) ** 14.0) * ((1.0 - d) ** 1.45) * 0.92
            secondary = (abs(math.sin(ang * 2.0)) ** 18.0) * ((1.0 - d) ** 2.1) * 0.58
            halo = ((1.0 - d) ** 3.2) * 0.75
            core = math.exp(-d * d * 42.0) * 1.15
            # Subtle thin shockwave ring at d=0.42
            ring = math.exp(-((d - 0.42) / 0.032) ** 2) * 0.34
            v = clamp(core + primary + secondary + halo + ring)
            # Warm white core transitioning to soft gold-lavender edge
            edge = clamp(d * 1.15)
            r = int(round(255 * clamp(v * (1.02 - 0.06 * edge))))
            g = int(round(255 * clamp(v * (0.98 - 0.16 * edge))))
            b = int(round(255 * clamp(v * (0.94 + 0.06 * edge))))
            px[x, y] = (r, g, b)
    return _radial_fade_black(img, 0.85)


def make_forge_hammer_strike() -> Image.Image:
    """512x512 luminous celestial rune-forging hammer VFX sprite (pure black bg, additive)."""
    s = 1024
    core = Image.new("RGB", (s, s), (0, 0, 0))
    draw = ImageDraw.Draw(core)
    white = (255, 250, 236)
    gold = (255, 198, 96)
    violet = (212, 162, 255)

    # Build upright hammer centered on canvas, then rotate -42 deg for dramatic strike posture
    upright = Image.new("RGB", (s, s), (0, 0, 0))
    ud = ImageDraw.Draw(upright)
    cx, cy = 512, 470

    # Radiant handle shaft with wrapped rune bands
    ud.polygon([(cx - 18, cy + 50), (cx + 18, cy + 50), (cx + 24, cy + 360), (cx - 24, cy + 360)],
               fill=(96, 62, 28), outline=gold, width=5)
    ud.line([(cx, cy + 62), (cx, cy + 348)], fill=white, width=4)
    for hy in (cy + 120, cy + 200, cy + 280, cy + 345):
        ud.line([(cx - 22, hy), (cx + 22, hy)], fill=white, width=5)
    # Pommel diamond
    ud.polygon([(cx, cy + 398), (cx + 30, cy + 360), (cx, cy + 342), (cx - 30, cy + 360)],
               fill=gold, outline=white, width=4)

    # Heavy beveled celestial hammer head
    head_pts = [
        (cx - 210, cy - 88), (cx - 172, cy - 122), (cx + 172, cy - 122), (cx + 210, cy - 88),
        (cx + 210, cy + 56), (cx + 172, cy + 90), (cx - 172, cy + 90), (cx - 210, cy + 56),
    ]
    ud.polygon(head_pts, fill=(118, 86, 46), outline=white, width=7)
    # Inner chamfer & glowing rune diamond crest in center of head
    inner_pts = [
        (cx - 168, cy - 68), (cx - 140, cy - 92), (cx + 140, cy - 92), (cx + 168, cy - 68),
        (cx + 168, cy + 36), (cx + 140, cy + 60), (cx - 140, cy + 60), (cx - 168, cy + 36),
    ]
    ud.polygon(inner_pts, outline=gold, width=4)
    ud.polygon([(cx, cy - 68), (cx + 58, cy - 16), (cx, cy + 36), (cx - 58, cy - 16)],
               fill=violet, outline=white, width=5)
    ud.polygon([(cx, cy - 42), (cx + 28, cy - 16), (cx, cy + 10), (cx - 28, cy - 16)], fill=white)
    # Glowing strike-face rim highlights (bottom & sides)
    ud.line([(cx - 172, cy + 90), (cx + 172, cy + 90)], fill=white, width=10)
    ud.line([(cx - 188, cy - 72), (cx - 188, cy + 44)], fill=white, width=6)
    ud.line([(cx + 188, cy - 72), (cx + 188, cy + 44)], fill=white, width=6)

    # Energy swing wake arcs trailing above the head
    for rad, w, col in ((250, 5, gold), (292, 3, violet)):
        ud.arc([cx - rad, cy - 40 - rad, cx + rad, cy - 40 + rad], start=215, end=325, fill=col, width=w)

    rotated = upright.rotate(-38, resample=Image.Resampling.BICUBIC, expand=False, fillcolor=(0, 0, 0))
    bloomed = _add_bloom(rotated, ((6.0, 0.80), (18.0, 0.58), (42.0, 0.34)), (1.08, 0.92, 0.82))
    return _radial_fade_black(bloomed.resize((512, 512), Image.Resampling.LANCZOS), 0.88)


def make_forge_ember_soft() -> Image.Image:
    """128x128 silky smooth additive radial ember & bloom orb (pure black bg)."""
    size = 128
    cx = cy = (size - 1) * 0.5
    img = Image.new("RGB", (size, size), (0, 0, 0))
    px = img.load()
    for y in range(size):
        for x in range(size):
            d = math.hypot(x - cx, y - cy) / 60.0
            if d < 1.0:
                v = ((1.0 - d) ** 2.4) * 0.72 + math.exp(-d * d * 18.0) * 0.55
                c = int(round(clamp(v) * 255))
                px[x, y] = (c, c, c)
    return _to_additive_rgba(img)


def build_all() -> dict[Path, bytes]:
    outputs: dict[Path, bytes] = {}

    particle_sets = {
        "enhance_spark": make_enhance_spark_frames(),
        "breakthrough_ring": make_breakthrough_ring_frames(),
        "rune_infuse": make_rune_infuse_frames("default"),
        "rune_infuse_fire": make_rune_infuse_frames("fire"),
        "rune_infuse_lightning": make_rune_infuse_frames("lightning"),
        "rune_infuse_wind": make_rune_infuse_frames("wind"),
        "rune_infuse_ice": make_rune_infuse_frames("ice"),
        "level_up": make_level_up_frames(),
    }
    for name, frames in particle_sets.items():
        outputs[PARTICLES_JSON / f"{name}.json"] = particle_def(name, len(frames))
        for i, frame in enumerate(frames):
            outputs[PARTICLES_TEX / f"{name}_{i}.png"] = png_bytes(frame)

    bt_model, bt_tex = make_breakthrough_ring_model()
    outputs[VFX_MODELS / "breakthrough_ring.json"] = json_bytes(bt_model)
    outputs[VFX_TEX / "breakthrough_ring.png"] = png_bytes(bt_tex)

    lu_model, lu_tex = make_level_up_model()
    outputs[VFX_MODELS / "level_up.json"] = json_bytes(lu_model)
    outputs[VFX_TEX / "level_up.png"] = png_bytes(lu_tex)

    outputs[UI_VFX_SPRITES / "ui_slot_glow.png"] = png_bytes(make_ui_slot_glow())
    outputs[UI_VFX_SPRITES / "ui_combine_flash.png"] = png_bytes(make_ui_combine_flash())

    outputs[FORGE_ADDITIVE / "ring3.png"] = png_bytes(make_forge_ring3())
    outputs[FORGE_ADDITIVE / "circle_core.png"] = png_bytes(make_forge_circle_core())
    outputs[FORGE_ADDITIVE / "vfx_sparks.png"] = png_bytes(make_forge_vfx_sparks())
    outputs[FORGE_ADDITIVE / "vfx_flash.png"] = png_bytes(make_forge_vfx_flash())
    outputs[FORGE_ADDITIVE / "hammer_strike.png"] = png_bytes(make_forge_hammer_strike())
    outputs[FORGE_ADDITIVE / "ember_soft.png"] = png_bytes(make_forge_ember_soft())

    return outputs


def main(argv: list[str]) -> int:
    check = "--check" in argv
    outputs = build_all()
    mismatches: list[Path] = []
    for path, content in sorted(outputs.items()):
        if check:
            if not path.is_file() or path.read_bytes() != content:
                mismatches.append(path)
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(content)
    if check:
        if mismatches:
            print("VFX assets are out of date:", file=sys.stderr)
            for p in mismatches:
                print(f"  {p.relative_to(ROOT)}", file=sys.stderr)
            return 1
        print(f"tools/vfx/build.py --check: {len(outputs)} files match.")
        return 0
    print(f"tools/vfx/build.py: wrote {len(outputs)} files.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
