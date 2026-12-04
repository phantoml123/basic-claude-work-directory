"""Fuel cell stack housing (docs/planet/17-buildings-by-component.md, Fuel Cell).

One pressure-rated housing round a fuel cell stack, standing in a row in front of the stack house: a rounded
box on a printed plinth, held by three dark stiffener bands, with a bolted cover plate on its front; hydrogen
and oxygen nozzles on top (flanged, with insulated drops from the headers above); a coolant pair at the side; a
product-water outlet low on the front with a valve; a bus duct from its back into the house; a status strip.

Local frame: the housing is centred on the origin, its cover toward -y; the house wall is toward +y.
"""
from mathutils import Vector

import real as R

W, D, H = 2.0, 1.3, 2.3
Z0 = 0.28


def FOOT(**_):
    return (-1.4, 1.4, -1.2, 1.6)


VIEWS = {
    "day": ((3.6, -4.6, 2.0), (0.0, 0.0, 1.5), 30, False),
    "night": ((3.6, -4.6, 2.0), (0.0, 0.0, 1.5), 30, True),
    "top": ((2.2, -2.6, 4.2), (0.0, 0.0, 2.6), 30, False),
}


def build(M, header_z=None, duct_y=1.4):
    hw, hd = W / 2, D / 2
    zt = Z0 + H
    R.box("plinth", -hw - 0.2, hw + 0.2, -hd - 0.25, hd + 0.2, -0.15, Z0, M["printed"], bev=0.015)
    R.rbox("body", -hw, hw, -hd, hd, Z0, zt, M["armour"], radius=0.22, seg=6)
    for z in (Z0 + 0.35, Z0 + H / 2, zt - 0.35):
        R.rbox(f"band{z:.2f}", -hw - 0.025, hw + 0.025, -hd - 0.025, hd + 0.025, z - 0.07, z + 0.07, M["dark"], radius=0.24, seg=6)
    # bolted cover plate on the front
    R.rbox("cover", -hw + 0.3, hw - 0.3, -hd - 0.035, -hd + 0.01, Z0 + 0.5, zt - 0.5, M["armour"], radius=0.05, seg=3)
    for i in range(7):
        x = -hw + 0.38 + i * (W - 0.76) / 6
        for z in (Z0 + 0.56, zt - 0.56):
            R.bolt(f"cb{i}{z:.2f}", (x, -hd - 0.035, z), (0, -1, 0), M, size=0.018)
    for j in range(5):
        z = Z0 + 0.56 + j * (H - 1.12) / 4
        for x in (-hw + 0.36, hw - 0.36):
            R.bolt(f"cs{j}{x:.2f}", (x, -hd - 0.035, z), (0, -1, 0), M, size=0.018)
    R.box("status", -0.3, 0.3, -hd - 0.042, -hd - 0.035, zt - 0.28, zt - 0.25, M["status"], bev=0.0)
    # nozzles on top, with insulated drops to the headers
    for k, (x, r) in enumerate(((-0.5, 0.09), (0.5, 0.07))):
        p = Vector((x, 0.0, zt))
        R.cyl(f"noz{k}", p - Vector((0, 0, 0.05)), p + Vector((0, 0, 0.25)), r, M["steel"], verts=16)
        R.cyl(f"nzf{k}", p + Vector((0, 0, 0.25)), p + Vector((0, 0, 0.29)), r + 0.07, M["dark"], verts=18, bev=0.004)
        R.cyl(f"nzv{k}", p + Vector((0, 0, 0.29)), p + Vector((0, 0, 0.48)), r + 0.04, M["dark"], verts=16, bev=0.006)
        R.cyl(f"nzw{k}", p + Vector((0, 0, 0.52)), p + Vector((0, 0, 0.55)), 0.13, M["dark"], verts=18, bev=0.004)
        R.cyl(f"nzs{k}", p + Vector((0, 0, 0.48)), p + Vector((0, 0, 0.52)), 0.02, M["steel"], verts=8)
        if header_z is not None:
            R.tube(f"drop{k}", [p + Vector((0, 0, 0.29)), p + Vector((0, -0.12 * (k * 2 - 1), 0.62)), Vector((x, -0.25 + k * 0.5, header_z - 0.15)),
                                Vector((x, -0.25 + k * 0.5, header_z))], r + 0.03, M["blanket"], bend=0.15)
    # coolant pair on the +x side
    for k, z in enumerate((Z0 + 0.6, Z0 + 1.0)):
        p = Vector((hw, 0.2 - k * 0.4, z))
        R.cyl(f"cl{k}", p - Vector((0.05, 0, 0)), p + Vector((0.3, 0, 0)), 0.05, M["steel"], verts=14)
        R.tube(f"clp{k}", [p + Vector((0.3, 0, 0)), p + Vector((0.45, 0, 0)), Vector((hw + 0.45, 0.2 - k * 0.4, 0.15 + k * 0.12)),
                           Vector((hw + 0.75, 0.2 - k * 0.4, 0.15 + k * 0.12))], 0.05, M["blanket"], bend=0.12)
    # product water outlet with a valve
    p = Vector((-hw + 0.45, -hd, Z0 + 0.25))
    R.cyl("wo", p + Vector((0, 0.05, 0)), p + Vector((0, -0.3, 0)), 0.04, M["steel"], verts=12)
    R.cyl("wv", p + Vector((0, -0.3, 0)), p + Vector((0, -0.45, 0)), 0.065, M["dark"], verts=14, bev=0.005)
    R.cyl("wvs", p + Vector((0, -0.38, 0)), p + Vector((0, -0.38, 0.22)), 0.012, M["steel"], verts=6)
    R.cyl("wvh", p + Vector((0, -0.38, 0.22)), p + Vector((0, -0.38, 0.24)), 0.07, M["dark"], verts=16)
    R.tube("wl", [p + Vector((0, -0.45, 0)), p + Vector((0, -0.6, 0)), p + Vector((-0.3, -0.6, -0.3)), p + Vector((-0.75, -0.6, -0.3))], 0.04, M["steel"],
           bend=0.1)
    # bus duct from the back into the house
    R.box("duct", -0.25, 0.25, hd - 0.05, duct_y, Z0 + 1.5, Z0 + 1.82, M["dark"], bev=0.01)
    for y in (hd + 0.25, duct_y - 0.25):
        R.box(f"dsup{y:.2f}", -0.3, 0.3, y - 0.04, y + 0.04, 0.0, Z0 + 1.5, M["truss"], bev=0.004)
        R.box(f"dbnd{y:.2f}", -0.28, 0.28, y - 0.05, y + 0.05, Z0 + 1.48, Z0 + 1.84, M["truss"], bev=0.004)
