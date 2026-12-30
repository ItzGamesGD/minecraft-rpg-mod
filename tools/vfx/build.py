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

from PIL import Image, ImageDraw

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
ASSETS = ROOT / "src/main/resources/assets/rpgmod"
PARTICLES_JSON = ASSETS / "particles"
PARTICLES_TEX = ASSETS / "textures/particle"
VFX_MODELS = ASSETS / "vfx"
VFX_TEX = ASSETS / "textures/vfx"
UI_VFX_SPRITES = ASSETS / "textures/gui/sprites/vfx"
SMITHING_SPRITES = ASSETS / "textures/gui/sprites/smithing"

# Five-tone ramps matching the mod's drawn-effect style (decision 0087).
FIRE_RAMP = ((212, 72, 15), (255, 122, 26), (255, 166, 45), (255, 210, 74), (255, 240, 160))
LIGHTNING_RAMP = ((42, 75, 208), (79, 141, 255), (124, 196, 255), (185, 236, 255), (255, 255, 255))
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
    """6 frames (16x16): rune infusion spark (default white-tintable, fire, or lightning)."""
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


def make_anvil_sprite() -> Image.Image:
    """64x40 pixel-art fantasy blacksmith anvil."""
    img = Image.new("RGBA", (64, 40), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img)
    # Dark outline + steel bevel shades
    dark = (24, 26, 34, 255)
    body = (52, 56, 68, 255)
    mid = (78, 84, 98, 255)
    hi = (124, 134, 152, 255)
    ember = (210, 96, 32, 255)
    # Horn (left tapered beak) + top face + heel (right)
    draw.polygon([(4, 11), (18, 6), (56, 6), (60, 12), (56, 17), (46, 17), (44, 26), (54, 34), (54, 38), (10, 38), (10, 34), (20, 26), (18, 17), (9, 15)], fill=dark)
    draw.polygon([(7, 11), (19, 8), (55, 8), (58, 12), (55, 15), (19, 15)], fill=mid)
    draw.rectangle([19, 8, 54, 10], fill=hi)
    draw.line([(9, 11), (19, 9)], fill=hi, width=1)
    # Waist
    draw.polygon([(22, 16), (44, 16), (42, 27), (24, 27)], fill=body)
    draw.line([(24, 17), (26, 26)], fill=mid, width=2)
    # Base
    draw.polygon([(13, 35), (22, 27), (44, 27), (52, 35), (52, 36), (13, 36)], fill=body)
    draw.line([(22, 28), (44, 28)], fill=mid, width=1)
    # Subtle warm forge reflection along lower rim
    draw.line([(14, 35), (50, 35)], fill=ember, width=1)
    return img


def make_hammer_sprite() -> Image.Image:
    """32x32 pixel-art heavy smithing hammer (angled ready to strike)."""
    img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img)
    # Wooden handle
    draw.line([(5, 27), (20, 12)], fill=(54, 30, 16, 255), width=5)
    draw.line([(6, 26), (20, 12)], fill=(122, 74, 36, 255), width=3)
    draw.line([(6, 25), (19, 12)], fill=(164, 108, 58, 255), width=1)
    # Heavy steel head
    head = [(13, 5), (20, 2), (29, 11), (22, 18)]
    draw.polygon(head, fill=(32, 36, 46, 255))
    inner = [(15, 6), (20, 4), (27, 11), (22, 16)]
    draw.polygon(inner, fill=(92, 100, 116, 255))
    draw.line([(15, 6), (20, 4), (26, 10)], fill=(168, 178, 198, 255), width=1)
    # Gold collar ring
    draw.line([(17, 13), (20, 16)], fill=(230, 186, 82, 255), width=2)
    return img


def make_rune_circle_outer() -> Image.Image:
    """96x96 white-alpha ornate concentric rune circle for Proposal B."""
    img = Image.new("RGBA", (96, 96), (0, 0, 0, 0))
    px = img.load()
    cx = cy = 47.5
    for y in range(96):
        for x in range(96):
            dx, dy = x - cx, y - cy
            d = math.hypot(dx, dy)
            ang = math.atan2(dy, dx)
            outer_rim = max(0.0, 1.0 - abs(d - 44.0) / 1.8)
            mid_rim = max(0.0, 1.0 - abs(d - 36.5) / 1.3)
            # 12 radial rune divider ticks between the two rings
            sector = abs(((ang / (math.pi / 6.0)) + 12.5) % 1.0 - 0.5) * 2.0
            in_band = 37.0 <= d <= 43.5
            tick = (1.0 if sector > 0.88 else 0.0) if in_band else 0.0
            # Alternating rune glyph pips inside each sector
            glyph = (0.78 if (0.28 < sector < 0.52 and 39.2 <= d <= 41.2) else 0.0) if in_band else 0.0
            # 12 outer star vertices
            node_ang = round(ang / (math.pi / 6.0)) * (math.pi / 6.0)
            nx, ny = math.cos(node_ang) * 44.0, math.sin(node_ang) * 44.0
            node = max(0.0, 1.0 - math.hypot(dx - nx, dy - ny) / 2.6)
            v = clamp(max(outer_rim, mid_rim * 0.85, tick * 0.9, glyph, node))
            if v > 0.05:
                px[x, y] = (255, 255, 255, int(round(v * 235)))
    return img


def make_rune_circle_inner() -> Image.Image:
    """64x64 white-alpha inner hexagram & arcane seal for Proposal B."""
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img)
    cx = cy = 31.5
    draw.ellipse([4, 4, 59, 59], outline=(255, 255, 255, 210), width=1)
    draw.ellipse([10, 10, 53, 53], outline=(255, 255, 255, 130), width=1)
    # Two interlocked triangles (hexagram)
    for offset in (0.0, math.pi / 3.0):
        pts = [
            (cx + math.cos(offset + i * 2.0 * math.pi / 3.0) * 26.0,
             cy + math.sin(offset + i * 2.0 * math.pi / 3.0) * 26.0)
            for i in range(3)
        ]
        draw.polygon(pts, outline=(255, 255, 255, 185))
    return img


