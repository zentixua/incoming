#!/usr/bin/env python3
"""Synthesis for Incoming mod sounds (numpy, fixed seed for reproducible output): library for
tools/build_sounds.py, which mixes these layers with real recordings and writes the files.

Synthesis supplies what recordings lack or cut off: infrabass explosion "chest hit", nuclear front impact and clang,
concrete drilling grind, tinnitus, target-lock signal; the rest is mixed into recordings.
"""
import numpy as np
from scipy.signal import lfilter

SR = 32000
rng = np.random.default_rng(42)


# ---------------------------------------------------------------- utilities

def F(x, lo=None, hi=None, bells=()):
    """Frequency-domain filter: low/high cuts and bells (frequency, dB, width in octaves)."""
    X = np.fft.rfft(x)
    f = np.fft.rfftfreq(len(x), 1 / SR)
    H = np.ones_like(f)
    if lo:
        H *= 1 / np.sqrt(1 + (lo / np.maximum(f, 1e-3)) ** 4)
    if hi:
        H *= 1 / np.sqrt(1 + (f / hi) ** 4)
    for fc, db, q in bells:
        H *= 1 + (10 ** (db / 20) - 1) * np.exp(-0.5 * ((np.log2(np.maximum(f, 1) / fc)) / q) ** 2)
    return np.fft.irfft(X * H, len(x))


def conv(x, h):
    n = len(x) + len(h) - 1
    N = 1 << (n - 1).bit_length()
    return np.fft.irfft(np.fft.rfft(x, N) * np.fft.rfft(h, N), N)[:len(x)]


def reverb(x, t60=1.2, mix=0.3, pre=0.02, hi=3000):
    n = int(SR * t60 * 1.3)
    t = np.arange(n) / SR
    ir = F(rng.standard_normal(n) * np.exp(-6.9 * t / t60), hi=hi)
    ir[:int(pre * SR)] = 0
    ir /= np.sqrt((ir ** 2).sum())
    y = conv(x, ir)
    return (1 - mix) * x + mix * y * np.std(x) / max(np.std(y), 1e-9)


def norm(x, rms_db=-12, peak=0.9):
    x = x - np.mean(x)
    x = x * (10 ** (rms_db / 20) / max(np.sqrt(np.mean(x ** 2)), 1e-9))
    x = np.tanh(x * 1.2) / np.tanh(1.2)  # soft limiter
    return x * min(1.0, peak / np.max(np.abs(x)))


def env_noise(n, rate, depth):
    """Slow "turbulent" volume modulation."""
    m = F(rng.standard_normal(n), hi=rate)
    m /= np.max(np.abs(m))
    return 1 + depth * m


def loop(sig, seconds, fade=0.5):
    """Seamless loop of length seconds: signal tail crossfades into the start (equal power)."""
    L, Fd = int(seconds * SR), int(fade * SR)
    assert len(sig) >= L + Fd
    out = sig[:L].copy()
    w = np.linspace(0, np.pi / 2, Fd)
    out[:Fd] = sig[:Fd] * np.sin(w) + sig[L:L + Fd] * np.cos(w)
    return out


# ---------------------------------------------------------------- B-2 and bomb

def jet(dur=8.0):
    n = int(dur * SR)
    roar = F(rng.standard_normal(n), lo=30, hi=2200, bells=[(90, 8, 0.9), (250, 5, 1.0)])
    wh = np.sin(2 * np.pi * np.cumsum(1450 * (1 + 0.003 * np.sin(2 * np.pi * 0.2 * np.arange(n) / SR))) / SR)
    return roar / np.std(roar) * env_noise(n, 1.5, 0.35) + 0.12 * wh


def spinning(seconds, orders, wander=0.0015):
    """Rotor tones of exactly periodic length (no loop seam): orders - [(Hz, amplitude)], the speed wandering by a share
    `wander` over whole periods of the loop; tones of one shaft wander together."""
    n = int(seconds * SR)
    t = np.arange(n) / SR
    drift = np.zeros(n)
    for k in (2, 3, 5):
        a = rng.uniform(0, 2 * np.pi)
        drift += (np.cos(2 * np.pi * k * t / seconds + a) - np.cos(a)) * seconds / (2 * np.pi * k) * wander / 3
    out = np.zeros(n)
    for f, amp in orders:
        f = round(f * seconds) / seconds
        out += amp * np.sin(2 * np.pi * f * (t + drift) + rng.uniform(0, 2 * np.pi))
    return out


