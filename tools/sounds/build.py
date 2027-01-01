"""Makes the sounds and the music of the mod and writes them as OGG files. See README.md."""
import argparse
import subprocess
import sys
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

import numpy as np
from scipy import signal

import effects as fx
import music
from synth import R, rng

OUT = Path(__file__).resolve().parents[2] / "src/main/resources/assets/rpgmod/sounds"

# How loud the loudest tenth of a second is, in decibels below the most there can be. Next to them, the game's own: a
# strong hit -13, a mob that is hurt -13, an explosion -11, an experience orb -17, a click -22, a step on grass -39.
# What the owner has listened to keeps the levels of that page.
CHOSEN = [
    ("combat/swing1", fx.swing, -18), ("combat/swing2", lambda: fx.swing(0.24, (700, 2300, 3100, 1100)), -18),
    ("combat/swing_heavy1", lambda: fx.swing(0.4, (260, 900, 1700, 500), 0.9), -16), ("combat/hit1", fx.hit, -13), ("combat/hit_heavy1", fx.heavy_hit, -13),
    ("combat/parry", fx.parry, -13), ("combat/dodge1", fx.dodge, -20), ("combat/smash", fx.smash, -13), ("combat/warning_yellow", fx.warn_yellow, -17),
    ("combat/warning_red", fx.warn_red, -14), ("world/stone", fx.stones, -13), ("ui/click", fx.click, -24), ("quest/done", music.quest_done, -13), ("quest/level_up", music.level_up, -13),
]
MADE = {
    # What is heard again and again comes in more than one kind.
    "combat/swing3": (lambda: fx.swing(0.25, (420, 1700, 2900, 1000), 0.4), -18),
    "combat/swing_heavy2": (lambda: fx.swing(0.42, (300, 1000, 1500, 420), 1.0), -16),
    "combat/hit2": (lambda: fx.hit(205, 66, (600, 3400), 0.24), -13),
    "combat/hit3": (lambda: fx.hit(176, 58, (820, 4200), 0.36), -13),
    "combat/hit_heavy2": (lambda: fx.heavy_hit(39, (1610, 2730, 4180)), -13),
    "combat/dodge2": (fx.dodge, -20),
    "combat/guard": (fx.guard, -20), "combat/blocked": (fx.blocked, -15), "combat/dodged": (fx.dodged, -17), "combat/broken": (fx.broken, -12), "combat/finisher": (fx.finisher, -11),
    "combat/rise": (fx.rise, -12), "combat/heavy_step": (fx.heavy_step, -16), "combat/vanish": (fx.vanish, -15), "combat/axe_thrown": (fx.whirling, -17), "combat/axe_caught": (fx.caught, -18),
    "skill/dash": (fx.dash, -16), "skill/wave": (fx.wave, -16), "skill/gather": (fx.gather, -20), "skill/flames": (fx.flames, -15), "skill/blast": (fx.blast, -12), "skill/kindle": (fx.kindle, -16),
    "skill/spark": (fx.spark, -17), "skill/thunder": (fx.thunder, -12),
    "skill/gust": (fx.gust, -17), "skill/whirlwind": (fx.whirlwind, -15), "skill/freeze": (fx.freeze, -16), "skill/shatter": (fx.shatter, -15),
}
MUSIC = {"music/village": (music.village, -21), "music/hunt": (music.hunt, -23), "music/kingdom": (music.kingdom, -21), "music/boss": (music.battle, -21)}
ALL = [name for name, _, _ in CHOSEN] + list(MADE) + list(MUSIC)
STEREO = {"quest/done", "quest/level_up", *MUSIC}


def loudness(x):
    """The loudest tenth of a second, without the deepest and the highest, which an ear hears less of."""
    y = signal.sosfilt(signal.butter(2, [120, 9000], "band", fs=R, output="sos"), x.mean(1))
    n = int(0.1 * R)
    c = np.cumsum(np.concatenate([y, np.zeros(n)]) ** 2)
    return 10 * np.log10(np.max(c[n:] - c[:-n]) / n + 1e-12)


def level(x, to):
    x = x * 10 ** ((to - loudness(x)) / 20)
    # Whatever still sticks out is rounded off.
    knee, most = 0.8, 0.97
    over = np.abs(x) > knee
    x[over] = np.sign(x[over]) * (knee + (most - knee) * np.tanh((np.abs(x[over]) - knee) / (most - knee)))
    return x