def make_star_node(lit: bool) -> Image.Image:
    """16x16 celestial star node (lit = bright 4-point flare, dim = hollow ring)."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    cx = cy = 7.5
    for y in range(16):
        for x in range(16):
            dx, dy = abs(x - cx), abs(y - cy)
            d = math.hypot(dx, dy)
            if lit:
                cross = min(dx * 2.4 + dy * 0.5, dy * 2.4 + dx * 0.5)
                v = clamp(max(1.0 - cross / 6.8, (1.0 - d / 4.2) * 1.1))
                if v > 0.06:
                    px[x, y] = (255, 255, 255, int(round(v * 250)))
            else:
                ring = max(0.0, 1.0 - abs(d - 3.6) / 1.2)
                dot = max(0.0, 1.0 - d / 1.6) * 0.45
                v = clamp(max(ring * 0.8, dot))
                if v > 0.06:
                    px[x, y] = (210, 220, 238, int(round(v * 185)))
    return img


def make_crucible_sprite() -> Image.Image:
    """64x28 dwarven foundry pouring crucible for Proposal D."""
    img = Image.new("RGBA", (64, 28), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img)
    dark = (28, 24, 26, 255)
    iron = (62, 58, 66, 255)
    rim = (118, 112, 124, 255)
    gold = (220, 168, 64, 255)
    molten = (255, 168, 52, 255)
    # Outer iron bowl with central pouring lip
    draw.polygon([(6, 4), (58, 4), (52, 20), (37, 20), (35, 26), (29, 26), (27, 20), (12, 20)], fill=dark)
    draw.polygon([(9, 6), (55, 6), (50, 18), (14, 18)], fill=iron)
    draw.rectangle([9, 5, 55, 7], fill=rim)
    draw.rectangle([29, 18, 35, 25], fill=iron)
    draw.rectangle([30, 19, 34, 25], fill=molten)
    # Rivets & glowing molten surface inside crucible
    draw.rectangle([13, 8, 51, 10], fill=molten)
    for rx in (14, 24, 40, 50):
        draw.rectangle([rx, 13, rx + 2, 15], fill=gold)
    return img


def make_spotlight_beam() -> Image.Image:
    """64x96 soft vertical spotlight cone (white alpha, tinted in code) for Proposal E."""
    img = Image.new("RGBA", (64, 96), (0, 0, 0, 0))
    px = img.load()
    for y in range(96):
        ty = y / 95.0
        half_w = lerp(7.0, 30.0, ty)
        v_fade = (1.0 - ty) ** 0.75 * clamp(ty / 0.12)
        for x in range(64):
            dist = abs(x - 31.5) / half_w
            if dist < 1.0:
                h_fade = (1.0 - dist * dist) ** 1.4
                a = int(round(clamp(v_fade * h_fade * 0.65) * 255))
                if a > 0:
                    px[x, y] = (255, 255, 255, a)
    return img


def make_radial_halo() -> Image.Image:
    """96x96 smooth radial aura glow (white alpha, localized glow with zero harsh strobing)."""
    img = Image.new("RGBA", (96, 96), (0, 0, 0, 0))
    px = img.load()
    cx = cy = 47.5
    for y in range(96):
        for x in range(96):
            d = math.hypot(x - cx, y - cy) / 47.0
            if d < 1.0:
                v = (1.0 - d) ** 2.1
                a = int(round(clamp(v) * 220))
                if a > 0:
                    px[x, y] = (255, 255, 255, a)
    return img


def make_spark_dot() -> Image.Image:
    """8x8 crisp diamond glint for lightweight 60fps GUI particles."""
    img = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
    px = img.load()
    for y in range(8):
        for x in range(8):
            d = abs(x - 3.5) + abs(y - 3.5)
            v = clamp(1.0 - d / 3.8)
            if v > 0.08:
                px[x, y] = (255, 255, 255, int(round(v * 255)))
    return img


def build_all() -> dict[Path, bytes]:
    outputs: dict[Path, bytes] = {}

    particle_sets = {
        "enhance_spark": make_enhance_spark_frames(),
        "breakthrough_ring": make_breakthrough_ring_frames(),
        "rune_infuse": make_rune_infuse_frames("default"),
        "rune_infuse_fire": make_rune_infuse_frames("fire"),
        "rune_infuse_lightning": make_rune_infuse_frames("lightning"),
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

    outputs[SMITHING_SPRITES / "anvil.png"] = png_bytes(make_anvil_sprite())
    outputs[SMITHING_SPRITES / "hammer.png"] = png_bytes(make_hammer_sprite())
    outputs[SMITHING_SPRITES / "rune_circle_outer.png"] = png_bytes(make_rune_circle_outer())
    outputs[SMITHING_SPRITES / "rune_circle_inner.png"] = png_bytes(make_rune_circle_inner())
    outputs[SMITHING_SPRITES / "star_node.png"] = png_bytes(make_star_node(True))
    outputs[SMITHING_SPRITES / "star_node_dim.png"] = png_bytes(make_star_node(False))
    outputs[SMITHING_SPRITES / "crucible.png"] = png_bytes(make_crucible_sprite())
    outputs[SMITHING_SPRITES / "spotlight_beam.png"] = png_bytes(make_spotlight_beam())
    outputs[SMITHING_SPRITES / "radial_halo.png"] = png_bytes(make_radial_halo())
    outputs[SMITHING_SPRITES / "spark_dot.png"] = png_bytes(make_spark_dot())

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
