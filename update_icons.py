import os
import shutil

# Skrypt bez zaleznosci zewnetrznych (nie wymaga PIL/Pillow)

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
        print("Brak pliku icon-512.png / icon-192.png - pomijam podmiane ikon")
        return

    folders = [
        "mipmap-mdpi",
        "mipmap-hdpi",
        "mipmap-xhdpi",
        "mipmap-xxhdpi",
        "mipmap-xxxhdpi",
    ]
    names = [
        "ic_launcher.png",
        "ic_launcher_round.png",
        "ic_launcher_foreground.png",
        "ic_launcher_background.png",
    ]

    for folder in folders:
        out_dir = os.path.join("android", "app", "src", "main", "res", folder)
        os.makedirs(out_dir, exist_ok=True)
        for fname in names:
            shutil.copyfile(src, os.path.join(out_dir, fname))

    print("Zaktualizowano ikony mipmap z pliku:", src)


if __name__ == "__main__":
    main()
