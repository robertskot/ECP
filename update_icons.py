import os
import shutil
import struct
import zlib


def _read_png_rgba(path):
    with open(path, "rb") as f:
        data = f.read()
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError("Not a valid PNG")
    pos = 8
    width = height = bit_depth = color_type = None
    idat_parts = []
    while pos + 8 <= len(data):
        length = struct.unpack(">I", data[pos:pos + 4])[0]
        ctype = data[pos + 4:pos + 8]
        chunk = data[pos + 8:pos + 8 + length]
        pos += 12 + length
        if ctype == b"IHDR":
            width, height, bit_depth, color_type, comp, filt, interlace = struct.unpack(">IIBBBBB", chunk)
            if bit_depth != 8 or interlace != 0:
                raise ValueError("Unsupported PNG format")
        elif ctype == b"IDAT":
            idat_parts.append(chunk)
        elif ctype == b"IEND":
            break

    raw = zlib.decompress(b"".join(idat_parts))
    if color_type == 6:
        bpp = 4
    elif color_type == 2:
        bpp = 3
    elif color_type == 0:
        bpp = 1
    elif color_type == 4:
        bpp = 2
    else:
        raise ValueError("Unsupported color type")

    stride = width * bpp
    pixels = bytearray(width * height * 4)

    def paeth(a, b, c):
        p = a + b - c
        pa = abs(p - a)
        pb = abs(p - b)
        pc = abs(p - c)
        if pa <= pb and pa <= pc:
            return a
        if pb <= pc:
            return b
        return c

    prev_row = bytearray(stride)
    idx = 0
    for y in range(height):
        ftype = raw[idx]
        idx += 1
        row = bytearray(raw[idx:idx + stride])
        idx += stride
        for i in range(stride):
            a = row[i - bpp] if i >= bpp else 0
            b = prev_row[i]
            c = prev_row[i - bpp] if i >= bpp else 0
            if ftype == 1:
                row[i] = (row[i] + a) & 0xFF
            elif ftype == 2:
                row[i] = (row[i] + b) & 0xFF
            elif ftype == 3:
                row[i] = (row[i] + ((a + b) >> 1)) & 0xFF
            elif ftype == 4:
                row[i] = (row[i] + paeth(a, b, c)) & 0xFF
        prev_row = row

        for x in range(width):
            out_pos = (y * width + x) * 4
            if color_type == 6:
                p_pos = x * 4
                pixels[out_pos:out_pos + 4] = row[p_pos:p_pos + 4]
            elif color_type == 2:
                p_pos = x * 3
                pixels[out_pos:out_pos + 3] = row[p_pos:p_pos + 3]
                pixels[out_pos + 3] = 255
            elif color_type == 0:
                v = row[x]
                pixels[out_pos:out_pos + 3] = bytes((v, v, v))
                pixels[out_pos + 3] = 255
            elif color_type == 4:
                p_pos = x * 2
                v = row[p_pos]
                pixels[out_pos:out_pos + 3] = bytes((v, v, v))
                pixels[out_pos + 3] = row[p_pos + 1]

    return width, height, bytes(pixels)


def _write_png_rgba(path, width, height, rgba_bytes):
    def chunk(ctype, payload):
        crc = zlib.crc32(ctype + payload) & 0xFFFFFFFF
        return struct.pack(">I", len(payload)) + ctype + payload + struct.pack(">I", crc)

    raw_rows = bytearray()
    row_len = width * 4
    for y in range(height):
        raw_rows.append(0)
        start = y * row_len
        raw_rows.extend(rgba_bytes[start:start + row_len])

    ihdr = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    idat = zlib.compress(bytes(raw_rows), level=6)
    png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr) + chunk(b"IDAT", idat) + chunk(b"IEND", b"")
    with open(path, "wb") as f:
        f.write(png)


def _resize_rgba(src_w, src_h, rgba, dst_w, dst_h):
    out = bytearray(dst_w * dst_h * 4)
    for y in range(dst_h):
        sy = min(src_h - 1, (y * src_h) // dst_h)
        for x in range(dst_w):
            sx = min(src_w - 1, (x * src_w) // dst_w)
            s_idx = (sy * src_w + sx) * 4
            d_idx = (y * dst_w + x) * 4
            out[d_idx:d_idx + 4] = rgba[s_idx:s_idx + 4]
    return bytes(out)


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

    try:
        sw, sh, rgba = _read_png_rgba(src)
        for folder, px in sizes.items():
            out_dir = os.path.join("android", "app", "src", "main", "res", folder)
            os.makedirs(out_dir, exist_ok=True)
            resized = _resize_rgba(sw, sh, rgba, px, px)
            for fname in names:
                _write_png_rgba(os.path.join(out_dir, fname), px, px, resized)
    except Exception:
        for folder in sizes:
            out_dir = os.path.join("android", "app", "src", "main", "res", folder)
            os.makedirs(out_dir, exist_ok=True)
            for fname in names:
                shutil.copyfile(src, os.path.join(out_dir, fname))


if __name__ == "__main__":
    main()
