"""The instruments, the pieces of music, and the two short tunes. Notes are written down here, nothing is recorded."""
import numpy as np
from scipy import signal

from synth import R, add, band, crush, decay, drop, lowpass, noise, norm, rng, room, t, tone


def pluck(f, seconds, bright=0.5, fall=0.996):
    n = max(2, int(round(R / f - 0.5)))
    size = int(seconds * R)
    burst = lowpass(rng.uniform(-1, 1, n), 1500 + 9000 * bright, 1)
    burst -= burst.mean()
    x = np.zeros(size)
    x[:n] = burst
    # y[i] = x[i] + fall * (y[i-n] + y[i-n-1]) / 2
    a = np.zeros(n + 2)
    a[0], a[n], a[n + 1] = 1, -fall / 2, -fall / 2
    y = signal.lfilter([1], a, x)
    end = int(0.05 * R)
    y[-end:] *= np.linspace(1, 0, end)
    return y * 0.9


def flute(f, seconds):
    a = t(seconds)
    vib = 0.012 * np.clip((a - 0.25) * 3, 0, 1) * np.sin(2 * np.pi * 5 * a)
    phase = 2 * np.pi * f * (a + np.cumsum(vib) / R)
    x = np.sin(phase) + 0.32 * np.sin(2 * phase + 0.4) + 0.12 * np.sin(3 * phase) + 0.05 * np.sin(4 * phase)
    breath = band(noise(seconds), f * 1.5, min(f * 5, 9000)) * 0.045
    shape = np.minimum(1, a / 0.07) * np.minimum(1, np.maximum(0, (seconds - a) / 0.12))
    return (x + breath) * shape * 0.35


def strings(f, seconds, attack=0.35, bright=1500):
    a = t(seconds)
    x = sum(signal.sawtooth(2 * np.pi * f * d * a + p) for d, p in ((1, 0), (1.004, 1.1), (0.996, 2.3), (1.0015, 4)))
    shape = np.minimum(1, a / attack) * np.minimum(1, np.maximum(0, (seconds - a) / min(0.4, seconds / 3)))
    return lowpass(x, bright, 2) * shape * 0.11


def drum(f=70, seconds=0.9, hard=1.0):
    skin = drop(f * 2.4, f, 0.03, seconds, 0.22)
    slap = decay(band(noise(0.12), 180, 2200), 0.02) * hard
    return crush(add((0, skin, 1), (0, norm(slap), 0.35 * hard)), 1.4)


def kettle(f, seconds=1.6, hard=1.0):
    """A kettledrum: a drum that has a pitch."""
    a = t(seconds)
    skin = sum(np.sin(2 * np.pi * f * m * a) * g * np.exp(-a / d) for m, g, d in ((1, 1, 0.5), (1.504, 0.55, 0.3), (1.99, 0.35, 0.2), (2.44, 0.2, 0.12)))
    return add((0, skin * np.minimum(1, a / 0.002), 1), (0, norm(decay(band(noise(0.1), 120, 1200), 0.015)), 0.3 * hard))


NAMES = {"C": 0, "C#": 1, "D": 2, "Eb": 3, "E": 4, "F": 5, "F#": 6, "G": 7, "G#": 8, "A": 9, "Bb": 10, "B": 11}


def step(name):
    return NAMES[name[:-1]] + 12 * (int(name[-1]) + 1)


def pitch(number):
    return 440 * 2 ** ((number - 69) / 12)


def hz(name):
    return pitch(step(name))


def under(name, chord):
    """The note of the chord that goes along below this one: at least a third away, at most an octave."""
    classes = {step(n) % 12 for n in chord}
    return next((step(name) - k for k in range(3, 13) if (step(name) - k) % 12 in classes), step(name) - 12)


