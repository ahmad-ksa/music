"""Builds the songs and videos used by the device tests. Everything is synthetic."""
import math, random, struct, subprocess, sys, wave
from pathlib import Path
from mutagen.id3 import APIC, ID3, TALB, TDRC, TIT2, TPE1, TRCK, USLT
from PIL import Image, ImageDraw, ImageFilter

out = Path(sys.argv[1]); (out / "Music/Chill").mkdir(parents=True, exist_ok=True); (out / "Movies/Clips").mkdir(parents=True, exist_ok=True)
random.seed(7)
ALBUMS = [
    ("ليالي الرياض", "سارة المطر", 2026, "#1B2A6B", "#FF8A5B", ["ضوء المدينة", "طريق المطار", "قهوة الفجر"]),
    ("Glass Horizon", "Neon Harbor", 2025, "#0A6E6E", "#F5E663", ["Night Drive", "Paper Lanterns", "Slow Orbit"]),
    ("بحر هادئ", "فرقة المدى", 2024, "#0E4D92", "#8FE3CF", ["موجة", "رسالة في زجاجة"]),
    ("Red Garden", "Ivy Crane", 2026, "#7A1034", "#FFB3C7", ["Bloom", "Thorns & Honey"]),
    ("صحراء", "نواف السهلي", 2023, "#8C4A1F", "#FFD27A", ["سراب", "نجوم الربع الخالي"]),
    ("Untitled Sketches", "Mono Field", 2022, None, None, ["Sketch One", "Sketch Two"]),
]
LRC = "\n".join(f"[00:{t:02d}.00]{l}" for t, l in [
    (1, "المدينة تفتح نوافذها للمساء"), (5, "والضوء يمشي على مهل"), (9, "كل شارع يحكي حكاية"),
    (13, "وكل حكاية لها نغم"), (17, "نمشي ولا نسأل عن الوقت"), (21, "فالليل أطول من خطانا"), (25, "والضوء يعرف الطريق")])

def cover(a, b, i):
    n = 800; im = Image.new("RGB", (n, n), a); d = ImageDraw.Draw(im)
    for k in range(9):
        r = n * (0.95 - k * 0.1); cx, cy = n * (0.3 + 0.1 * (i % 4)), n * 0.62
        c = tuple(int(int(a[j:j+2], 16) * (1 - k / 9) + int(b[j:j+2], 16) * k / 9) for j in (1, 3, 5))
        d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=c)
    im = im.filter(ImageFilter.GaussianBlur(3)); d = ImageDraw.Draw(im)
    for k in range(5):
        y = n * (0.78 + k * 0.045); d.line([(x, y + 14 * math.sin(x / 60 + k + i)) for x in range(0, n + 8, 8)], fill=a, width=12)
    p = out / f"cover{i}.jpg"; im.save(p, quality=90); return p.read_bytes()

def tone(path, seconds, base):
    rate = 44100; scale = [0, 3, 5, 7, 10, 12]
    notes = [base * 2 ** (random.choice(scale) / 12) for _ in range(seconds * 2)]
    data = bytearray()
    for s in range(rate * seconds):
        t = s / rate; k = s * 2 // rate; f = notes[k]; env = math.exp(-3 * (t * 2 - k))
        v = int(9000 * env * (math.sin(2 * math.pi * f * t) + 0.4 * math.sin(4 * math.pi * f * t)))
        data += struct.pack("<h", max(-32767, min(32767, v)))
    with wave.open(str(path), "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(rate); w.writeframes(bytes(data))

n = 0
for i, (album, artist, year, a, b, titles) in enumerate(ALBUMS):
    art = cover(a, b, i) if a else None
    for t, title in enumerate(titles):
        n += 1; wav = out / "t.wav"; tone(wav, 40, 160 + 17 * n)
        folder = "Music/Chill" if i == 3 else "Music"
        mp3 = out / folder / f"track{n:02d}.mp3"
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-stream_loop", "3", "-i", wav, "-b:a", "128k", mp3], check=True)
        tags = ID3()
        for f in (TIT2(3, title), TPE1(3, artist), TALB(3, album), TDRC(3, str(year)), TRCK(3, str(t + 1))): tags.add(f)
        if art: tags.add(APIC(3, "image/jpeg", 3, "", art))
        if n == 1: tags.add(USLT(3, "ara", "", LRC))
        tags.save(mp3)
(out / "subs.srt").write_text("\n".join(f"{k+1}\n00:00:{k*2:02d},000 --> 00:00:{k*2+1:02d},900\nترجمة تجريبية رقم {k+1}\n" for k in range(29)), encoding="utf-8")
V = [("Movies/Aurora test 1080p.mkv", "gradients=s=1920x1080:r=30:speed=0.02:c0=0x0b1d51:c1=0x21d4a5:c2=0x7a2fd0:c3=0xff8a5b", True),
     ("Movies/Clips/Fractal.mp4", "mandelbrot=s=1280x720:r=30", False), ("Movies/Clips/Vertical story.mp4", "gradients=s=720x1280:r=30:speed=0.03:c0=0xff5a36:c1=0x2b1055:c2=0xffc857", False)]
for name, src, subs in V:
    cmd = ["ffmpeg", "-y", "-loglevel", "error", "-f", "lavfi", "-i", src, "-f", "lavfi", "-i", "sine=f=330:r=44100", "-f", "lavfi", "-i", "sine=f=220:r=44100"]
    if subs: cmd += ["-i", out / "subs.srt"]
    cmd += ["-map", "0:v", "-map", "1:a"] + (["-map", "2:a", "-map", "3:s", "-c:s", "srt", "-metadata:s:a:0", "language=ara", "-metadata:s:a:1", "language=eng", "-metadata:s:s:0", "language=ara"] if subs else [])
    cmd += ["-t", "60", "-c:v", "libx264", "-preset", "ultrafast", "-pix_fmt", "yuv420p", "-g", "30", "-c:a", "aac", out / name]
    subprocess.run(cmd, check=True)
for junk in [out / "t.wav", out / "subs.srt", *out.glob("cover*.jpg")]: junk.unlink()
