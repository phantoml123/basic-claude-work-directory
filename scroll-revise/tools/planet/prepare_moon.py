"""Turns NASA's Moon data into the planet version's terrain assets (docs/planet/01-globe-camera-terrain.md).

Sources (public domain, NASA):
- LOLA global height grid LDEM_16 (16 samples per degree): pds-geosciences.wustl.edu, lro-l-lola-3-rdr-v1, lola_gdr/cylindrical
- LOLA south polar grid LDEM_80S_80M (polar stereographic, 80 m): the same, lola_gdr/polar
- LROC colour mosaic with filled poles, lroc_color_poles_4k.tif: NASA SVS CGI Moon Kit (svs.gsfc.nasa.gov/4720)

    python3 tools/planet/prepare_moon.py SOURCE_DIR OUT_DIR

Writes moon_global.bin (8 samples per degree), moon_south.bin (160 m, 300 km round the south pole) and
moon_color.jpg. The .bin files are "LDEM", then little-endian int32 width, int32 height, float32 metres per unit,
float32 pixel size (polar) and zlib-compressed little-endian int16 heights. MoonTerrain.load reads them.
"""
import math
import struct
import sys
import zlib

import numpy as np
from PIL import Image

R = 1737400.0


def write(path, grid, metres_per_unit, pixel=0.0):
    h, w = grid.shape
    with open(path, "wb") as f:
        f.write(b"LDEM")
        f.write(struct.pack("<iiff", w, h, metres_per_unit, pixel))
        f.write(zlib.compress(grid.astype("<i2").tobytes(), 9))


def main(src, out):
    # --- global: LDEM_16 runs from 0° to 360° east, north at the top; the game's grid starts at 180°W
    g = np.fromfile(f"{src}/ldem_16.img", dtype="<i2").reshape(2880, 5760)
    g = np.roll(g, 2880, axis=1)                          # column 0 now at 180°W (= 180°E)
    g8 = g.reshape(1440, 2, 2880, 2).astype(np.float32).mean(axis=(1, 3))
    write(f"{out}/moon_global.bin", np.round(g8).astype(np.int16), 0.5)
    lat_c, lon_c = 17.0, 59.0                           # Mare Crisium's floor: about 4 km down
    yy = int((90 - lat_c) / 180 * 1440)
    xx = int((lon_c + 180) / 360 * 2880)
    print("global: Crisium floor", g8[yy, xx] * 0.5, "m; overall", g8.min() * .5, "to", g8.max() * .5)

    # --- south pole: crop ±150 km round the pole, then average to 160 m
    p = np.fromfile(f"{src}/ldem_80s_80m.img", dtype="<i2").reshape(7600, 7600)
    a, b = 1925, 1925 + 3750
    crop = p[a:b, a:b].astype(np.float32).reshape(1875, 2, 1875, 2).mean(axis=(1, 3))
    write(f"{out}/moon_south.bin", np.round(crop).astype(np.int16), 0.5, 160.0)
    # Check the orientation against Shackleton crater (centre 89.67°S 129.78°E, floor ~4 km below its rim).
    half = (1875 - 1) / 2
    def sample(lat, lon, flip):
        rho = 2 * R * math.tan(math.pi / 4 + math.radians(lat) / 2)
        x, y = rho * math.sin(math.radians(lon)), rho * math.cos(math.radians(lon))
        fx, fy = half + x / 160, (half + y / 160) if flip else (half - y / 160)
        return crop[int(round(fy)), int(round(fx))] * 0.5
    for flip in (False, True):
        floor = sample(-89.67, 129.78, flip)
        rim = sample(-89.9, 129.78 + 180, flip)
        print(f"south (y {'down' if flip else 'up'}): Shackleton centre {floor:.0f} m, far rim {rim:.0f} m")

    # --- colour: LROC with filled poles, 4096 × 2048 (check where its longitude starts)
    im = Image.open(f"{src}/lroc_color_poles_4k.tif").convert("RGB")
    arr = np.asarray(im).astype(np.float32).mean(axis=2)
    w = arr.shape[1]
    def bright(lat, lon, start):  # start = longitude at column 0
        x = int(((lon - start) % 360) / 360 * w)
        y = int((90 - lat) / 180 * arr.shape[0])
        return arr[y - 3:y + 4, x - 3:x + 4].mean()
    for start in (-180, 0):
        print(f"colour (column 0 at {start}°): Crisium {bright(17, 59, start):.0f}, highlands at 0N 150E {bright(0, 150, start):.0f}")
    crisium_dark_at_minus180 = bright(17, 59, -180) < bright(0, 150, -180)
    if not crisium_dark_at_minus180:
        im = Image.fromarray(np.roll(np.asarray(im), w // 2, axis=1))
        print("colour: rolled so column 0 is at 180°W")
    im.save(f"{out}/moon_color.jpg", quality=86)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
