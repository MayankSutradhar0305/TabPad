"""Generate crisp TabPad Windows icon (.ico / .png) cleanly."""
import os
from PIL import Image, ImageDraw


def ensure_icon(out_dir: str | None = None) -> str:
    if out_dir is None:
        out_dir = os.path.dirname(os.path.abspath(__file__))
    os.makedirs(out_dir, exist_ok=True)
    ico_path = os.path.join(out_dir, "tabpad.ico")
    png_path = os.path.join(out_dir, "tabpad.png")

    size = 256
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img)
    draw.rounded_rectangle([12, 12, size - 12, size - 12], radius=44, fill=(15, 23, 42, 255), outline=(255, 176, 32, 255), width=8)

    margin = 44
    gap = 12
    cell = (size - 2 * margin - 3 * gap) // 4
    colors = [(255, 176, 32, 255), (255, 176, 32, 210), (56, 189, 248, 220), (34, 197, 94, 220)]
    for r in range(4):
        for c in range(4):
            x0 = margin + c * (cell + gap)
            y0 = margin + r * (cell + gap)
            col = colors[(r + c) % len(colors)] if (r in (1, 2) and c in (1, 2)) else (30, 41, 59, 255)
            outline = (255, 176, 32, 255) if r == 0 or c == 0 else (71, 85, 105, 255)
            draw.rounded_rectangle([x0, y0, x0 + cell, y0 + cell], radius=6, fill=col, outline=outline, width=2)

    img.save(png_path, format="PNG")
    img.save(ico_path, format="ICO", sizes=[(256, 256), (128, 128), (64, 64), (48, 48), (32, 32), (16, 16)])
    return ico_path


if __name__ == "__main__":
    print(ensure_icon())
