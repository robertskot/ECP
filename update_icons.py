import os
import shutil
from PIL import Image


def main():
    anydpi = os.path.join("android", "app", "src", "main", "res", "mipmap-anydpi-v26")
    if os.path.isdir(anydpi):
        shutil.rmtree(anydpi, ignore_errors=True)

    src = None
    for candidate in ("icon-512.png", "icon-192.png"):
        if os.path.exists(candidate):
            src = candidate
            break

    if not src:
        return

    im = Image.open(src).convert("RGBA")
    sizes = {
        "mipmap-mdpi": 48,
        "mipmap-hdpi": 72,
        "mipmap-xhdpi": 96,
        "mipmap-xxhdpi": 144,
        "mipmap-xxxhdpi": 192,
    }
    names = (
        "ic_launcher.png",
        "ic_launcher_round.png",
        "ic_launcher_foreground.png",
        "ic_launcher_background.png",
    )

    for folder, px in sizes.items():
        out_dir = os.path.join("android", "app", "src", "main", "res", folder)
        os.makedirs(out_dir, exist_ok=True)
        resized = im.resize((px, px), Image.Resampling.LANCZOS)
        for fname in names:
            resized.save(os.path.join(out_dir, fname), format="PNG")


if __name__ == "__main__":
    main()
