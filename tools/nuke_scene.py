"""The sound of a nuclear flash and its wave, for tools/build_sounds.py (sections scene and front).

A track of real recordings goes along drawn curves, twelve bands each: a swirl and a bang at the flash, stopped ears, hearing that comes back, the cloud's
roar until it dies. The wave is one blow, with its body, the push of air and what falls after it, near, far, and as a dull roll from very far away.
Every sound is made for the two sides of the head: two files that never repeat each other.
"""
import numpy as np
from scipy.interpolate import PchipInterpolator
from scipy.ndimage import gaussian_filter1d, uniform_filter1d
from scipy.signal import butter, fftconvolve, sosfilt, sosfiltfilt

SR = 44100
EDGES = np.geomspace(24, 13500, 13)
FC = np.sqrt(EDGES[1:] * EDGES[:-1])
OCT = np.log2(FC)
WIDTH = np.log2(EDGES[1] / EDGES[0])


def db(x):
    return 10 ** (np.asarray(x) / 20)


def smooth(a, b, x):
    u = np.clip((x - a) / (b - a), 0, 1)
    return u * u * (3 - 2 * u)


def split(x):
    """Twelve bands that add up to the sound itself."""
    spec = np.fft.rfft(x)
    f = np.maximum(np.fft.rfftfreq(len(x), 1 / SR), 1)
    u = np.clip(np.log2(f / EDGES[0]) / WIDTH - 0.5, 0, 11)
    return [np.fft.irfft(spec * np.cos(np.pi / 2 * np.clip(np.abs(u - i), 0, 1)) ** 2, len(x)) for i in range(12)]


def even(x, seconds=0.8):
    """Its slow loudness evened out: the curves lead it."""
    return x / np.sqrt(uniform_filter1d(x * x, int(seconds * SR), mode="reflect") + 1e-12)


def life(n, amp, seed):
    """Slow uneven life, dB."""
    r = np.random.default_rng(seed)
    k = int(n / SR * 50) + 2
    q = gaussian_filter1d(r.standard_normal(k), 50 * 0.28)
    p = gaussian_filter1d(r.standard_normal(k), 50 * 1.1)
    return amp * np.interp(np.arange(n) / SR, np.arange(k) / 50, 0.7 * q / q.std() + 0.7 * p / p.std())


# ---------------------------------------------------------------- the track before the wave

# moment: (recording, from s, share, lowest Hz, highest Hz)
LAYERS = dict(
    swirl=[(486551, 27, 1.0), (524307, 10, 0.8)],
    bang=[(675764, 7, 1.0), (712918, 0, 1.0)],
    # its top is the bang's own: 579871 holds a steady 2400 Hz
    stopped=[(579871, 54.25, 1.0, 0, 900), (523541, 7, 0.7, 0, 1200), (421826, 197, 0.6, 0, 1200), (712918, 0, 1.0, 1200, 1e9)],
    back=[(155142, 22.27, 1.1, 0, 1700), (17785, 75.7, 1.0, 0, 900), (361487, 15, 0.5)],
    roar=[(712918, 0, 1.0), (361487, 15, 1.0)],
)