def turbojet(seconds=8.0, shaft=1000.0):
    """Small turbojet without bypass: the shaft's whistle and its orders over a thin tearing jet."""
    n = int((seconds + 1) * SR)
    roar = F(rng.standard_normal(n), lo=180, hi=2600, bells=[(420, 5, 0.9)])
    hiss = F(rng.standard_normal(n), lo=3000, hi=9000)
    bed = loop(roar / np.std(roar) + 0.3 * hiss / np.std(hiss), seconds, 0.8)
    tones = spinning(seconds, [(shaft, 1.0), (2 * shaft, 0.55), (3 * shaft, 0.4), (4 * shaft, 0.16), (1.5 * shaft, 0.12)])
    return bed / np.std(bed) + 1.15 * tones / np.std(tones)


def fan_pod(seconds=8.0, shaft=110.0, blades=16):
    """Turbofan in an open pod: the fan's low buzz-saw orders and its blade tone over a broad soft jet."""
    n = int((seconds + 1) * SR)
    jet = F(rng.standard_normal(n), lo=60, hi=900, bells=[(170, 6, 0.9)])
    bed = loop(jet / np.std(jet), seconds, 0.8)
    saw = spinning(seconds, [(k * shaft, 1 / k ** 0.6) for k in range(2, 9)] + [(blades * shaft, 0.35), (2 * blades * shaft, 0.12)], 0.001)
    return bed / np.std(bed) + 1.05 * saw / np.std(saw)


def drill(dur=6.0):
    n = int(dur * SR)
    grind = F(rng.standard_normal(n), lo=60, hi=1400, bells=[(180, 6, 0.8), (420, 4, 0.6)])
    knocks = np.zeros(n)
    for k in np.nonzero(rng.random(n) < 22 / SR)[0]:
        L = min(int(0.05 * SR), n - k)
        knocks[k:k + L] += np.sin(2 * np.pi * 70 * np.arange(L) / SR) * np.exp(-np.arange(L) / (0.012 * SR)) * rng.uniform(0.5, 1.2)
    return F(grind / np.std(grind) * env_noise(n, 6, 0.5) + 1.3 * knocks / np.std(knocks), hi=1200)


# ---------------------------------------------------------------- one-shots

def bomb_impact():
    n = int(3.5 * SR)
    t = np.arange(n) / SR
    thump = np.sin(2 * np.pi * (48 * t - 8 * t * t)) * np.exp(-t / 0.25) * 1.8
    crunch = F(rng.standard_normal(n), lo=200, hi=2800) * np.exp(-t / 0.35) * (1 + 0.8 * (rng.random(n) < 0.004))
    earth = F(rng.standard_normal(n), lo=25, hi=200) * np.exp(-t / 0.9)
    return norm(reverb(thump + 0.7 * crunch / np.std(crunch) + 0.8 * earth / np.std(earth), t60=1.6, mix=0.3), -11)


def bomb_quake():
    n = int(6 * SR)
    t = np.arange(n) / SR
    q = F(rng.standard_normal(n), lo=15, hi=90) * np.minimum(1, t / 0.15) * np.exp(-t / 1.8)
    rattle = F(rng.standard_normal(n), lo=900, hi=4000) * (rng.random(n) < 0.02) * np.exp(-t / 1.2)
    return norm(q / np.std(q) + 0.04 * rattle / max(np.std(rattle), 1e-9), -9)


def bomb_deep():
    n = int(7 * SR)
    t = np.arange(n) / SR
    boom = F(rng.standard_normal(n), lo=18, hi=180) * np.exp(-t / 0.7) * np.minimum(1, t / 0.05)
    sub = np.sin(2 * np.pi * (36 * t - 3 * t * t)) * np.exp(-t / 0.9)
    return norm(reverb(boom / np.std(boom) + 1.2 * sub, t60=3.2, mix=0.45, hi=400), -9)


def bomb_vent():
    n = int(4 * SR)
    t = np.arange(n) / SR
    v = F(rng.standard_normal(n), lo=50, hi=1800, bells=[(250, 7, 1.0)]) * env_noise(n, 12, 0.5) * np.exp(-t / 1.6) * np.minimum(1, t / 0.08)
    return norm(reverb(v, t60=1.2, mix=0.25), -10)