class Score:
    """Two channels into which notes are put; what rings beyond the end comes back at the beginning, so that it loops."""

    def __init__(self, seconds):
        self.length = int(seconds * R)
        self.x = np.zeros((self.length, 2))

    def put(self, at, sound, gain, pan=0.0):
        i = int(at * R)
        for c, g in enumerate((np.cos((pan + 1) * np.pi / 4), np.sin((pan + 1) * np.pi / 4))):
            np.add.at(self.x[:, c], (i + np.arange(len(sound))) % self.length, sound * gain * g)

    def done(self, seconds, wet, dark=6000):
        wide = room(self.x, seconds, wet, dark, stereo=True)
        out = np.zeros_like(self.x)
        for start in range(0, len(wide), self.length):
            part = wide[start:start + self.length]
            out[: len(part)] += part
        return out


def in_time(tune):
    """A tune as (when, note, how long), all in beats, from notes that follow each other."""
    at = 0
    for name, beats in tune:
        if name:
            yield at, name, beats
        at += beats


# ---- the two short tunes the owner has listened to, from the same seed as the effects before them

def quest_done():
    out = Score(2.6)
    for i, n in enumerate(["D4", "F#4", "A4", "D5"]):
        out.put(0.1 * i, pluck(hz(n), 1.8, 0.7), 0.5, -0.3 + 0.2 * i)
    for n in ("D4", "A4", "F#5", "A5"):
        out.put(0.46, pluck(hz(n), 2.0, 0.6), 0.42, 0)
    out.put(0.46, flute(hz("D5"), 1.0), 0.3, 0)
    return norm(out.done(0.9, 0.35), 0.85)


def level_up():
    out = Score(2.8)
    for i, n in enumerate(["G4", "B4", "D5", "G5", "B5", "D6"]):
        f = hz(n)
        out.put(0.07 * i, tone(f, 1.4, 0.4) + 0.35 * tone(f * 2.76, 1.4, 0.15), 0.3, -0.4 + 0.16 * i)
    for n in ("G3", "D4", "B4"):
        out.put(0.42, strings(hz(n), 1.5, 0.08, 2400), 0.7, 0)
    return norm(out.done(1.0, 0.4, 9000), 0.85)


# ---- the village: a slow waltz in D, plucked strings with a flute above them and soft ones below

VILLAGE_CHORDS = {"D": ["D3", "A3", "D4", "F#4"], "A": ["A2", "E3", "C#4", "E4"], "Bm": ["B2", "F#3", "B3", "D4"], "G": ["G2", "D3", "B3", "D4"],
                  "Em": ["E3", "B3", "E4", "G4"], "F#m": ["F#2", "C#3", "A3", "C#4"]}
VILLAGE = (["D", "A", "Bm", "G", "D", "G", "Em", "A", "D", "A", "Bm", "G", "Em", "A", "D", "D"],
           [("F#5", 2), ("A5", 1), ("E5", 2), ("C#5", 1), ("D5", 1.5), ("E5", 0.5), ("F#5", 1), ("D5", 2), ("B4", 1),
            ("A4", 1), ("D5", 1), ("F#5", 1), ("G5", 1.5), ("F#5", 0.5), ("E5", 1), ("E5", 1.5), ("F#5", 0.5), ("G5", 1), ("E5", 3),
            ("F#5", 2), ("A5", 1), ("A5", 1), ("G5", 1), ("E5", 1), ("F#5", 1.5), ("E5", 0.5), ("D5", 1), ("B4", 2), ("D5", 1),
            ("E5", 1), ("G5", 1), ("B5", 1), ("A5", 1.5), ("G5", 0.5), ("E5", 1), ("D5", 3), (None, 3)])
VILLAGE_MIDDLE = (["G", "A", "F#m", "Bm", "G", "A", "D", "D", "G", "A", "F#m", "Bm", "Em", "G", "A", "A"],
                  [("B5", 2), ("A5", 1), ("C#6", 1.5), ("B5", 0.5), ("A5", 1), ("A5", 2), ("F#5", 1), ("F#5", 1), ("E5", 1), ("D5", 1),
                   ("B4", 1), ("D5", 1), ("G5", 1), ("E5", 2), ("G5", 1), ("F#5", 3), (None, 1), ("A5", 1), ("B5", 1),
                   ("D6", 2), ("B5", 1), ("C#6", 1), ("A5", 1), ("E5", 1), ("A5", 1.5), ("B5", 0.5), ("C#6", 1), ("B5", 2), ("F#5", 1),
                   ("G5", 1), ("E5", 1), ("G5", 1), ("B5", 1.5), ("A5", 0.5), ("G5", 1), ("F#5", 1), ("E5", 1), ("C#5", 1), ("E5", 3)])
