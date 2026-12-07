import math, os, random, struct, wave
from PIL import Image, ImageDraw

def tone(path, freqs, dur, decay):
    rate = 22050
    random.seed(3)
    with wave.open(path, "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(rate)
        out = bytearray()
        for i in range(int(rate * dur)):
            t = i / rate
            s = sum(math.sin(2 * math.pi * f * t) for f in freqs) / len(freqs)
            s += random.uniform(-.25, .25) * math.exp(-t * 200)
            out += struct.pack("<h", int(max(-1, min(1, s * math.exp(-t * decay))) * 22000))
        w.writeframes(bytes(out))

tone("res/raw/click.wav", [820, 1330], .08, 60)
tone("res/raw/capture.wav", [520, 780, 1040], .28, 14)

S = 768
img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
d = ImageDraw.Draw(img)
d.rounded_rectangle([0, 0, S - 1, S - 1], 160, fill=(52, 31, 19, 255))
d.rounded_rectangle([60, 150, S - 60, S - 150], 190, fill=(28, 17, 10, 255))
for cx, cy in [(250, 280), (518, 280), (250, 488), (518, 488)]:
    d.ellipse([cx - 108, cy - 96, cx + 108, cy + 96], fill=(143, 80, 50, 255))
    for dx, dy, col in [(-40, -12, (214, 211, 150)), (38, -22, (190, 187, 110)), (2, 36, (232, 229, 205))]:
        d.ellipse([cx + dx - 36, cy + dy - 36, cx + dx + 36, cy + dy + 36], fill=col + (255,))
for name, px in [("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)]:
    os.makedirs("res/mipmap-" + name, exist_ok=True)
    img.resize((px, px), Image.LANCZOS).save("res/mipmap-%s/ic_launcher.png" % name)
