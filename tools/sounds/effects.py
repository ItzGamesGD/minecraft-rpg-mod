"""The sounds of fights, quests and windows. What each is for stands in assets/rpgmod/sounds.json."""
import numpy as np
from scipy import signal

from synth import R, add, band, crush, decay, drop, highpass, lowpass, noise, norm, rng, room, sweep, t, tone


# ---- those the owner has listened to and chosen (decision 0083): made one after the other from one seed, so nothing
# may be put in between, or all that follow change

def swing(length=0.26, freqs=(500, 1900, 2600, 900), body=0.35):
    a = np.linspace(0, 1, int(length * R))
    shape = np.sin(np.pi * a ** 0.7) ** 2.2
    air = norm(sweep(noise(length), freqs)) * shape
    low = norm(sweep(noise(length), [f * 0.35 for f in freqs])) * shape
    return norm(add((0, air, 1), (0, low, body)), 0.8)


def hit(high=190, low=62, slap=(700, 3800), sharp=0.3):
    thump = drop(high, low, 0.02, 0.2, 0.05)
    skin = decay(band(noise(0.09), *slap), 0.016)
    cut = decay(highpass(noise(0.12), 4500), 0.03) * 0.5
    return norm(crush(add((0, thump, 1), (0, norm(skin), 0.8), (0.004, norm(cut), sharp)), 1.6), 0.9)


def heavy_hit(low=42, steel=(1730, 2960, 4410)):
    thump = drop(4 * low + 2, low, 0.035, 0.5, 0.14)
    crack = decay(band(noise(0.16), 400, 5200), 0.028)
    second = decay(band(noise(0.2), 180, 900), 0.07)
    ring = sum(tone(f, 0.4, d) * g for f, d, g in zip(steel, (0.06, 0.04, 0.03), (0.5, 0.4, 0.3)))
    return norm(crush(room(add((0, thump, 1.2), (0, norm(crack), 1), (0.018, norm(second), 0.7), (0, ring, 0.18)), 0.35, 0.25), 2.2), 0.95)


BLADE = [(1318, 0.42, 0.7), (2093, 0.36, 1), (2794, 0.3, 0.8), (3520, 0.22, 0.75), (4699, 0.16, 0.6), (6272, 0.1, 0.5), (8372, 0.06, 0.35)]


def ringing(parts, seconds=1.1):
    return sum(g * (tone(f * (1 + 0.0015 * k), seconds, d) + tone(f * 1.006, seconds, d * 0.8)) for k, (f, d, g) in enumerate(parts))


def parry():
    ring = ringing(BLADE)
    tick = decay(highpass(noise(0.05), 2500), 0.006)
    thud = drop(240, 90, 0.015, 0.15, 0.04)
    return norm(room(add((0, norm(ring), 0.9), (0, norm(tick), 0.8), (0, thud, 0.55)), 0.7, 0.35, 9000), 0.9)


def dodge():
    a = swing(0.3, (300, 900, 1500, 500), 0.8)
    cloth = decay(band(noise(0.2), 900, 2600), 0.05, 0.03)
    return norm(add((0, a, 0.8), (0.05, norm(cloth), 0.25)), 0.6)


def smash():
    boom = drop(120, 30, 0.07, 1.4, 0.4)
    crack = decay(band(noise(0.3), 150, 2400), 0.06)
    rubble = np.zeros(int(1.3 * R))
    for _ in range(46):
        at = rng.exponential(0.25)
        if at > 1.1:
            continue
        one = decay(band(noise(0.08), rng.uniform(300, 900), rng.uniform(1400, 3800)), rng.uniform(0.008, 0.03)) * rng.uniform(0.1, 0.5) * np.exp(-at / 0.5)
        i = int(at * R)
        rubble[i:i + len(one)] += one[: len(rubble) - i]
    return norm(crush(room(add((0, boom, 1.4), (0, norm(crack), 1), (0.04, norm(rubble), 0.5)), 0.9, 0.35, 2600), 1.8), 0.98)