def bomb_cave():
    n = int(7 * SR)
    t = np.arange(n) / SR
    crack = F(rng.standard_normal(n), lo=40, hi=9000) * np.exp(-t / 0.02)
    th = np.sin(2 * np.pi * (60 * t - 10 * t * t)) * np.exp(-t / 0.4) * 1.6
    debris = F(rng.standard_normal(n), lo=500, hi=6000) * np.exp(-t / 1.5) * (rng.random(n) < 0.01)
    x = crack + th + 0.5 * F(rng.standard_normal(n), lo=25, hi=250) * np.exp(-t / 1.2) + 0.4 * debris
    return norm(reverb(x, t60=3.8, mix=0.6, pre=0.03, hi=2500), -9)


def lock_beep():
    """Target lock: two short instrument beeps."""
    n = int(0.25 * SR)
    x = np.zeros(n)
    for t0 in (0.0, 0.12):
        k, L = int(t0 * SR), int(0.06 * SR)
        tt = np.arange(L) / SR
        x[k:k + L] += np.sin(2 * np.pi * 1760 * tt) * np.sin(np.pi * tt / (L / SR))
    return norm(x, -16, 0.6)


# ---------------------------------------------------------------- nuclear strike

def nuke_crack(dur=6.5):
    """Front arrival nearby: Friedlander impact, clang, huge bass; deliberately overloaded (clipping)."""
    n = int(dur * SR)
    t = np.arange(n) / SR
    s = np.maximum(t - 0.05, 0)
    on = t >= 0.05
    slam = on * np.minimum(1, s / 0.002) * (1 - s / 0.35) * np.exp(-s / 0.35)
    body = on * np.sin(2 * np.pi * (32 * np.minimum(s, 2.5) - 6 * np.minimum(s, 2.5) ** 2)) * np.exp(-s / 0.8)
    rumble = F(rng.standard_normal(n), lo=18, hi=160) * np.exp(-s / 1.4) * on
    front = F(rng.standard_normal(n), lo=300, hi=11000) * np.exp(-s / 0.03) * on
    clang = on * sum(a * np.sin(2 * np.pi * fr * s) * np.exp(-s / (0.3 * (300 / fr) ** 0.4))
                     for fr, a in [(287, 1), (461, 0.8), (733, 0.7), (1170, 0.5), (1690, 0.4), (2410, 0.3)])
    debris = F(rng.standard_normal(n), lo=800, hi=6000) * (rng.random(n) < 0.015) * np.exp(-s / 1.2) * on
    x = 2.5 * slam + 1.4 * body + 0.9 * rumble / np.std(rumble) + 0.8 * front / np.std(front) \
        + 0.35 * clang + 0.2 * debris / np.std(debris)
    x = F(np.clip(3 * x / np.max(np.abs(x)), -1, 1), hi=8000)  # treble cut: Vorbis overshoots at the clipping step
    return norm(reverb(x, t60=2.4, mix=0.3, hi=3500), -11, 0.6)


def nuke_boom_far(dur=14.0):
    """Distant detonation: muffled impact, then long rolling thunder (terrain reflections)."""
    n = int(dur * SR)
    t = np.arange(n) / SR
    boom = F(rng.standard_normal(n), lo=20, hi=180) * np.exp(-t / 0.6) * np.minimum(1, t / 0.04)
    boom = boom / np.max(np.abs(boom)) + 0.8 * np.sin(2 * np.pi * (30 * t - 4 * t * t)) * np.exp(-t / 0.7)
    E = np.zeros(n)
    for t0 in np.sort(rng.uniform(0.5, 9.0, 14)):
        att, dec = rng.uniform(0.1, 0.4), rng.uniform(0.5, 1.5)
        s = t - t0
        E += (s > 0) * rng.uniform(0.4, 1) * np.exp(-t0 / 4) * np.minimum(1, np.maximum(s, 0) / att) * np.exp(-np.maximum(s - att, 0) / dec)
    thunder = F(rng.standard_normal(n), lo=22, hi=260) * E
    x = (boom + 0.6 * thunder / np.std(thunder)) * np.clip((dur - t) / 2, 0, 1)
    return norm(reverb(x, t60=4.0, mix=0.5, hi=600), -12)


def hurricane(dur=9.0):
    """Hurricane wind: gusts, howling in several narrow bands, low rumble, rustling."""
    n = int(dur * SR)
    body = F(rng.standard_normal(n), lo=60, hi=1800, bells=[(350, 5, 1.2)])
    x = body / np.std(body) * env_noise(n, 0.8, 0.55)
    for fc, g in [(620, 0.5), (940, 0.35), (1480, 0.2)]:
        howl = F(rng.standard_normal(n), lo=fc * 0.85, hi=fc * 1.2, bells=[(fc, 24, 0.04)])
        x += 0.4 * g * howl / np.std(howl) * env_noise(n, 0.5, 0.8)
    rumble = F(rng.standard_normal(n), lo=20, hi=120)
    hiss = F(rng.standard_normal(n), lo=2000, hi=7000)
    return x + 0.7 * rumble / np.std(rumble) * env_noise(n, 1.0, 0.4) + 0.2 * hiss / np.std(hiss) * env_noise(n, 2, 0.6)