# seconds after the flash, and the level of each band, dBFS: drawn by ear and by measurement
BANG_AT = [0, .02, .05, .1, .15, .2, .25, .3, .35, .4, .5, .6, .7, .8, .9, 1, 1.1, 1.25, 1.5, 1.75, 2, 2.25, 2.5, 3]
BANG = """-52 -53 -51 -46 -41 -43 -46 -41 -42 -34 -31 -27 -18 -20 -25 -30 -21 -26 -24 -24 -23 -25 -26 -28
-55 -57 -53 -42 -37 -32 -29 -33 -31 -29 -17 -17 -18 -23 -19 -21 -22 -20 -21 -22 -23 -25 -25 -27
-55 -52 -49 -39 -34 -28 -31 -30 -30 -25 -19 -24 -24 -26 -23 -23 -26 -22 -24 -25 -27 -28 -27 -28
-54 -52 -52 -42 -32 -29 -26 -28 -33 -25 -25 -28 -26 -26 -29 -29 -31 -30 -31 -34 -34 -34 -34 -36
-47 -46 -50 -45 -34 -30 -27 -30 -34 -28 -30 -36 -34 -31 -32 -29 -36 -35 -37 -40 -41 -42 -42 -44
-46 -44 -47 -41 -34 -32 -28 -33 -37 -31 -37 -43 -40 -34 -35 -36 -41 -40 -40 -44 -46 -46 -48 -50
-44 -43 -47 -45 -38 -37 -31 -32 -36 -33 -39 -48 -42 -36 -34 -40 -45 -43 -40 -49 -50 -52 -52 -54
-45 -43 -48 -48 -41 -36 -35 -34 -38 -34 -41 -50 -42 -38 -39 -43 -47 -45 -43 -51 -53 -55 -56 -59
-46 -44 -49 -50 -39 -37 -38 -38 -42 -38 -42 -53 -45 -40 -41 -46 -48 -46 -45 -50 -52 -55 -57 -63
-51 -49 -54 -51 -40 -40 -40 -42 -45 -40 -43 -56 -47 -41 -42 -47 -48 -47 -46 -48 -51 -55 -60 -70
-58 -56 -60 -56 -44 -42 -42 -45 -46 -45 -49 -63 -53 -41 -43 -49 -49 -49 -45 -47 -50 -54 -61 -75
-65 -62 -64 -61 -52 -49 -49 -49 -50 -48 -55 -65 -58 -45 -49 -59 -59 -59 -54 -57 -61 -63 -67 -76"""
STOPPED = [-26.5, -26.7, -30.7, -43.1, -50.5, -53.5, -56.7, -63.3, -69.4, -74.4, -76.5, -75.8]
# seconds from the first of returning hearing: .9 s later it is half back, from the third second it is the roar
BACK_AT = [0, .3, .6, .9, 1.2, 1.5, 1.8, 2.1, 2.4, 2.8, 3.2, 3.6, 4.1, 4.6, 5.2, 5.8, 6.4, 7.4, 8.4, 9.4, 10.4, 11.4, 12.4, 13.4, 14.4, 15.4, 16.4, 17.4, 18.4, 19.4, 20.4, 21.4]
BACK = """-27 -29 -29 -32 -36 -36 -35 -33 -31 -32 -32 -29 -27 -28 -31 -32 -31 -30 -30 -31 -33 -34 -35 -35 -38 -41 -47 -50 -53 -58 -65 -68
-26 -26 -27 -30 -34 -34 -31 -28 -27 -25 -24 -23 -24 -24 -27 -28 -25 -26 -25 -26 -27 -28 -30 -31 -33 -37 -42 -44 -49 -55 -63 -66
-32 -32 -32 -32 -34 -34 -33 -31 -30 -28 -27 -26 -26 -27 -29 -30 -29 -28 -27 -28 -30 -32 -35 -35 -39 -40 -46 -49 -54 -61 -68 -70
-48 -46 -42 -39 -39 -38 -37 -35 -34 -32 -31 -30 -32 -32 -33 -34 -34 -31 -32 -31 -35 -36 -40 -42 -45 -46 -52 -55 -61 -66 -73 -78
-52 -46 -40 -36 -37 -37 -36 -35 -35 -34 -34 -33 -34 -35 -36 -35 -35 -35 -35 -35 -37 -38 -40 -42 -47 -49 -57 -59 -65 -70 -77 -81
-56 -51 -44 -40 -39 -38 -37 -36 -35 -34 -34 -34 -35 -35 -36 -36 -34 -34 -34 -35 -38 -39 -43 -46 -49 -51 -59 -61 -67 -72 -80 -83
-58 -52 -45 -41 -39 -37 -36 -35 -33 -33 -34 -34 -35 -35 -36 -37 -36 -36 -36 -36 -39 -40 -45 -46 -50 -51 -60 -62 -68 -74 -81 -84
-63 -56 -49 -45 -44 -42 -40 -38 -35 -34 -36 -36 -37 -37 -38 -38 -39 -40 -38 -38 -41 -43 -46 -48 -51 -53 -61 -65 -71 -77 -86 -89
-68 -62 -56 -52 -51 -48 -46 -43 -40 -39 -41 -42 -42 -42 -42 -43 -43 -42 -43 -42 -45 -46 -51 -53 -58 -60 -68 -71 -78 -84 -92 -96
-74 -70 -65 -63 -61 -57 -52 -48 -46 -46 -46 -45 -45 -45 -45 -45 -45 -44 -44 -43 -48 -51 -55 -56 -62 -66 -74 -76 -83 -89 -96 -99
-77 -75 -72 -70 -68 -64 -58 -54 -53 -52 -52 -51 -50 -50 -50 -48 -50 -49 -49 -48 -52 -55 -59 -62 -66 -69 -77 -80 -87 -94 -99 -99
-77 -77 -76 -74 -73 -71 -69 -67 -65 -65 -65 -64 -64 -64 -57 -53 -60 -60 -60 -60 -62 -66 -69 -74 -79 -82 -90 -94 -99 -99 -99 -99"""