def finish(name, x, loud):
    x = x if x.ndim == 2 else x[:, None]
    if name not in MUSIC:
        # Without the silence in front, which would make it late, and what is no longer heard at the end.
        heard = np.flatnonzero(np.abs(x).max(1) > 0.02 * np.abs(x).max())
        quiet = np.flatnonzero(np.abs(x).max(1) > 0.0015 * np.abs(x).max())
        x = x[max(0, heard[0] - 40):quiet[-1] + 1].copy()
        fade = min(len(x), int(0.006 * R))
        x[-fade:] *= np.linspace(1, 0, fade)[:, None]
        x = np.concatenate([x, np.zeros((int(0.01 * R), x.shape[1]))])
    return level(x, loud)


def write(name, x):
    path = OUT / f"{name}.ogg"
    path.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(R), "-ac", str(x.shape[1]), "-i", "-", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact",
                    "-c:a", "libvorbis", "-q:a", "3" if name in MUSIC else "5", str(path)], input=np.clip(x, -1, 1).astype("<f4").tobytes(), check=True)


def read(name):
    path = OUT / f"{name}.ogg"
    streams = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "stream=codec_name,sample_rate,channels", "-of", "csv=p=0", str(path)], capture_output=True, text=True, check=True).stdout.strip()
    codec, rate, channels = streams.split(",")
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(path), "-f", "f32le", "-"], capture_output=True, check=True).stdout
    return codec, int(rate), np.frombuffer(raw, np.float32).astype(float).reshape(-1, int(channels))


def make(group):
    """One of the lots that are made side by side. The chosen ones share a seed and so stay together."""
    made = []
    if group == "chosen":
        made = [(name, finish(name, how(), loud)) for name, how, loud in CHOSEN]
    else:
        how, loud = {**MADE, **MUSIC}[group]
        rng.seed(group)
        made = [(group, finish(group, how(), loud))]
    for name, x in made:
        write(name, x)
    return [check(name) for name, _ in made]


def wrong(name, codec, rate, x, loud):
    if codec != "vorbis" or rate != R:
        yield f"{codec} at {rate}"
    if x.shape[1] != (2 if name in STEREO else 1):
        yield f"{x.shape[1]} channels"
    if abs(loudness(x) - loud) > 1.5:
        yield f"loudness {loudness(x):.1f} in place of {loud}"
    if np.abs(x).max() > 1.05:
        yield f"peak {np.abs(x).max():.2f}"
    if abs(x.mean()) > 0.01:
        yield f"off the middle by {x.mean():.3f}"
    if name == "music/boss":
        # It goes round: from the last sample to the first there is no greater step than anywhere else.
        steps = np.abs(np.diff(x, axis=0)).max(1)
        seam = np.abs(x[0] - x[-1]).max()
        if seam > np.quantile(steps, 0.999):
            yield f"a click where it begins again: {seam:.3f}"
    elif name not in MUSIC:
        start = np.flatnonzero(np.abs(x).max(1) > 0.1 * np.abs(x).max())[0] / R
        if start > 0.12 and name not in ("skill/gather", "combat/rise", "combat/vanish", "combat/guard", "combat/axe_thrown"):
            yield f"begins only after {start:.2f} s"
        if np.abs(x[-20:]).max() > 0.02:
            yield "cut off at the end"


def check(name):
    loud = {**{n: l for n, _, l in CHOSEN}, **{n: l for n, (_, l) in {**MADE, **MUSIC}.items()}}[name]
    path = OUT / f"{name}.ogg"
    if not path.is_file():
        return name, "missing", ["missing"]
    codec, rate, x = read(name)
    return name, f"{len(x) / R:6.2f} s  {'stereo' if x.shape[1] == 2 else 'mono  '}  loudest {loudness(x):6.1f} dB  peak {np.abs(x).max():.2f}  {path.stat().st_size / 1024:6.0f} KB", list(wrong(name, codec, rate, x, loud))


def main():
    args = argparse.ArgumentParser(description=__doc__)
    args.add_argument("names", nargs="*", help="only these, for example skill/wave (the chosen ones are always made together: write 'chosen')")
    args.add_argument("--check", action="store_true", help="make nothing, look only at the files that are there")
    options = args.parse_args()
    if options.check:
        with ProcessPoolExecutor(4) as pool:
            done = list(pool.map(check, ALL))
        known = {OUT / f"{name}.ogg" for name in ALL}
        done += [(str(path.relative_to(OUT)), "not made by this tool", []) for path in sorted(OUT.rglob("*.ogg")) if path not in known]
    else:
        groups = options.names or [*MUSIC, "chosen", *MADE]
        with ProcessPoolExecutor(4) as pool:
            done = [one for lot in pool.map(make, groups) for one in lot]
    for name, text, problems in done:
        print(f"{name:24s} {text}{'   WRONG: ' + ', '.join(problems) if problems else ''}")
    if any(problems for _, _, problems in done):
        sys.exit(1)


if __name__ == "__main__":
    main()