def warn_yellow():
    ring = add(*[(at, tone(f, 0.5, 0.13) + 0.4 * tone(f * 2.76, 0.5, 0.06) + 0.2 * tone(f * 5.4, 0.5, 0.03), 0.6) for f, at in ((1568, 0), (2349, 0.05))])
    air = swing(0.22, (1500, 4000, 6000), 0)
    return norm(room(add((0, ring, 1), (0, air, 0.25)), 0.4, 0.25, 9000), 0.7)


def warn_red():
    a = t(0.75)
    f = 82 * (1 + 0.12 * a / 0.75)
    growl = signal.sawtooth(2 * np.pi * np.cumsum(f) / R) + signal.sawtooth(2 * np.pi * np.cumsum(f * 1.498) / R) * 0.6 + signal.sawtooth(2 * np.pi * np.cumsum(f * 1.007) / R)
    growl *= 1 + 0.4 * np.sin(2 * np.pi * 27 * a)
    shape = np.minimum(1, a / 0.12) * np.exp(-np.maximum(0, a - 0.35) / 0.12)
    x = lowpass(growl * shape, 900, 3)
    return norm(room(crush(add((0, norm(x), 1), (0, drop(95, 45, 0.2, 0.7, 0.3), 0.6)), 1.8), 0.6, 0.3, 2500), 0.85)


def stones():
    out = []
    for _ in range(34):
        at = abs(rng.normal(0.05, 0.12))
        f = rng.choice([1174, 1396, 1760, 2093, 2637, 3135, 3951]) * rng.uniform(0.99, 1.01)
        d = rng.uniform(0.05, 0.28)
        out.append((at, tone(f, 0.9, d) + 0.5 * tone(f * 2.32, 0.9, d * 0.5) + 0.25 * tone(f * 4.25, 0.9, d * 0.3), rng.uniform(0.08, 0.35)))
    out.append((0, decay(band(noise(0.35), 300, 5200), 0.05), 0.5))
    out.append((0, drop(150, 55, 0.04, 0.5, 0.12), 0.8))
    return norm(room(add(*out), 0.8, 0.4, 9000), 0.9)


def click():
    return norm(add((0, decay(band(noise(0.04), 900, 4200), 0.005), 1), (0, tone(1400, 0.05, 0.008), 0.35)), 0.5)


# ---- the rest of a fight, each from a seed of its own

def guard():
    """A blade is raised: steel along leather, and a short ring."""
    scrape = norm(sweep(noise(0.2), (1800, 3600, 5200), 2.2)) * np.sin(np.pi * np.linspace(0, 1, int(0.2 * R)) ** 1.6) ** 1.5
    ring = sum(tone(f, 0.45, d) * g for f, d, g in ((2230, 0.12, 0.5), (3470, 0.09, 0.4), (5210, 0.06, 0.25)))
    ring *= np.minimum(1, t(0.45) / 0.03)
    return norm(room(add((0, scrape, 0.5), (0.09, norm(ring), 0.5), (0.0, drop(260, 160, 0.02, 0.1, 0.03), 0.25)), 0.3, 0.2, 8000), 0.6)


def blocked():
    """Steel on something it does not get through: short and dull, nothing rings on."""
    clank = sum(tone(f, 0.3, d) * g for f, d, g in ((587, 0.05, 1), (1093, 0.035, 0.8), (1811, 0.028, 0.6), (2690, 0.018, 0.4), (4020, 0.01, 0.3)))
    tick = decay(band(noise(0.05), 1500, 6500), 0.007)
    return norm(crush(room(add((0, norm(clank), 0.8), (0, norm(tick), 0.6), (0, drop(210, 95, 0.012, 0.18, 0.045), 0.8)), 0.3, 0.18, 3500), 1.5), 0.8)


