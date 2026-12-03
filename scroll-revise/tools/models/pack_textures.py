"""Compress a building's baked textures for the phone (after export_planet.py).

    <venv>/bin/python tools/models/pack_textures.py IN_DIR/fission OUT_DIR/fission

Reads fission_base.png, fission_orm.png and fission_normal.png and writes fission_base.tex, fission_orm.tex and
fission_normal.tex: ETC2 (which every phone that runs the game decodes in its GPU, so a 4096 texture takes 8 MB there
instead of 64), with every smaller copy (mip level) down to 4 pixels made here.

Sizes: colour as baked; the normal map at half (its bumps are fine at that); roughness and metal at a quarter of the
colour's size (they change slowly).

File: "TEX1", then little-endian u32 width, height, levels, format (1 sRGB colour, 2 linear), then each level as a u32
byte count and its blocks.
"""
import struct
import sys

import etcpak
import numpy as np
from PIL import Image

SRGB, LINEAR = 1, 2


def levels(img):
    out = [img]
    while min(out[-1].size) > 4:
        w, h = out[-1].size
        out.append(out[-1].resize((max(4, w // 2), max(4, h // 2)), Image.LANCZOS))
    return out


def renormalise(img):
    """Mip levels of a normal map: shrinking averages the vectors, so set them back to unit length."""
    a = np.asarray(img, np.float32) / 127.5 - 1.0
    n = np.linalg.norm(a, axis=2, keepdims=True)
    a = a / np.maximum(n, 1e-6)
    return Image.fromarray(np.clip((a + 1.0) * 127.5 + 0.5, 0, 255).astype(np.uint8), "RGB")


def write(path, img, fmt, normal=False):
    mips = levels(img.convert("RGB"))
    if normal:
        mips = [mips[0]] + [renormalise(m) for m in mips[1:]]
    with open(path, "wb") as f:
        f.write(b"TEX1")
        f.write(struct.pack("<4I", mips[0].size[0], mips[0].size[1], len(mips), fmt))
        for m in mips:
            rgba = np.asarray(m.convert("RGBA"), np.uint8)
            data = etcpak.compress_etc2_rgb(rgba.tobytes(), m.size[0], m.size[1])
            f.write(struct.pack("<I", len(data)))
            f.write(data)


def main():
    src, dst = sys.argv[1], sys.argv[2]
    base = Image.open(src + "_base.png")
    size = base.size[0]
    write(dst + "_base.tex", base, SRGB)
    write(dst + "_normal.tex", Image.open(src + "_normal.png").resize((size // 2, size // 2), Image.LANCZOS), LINEAR, normal=True)
    write(dst + "_orm.tex", Image.open(src + "_orm.png").resize((max(4, size // 4), max(4, size // 4)), Image.LANCZOS), LINEAR)


if __name__ == "__main__":
    main()
