"""Building 13, the Storage Silo and Vault, assembled from components (docs/planet/17-buildings-by-component.md).

    <venv>/bin/python tools/models/bld_storage.py OUT_DIR [--quick] [--only day,night,yard,...]

A row of three silos (L12) fed by a covered conveyor (L13) running along their heads on a trestle; stockyard heaps
of regolith and ore between and behind them; the vault for valuable things beside the yard; lamp masts (L7).

Plan: x east, y north.
"""
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import bpy  # noqa: E402,F401
from mathutils import Vector  # noqa: E402

import real as R  # noqa: E402
import palette  # noqa: E402
import scene  # noqa: E402
import comp_silo as SL  # noqa: E402
import comp_conveyor as CV  # noqa: E402
import comp_vault as VT  # noqa: E402
import comp_lamp_mast as LM  # noqa: E402

SILOS = [Vector((x, 8.0, 0.0)) for x in (-10.0, 0.0, 10.0)]
VAULT = Vector((2.0, -14.0, 0.0))


def storage(M):
    rects = []
    for k, p in enumerate(SILOS):
        with R.group(f"silo{k}", loc=tuple(p)):
            SL.build(M, r=3.0, h=9.0, leg=5.5)
        rects.append((p.x - 4.2, p.x + 4.2, p.y - 4.2, p.y + 4.2))
    top = 5.5 + 1.6 + 9.0 + 2.32
    with R.group("feed", loc=(-28.0, 8.0, 0.0)):
        CV.build(M, length=14.0, z0=1.0, z1=top - 1.2, spacing=7.0, head=False)
    with R.group("over", loc=(-14.0, 8.0, 0.0)):
        CV.build(M, length=26.0, z0=top - 1.2, z1=top - 1.2, spacing=10.0, head=True)
    rects.append((-29.0, 13.0, 6.0, 10.0))
    for p in SILOS:
        R.box(f"drop{p.x}", p.x - 0.35, p.x + 0.35, p.y - 0.35, p.y + 0.35, top - 1.9, top - 1.2, M["dark"], bev=0.01)
    with R.group("vault", loc=tuple(VAULT)):
        VT.build(M)
    rects.append((VAULT.x - 12.5, VAULT.x + 14.0, VAULT.y - 7.0, VAULT.y + 7.0))
    for k, (loc, rot) in enumerate((((-20.0, -6.0), 120.0), ((24.0, 2.0), -100.0))):
        with R.group(f"mast{k}", loc=(loc[0], loc[1], 0.0), rot=rot):
            LM.build(M)
        rects.append((loc[0] - 2.0, loc[0] + 2.0, loc[1] - 2.0, loc[1] + 2.0))
    return rects


HEAPS = [(-5.0, 20.0, 5.5, -2.8), (6.0, 21.0, 5.0, -2.4), (-15.0, 19.0, 4.0, -1.8), (16.0, 19.5, 4.2, -2.0), (-5.0, 1.0, 2.2, -0.8)]

VIEWS = {
    "day": ((34.0, -40.0, 14.0), (0.0, 2.0, 5.0), 26, False),
    "night": ((34.0, -40.0, 14.0), (0.0, 2.0, 5.0), 26, True),
    "yard": ((-26.0, 34.0, 7.0), (0.0, 14.0, 4.0), 26, False),
    "vault": ((20.0, -28.0, 4.0), (2.0, -14.0, 2.5), 26, False),
}


def main():
    a = scene.args()
    R.reset()
    M = palette.materials()
    R.world_black()
    rects = storage(M)
    scene.stage(M, rects, extent=80.0, focus=(-35.0, 35.0, -30.0, 35.0), fine=0.15, coarse=0.8, rocks=2500, craters=HEAPS,
                tracks=[((-40.0, -24.0), (40.0, -24.0)), ((20.0, -24.0), (16.0, -14.0))])
    scene.shoot(VIEWS, a)


if __name__ == "__main__":
    main()