def nuke_tinnitus(dur=20.0):
    """Ringing loop: one quiet tone near 4750 Hz (by the post-impulse threshold-shift notch, 4 kHz) that drifts by about ±60 Hz over
5–10 s, as a real ring does, without beats; the game controls loudness by threshold shift. The drift's two periods (10 and 20/3 s) and the
tone itself have whole counts in dur: a seam without a click. Quiet: −29 plus ~3 dB from the norm limiter ≈ −26."""
    n = int(dur * SR)
    t = np.arange(n) / SR
    drift = 38 * np.sin(2 * np.pi * 2 / dur * t) + 24 * np.sin(2 * np.pi * 3 / dur * t + 1.1)
    drift -= np.mean(drift)
    return norm(np.sin(2 * np.pi * np.cumsum(4750 + drift) / SR), -29, 0.5)


def swell(t, up, start, end):
    """Rise from 0 over up = (from, to) s, then a fall between start and end s, both smooth."""
    def s(x):
        x = np.clip(x, 0, 1)
        return x * x * (3 - 2 * x)
    return s((t - up[0]) / (up[1] - up[0])) * (1 - s((t - start) / (end - start)))


def unit(x):
    return x / max(np.std(x), 1e-9)


def nuke_push(dur=22.0, tau=7.0):
    """The deep push behind a nuclear front: at once a heavy thud sinking from 46 to 24 Hz, then rolling lows (20–130 Hz) that fade by e in
tau s, the rolls slower and farther apart as they thin out. Fades over its last third to nothing."""
    n = int(dur * SR)
    t = np.arange(n) / SR
    thud = np.sin(2 * np.pi * np.cumsum(24 + 22 * np.exp(-t / 0.35)) / SR) * np.exp(-t / 0.7)
    deep = unit(F(rng.standard_normal(n), lo=24, hi=60)) * env_noise(n, 1.1, 0.35)
    body = unit(F(rng.standard_normal(n), lo=45, hi=130, bells=[(80, 4, 0.6)])) * env_noise(n, 1.6, 0.45)
    # lows a small speaker still gives; they go first
    chest = unit(F(rng.standard_normal(n), lo=90, hi=260)) * env_noise(n, 2.5, 0.4)
    x = 2.0 * thud + (deep + 0.85 * body * (0.35 + 0.65 * np.exp(-t / 5)) + 0.5 * chest * np.exp(-t / 2.2)) * (0.75 + 0.25 * np.exp(-t / 1.1))
    x *= np.minimum(1, t / 0.006) * np.exp(-t / tau)
    return x * np.cos(np.pi / 2 * np.clip((t - dur * 0.62) / (dur * 0.38), 0, 1)) ** 2


def nuke_rush(dur=4.0):
    """Air rushing past behind a nuclear front: lows swell first over half a second and go last, highs come last and leave first; torn by gusts,
no tone in it. The game leads it over the head."""
    n = int(dur * SR)
    t = np.arange(n) / SR
    low = unit(F(rng.standard_normal(n), lo=45, hi=220)) * env_noise(n, 5, 0.35) * swell(t, (0, 0.45), 1.5, 3.7)
    mid = unit(F(rng.standard_normal(n), lo=220, hi=1100, bells=[(420, 4, 0.8)])) * env_noise(n, 9, 0.45) * swell(t, (0.02, 0.6), 1.3, 3.0)
    high = unit(F(rng.standard_normal(n), lo=1300, hi=5500)) * env_noise(n, 14, 0.5) * swell(t, (0.25, 0.85), 1.0, 2.1)
    return 1.0 * low + 1.0 * mid + 0.32 * high


