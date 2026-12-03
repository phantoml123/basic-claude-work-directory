"""Cabinet canopy (docs/planet/17-buildings-by-component.md, Battery).

Steel portals over a row of battery cabinets: I-beam columns on base plates and printed pads, a haunched beam
across each pair, longitudinal ties and knee braces; on top, a shade roof of dark panels that keeps the Sun off
the cabinets; cable trays hung under the beams along the row, with drops to each cabinet; a downlight under the
roof in every bay.

Local frame: the row runs along x from -length/2 to length/2; the cabinets stand under it centred on y = 0.
"""
import math

from mathutils import Vector

import real as R

HW = 2.0        # half-width between the column lines
ZB = 4.3        # underside of the portal beams


def FOOT(length=26.0, **_):
    return (-length / 2 - 0.6, length / 2 + 0.6, -HW - 0.6, HW + 0.6)


def VIEWS(length=26.0, **_):
    return {"day": ((length * 0.55, -12.0, 3.0), (0.0, 0.0, 3.0), 26, False),
            "night": ((length * 0.55, -12.0, 3.0), (0.0, 0.0, 3.0), 26, True),
            "under": ((3.0, -1.4, 1.7), (-3.0, 0.6, 3.8), 26, False)}


def build(M, length=26.0, bays=4, drops=()):
    xs = [-length / 2 + length * k / bays for k in range(bays + 1)]
    sec = R.ibeam_section(0.3, 0.2, 0.018, 0.011)
    for k, x in enumerate(xs):
        for sy in (-1, 1):
            y = sy * HW
            R.sweep(f"col{k}{sy}", sec, Vector((x, y, 0.05)), Vector((x, y, ZB + 0.32)), M["truss"], up=(0, 1, 0), bev=0.004, seg=1)
            R.box(f"bp{k}{sy}", x - 0.25, x + 0.25, y - 0.25, y + 0.25, 0.0, 0.05, M["truss"], bev=0.005)
            R.box(f"pd{k}{sy}", x - 0.4, x + 0.4, y - 0.4, y + 0.4, -0.25, 0.0, M["printed"], bev=0.012)
            for dx in (-0.17, 0.17):
                for dy in (-0.17, 0.17):
                    R.bolt(f"ab{k}{sy}{dx}{dy}", (x + dx, y + dy, 0.05), (0, 0, 1), M, size=0.02)
            # knee brace from column to beam
            R.cyl(f"kb{k}{sy}", Vector((x, y, ZB - 0.9)), Vector((x, y - sy * 0.9, ZB + 0.02)), 0.045, M["galv"], verts=10)
        R.sweep(f"beam{k}", sec, Vector((x, -HW - 0.3, ZB + 0.15)), Vector((x, HW + 0.3, ZB + 0.15)), M["truss"], bev=0.004, seg=1)
    # longitudinal ties and the shade roof
    for sy in (-1, 1):
        R.sweep(f"tie{sy}", R.ibeam_section(0.22, 0.14, 0.014, 0.009), Vector((xs[0] - 0.3, sy * HW, ZB + 0.19)),
                Vector((xs[-1] + 0.3, sy * HW, ZB + 0.19)), M["truss"], bev=0.004, seg=1)
    for k in range(bays):
        R.cyl(f"xb{k}a", Vector((xs[k], -HW, ZB + 0.3)), Vector((xs[k + 1], HW, ZB + 0.3)), 0.022, M["galv"], verts=8)
        R.cyl(f"xb{k}b", Vector((xs[k], HW, ZB + 0.3)), Vector((xs[k + 1], -HW, ZB + 0.3)), 0.022, M["galv"], verts=8)
    n = int(length / 1.5)
    for i in range(n):
        a = xs[0] - 0.4 + (length + 0.8) * i / n
        b = xs[0] - 0.4 + (length + 0.8) * (i + 1) / n - 0.02
        R.hull(f"roof{i}", [Vector((x, y, ZB + 0.31 + 0.05 * (y + HW + 0.6) / (2 * HW + 1.2) + zz)) for x in (a, b) for y in (-HW - 0.6, HW + 0.6)
                            for zz in (0.0, 0.035)], M["roof"], bev=0.006, seg=1)
    # cable tray under the beams, with drops
    yt = -HW + 0.7
    R.box("tray", xs[0], xs[-1], yt - 0.2, yt + 0.2, ZB - 0.45, ZB - 0.43, M["truss"], bev=0.003, seg=1)
    for sg in (-1, 1):
        R.box(f"trs{sg}", xs[0], xs[-1], yt + sg * 0.2 - 0.006, yt + sg * 0.2 + 0.006, ZB - 0.45, ZB - 0.33, M["truss"], bev=0.002, seg=1)
    for k in range(3):
        R.cyl(f"trc{k}", Vector((xs[0], yt - 0.1 + k * 0.1, ZB - 0.4)), Vector((xs[-1], yt - 0.1 + k * 0.1, ZB - 0.4)), 0.035, M["rubber"], verts=10)
    for k, x in enumerate(xs):
        for sg in (-1, 1):
            R.cyl(f"hang{k}{sg}", Vector((x, yt + sg * 0.22, ZB - 0.45)), Vector((x, yt + sg * 0.22, ZB)), 0.012, M["steel"], verts=6)
    for j, (x, z) in enumerate(drops):
        R.tube(f"drop{j}", [Vector((x, yt, ZB - 0.4)), Vector((x, yt - 0.25, ZB - 0.6)), Vector((x, yt - 0.25, z))], 0.04, M["rubber"], bend=0.2)
    # downlights
    for k in range(bays):
        x = (xs[k] + xs[k + 1]) / 2
        R.cyl(f"dl{k}", Vector((x, 0.4, ZB + 0.3)), Vector((x, 0.4, ZB + 0.16)), 0.2, M["dark"], verts=20, bev=0.01)
        R.cyl(f"dle{k}", Vector((x, 0.4, ZB + 0.16)), Vector((x, 0.4, ZB + 0.15)), 0.16, M["downlight"], verts=20)
        R.spot(f"dls{k}", (x, 0.4, ZB + 0.12), (0, 0, -1), 700, size_deg=120, blend=0.7, radius=0.15, colour=(1.0, 0.97, 0.92))