def dodged():
    """A blow has gone past: for a moment everything stands still."""
    bells = add(*[(0.045 * i, tone(f, 0.9, 0.24) + 0.35 * tone(f * 2.76, 0.9, 0.08), 0.5) for i, f in enumerate((1318.5, 1975.5, 2637))])
    air = norm(sweep(noise(0.32), (900, 2600, 6800), 1.6)) * np.linspace(0, 1, int(0.32 * R)) ** 2
    return norm(room(add((0, air, 0.3), (0.1, norm(bells), 0.8)), 0.6, 0.4, 9000), 0.7)


def broken():
    """Its balance is gone: a crack, splinters, and something heavy goes down."""
    parts = [(0, norm(decay(band(noise(0.25), 500, 6500), 0.035)), 1), (0, drop(230, 48, 0.05, 0.7, 0.2), 1.1), (0.3, drop(95, 38, 0.05, 0.7, 0.18), 0.9),
             (0.3, norm(decay(band(noise(0.2), 120, 900), 0.05)), 0.45)]
    for _ in range(22):
        f, d = rng.uniform(1900, 6400), rng.uniform(0.02, 0.09)
        parts.append((rng.exponential(0.07), tone(f, 0.4, d) + 0.5 * tone(f * 1.51, 0.4, d * 0.6), rng.uniform(0.06, 0.2)))
    return norm(crush(room(add(*parts), 0.6, 0.3, 6000), 1.7), 0.95)


def finisher():
    """The last blow: the air is cut, a moment of nothing, then all of it at once and the steel sings on."""
    ring = ringing([(f * 0.75, d * 1.5, g) for f, d, g in BLADE], 1.5)
    return norm(crush(room(add((0, swing(0.2, (400, 1800, 4200), 0.6), 0.55), (0.1, heavy_hit(36), 1.2), (0.1, norm(ring), 0.42), (0.1, drop(105, 30, 0.09, 1.1, 0.32), 0.9)), 0.8, 0.3, 8000), 1.6), 0.97)


def struck_drum(low, seconds=1.2, fall=0.35, slap=0.4):
    skin = drop(2.3 * low, low, 0.035, seconds, fall) + 0.35 * drop(3.6 * low, 1.59 * low, 0.03, seconds, fall * 0.5)
    return crush(add((0, skin, 1), (0, norm(decay(band(noise(0.15), 160, 2600), 0.022)), slap)), 1.5)


def rise():
    """A boss stands up to fight, or changes: two great drums and horns that swell from below."""
    a = t(1.5)
    horns = sum(signal.sawtooth(2 * np.pi * f * d * a + p) for f in (73.4, 110, 146.8) for d, p in ((1, 0), (1.006, 1.3), (0.995, 2.9)))
    soft, hard = lowpass(horns, 320), lowpass(horns, 1700)
    up = np.clip(a / 0.5, 0, 1) ** 2
    shape = np.minimum(1, a / 0.05) * np.exp(-np.maximum(0, a - 0.75) / 0.22)
    swell = ((1 - up) * soft + up * hard) * shape * (0.45 + 0.55 * up)
    air = highpass(noise(0.75), 3500) * np.linspace(0, 1, int(0.75 * R)) ** 3
    return norm(crush(room(add((0, struck_drum(52), 1), (0.17, struck_drum(46), 1.1), (0.05, norm(swell), 0.85), (0, norm(air), 0.12)), 0.9, 0.3, 4000), 1.5), 0.95)


def heavy_step():
    """Something heavy runs."""
    return norm(add((0, drop(105, 42, 0.03, 0.3, 0.09), 1), (0, norm(decay(band(noise(0.12), 200, 1500), 0.02)), 0.5), (0.03, norm(decay(band(noise(0.15), 900, 3200), 0.03)), 0.12)), 0.8)