def black_rain(dur=7.0):
    """Heavy, fat drops: impact, bubble "plop" (rising tone), muffled slap; small drops and rustling in the background."""
    n = int(dur * SR)
    heavy = np.zeros(n)
    L = int(0.06 * SR)
    tt = np.arange(L) / SR
    for k in np.nonzero(rng.random(n) < 45 / SR)[0]:
        if k + L >= n:
            continue
        f0 = rng.uniform(350, 1100)
        d = 2 * rng.standard_normal(L) * np.exp(-tt / 0.003) \
            + np.sin(2 * np.pi * f0 * (tt + 4 * tt * tt)) * np.exp(-tt / rng.uniform(0.015, 0.04)) \
            + 1.5 * np.sin(2 * np.pi * rng.uniform(120, 200) * tt) * np.exp(-tt / 0.01)
        heavy[k:k + L] += d * rng.lognormal(0, 0.5)
    small = F((rng.random(n) < 250 / SR) * rng.lognormal(-1, 0.6, n), lo=1200, hi=9000)
    wash = F(rng.standard_normal(n), lo=400, hi=7000, bells=[(2500, 3, 1)]) * env_noise(n, 0.7, 0.2)
    return F(heavy / np.std(heavy) + 0.5 * small / np.std(small) + 0.5 * wash / np.std(wash), lo=60)


# ---------------------------------------------------------------- after the impact: distant bang, burning city

def nuke_crack_far(dur=4.0, t_plus=1.2, pa=345.0):
    """Nuclear detonation front impact kilometers away: recording for when the game cannot play the model-generated track
(base/api/sound/BlastPulse: its pressure and phase are at the listener; here they are typical values). Weak shock wave:
one pressure jump pa, smooth positive-phase decay t_plus and rarefaction (Friedlander pulse); no N-wave tail shock,
which develops only beyond a hundred kilometers. Front rise time 0.17/pa s (wave itself maintains steepness, per sonic-boom
measurements); hearing does not detect below 20 Hz, so a second-order Butterworth cut, causal: nothing before the front."""
    n = int(dur * SR)
    t = np.arange(n) / SR
    theta = max(0.5 / SR, 0.17 / pa / (2 * np.arctanh(0.8)))
    s = t - (4 * theta + 0.002)
    x = 0.5 * (1 + np.tanh(s / theta)) * (1 - np.maximum(s, 0) / t_plus) * np.exp(-np.maximum(s, 0) / t_plus)
    k = np.tan(np.pi * 20 / SR)
    q = np.sqrt(0.5)
    a0 = 1 + k / q + k * k
    x = lfilter(np.array([1, -2, 1]) / a0, [1, 2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0], x)
    x *= np.clip((dur - t) / (dur / 4), 0, 1)
    return 0.98 * x / np.max(np.abs(x))


def nuke_collapse(dur=4.5):
    """Collapse in ruins: cracking support, cascade of heavy masonry and beam impacts, a shower of small debris
that fades away."""
    n = int(dur * SR)
    t = np.arange(n) / SR
    x = np.zeros(n)
    # support crack
    a = 0.02 + rng.uniform(0, 0.03)
    s = t - a
    snap = F(rng.standard_normal(n), lo=600, hi=6000) * np.exp(-np.maximum(s, 0) / 0.02) * (s > 0)
    creak = F(rng.standard_normal(n), lo=150, hi=900, bells=[(320, 8, 0.3)]) * np.exp(-np.maximum(s, 0) / 0.15) * (s > 0)
    x += 0.8 * snap / np.max(np.abs(snap)) + 0.3 * creak / np.max(np.abs(creak))
    # cascade of impacts: increasingly sparse and quiet
    t1 = a + rng.uniform(0.15, 0.35)
    for k in range(rng.integers(4, 8)):
        s = t - t1
        dec = rng.uniform(0.25, 0.8)
        hit = F(rng.standard_normal(n), lo=35, hi=rng.uniform(180, 420)) * np.exp(-np.maximum(s, 0) / dec) * (s > 0)
        hit *= np.minimum(1, np.maximum(s, 0) / 0.004)
        x += rng.uniform(0.5, 1.0) * np.exp(-k / 3) * hit / np.max(np.abs(hit))
        t1 += rng.exponential(0.18) + 0.04
    # debris shower: small stones, increasingly sparse
    rate = 60 * np.exp(-np.maximum(t - a - 0.3, 0) / 1.0) * (t > a + 0.2)
    pebbles = F((rng.random(n) < rate / SR) * rng.lognormal(-1, 0.6, n), lo=1500, hi=7000)
    x += 0.4 * pebbles / max(np.max(np.abs(pebbles)), 1e-9)
    x *= np.clip((dur - t) / 0.8, 0, 1)
    x = reverb(x, t60=1.1, mix=0.22, hi=3000)
    return 0.89 * x / np.max(np.abs(x))
