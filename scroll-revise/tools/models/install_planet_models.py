"""Put the exported Moon buildings into the app (after export_planet.py).

    <venv>/bin/python tools/models/install_planet_models.py EXPORT_DIR

For each building exported to EXPORT_DIR (its .json is there): copies the near and far GLBs to
app/src/main/assets/planet/models/, compresses its textures there (pack_textures.py), and writes every building's
footprint (from its model) to app/src/main/java/com/scrollrevise/app/planet/ModelFoot.kt, which the game's placing rules
use.
"""
import json
import os
import shutil
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import pack_textures  # noqa: E402
from PIL import Image  # noqa: E402

APP = os.path.join(HERE, "..", "..", "app", "src", "main")
MODELS = ["hub", "solar", "battery", "fuel_cell", "fission", "fusion", "bore", "ice_miner", "he3", "smelter", "water_plant",
          "assembler", "storage", "launch", "survey_hangar", "hopper_port", "mass_driver"]


def main():
    src = sys.argv[1]
    out = os.path.join(APP, "assets", "planet", "models")
    os.makedirs(out, exist_ok=True)
    feet = {}
    for m in MODELS:
        j = os.path.join(src, m + ".json")
        if not os.path.exists(j):
            print("not exported yet:", m)
            continue
        info = json.load(open(j))
        feet[m] = info
        for suffix in (".glb", "_far.glb"):
            shutil.copyfile(os.path.join(src, m + suffix), os.path.join(out, m + suffix))
        stem = os.path.join(src, m)
        dst = os.path.join(out, m)
        base = Image.open(stem + "_base.png")
        size = base.size[0]
        pack_textures.write(dst + "_base.tex", base, pack_textures.SRGB)
        pack_textures.write(dst + "_normal.tex", Image.open(stem + "_normal.png").resize((size // 2, size // 2), Image.LANCZOS),
                            pack_textures.LINEAR, normal=True)
        pack_textures.write(dst + "_orm.tex", Image.open(stem + "_orm.png").resize((max(4, size // 4), max(4, size // 4)), Image.LANCZOS),
                            pack_textures.LINEAR)
        print(f"installed {m}: {info['tris']} triangles, textures {size}")
    lines = [
        "package com.scrollrevise.app.planet",
        "",
        "/** Each building model's footprint (metres, x east and y north of where it's placed), from tools/models/install_planet_models.py. */",
        "object ModelFoot {",
        "    val of: Map<String, Foot> = mapOf(",
    ]
    for m, i in sorted(feet.items()):
        lines.append(f'        "{m}" to Foot({i["x0"]:.1f}, {i["x1"]:.1f}, {i["y0"]:.1f}, {i["y1"]:.1f}),')
    lines += ["    )", "}", ""]
    with open(os.path.join(APP, "java", "com", "scrollrevise", "app", "planet", "ModelFoot.kt"), "w") as f:
        f.write("\n".join(lines))
    print("footprints for", len(feet), "models")


if __name__ == "__main__":
    main()