def vanish():
    """Air rushes in where somebody was."""
    n = int(0.24 * R)
    inward = norm(sweep(noise(0.24), (350, 900, 3000), 1.5)) * np.linspace(0, 1, n) ** 2.5
    glass = add(*[(0.2 + 0.03 * i, tone(f, 0.6, 0.14) + 0.4 * tone(f * 2.32, 0.6, 0.06), 0.3) for i, f in enumerate((2093, 1568, 1174.7))])
    return norm(room(add((0, inward, 0.9), (0.235, drop(210, 58, 0.04, 0.4, 0.1), 1), (0.235, norm(decay(band(noise(0.1), 300, 2200), 0.02)), 0.4), (0, glass, 0.5)), 0.6, 0.35, 7000), 0.85)


def whirling(seconds=0.95, turns=9.0):
    """An axe that turns over and over in the air."""
    a = t(seconds)
    beat = np.maximum(0, np.sin(2 * np.pi * turns * a - 0.6)) ** 2.2
    air = norm(sweep(noise(seconds), (650, 850, 600), 1.2)) * beat + 0.6 * norm(sweep(noise(seconds), (260, 330, 240), 1.6)) * beat
    return norm(air * np.minimum(1, a / 0.03) * np.minimum(1, (seconds - a) / 0.2), 0.75)


def caught():
    """Wood smacks into a palm, and the blade hums once."""
    return norm(add((0, norm(decay(band(noise(0.1), 350, 2600), 0.012)), 1), (0, drop(300, 130, 0.015, 0.16, 0.035), 0.8), (0.004, tone(930, 0.35, 0.06) + 0.6 * tone(1710, 0.35, 0.04), 0.22)), 0.8)


def dash():
    """Somebody throws themselves forward."""
    a = np.linspace(0, 1, int(0.42 * R))
    air = norm(sweep(noise(0.42), (280, 1300, 700, 320), 1.1)) * np.sin(np.pi * a ** 0.45) ** 1.6
    cloth = band(noise(0.42), 700, 2400) * (0.5 + 0.5 * np.sin(2 * np.pi * 21 * t(0.42)[: len(a)])) * np.sin(np.pi * a ** 0.6) ** 2
    return norm(add((0, air, 1), (0, norm(cloth), 0.3), (0, drop(150, 60, 0.03, 0.2, 0.05), 0.7)), 0.8)


def wave():
    """What a blade throws off flies away singing."""
    a = t(0.6)
    air = norm(sweep(noise(0.6), (800, 2900, 1900, 1200), 2)) * np.minimum(1, a / 0.04) * np.exp(-a / 0.2)
    glide = np.cumsum(620 + 380 * (1 - np.exp(-a / 0.12))) / R
    song = (np.sin(2 * np.pi * glide) + 0.6 * np.sin(2 * np.pi * glide * 1.5 + 1) + 0.3 * np.sin(2 * np.pi * glide * 2.51)) * np.minimum(1, a / 0.03) * np.exp(-a / 0.16)
    return norm(room(add((0, air, 1), (0, norm(song), 0.4)), 0.5, 0.35, 8000), 0.8)


def gather():
    """Strength is drawn together before a great blow."""
    a = t(0.5)
    hum = sum(np.sin(2 * np.pi * np.cumsum(f * (1 + 0.5 * (a / 0.5) ** 2)) / R) * g for f, g in ((196, 1), (294, 0.7), (392, 0.5), (589, 0.3)))
    air = norm(sweep(noise(0.5), (500, 1500, 4500), 1.6))
    up = (a / 0.5) ** 1.6 * np.minimum(1, (0.5 - a) / 0.03)
    return norm(room(add((0, norm(hum) * up, 0.8), (0, air * up, 0.45)), 0.3, 0.25, 7000), 0.6)


def crackle(seconds, many, late, low=900, high=5200):
    """Single small cracks, the most of them early on."""
    out = np.zeros(int(seconds * R))
    for _ in range(many):
        i = int(rng.exponential(late) * R)
        one = decay(band(noise(0.03), rng.uniform(low, 2 * low), rng.uniform(high / 2, high)), rng.uniform(0.001, 0.005), 0.0004) * rng.uniform(0.2, 1) ** 2
        if i + len(one) < len(out):
            out[i:i + len(one)] += norm(one, rng.uniform(0.2, 1))
    return out


