"""Launcher icon for Paprastas: four big coloured tiles (call, camera, photos, light)."""
import os
import sys
from PIL import Image, ImageDraw

res = sys.argv[1]
S = 4
W = 432 * S
BG = (30, 30, 30, 255)
COLS = [(46, 125, 50), (21, 101, 192), (106, 27, 154), (255, 213, 79)]


def foreground():
    img = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    # 2x2 tiles inside the 66dp safe zone (center 264px of 432)
    x0, y0, size, gap = 111, 111, 99, 12
    k = 0
    for r in range(2):
        for c in range(2):
            x = x0 + c * (size + gap)
            y = y0 + r * (size + gap)
            d.rounded_rectangle([x * S, y * S, (x + size) * S, (y + size) * S], radius=22 * S, fill=COLS[k] + (255,))
            k += 1
    return img


fg = foreground()
for name, px in [("mdpi", 108), ("hdpi", 162), ("xhdpi", 216), ("xxhdpi", 324), ("xxxhdpi", 432)]:
    d = os.path.join(res, f"mipmap-{name}")
    os.makedirs(d, exist_ok=True)
    fg.resize((px, px), Image.LANCZOS).save(os.path.join(d, "ic_launcher_fg.png"))

legacy = Image.new("RGBA", (W, W), (0, 0, 0, 0))
ImageDraw.Draw(legacy).ellipse([72 * S, 72 * S, 360 * S, 360 * S], fill=BG)
legacy = Image.alpha_composite(legacy, fg).crop((72 * S, 72 * S, 360 * S, 360 * S))
for name, px in [("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)]:
    legacy.resize((px, px), Image.LANCZOS).save(os.path.join(res, f"mipmap-{name}", "ic_launcher.png"))

prev = Image.new("RGBA", (W, W), BG)
Image.alpha_composite(prev, fg).resize((432, 432), Image.LANCZOS).save("/home/claude/launcher_icon_preview.png")
