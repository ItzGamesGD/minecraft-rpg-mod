"""What every sound is made of: noise, sines, filters and strings. Nothing is recorded or taken from anywhere."""
import zlib

import numpy as np
from scipy import signal

R = 44100


class Dice:
    """Where the chance comes from. One seed for each sound, so that a new one never changes another."""

    def __init__(self):
        self.rng = np.random.default_rng(82)

    def seed(self, name):
        self.rng = np.random.default_rng(zlib.crc32(name.encode()))

    def __getattr__(self, name):
        return getattr(self.rng, name)


rng = Dice()


def t(seconds):
    return np.arange(int(seconds * R)) / R


def noise(seconds):
    return rng.standard_normal(int(seconds * R))


def band(x, low, high, order=2):
    return signal.sosfilt(signal.butter(order, [low, min(high, R * 0.45)], "band", fs=R, output="sos"), x)


def lowpass(x, f, order=2):
    return signal.sosfilt(signal.butter(order, f, "low", fs=R, output="sos"), x)


def highpass(x, f, order=2):
    return signal.sosfilt(signal.butter(order, f, "high", fs=R, output="sos"), x)


def decay(x, seconds, attack=0.002):
    a = t(len(x) / R)[: len(x)]
    return x * np.minimum(1, a / attack) * np.exp(-a / seconds)


def sweep(x, freqs, q=1.4):
    """A band that moves over the noise, piece by piece."""
    size, hop = 1024, 256
    out = np.zeros(len(x) + size)
    window = np.hanning(size)
    for start in range(0, len(x) - size, hop):
        f = np.interp(start / len(x), np.linspace(0, 1, len(freqs)), freqs)
        spectrum = np.fft.rfft(x[start:start + size] * window)
        bins = np.fft.rfftfreq(size, 1 / R)
        gain = np.exp(-0.5 * (np.log2(np.maximum(bins, 1) / f) * q) ** 2)
        out[start:start + size] += np.fft.irfft(spectrum * gain) * window
    return out[: len(x)]


def add(*parts):
    """Parts as (start in seconds, sound, gain)."""
    out = np.zeros(max(int(at * R) + len(x) for at, x, _ in parts))
    for at, x, gain in parts:
        out[int(at * R):int(at * R) + len(x)] += gain * x
    return out


def norm(x, peak=1.0):
    return x / (np.max(np.abs(x)) + 1e-9) * peak


def room(x, seconds, wet, dark=5000, stereo=False):
    """The walls around it; in stereo each ear hears other ones."""
    def one():
        tail = lowpass(noise(seconds * 2), dark) * np.exp(-t(seconds * 2) / (seconds / 3))
        tail[: int(0.012 * R)] = 0
        return tail / np.sqrt(np.sum(tail ** 2))
    if stereo:
        x = x if x.ndim == 2 else np.stack([x, x], 1)
        return np.stack([np.concatenate([x[:, c], np.zeros(int(seconds * 2 * R) - 1)]) + wet * signal.fftconvolve(x.mean(1), one()) for c in (0, 1)], 1)
    return np.concatenate([x, np.zeros(int(seconds * 2 * R) - 1)]) + wet * signal.fftconvolve(x, one())


def crush(x, drive):
    return np.tanh(x * drive) / np.tanh(drive)


def tone(f, seconds, fall, vib=0):
    a = t(seconds)
    return np.sin(2 * np.pi * f * a + vib * np.sin(2 * np.pi * 5.2 * a)) * np.exp(-a / fall)


def drop(high, low, speed, seconds, fall):
    """A tone that falls from one pitch to another, like a skin that was struck."""
    a = t(seconds)
    f = low + (high - low) * np.exp(-a / speed)
    return np.sin(2 * np.pi * np.cumsum(f) / R) * np.exp(-a / fall)