def flames():
    """A blade that burns goes through the air."""
    a = t(0.85)
    roar = norm(sweep(noise(0.85), (240, 950, 520, 260), 0.9)) * np.minimum(1, a / 0.05) * np.exp(-a / 0.24)
    lick = 1 + 0.5 * norm(lowpass(noise(0.85), 24))
    return norm(room(add((0, roar * lick, 1), (0, crackle(0.8, 60, 0.18), 0.35), (0, drop(130, 55, 0.05, 0.4, 0.12), 0.4)), 0.4, 0.2, 4500), 0.85)


def kindle():
    """Something catches fire with a deep breath, and goes on glowing."""
    a = t(1.0)
    breath = norm(sweep(noise(1.0), (180, 700, 1500, 420), 0.9)) * np.minimum(1, a / 0.16) ** 1.5 * np.exp(-np.maximum(0, a - 0.16) / 0.22)
    glow = sum(np.sin(2 * np.pi * np.cumsum(f * (1 + 0.25 * np.minimum(1, a / 0.2))) / R) * g for f, g in ((147, 1), (220, 0.6), (441, 0.25))) * np.minimum(1, a / 0.15) * np.exp(-a / 0.3)
    return norm(room(add((0, breath, 1), (0, norm(glow), 0.45), (0.1, crackle(0.8, 45, 0.2), 0.35), (0.12, drop(170, 70, 0.05, 0.4, 0.1), 0.5)), 0.4, 0.22, 5500), 0.85)


def blast():
    """Fire goes off all at once."""
    a = t(1.3)
    body = noise(1.3)
    burst = norm(lowpass(body, 3200) * np.exp(-a / 0.05) + 1.6 * lowpass(body, 900) * np.exp(-a / 0.16) + 2.6 * lowpass(body, 260) * np.exp(-a / 0.4))
    return norm(crush(room(add((0, burst, 1), (0, drop(125, 32, 0.06, 1.0, 0.3), 1.2), (0.05, crackle(1.1, 70, 0.25), 0.3)), 0.8, 0.3, 3000), 1.9), 0.95)


def spark(seconds=0.42, many=46):
    """Lightning runs along a blade."""
    out = np.zeros(int((seconds + 0.05) * R))
    at = 0.0
    for _ in range(many):
        at += rng.uniform(0.002, 0.016)
        if at > seconds:
            break
        one = decay(highpass(noise(0.02), rng.uniform(1200, 3800)), rng.uniform(0.0008, 0.004), 0.0002)
        i = int(at * R)
        out[i:i + len(one)] += norm(one, rng.uniform(0.25, 1)) * np.exp(-at / (0.5 * seconds))
    a = t(seconds)
    buzz = signal.square(2 * np.pi * 118 * a, 0.2) * (0.5 + 0.5 * signal.square(2 * np.pi * 31 * a + 1)) * np.exp(-a / (0.4 * seconds))
    return norm(room(add((0, out, 1), (0, band(buzz, 400, 5000), 0.35), (0, drop(900, 200, 0.02, 0.1, 0.02), 0.4)), 0.3, 0.2, 9000), 0.8)


def thunder():
    """It strikes right here, and rolls away."""
    a = t(1.7)
    crack = norm(highpass(noise(0.3), 1800) * np.exp(-t(0.3) / 0.012) + 0.8 * band(noise(0.3), 300, 3500) * np.exp(-t(0.3) / 0.045))
    lumps = 0.35 + np.maximum(0, norm(lowpass(noise(1.7), 9)))
    roll = norm(lowpass(noise(1.7), 190, 3) * lumps * np.exp(-a / 0.55))
    return norm(crush(room(add((0, crack, 1.1), (0.012, spark(0.2, 24), 0.35), (0.02, roll, 0.8), (0, drop(140, 38, 0.05, 0.9, 0.25), 0.9)), 0.9, 0.3, 3500), 1.8), 0.95)


