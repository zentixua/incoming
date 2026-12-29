"""The sound of the ground before a nuclear wave, for tools/build_sounds.py (section ground).

Heard is not the swing itself (1-4 Hz) but the rumble it carries: the lows of an earthquake and of far thunder, their own events evened out, so that the client
leads them by the law of the ground's speed (client/nuclear/TremorSounds). The lowest part and the body are apart: before a wave the body holds its breath, the lowest is
still felt. A slow deep flutter is kept out (it reads as a heartbeat), and so is any steady note.
"""
import numpy as np
from scipy.ndimage import uniform_filter1d
from scipy.signal import butter, fftconvolve, sosfiltfilt

SR = 44100
# recording, from and to s, dB
RUMBLE = [(222521, 1.5, 9.5, 0), (203281, 1, 29, -3), (717845, 3, 58, -1), (855092, 5, 115, -6)]
# a muffled far burst; what comes from overhead in a mine has a second one over it
PUSH, OVER = (149966, 0, 4), (320788, 42, 47)
# a shelf of cups, dishes, panes in the wind: what is loose in the houses round
RATTLE = [[(232244, 3, 10.5, 0, 3800), (616614, 17, 29, -4, 2500)], [(329555, 13, 21, 0, 3000), (616614, 17, 29, -4, 2500)]]
CRUMBS = [(521956, 0, .45), (521956, .55, 1.6), (391919, .3, 1.2), (391919, 1.2, 2.25), (426174, 2.9, 3.8), (426174, 6, 6.9)]
PEBBLES, HOPS = (575449, 20.5, 60), 4


def db(x):
    return 10 ** (np.asarray(x) / 20)


def band(x, lo=None, hi=None, order=3):
    if lo:
        x = sosfiltfilt(butter(order, lo, "hp", fs=SR, output="sos"), x, axis=0)
    if hi:
        x = sosfiltfilt(butter(order, hi, "lp", fs=SR, output="sos"), x, axis=0)
    return x


def rms(x):
    return np.sqrt(np.mean(x ** 2) + 1e-15)


def life(n, lo, hi, amp, rng):
    """Uneven strength, dB, between two rates; it closes on itself, for a loop."""
    f = np.fft.rfftfreq(n, 1 / SR)
    k = (f > lo) & (f < hi)
    spec = np.zeros(len(f), complex)
    spec[k] = rng.standard_normal(k.sum()) + 1j * rng.standard_normal(k.sum())
    x = np.fft.irfft(spec, n)
    return np.clip(x / x.std() * amp, -2.2 * amp, 1.6 * amp)


def rumble(src, seconds, lo, hi, side, rng):
    """A loop of pieces laid over each other round the ring."""
    n = int(seconds * SR)
    out = np.zeros(n)
    for fid, a, b, gain in RUMBLE:
        x = band(src(fid, stereo=True)[int(a * SR):int(b * SR), side], lo, hi)
        x = x / np.maximum(np.sqrt(uniform_filter1d(x * x, int(.8 * SR), mode="reflect")), .2 * rms(x))
        pieces = int(np.ceil(seconds / 4.2))
        step, over = n // pieces, int(.8 * SR)
        size = min(len(x), step + over)
        for i in range(pieces):
            q = int(rng.uniform(0, len(x) - size + 1))
            w = x[q:q + size].copy()
            up = np.sin(np.linspace(0, np.pi / 2, over))
            w[:over] *= up
            w[-over:] *= up[::-1]
            out[(np.arange(size) + i * step) % n] += w * db(gain)
    return out / rms(out) * db(life(n, .2, 1.1, 2.0, rng) + life(n, 3, 14, 1.5, rng))


def tremble(src, rng):
    """The lowest, from everywhere, and the body for the two sides; at one scale: 0 dB is the whole bed's strength."""
    low = rumble(src, 16, 18, 52, 0, rng)
    return low, [rumble(src, 14 + 1.6 * s, 52, 190, s, rng) for s in (0, 1)]


def push(src, over):
    """One dull push, its edge taken off; `over`: the heavier one, that comes down through the rock."""
    def take(fid, a, b, hi, soft):
        x = band(src(fid)[int(a * SR):int(b * SR)], 17, hi)
        x = x[max(0, int(np.argmax(np.abs(x) > .05 * np.abs(x).max())) - int(.02 * SR)):]
        t = np.arange(len(x)) / SR
        x = x * (1 - np.exp(-(t / soft) ** 1.5)) * np.clip((t[-1] - t) / .6, 0, 1)
        return x / rms(x[:SR])
    x = take(*PUSH, 180 if over else 140, .03 if over else .07)
    if over:
        y = take(*OVER, 200, .03) * db(-5)
        n = max(len(x), len(y))
        x = np.pad(x, (0, n - len(x))) + np.pad(y, (0, n - len(y)))
    return x


def rattle(src, rng):
    out = []
    for side, layers in enumerate(RATTLE):
        n = int((7 + .9 * side) * SR)
        x = np.zeros(n)
        for fid, a, b, gain, hi in layers:
            y = band(src(fid)[int(a * SR):int(b * SR)], 350, hi, 2)
            y = np.resize(y, n + SR // 2)
            w = np.linspace(0, np.pi / 2, SR // 2)
            y[:SR // 2] = y[:SR // 2] * np.sin(w) + y[n:] * np.cos(w)
            x += y[:n] / rms(y[:n]) * db(gain)
        out.append(x / rms(x) * db(life(n, .8, 4, 3, rng)))
    return out


def drift(x, rng):
    """Close walls of a drift, short and dull; the noise it is made of levelled, or its own peaks would ring in every crumb."""
    n = int(.35 * SR)
    t = np.arange(n) / SR
    spec = np.fft.rfft(rng.standard_normal(n) * np.exp(-t / .07), 2 * n)
    h = np.fft.irfft(spec / np.abs(spec) ** .85, 2 * n)[:n] * np.minimum(1, (n - np.arange(n)) / (.1 * n))
    h = band(h, 200, 3500, 1)
    h /= np.sqrt((h ** 2).sum())
    return np.pad(x, (0, n)) + np.pad(fftconvolve(x, h * db(-11)), (0, 1))


def crumbs(src, rng):
    """Trickles of grit, and grains that hop: each hop shorter and weaker."""
    out = []
    for fid, a, b in CRUMBS:
        x = band(src(fid)[int(a * SR):int(b * SR)], 700, 9000, 2)
        t = np.arange(len(x)) / SR
        out.append(x * np.clip(t / .03, 0, 1) * np.clip((t[-1] - t) / .35, 0, 1))
    x = band(src(PEBBLES[0])[int(PEBBLES[1] * SR):int(PEBBLES[2] * SR)], 900, 8000, 2)
    e, w = np.abs(x), int(.08 * SR)
    at = [i for i in range(w, len(x) - w, w // 2) if e[i:i + w // 2].max() == e[i - w:i + w].max() > .12 * e.max()]
    for _ in range(HOPS):
        y, t, gap, gain = np.zeros(int(1.3 * SR)), .01, .13, 0.
        for hop in range(9):
            i = at[rng.integers(len(at))]
            i += int(np.argmax(e[i:i + w // 2]))
            z = x[i - int(.004 * SR):i + int(.06 * SR)]
            z = z / np.abs(z).max() * np.clip(np.arange(len(z))[::-1] / (.04 * SR), 0, 1)
            k = int(t * SR)
            y[k:k + len(z)] += z * db(gain - rng.uniform(0, 5))
            t += gap * rng.uniform(.7, 1.3)
            gap, gain = gap * .85, gain - 1.5
        out.append(y)
    return [drift(y, rng) for y in out]