def table(text):
    return [[float(v) for v in row.split()] for row in text.splitlines()]


def texture(src, layers, side, n):
    """The bands of recordings laid over each other, each band of loudness 1, `n` samples."""
    out, power = np.zeros((12, n)), np.zeros(12)
    for fid, at, share, *lim in layers:
        lo, hi = lim or (0, 1e9)
        x = src(fid, stereo=True)
        # a recording with one side gets its other from a later part of itself
        shift = 0 if np.abs(x[:, 0] - x[:, 1]).max() > 1e-3 or not side else int(3.1 * SR)
        a = max(0, min(int(at * SR) + shift, len(x) - int(min(14, len(x) / SR) * SR)))
        y = x[a:a + 14 * SR, side]
        k = int(min(0.8, len(y) / SR / 4) * SR)
        u = np.linspace(0, 1, k)
        y = np.r_[y[-k:] * np.sqrt(1 - u) + y[:k] * np.sqrt(u), y[k:-k]]
        y = np.tile(y, n // len(y) + 1)[:n]
        for i, band in enumerate(split(y)):
            w = share * (1 if lo <= FC[i] <= hi else (hi / FC[i] if FC[i] > hi else FC[i] / lo) ** 3)
            out[i] += w * even(band)
            power[i] += w * w
    return out / np.sqrt(power)[:, None]


def track(src):
    """The strike and the first of the stillness after it (4.8 s), the stopped ears (a loop) and what comes back (22 s), each for both sides."""
    strikes, ears, backs = [], [], []
    for side in (0, 1):
        n = int(4.8 * SR)
        t = np.arange(n) / SR
        a, b = texture(src, LAYERS["swirl"], side, n), texture(src, LAYERS["bang"], side, n)
        turn, end = smooth(0.34, 0.5, t), 1 - smooth(1.4, 2.4, t)
        x = sum((a[i] * np.sqrt(1 - turn) + b[i] * np.sqrt(turn)) * db(np.interp(t, BANG_AT, lv)) for i, lv in enumerate(table(BANG)))
        blow = x * np.sqrt(end)

        seconds = (13.0, 11.3)[side]
        n, k = int((seconds + 1.5) * SR), int(1.5 * SR)
        s = texture(src, LAYERS["stopped"], side, n)
        # heavy and restless below, as blood and pressure are
        x = sum(s[i] * db(lv + life(n, 1.6, 88 + side) * (1 - i / 11)) for i, lv in enumerate(STOPPED))
        x = without(x, STILL)
        first = x[:len(blow)] * np.sqrt(1 - end) * np.sqrt(1 - smooth(3.6, 4.6, t))
        strikes.append(blow + first)
        u = np.linspace(0, 1, k)
        ears.append(np.r_[x[-k:] * np.sqrt(1 - u) + x[:k] * np.sqrt(u), x[k:-k]])

        n = int(BACK_AT[-1] * SR)
        t = np.arange(n) / SR
        a, b = texture(src, LAYERS["back"], side, n), texture(src, LAYERS["roar"], side, n)
        turn = smooth(1.85, 2.75, t)
        x = sum((a[i] * np.sqrt(1 - turn) + b[i] * np.sqrt(turn)) * db(np.interp(t, BACK_AT, lv)) for i, lv in enumerate(table(BACK)))
        x = opening(without(x, STEADY, t, 2.65, 4.15), t)
        backs.append(x * np.sqrt(smooth(0, 0.9, t)) * np.clip((n / SR - t) / 0.5, 0, 1))
    return strikes, ears, backs


# faint steady notes of the recordings under returning hearing: between the ring and the roar they were remains of a melody
STEADY = (220, 293, 312, 586, 627, 659, 756, 917, 1170, 1394, 1512, 2282, 2349)
# and those under the stopped ears
STILL = (*STEADY, 401, 960, 999)


def without(x, notes, t=None, a=0.0, b=0.0):
    """Steady notes taken out; with `t` they come back from a to b s, under the roar."""
    y = x
    for f in notes:
        y = sosfiltfilt(butter(2, [f * .965, f * 1.035], "bandstop", fs=SR, output="sos"), y)
    return y if t is None else y + (x - y) * smooth(a, b, t)


def opening(x, t):
    """The roar grows out of the ring: at first low and dull, it opens from below while the ring melts."""
    out, rest = np.zeros_like(x), x
    for top, down, a, b in [(160, 6, .95, 4.65), (600, 12, 1.55, 5.45), (2200, 17, 2.15, 6.35), (None, 24, 2.95, 7.15)]:
        band = rest if top is None else sosfiltfilt(butter(2, top, fs=SR, output="sos"), rest)
        out += band * db(-down * (1 - smooth(a, b, t)))
        rest = rest - band
    return out


# thin voices that tear off the ring: pitch, Hz, and level, dBFS, by seconds after a flash whose hearing returns at 4.85 s; how much each scrapes; its side
RING = ([(2.4, 4752), (3.6, 4744), (4.4, 4770), (5.4, 4735), (6.6, 4668), (7.6, 4692), (9, 4722), (11, 4748), (14, 4755)],
        [(2.4, -80), (3.4, -43), (4.4, -40.5), (9, -41.5), (11, -46), (14, -80)], 0, 0.0)
TORN = [
    ([(5.0, 3585), (5.7, 3570), (6.3, 3530), (6.7, 3440), (6.95, 3330), (7.3, 3312), (9.2, 3290)], [(5, -80), (5.5, -54), (6.0, -42), (6.5, -40), (7.2, -42), (8, -48), (9.2, -80)], .5, -.45),
    ([(5.9, 3345), (6.6, 3330), (7.2, 3300), (9, 3284)], [(5.9, -80), (6.4, -52), (7.0, -43), (7.6, -46), (9, -80)], .6, .35),
    ([(6.6, 4085), (7.2, 4100), (7.6, 4030), (7.9, 3900), (8.3, 3860), (8.65, 3700), (9.6, 3680)], [(6.6, -80), (7.0, -48), (7.4, -41), (8, -44), (8.5, -45), (9, -52), (9.6, -80)], .55, .5),
    ([(6.2, 4420), (6.9, 4395), (7.3, 4310), (8.4, 4290)], [(6.2, -80), (6.8, -56), (7.2, -46), (7.6, -51), (8.4, -80)], .7, -.3),
    ([(6.8, 5990), (7.3, 5930), (7.7, 5960), (8.4, 5880)], [(6.8, -80), (7.1, -52), (7.4, -47.5), (7.8, -53), (8.4, -80)], 1., .15),
    ([(6.8, 2925), (7.6, 2895), (8.6, 2880)], [(6.8, -80), (7.3, -56), (7.9, -58), (8.6, -80)], .7, -.6),
    # whispers before it, one here, one there
    ([(4.6, 3680), (5.2, 3665)], [(4.6, -80), (4.8, -57), (5.0, -59), (5.2, -80)], .6, .6),
    ([(4.8, 4405), (5.4, 4412)], [(4.8, -80), (5, -60), (5.2, -62), (5.4, -80)], .6, -.6),
    ([(4.9, 5850), (5.6, 5800)], [(4.9, -80), (5.1, -59), (5.4, -62), (5.6, -80)], .8, -.2),
    ([(5.5, 5160), (6.3, 5130)], [(5.5, -80), (5.8, -61), (6, -62), (6.3, -80)], .8, .4),
]
MELT_FROM, MELT_TO = 4.5, 11.5  # the piece kept, s after that flash


def melt():
    """The ring melts, all synthesis: voices slide off it in steps, and a long echo keeps every pitch they have passed. The ring itself is not in it (the client
    leads the one loop of it, FlashLaw.ringLeft, ringBends), only its echo."""
    n = int(16 * SR)
    t = np.arange(n) / SR
    dry, all_ = np.zeros((n, 2)), np.zeros((n, 2))

    def slow(seed, s):
        r = np.random.default_rng(seed)
        k = int(n / SR * 100) + 4
        q = gaussian_filter1d(r.standard_normal(k), 100 * s)
        return np.interp(t, np.arange(k) / 100, q / q.std())

    for i, (pitch, level, scrape, pan) in enumerate([RING, *TORN]):
        q, v = zip(*pitch)
        f = PchipInterpolator(q, v)(np.clip(t, q[0], q[-1])) + (2 if i == 0 else 13 if scrape < .9 else 45) * slow(200 + i, .10 if scrape < .9 else .02)
        q, v = zip(*level)
        y = np.sin(2 * np.pi * np.cumsum(f) / SR + i) * db(np.interp(t, q, v)) * ((t > q[0]) & (t < q[-1]))
        if scrape:
            y *= 1 - scrape * .6 + scrape * .6 * np.clip(.6 + .7 * slow(300 + i, .03), 0, 2)
        y = y[:, None] * np.array([np.cos(np.pi / 4 * (1 + pan)), np.sin(np.pi / 4 * (1 + pan))])
        all_ += y
        if i:
            dry += y
    u = np.arange(int(4.5 * SR)) / SR
    echo = np.stack([fftconvolve(all_[:, c] + .5 * all_[:, 1 - c], np.random.default_rng(60 + c).standard_normal(len(u)) * 10 ** (-3 * u / 3.6) * np.clip(u / .05, 0, 1))[:n] for c in (0, 1)], 1)
    echo *= 1.05 * all_.std() / echo.std()
    x = (dry + echo) * (1 - smooth(9, 11.5, t))[:, None]
    x = x[int(MELT_FROM * SR):int(MELT_TO * SR)]
    return x * smooth(0, .4, np.arange(len(x)) / SR)[:, None]


# ---------------------------------------------------------------- the wave

# the blow: (recording, just before its blast, end, near dB, far dB, its level by time); then grit and falling pieces: (recording, from, to, near dB, far dB, delay)
BLOW = [
    (239135, 8.53, 10.4, 1, -1, [(0, -17), (.12, -19), (.4, -26), (.9, -60)]),
    (165808, 2.10, 10.2, 0, -3, [(0, -17), (.15, -20), (.5, -25), (1.5, -32), (3, -60)]),
    (568140, .36, 12.5, 3, 3, [(0, -19), (.4, -17), (2, -14), (6, -13), (11, -22), (12, -60)]),
    (417691, .44, 9, 3, 3, [(0, -19), (.5, -15), (2, -9), (8, -12), (8.5, -60)]),
]
GRIT = [(810962, 8, 20, -26, -35, .1), (127943, 3, 13, -30, -39, .6), (190505, 3, 14, -35, -45, .7)]
PUSH = (565140, 12, 39)
# the wave's level by half seconds from .5, 1, 1.5, 2 and 3 s, dB under its peak: heavy, and long in going
HOLD = [-5.2, -6.4, -8.4, -11, -13.6]
LEAN = dict(near=[4, 1, -4.5, -8.5, -14, -19], far=[3, 1, -2.5, -4, -6, -9])
# what the files keep over the wave as it is heard after a phase of PHASE_* s (client FrontLaw.hold takes it off again): room for the longer push of a greater burst
LIFT_DB, LIFT_FROM, LIFT_TO = 6.0, 0.6, 3.0


def torn(u, seed, deep):
    """Gusts: short tears, never in step with anything."""
    r = np.random.default_rng(seed)
    q, t = np.zeros(len(u)), 0.0
    while t < 12:
        w, h = r.uniform(.05, .22), r.uniform(.2, 1.0)
        q += h * np.exp(-np.maximum(u - t, 0) / w) * np.clip((u - t) / (.25 * w), 0, 1) * (u > t)
        t += r.exponential(.13) + .03
    q /= np.percentile(q[(u > 0) & (u < 4)], 90)
    return db(deep * (np.clip(q, 0, 1.3) - 1))


def by(t, points):
    a, v = zip(*points)
    return db(np.interp(t, a, v))


def wide(x, ms):
    """A recording with one side gets a second from a little later."""
    if np.abs(x[:, 0] - x[:, 1]).max() > 1e-3:
        return x
    return np.stack([x[:, 0], .5 * x[:, 0] + .8 * np.roll(x[:, 0], int(ms * SR / 1000))], 1)


def press(x, most):
    """The tip of the blow pressed softly, as air and a microphone do; below .55 nothing is touched."""
    k = .55
    return np.where(np.abs(x) > k, np.sign(x) * (k + (most - k) * np.tanh((np.abs(x) - k) / (most - k))), x)


def wave(src, near, seconds, hot):
    """One front, two sides, from its first sample: all bands at once, a body that holds, a torn push of air, pieces landing, the rumble left over."""
    rng = np.random.default_rng(77)
    n = int(seconds * SR)
    u = np.arange(n) / SR
    out = np.zeros((n, 2))

    def add(x, at, gain):
        a = int(at * SR)
        m = min(len(x), n - a)
        out[a:a + m] += x[:m] * gain[:m, None]

    # the synthesised body: every band starts in the same instant, the higher the sooner it is over
    hit = np.clip(u / .0015, 0, 1)
    z = [split(rng.standard_normal(n)) for _ in (0, 1)]
    lev = np.interp(OCT, np.log2([30, 55, 110, 250, 700, 2000, 5000, 12000]), [-19, -14, -13.5, -18, -24.5, -30, -37, -48] if near else [-17, -13, -13.5, -19.5, -27, -34, -43, -57]) + 1.5
    t60 = np.interp(OCT, np.log2([30, 110, 300, 1000, 4000, 12000]), [1.9, 1.5, .95, .5, .24, .12]) * (1 if near else 1.45) * 1.9
    for i in range(12):
        e = hit * (.3 * db(-60 * u / (1.9 * t60[i])) + db(-60 * u / (.55 * t60[i])))
        out[:, 0] += z[0][i] / z[0][i].std() * e * db(lev[i])
        both = .8 * z[1][i] + .6 * z[0][i]
        out[:, 1] += both / both.std() * e * db(lev[i])
    # the pressure itself: up in a millisecond, down below, back
    td = .055 if near else .085
    p = (1 - u / td) * np.exp(-1.1 * u / td) * np.clip(u / .001, 0, 1)
    out += (sosfilt(butter(2, 22, "hp", fs=SR, output="sos"), p) * db(-6.5))[:, None]
    for k, (fid, a, b, gn, gf, level) in enumerate(BLOW):
        x = src(fid, stereo=True)[int(a * SR):int(b * SR)]
        m = np.abs(x).max(1)
        x = x[max(0, int(np.argmax(m > .25 * m[:int(.3 * SR)].max())) - int(.0008 * SR)):]
        x = wide(x, 11 + 6 * k)
        x = sosfilt(butter(1, 3600 if near else 1900, fs=SR, output="sos"), x / np.sqrt((x[:int(.35 * SR)] ** 2).mean()), axis=0)
        add(x, 0, by(np.arange(len(x)) / SR, level) * db(gn if near else gf))
    # the push of air, and the weaker pull back
    x = src(PUSH[0], stereo=True)[PUSH[1] * SR:PUSH[2] * SR]
    x = np.pad(x, ((0, max(0, n - len(x))), (0, 0)))[:n]
    pl = np.interp(OCT, np.log2([30, 60, 150, 400, 1200, 3500, 9000]), [-27, -24, -24.5, -26.5, -30.5, -37, -47] if near else [-28, -25, -26, -29, -35.5, -44, -58]) - 1
    for c in (0, 1):
        there, back = .6 * torn(u, 900 + c, 9) + .4 * torn(u, 899, 9), torn(u - 5.2, 950 + c, 10)
        for i, y in enumerate(split(x[:, c])):
            hi = i / 11
            push = smooth(.02, .30, u) * by(u / 2, [(0, 0), (.45, 0), (1.1, -3 - 2 * hi), (2, -9 - 6 * hi), (3.2, -20 - 11 * hi), (5, -60)])
            pull = smooth(4.4, 7.2, u) * by(u, [(0, -11 - 12 * hi), (4.5, -11 - 12 * hi), (7, -17 - 14 * hi), (11, -30 - 20 * hi), (14, -70)])
            out[:, c] += even(y, .6) * db(pl[i]) * (push * there + pull * back)
    for fid, a, b, gn, gf, at in GRIT:
        x = wide(src(fid, stereo=True)[int(a * SR):int(b * SR)], 23)
        x = sosfilt(butter(2, 300, "hp", fs=SR, output="sos"), x, axis=0)
        x = sosfilt(butter(1, 5000 if near else 2500, fs=SR, output="sos"), x, axis=0)
        s = len(x) / SR
        add(x / x.std(), at, by(np.arange(len(x)) / SR, [(0, -30), (.3, 0), (min(2, .4 * s), -2), (s - .6, -13), (s, -50)]) * db(gn if near else gf))
    # it comes back from the ground around: a low uneven thunder
    q = np.stack([sum(y * db(g) for y, g in zip(z[c][:5], [-3, 0, -2, -7, -14])) for c in (0, 1)], 1)
    out += q / q.std() * (smooth(.6, 2.4, u) * (1 - smooth(4, 9.5, u)) * db(life(n, 3.2, 777) - 25))[:, None]
    head = np.abs(out).max(1)[:int(.6 * SR)]
    out *= min(1, hot / np.percentile(head, 99.97))
    # the cloud's rumble is there when the push lets go
    low = smooth(.4, 2.6, u) * db(np.interp(u, [0, 3, 9, 16], [4, 1.5, -.5, -2] if near else [5, 3, 0, -2]))
    for c in (0, 1):
        for i, y in enumerate(texture(src, LAYERS["roar"], c, n)):
            lv = np.interp(OCT[i], np.log2([30, 80, 200, 500, 1200, 4000]), [-39, -38, -42, -50, -62, -84]) + life(n, 1.26, 300 + i) + life(n, 1, 20) + (1 if near else -5)
            out[:, c] += y * db(lv) * low
    # behind the edge the bass leads
    k = smooth(.03, .25, u)
    lean = np.interp(OCT, np.log2([60, 130, 400, 1000, 3000, 9000]), LEAN["near" if near else "far"])
    out = np.stack([sum(y * db(k * g) for y, g in zip(split(out[:, c]), lean)) for c in (0, 1)], 1)
    if near:
        # under the push the ears close: the client's filter reaches only the top, so the middle goes here
        shut = smooth(1.35, 3.2, u)
        away = np.interp(OCT, np.log2([90, 200, 500, 1500, 5000]), [0, -2, -8, -10, -4])
        out = np.stack([sum(y * db(shut * g) for y, g in zip(split(out[:, c]), away)) for c in (0, 1)], 1)
    # one event, one curve: the sum of the layers is led along it, slowly, so that its own tears stay
    gain, g = np.ones(n), np.zeros(5)
    for _ in range(5):
        m = press(out * gain[:, None], .93).mean(1)
        e = np.sqrt(np.convolve(m * m, np.ones(4410) / 4410, "same"))
        peak = 20 * np.log10(e[:SR // 2].max())
        now = [10 * np.log10((m[int(t * SR):int((t + .5) * SR)] ** 2).mean()) - peak for t in (.5, 1, 1.5, 2, 3)]
        g += .8 * (np.array(HOLD) - now)
        gain = db(PchipInterpolator([0, .3, .75, 1.25, 1.75, 2.25, 3.25, 7, 60], [0, 0, *g, 0, 0])(u))
    return out * gain[:, None]


def finish(x, most=.93, lift=True):
    """The file of one wave: its tip pressed, its tail lifted by what the client takes off again, its end let go."""
    u = np.arange(len(x)) / SR
    x = press(x, most)
    if lift:
        x = x * db(LIFT_DB * smooth(LIFT_FROM, LIFT_TO, u))[:, None]
    return x * smooth(0, 5, len(x) / SR - u)[:, None]


def fronts(src):
    """Near, far and from very far: the last without an edge, a dull push that rolls away."""
    near, far = wave(src, True, 19, 1.8), wave(src, False, 15, 1.75)
    u = np.arange(len(far)) / SR
    soft = [3, 1, -4, -10, -18, -28]
    dull = np.stack([sum(y * db(g) for y, g in zip(split(far[:, c]), np.interp(OCT, np.log2([60, 130, 400, 1000, 3000, 9000]), soft))) for c in (0, 1)], 1)
    dull *= (smooth(-.02, .16, u) * (1 - .35 * (1 - smooth(.2, 1.2, u))))[:, None]
    return finish(near), finish(far), finish(dull * .8 / np.abs(dull).max())


def shudder(rng):
    """The ground, a second before the air: the shock runs faster through it."""
    n = int(1.6 * SR)
    t = np.arange(n) / SR
    x = sosfiltfilt(butter(4, [20, 44], "bp", fs=SR, output="sos"), rng.standard_normal(n))
    return x / x.std() * smooth(0, .3, t) * (1 - smooth(1.2, 1.55, t)) * db(life(n, 2.2, 501))