def gust():
    """A gust that is thrown, thin and clear, with nothing behind it."""
    a = t(0.55)
    air = norm(sweep(noise(0.55), (700, 2600, 3900, 1500, 700), 1.7)) * np.minimum(1, a / 0.025) * np.exp(-a / 0.13)
    under = norm(sweep(noise(0.55), (260, 720, 420), 1.3)) * np.minimum(1, a / 0.04) * np.exp(-a / 0.16)
    # It whistles past an edge.
    glide = np.cumsum(1150 + 900 * np.exp(-((a - 0.07) / 0.09) ** 2)) / R
    whistle = np.sin(2 * np.pi * glide + 0.5 * lowpass(noise(0.55), 30) * 40) * np.minimum(1, a / 0.04) * np.exp(-a / 0.12)
    return norm(room(add((0, air, 1), (0, under, 0.55), (0, whistle, 0.12)), 0.4, 0.25, 8000), 0.8)


def whirlwind(seconds=1.4):
    """Air that goes round and round, and comes up out of the ground with it."""
    a = t(seconds)
    turn = 0.6 + 0.4 * np.sin(2 * np.pi * np.cumsum(4.5 + 3 * np.minimum(1, a / 0.5)) / R)
    howl = norm(sweep(noise(seconds), (300, 640, 900, 700, 420), 1.9))
    high = norm(sweep(noise(seconds), (900, 2100, 2700, 1500), 2.2))
    shape = np.minimum(1, a / 0.12) ** 1.3 * np.exp(-np.maximum(0, a - 0.35) / 0.35) * np.minimum(1, (seconds - a) / 0.15)
    return norm(room(add((0, howl * shape * turn, 1), (0, high * shape * np.roll(turn, int(0.05 * R)), 0.4), (0, drop(95, 48, 0.1, 0.7, 0.2), 0.4)), 0.6, 0.3, 6000), 0.85)


def freeze():
    """Water that turns to ice within a moment: it creaks, and small crystals ring as they shoot up."""
    a = t(0.9)
    rime = norm(sweep(noise(0.9), (2400, 5200, 8200), 1.6)) * np.minimum(1, a / 0.01) * np.exp(-a / 0.11)
    parts = [(0, rime, 0.55), (0, norm(decay(band(noise(0.12), 900, 5200), 0.014)), 0.7), (0, drop(240, 90, 0.03, 0.3, 0.07), 0.55)]
    for i in range(26):
        # Each higher than those before it.
        at = rng.uniform(0, 0.34)
        f = 1500 * 2 ** (1.7 * at / 0.34 + rng.uniform(-0.25, 0.25))
        d = rng.uniform(0.03, 0.14)
        parts.append((at, tone(f, 0.7, d) + 0.45 * tone(f * 2.76, 0.7, d * 0.5), rng.uniform(0.05, 0.17)))
    for _ in range(14):
        parts.append((rng.uniform(0.01, 0.4), norm(decay(highpass(noise(0.03), 2600), rng.uniform(0.001, 0.004), 0.0003)), rng.uniform(0.1, 0.4)))
    return norm(room(add(*parts), 0.6, 0.32, 10000), 0.85)


def shatter():
    """A block of ice bursts, and its pieces rain down."""
    crack = norm(highpass(noise(0.3), 1500) * np.exp(-t(0.3) / 0.01) + 0.8 * band(noise(0.3), 500, 4200) * np.exp(-t(0.3) / 0.035))
    parts = [(0, crack, 1), (0, drop(210, 70, 0.03, 0.3, 0.07), 0.7)]
    for _ in range(46):
        at = rng.exponential(0.13)
        if at > 0.8:
            continue
        f, d = rng.uniform(2100, 7200), rng.uniform(0.015, 0.09)
        parts.append((at, tone(f, 0.5, d) + 0.5 * tone(f * 1.63, 0.5, d * 0.6), rng.uniform(0.05, 0.22) * np.exp(-at / 0.5)))
    return norm(room(add(*parts), 0.6, 0.3, 10000), 0.9)
