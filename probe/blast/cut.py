#!/usr/bin/env python3
"""cut.py <scene>: joins the takes into out/<scene>.mp4 for a phone: now, then new, each with its own sound, then what is left of both."""
import re, subprocess, sys, wave
import numpy as np

FPS, LEAD, CUT = 30, 1.5, .5  # CUT: seconds dropped at the head of a take
FONT = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
AFTER = 2.5


def sound(scene, kind):
    """Path of the take's sound cut so that the bang comes `ear` s after LEAD, and when the picture's bang is."""
    d = f"run/{scene}-{kind}-sound"
    start = int(re.search(r"audio from byte (\d+)", open(f"{d}/film.log").read()).group(1))
    raw = open(f"{d}/audio.wav", "rb").read()[start & ~3:]
    a = np.frombuffer(raw[:len(raw) // 4 * 4], "<i2").reshape(-1, 2).astype(float)
    m = np.abs(a).max(1)
    seg = m[48000:48000 * 10]
    on = 48000 + int(np.argmax(seg > .35 * seg.max()))
    print(scene, kind, "bang at", on / 48000, "peak", m.max(), "rms 1 s", np.sqrt((a[on:on + 48000] ** 2).mean()))
    return a, on


def bang(film):
    """Frame of the explosion: the largest change of the picture."""
    raw = subprocess.run(["ffmpeg", "-loglevel", "error", "-i", film, "-t", "3", "-vf", "scale=64:36,format=gray", "-f", "rawvideo", "-"], capture_output=True).stdout
    f = np.frombuffer(raw, np.uint8).reshape(-1, 36, 64).astype(float)
    d = np.abs(np.diff(f, axis=0)).mean((1, 2))
    return int(np.argmax(d[30:] > .5 * d[30:].max())) + 31


def main(scene, distance):
    parts = []
    for kind, label in (("now", "СЕЙЧАС"), ("new", "НОВОЕ")):
        film = f"run/{scene}-{kind}-film/out/film.mkv"
        n = float(subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", film], capture_output=True, text=True).stdout)
        a, on = sound(scene, kind)
        b = bang(film)
        print(scene, kind, "picture bang frame", b)
        if kind == "new":
            b = round(LEAD * FPS) + 1  # the flash is the first frame after LEAD; the largest change comes later
        off = on / 48000 - (b / FPS + (distance / 343 if kind == "new" else 0))  # sound time minus film time
        first = max(0, int((off + CUT) * 48000))
        cut = a[first:first + int((n - CUT) * 48000)].copy()
        fade = np.clip((len(cut) - np.arange(len(cut))) / 24000, 0, 1)[:, None]
        with wave.open(f"run/{scene}-{kind}.wav", "wb") as w:
            w.setnchannels(2); w.setsampwidth(2); w.setframerate(48000); w.writeframes((cut * fade).astype("<i2").tobytes())
        text = f"drawtext=fontfile={FONT}:text='{label}':x=28:y=24:fontsize=44:fontcolor=white:box=1:boxcolor=black@0.45:boxborderw=14"
        if kind == "new":
            text += f",drawtext=fontfile={FONT}:text='дым убран, что осталось':x=28:y=H-72:fontsize=32:fontcolor=white:box=1:boxcolor=black@0.45:boxborderw=10:enable='gte(t,{n - CUT - AFTER})'"
        out = f"run/{scene}-{kind}-part.mkv"
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-ss", str(CUT), "-i", film, "-i", f"run/{scene}-{kind}.wav", "-vf", text, "-c:v", "libx264", "-crf", "12", "-preset", "veryfast", "-c:a", "pcm_s16le", "-shortest", out], check=True)
        parts.append(out)
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", parts[0], "-i", parts[1], "-filter_complex", "[0:v][0:a][1:v][1:a]concat=n=2:v=1:a=1[v][a]", "-map", "[v]", "-map", "[a]",
                    "-c:v", "libx264", "-profile:v", "main", "-pix_fmt", "yuv420p", "-preset", "slow", "-b:v", "1250k", "-maxrate", "2500k", "-bufsize", "3M", "-c:a", "aac", "-b:a", "128k", "-movflags", "+faststart", f"run/{scene}.mp4"], check=True)


main(sys.argv[1], {"field": 32, "house": 34, "creeper": 24}[sys.argv[1]])
