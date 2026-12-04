"""Render one component close up for checking (docs/planet/17-buildings-by-component.md).

    <venv>/bin/python tools/models/preview.py comp_tank OUT_DIR [--quick] [--only day,night] [--opts '{"height": 12}']

The component module provides build(M, **opts), FOOT (x0, x1, y0, y1) for levelling the ground, and VIEWS
{name: (camera, target, lens, night)}.
"""
import importlib
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import bpy  # noqa: E402,F401

import real as R  # noqa: E402
import palette  # noqa: E402
import scene  # noqa: E402


def main():
    argv = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else sys.argv[1:]
    name, rest = argv[0], argv[1:]
    a = scene.args(rest, extra=[("--opts", dict(default="{}"))])
    mod = importlib.import_module(name)
    opts = json.loads(a.opts)
    R.reset()
    M = palette.materials()
    R.world_black()
    with R.group(name):
        mod.build(M, **opts)
    if hasattr(mod, "backdrop"):
        mod.backdrop(M)
    foot = mod.FOOT(**opts) if callable(mod.FOOT) else mod.FOOT
    scene.stage(M, [foot], extent=getattr(mod, "EXTENT", 40.0))
    views = mod.VIEWS(**opts) if callable(mod.VIEWS) else mod.VIEWS
    scene.shoot(views, a)


if __name__ == "__main__":
    main()