VILLAGE_END = (["Em", "A", "D", "D"], [("G5", 1), ("F#5", 1), ("E5", 1), ("C#5", 1.5), ("D5", 0.5), ("E5", 1), ("D5", 5), (None, 1)])


def village():
    """What the owner has listened to, then a middle part, then the first one again with a second voice, and an end."""
    beat = 60 / 104
    parts = [VILLAGE, VILLAGE_MIDDLE, VILLAGE, VILLAGE_END]
    out = Score(sum(len(chords) for chords, _ in parts) * 3 * beat + 3)
    first = 0
    for number, (bars, tune) in enumerate(parts):
        last = number == len(parts) - 1
        for i, name in enumerate(bars):
            low, *high = [hz(n) for n in VILLAGE_CHORDS[name]]
            start = (first + i * 3) * beat
            if last and i == len(bars) - 1:
                for k, f in enumerate([low, *high, 2 * high[0], 2 * high[1]]):
                    out.put(start + 0.07 * k, pluck(f, 3.6, 0.4), 0.45, -0.3 + 0.12 * k)
                continue
            out.put(start, pluck(low, 3.2, 0.25), 0.55, -0.15)
            for k, note in enumerate([0, 1, 2, 1, 0] if number != 1 else [0, 1, 2, 2, 1]):
                out.put(start + (0.5 + 0.5 * k) * beat + rng.uniform(0, 0.012), pluck(high[note], 2.4, 0.55), 0.3 + 0.05 * (k % 2), 0.35 - 0.15 * k)
            for n in VILLAGE_CHORDS[name][1:]:
                out.put(start, strings(hz(n), 3 * beat + 0.35, 0.5, 1100), 0.2 if number != 1 else 0.26, 0.0)
        for at, name, beats in in_time(tune):
            when = (first + at) * beat
            chord = VILLAGE_CHORDS[bars[int(at // 3)]]
            out.put(when, flute(hz(name), beats * beat * 0.97), 0.42 if number != 1 else 0.36, 0.1)
            if number == 1:
                out.put(when + 0.01, pluck(hz(name), 1.8, 0.7), 0.16, -0.35)
            if number == 2:
                out.put(when, flute(pitch(under(name, chord)), beats * beat * 0.97), 0.2, -0.3)
        first += len(bars) * 3
    return norm(out.done(1.6, 0.35), 0.85)


# ---- the kingdom: the same instruments with horns and kettledrums, at a walking pace in G

KINGDOM_CHORDS = {"G": ["G2", "D3", "G3", "B3"], "D": ["D2", "A2", "F#3", "A3"], "Em": ["E2", "B2", "G3", "B3"], "C": ["C2", "G2", "E3", "G3"],
                  "G/B": ["B2", "G2", "D3", "G3"], "Am": ["A2", "E3", "A3", "C4"]}
KINGDOM_OPEN = (["G", "D", "Em", "C", "G/B", "C", "D", "D"],
                [("G4", 1.5), ("A4", 0.5), ("B4", 1), ("D5", 1), ("A4", 3), ("F#4", 1), ("G4", 1.5), ("A4", 0.5), ("B4", 1), ("G4", 1), ("E4", 3), ("D4", 1),
                 ("D4", 1), ("G4", 1), ("B4", 1), ("D5", 1), ("E5", 2), ("D5", 1), ("C5", 1), ("A4", 2), ("B4", 1), ("C5", 1), ("A4", 4)])
KINGDOM_CLOSE = (["G", "D", "Em", "C", "Am", "D", "G", "G"],
                 [("G4", 1.5), ("A4", 0.5), ("B4", 1), ("D5", 1), ("A4", 3), ("F#4", 1), ("G4", 1.5), ("A4", 0.5), ("B4", 1), ("G4", 1), ("C5", 2), ("B4", 1), ("A4", 1),
                  ("C5", 1.5), ("B4", 0.5), ("A4", 1), ("E4", 1), ("F#4", 2), ("A4", 1), ("C5", 1), ("B4", 1), ("A4", 1), ("G4", 4), (None, 2)])
KINGDOM_MIDDLE = (["Em", "C", "G", "D", "Em", "C", "Am", "D"],
                  [("B5", 2), ("G5", 1), ("E5", 1), ("G5", 1.5), ("F#5", 0.5), ("E5", 2), ("D5", 1), ("G5", 1), ("B5", 1), ("D6", 1), ("A5", 3), ("F#5", 1),
                   ("G5", 1.5), ("A5", 0.5), ("B5", 1), ("G5", 1), ("C6", 2), ("B5", 1), ("A5", 1), ("A5", 1), ("C6", 1), ("B5", 1), ("A5", 1), ("F#5", 2), ("A5", 2)])


def horn(f, seconds, bright=1500):
    return strings(f, seconds, 0.06, bright)


def kingdom():
    beat = 60 / 92
    parts = [KINGDOM_OPEN, KINGDOM_CLOSE, KINGDOM_MIDDLE, KINGDOM_CLOSE]
    out = Score(sum(len(chords) for chords, _ in parts) * 4 * beat + 2)
    first = 0
    for number, (bars, tune) in enumerate(parts):
        light, full = number == 2, number == 3
        for i, name in enumerate(bars):
            chord = KINGDOM_CHORDS[name]
            start = (first + i * 4) * beat
            for n in chord[1:]:
                out.put(start, strings(hz(n), 4 * beat + 0.3, 0.4, 1000 if light else 1250), 0.3 if light else 0.36, 0.0)
            out.put(start, strings(hz(chord[0]), 4 * beat, 0.2, 700), 0.4, -0.1)
            # A harp that walks up and down through the chord.
            notes = [step(n) for n in chord[1:]] + [step(chord[1]) + 12, step(chord[2]) + 12]
            for k, note in enumerate((0, 1, 2, 3, 4, 3, 2, 1)):
                out.put(start + 0.5 * k * beat + rng.uniform(0, 0.012), pluck(pitch(notes[note] + (12 if light else 0)), 2.2, 0.5), 0.24 if light else 0.2, 0.4 - 0.1 * k)
            if not light:
                for at, how in ((0, 1), (2, 0.6)) if not full else ((0, 1), (1.5, 0.45), (2, 0.7), (3.5, 0.4)):
                    out.put(start + at * beat, kettle(hz(chord[0]) * (1 if hz(chord[0]) > 70 else 2), 1.5, how), 0.3 * how, -0.25)
        for at, name, beats in in_time(tune):
            when, long = (first + at) * beat, beats * beat
            if light:
                out.put(when, flute(hz(name), long * 0.97), 0.42, 0.15)
                continue
            for f, g in ((hz(name), 0.62), (hz(name) / 2, 0.4)):
                out.put(when, horn(f, long * 0.98), g, -0.2)
            if full:
                out.put(when, flute(2 * hz(name), long * 0.97), 0.2, 0.3)
                out.put(when, strings(pitch(under(name, KINGDOM_CHORDS[bars[int(at // 4)]])), long, 0.1, 1800), 0.3, 0.25)
        first += len(bars) * 4
    return norm(out.done(1.8, 0.35, 5000), 0.85)


# ---- a boss: drums, low strings that keep going, and horns on top, in D minor

BATTLE_HORN = [(8, "A3", 1.5), (9.5, "D4", 0.5), (10, "F4", 2), (12, "E4", 1), (13, "D4", 1), (14, "C4", 2), (16, "D4", 3), (19, "E4", 1), (20, "F4", 2), (22, "D4", 2),
               (24, "Bb3", 2), (26, "D4", 1), (27, "F4", 1), (28, "E4", 2), (30, "G4", 2),
               (40, "A4", 1.5), (41.5, "G4", 0.5), (42, "F4", 2), (44, "D4", 1), (45, "F4", 1), (46, "E4", 2), (48, "D4", 3), (51, "A3", 1), (52, "D4", 2), (54, "F4", 2),
               (56, "Bb4", 2), (58, "A4", 1), (59, "F4", 1), (60, "G4", 2), (62, "E4", 2)]
BATTLE_CHORDS = {"Dm": ("D2", ["D3", "F3", "A3"]), "Bb": ("Bb1", ["D3", "F3", "Bb3"]), "C": ("C2", ["E3", "G3", "C4"]), "Gm": ("G1", ["D3", "G3", "Bb3"]),
                 "F": ("F2", ["C3", "F3", "A3"]), "A": ("A1", ["C#3", "E3", "A3"])}
BATTLE = ["Dm", "Dm", "Bb", "C"] * 4
BATTLE_MIDDLE = ["Gm", "Gm", "Dm", "Dm", "Bb", "C", "A", "A", "Gm", "Gm", "F", "C", "Bb", "Gm", "A", "A"]
BATTLE_MIDDLE_HORN = [("G4", 3), ("A4", 1), ("Bb4", 2), ("A4", 1), ("G4", 1), ("F4", 3), ("E4", 1), ("D4", 4), ("D4", 1), ("F4", 1), ("Bb4", 2), ("G4", 2), ("E4", 1), ("G4", 1),
                      ("A4", 3), ("G4", 1), ("E4", 2), ("C#4", 2), ("G4", 2), ("Bb4", 2), ("D5", 3), ("C5", 1), ("C5", 2), ("A4", 2), ("G4", 2), ("E4", 1), ("C4", 1),
                      ("D4", 1), ("F4", 1), ("Bb4", 1), ("D5", 1), ("Bb4", 2), ("G4", 2), ("A4", 2), ("E4", 1), ("G4", 1), ("C#5", 2), ("E5", 2)]


def battle():
    """What the owner has listened to, then a middle part in which the drums hold back, then the first one with more of everything."""
    beat = 60 / 138
    bars = 16
    parts = [(BATTLE, BATTLE_HORN), (BATTLE_MIDDLE, list(in_time(BATTLE_MIDDLE_HORN))), (BATTLE, BATTLE_HORN)]
    parts[1] = (BATTLE_MIDDLE, [(at, name, long) for at, name, long in parts[1][1]])
    out = Score(len(parts) * bars * 4 * beat)
    for number, (chords, tune) in enumerate(parts):
        held, full = number == 1, number == 2
        first = number * bars * 4
        for i in range(bars):
            start = (first + i * 4) * beat
            root, chord = BATTLE_CHORDS[chords[i]]
            calm = held and i < 8
            hits = [(0, 1), (2.5, 0.7), (3.5, 0.5)] if calm else [(0, 1), (0.75, 0.55), (1.5, 0.8), (2, 0.5), (2.5, 0.9), (3.25, 0.55), (3.5, 0.6)]
            for at, how in hits:
                out.put(start + at * beat, drum(62, 0.9, how), 0.6 * how, -0.1)
            for k in range(8):
                if k % 2 and not calm:
                    out.put(start + k * beat / 2, drum(150, 0.25, 0.8), 0.16, 0.45)
            if i % 4 == 3:
                for k in range(8):
                    out.put(start + (2 + k / 4) * beat, drum(105 + 6 * k, 0.4, 0.8), 0.2 + 0.03 * k, 0.4 - 0.1 * k)
            low = hz(root)
            for k in range(16):
                if calm and k % 2:
                    continue
                f = low * (2 if k % 4 else 1) * (1.5 if k % 8 == 6 else 1)
                out.put(start + k * beat / 4, strings(f, beat / 4 * (1.9 if calm else 0.95), 0.008, 1900), 0.62 if k % 4 == 0 else 0.42, 0.25 * (-1) ** k)
            for n in chord:
                out.put(start, strings(hz(n), 4 * beat, 0.25, 900 if not held else 1300), 0.4 if not held else 0.5, 0)
            if full:
                # High strings that tremble on the chord.
                for k in range(16):
                    out.put(start + k * beat / 4, strings(2 * hz(chord[k % 2 + 1]), beat / 4 * 0.9, 0.01, 2600), 0.13, 0.5)
        for at, name, beats in tune:
            for f, g in ((hz(name), 0.6), (hz(name) / 2, 0.45), *(((2 * hz(name), 0.16),) if full else ())):
                out.put((first + at) * beat, strings(f, beats * beat, 0.05, 1500 if not full else 2100), g, -0.25)
    return norm(crush(norm(out.done(1.1, 0.22, 4500)), 1.3), 0.9)


# ---- the hunting ground: a hand drum and low plucked strings at a hunter's pace in A minor, a pipe that calls and is answered

HUNT_CHORDS = {"Am": ["A2", "E3", "A3", "C4"], "G": ["G2", "D3", "G3", "B3"], "F": ["F2", "C3", "F3", "A3"], "Em": ["E2", "B2", "E3", "G3"],
               "Dm": ["D2", "A2", "F3", "A3"], "C": ["C2", "G2", "E3", "G3"]}
HUNT = (["Am", "Am", "G", "Am", "F", "G", "Am", "Am"],
        [("A4", 1.5), ("C5", 0.5), ("E5", 2), (None, 1), ("D5", 1), ("C5", 1), ("A4", 1), ("B4", 1.5), ("G4", 0.5), ("D5", 2), ("C5", 1), ("B4", 0.5), ("C5", 0.5), ("A4", 2),
         ("F5", 1.5), ("E5", 0.5), ("C5", 2), ("D5", 1), ("E5", 1), ("B4", 2), ("A4", 3), (None, 5)])
HUNT_ON = (["Dm", "Am", "F", "C", "Dm", "F", "Em", "Em"],
           [("D5", 1), ("F5", 1), ("A5", 2), ("G5", 0.5), ("E5", 0.5), ("C5", 1), ("E5", 2), ("F5", 1), ("A5", 1), ("G5", 1), ("F5", 1), ("E5", 3), (None, 1),
            ("D5", 1), ("E5", 1), ("F5", 1), ("A5", 1), ("C6", 1.5), ("A5", 0.5), ("F5", 2), ("G5", 1), ("E5", 1), ("B4", 2), ("E5", 2), (None, 2)])


def hunt():
    """Quiet enough to hear what rustles: the drum alone at first, and the pipe never twice without a breath between."""
    beat = 60 / 100
    opening = (["Am", "Am"], [(None, 8)])
    parts = [opening, HUNT, HUNT_ON, HUNT, opening]
    out = Score(sum(len(chords) for chords, _ in parts) * 4 * beat + 2)
    first = 0
    for number, (bars, tune) in enumerate(parts):
        bare, full = number in (0, 4), number == 3
        for i, name in enumerate(bars):
            chord = HUNT_CHORDS[name]
            start = (first + i * 4) * beat
            for at, f, how in ((0, 74, 1), (1.5, 110, 0.45), (2, 74, 0.6), (3, 110, 0.5), (3.5, 110, 0.35)):
                out.put(start + at * beat + rng.uniform(0, 0.01), drum(f, 0.6, 0.6 * how), 0.34 * how, -0.15 if f < 100 else 0.25)
            for k, note in enumerate((0, 2, 1, 2, 0, 3, 1, 2)):
                out.put(start + 0.5 * k * beat + rng.uniform(0, 0.012), pluck(hz(chord[note]), 1.7, 0.35), (0.4 if k % 4 == 0 else 0.24) * (0.8 if bare else 1), -0.35 + 0.1 * k)
            if not bare:
                for n in chord[1:]:
                    out.put(start, strings(hz(n), 4 * beat + 0.3, 0.7, 800 if not full else 1100), 0.22 if not full else 0.28, 0.0)
        for at, name, beats in in_time(tune):
            when, long = (first + at) * beat, beats * beat
            out.put(when, flute(hz(name), long * 0.96), 0.36, 0.12)
            # From the other side of the wood.
            if beats >= 2:
                out.put(when + 1.5 * beat, flute(hz(name), 0.5 * beat), 0.1, -0.7)
            if full:
                out.put(when, pluck(hz(name), 1.5, 0.6), 0.16, 0.4)
        first += len(bars) * 4
    return norm(out.done(2.2, 0.4, 4200), 0.85)
