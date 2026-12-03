"""Reactor core building (docs/planet/17-buildings-by-component.md, Fission Reactor).

A heavy octagonal drum that holds a reactor: a printed plinth with a chamfered top; thick walls that batter
slightly inward, clad in armour panels with flush seams; a tapering buttress at every corner; a dark band and
cornice at the eaves; a faceted roof rising to a crown ring with a bolted top hatch (for refuelling), two vent
stacks and a beacon. Two faces carry the coolant loop penetrations (heavy flanged sleeves); one carries a shielded
plug door deep in a recess with guide rails and a lamp; instrument boxes and status lights.

Local frame: the drum is centred on the origin; face k faces outward at angle k * 45 degrees (face 6 faces -y).
"""
import math

from mathutils import Vector

import real as R
import fittings as F

R0 = 7.0            # apothem at the foot of the wall
ZP = 1.2            # top of the plinth
ZE = 10.0           # eaves
BATTER = 0.35       # inward lean of the wall over its height
ZC = 12.6           # crown
RC = 2.6            # crown ring radius


def FOOT(**_):
    e = R0 + 2.4
    return (-e, e, -e, e)


VIEWS = {
    "day": ((22.0, -26.0, 6.0), (0.0, 0.0, 6.0), 26, False),
    "night": ((22.0, -26.0, 6.0), (0.0, 0.0, 6.0), 26, True),
    "door": ((3.5, -15.5, 2.4), (0.0, -7.0, 3.0), 28, False),
    "roof": ((12.0, -14.0, 18.0), (0.0, 0.0, 11.5), 28, False),
}


def octo(ap, z):
    """The octagon with apothem `ap` at height z, corners between the faces."""
    Rc = ap / math.cos(math.pi / 8)
    return [Vector((Rc * math.cos((k - 0.5) * math.pi / 4), Rc * math.sin((k - 0.5) * math.pi / 4), z)) for k in range(8)]


def face_frame(k, ap, z):
    """A frame on face k at height z: x along the face (anticlockwise), y outward, z up."""
    a = k * math.pi / 4
    n = Vector((math.cos(a), math.sin(a), 0))
    t = Vector((-n.y, n.x, 0))
    return R.frame_matrix(n * ap + Vector((0, 0, z)), t, n, Vector((0, 0, 1)))


def build(M, loops=(0, 2), door=6):
    # plinth
    R.extrude("plinth", [(p.x, p.y) for p in octo(R0 + 1.3, 0.0)], -0.4, ZP - 0.2, M["printed"], axis="z", bev=0.03)
    R.extrude("plinth_top", [(p.x, p.y) for p in octo(R0 + 1.1, 0.0)], ZP - 0.2, ZP, M["sinter"], axis="z", bev=0.04)
    # walls: a lofted octagon from the foot to the eaves, leaning in
    import bmesh
    bm = bmesh.new()
    lo = [bm.verts.new(p) for p in octo(R0, ZP)]
    hi = [bm.verts.new(p) for p in octo(R0 - BATTER, ZE)]
    for i in range(8):
        j = (i + 1) % 8
        bm.faces.new((lo[i], lo[j], hi[j], hi[i]))
    bm.faces.new(hi)
    bm.faces.new(lo[::-1])
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces[:])
    w = R.from_bm("walls", bm, M["armour"], smooth=False)
    R.bevel(w, 0.03, 2)
    # door recess cut into the wall
    if door is not None:
        a = door * math.pi / 4
        n = Vector((math.cos(a), math.sin(a), 0))
        t = Vector((-n.y, n.x, 0))
        c = n * R0
        pts = [c + t * s + n * d + Vector((0, 0, z)) for s in (-1.9, 1.9) for d in (-1.2, 0.8) for z in (ZP, ZP + 4.6)]
        R.cutter("wall_cut", "door", pts)
        R.cut(w, "wall_cut")
    # eaves band and cornice
    ring_lo = octo(R0 - BATTER + 0.02, ZE - 0.9)
    R.extrude("band", [(p.x, p.y) for p in octo(R0 - BATTER + 0.04, 0)], ZE - 0.9, ZE - 0.3, M["dark"], axis="z", bev=0.01)
    R.extrude("cornice", [(p.x, p.y) for p in octo(R0 - BATTER + 0.25, 0)], ZE - 0.3, ZE, M["pier"], axis="z", bev=0.02)
    del ring_lo
    # roof facets up to the crown ring
    bm = bmesh.new()
    e = [bm.verts.new(p) for p in octo(R0 - BATTER + 0.1, ZE)]
    c = [bm.verts.new(p) for p in octo(RC, ZC)]
    for i in range(8):
        j = (i + 1) % 8
        bm.faces.new((e[i], e[j], c[j], c[i]))
    bm.faces.new(c)
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces[:])
    rf = R.from_bm("roof", bm, M["roof"], smooth=False)
    R.bevel(rf, 0.02, 2)
    # buttresses at the corners
    for i, p in enumerate(octo(R0, 0)):
        out = Vector((p.x, p.y, 0)).normalized()
        sd = Vector((-out.y, out.x, 0))
        base = p + out * 0.0
        pts = []
        for (d, z) in ((-0.3, ZP), (1.9, ZP), (0.35, ZE - 1.6), (-0.3, ZE - 1.0)):
            for s in (-0.38, 0.38):
                q = base + out * d + sd * s * (1.0 if z < 3 else 0.8) + Vector((0, 0, z))
                q -= out * (BATTER * (z - ZP) / (ZE - ZP))
                pts.append(q)
        R.hull(f"butt{i}", pts, M["pier"], bev=0.03)
        R.hull(f"bcap{i}", [q + Vector((0, 0, 0.0)) for q in pts if q.z > ZE - 2.0] +
               [q + Vector((0, 0, 0.12)) for q in pts if q.z > ZE - 2.0], M["dark"], bev=0.01)
    # crown: hatch drum, bolts, vent stacks, beacon
    R.cyl("crown", (0, 0, ZC - 0.05), (0, 0, ZC + 0.7), RC - 0.3, M["tank"], verts=48, bev=0.02)
    R.cyl("hatch", (0, 0, ZC + 0.7), (0, 0, ZC + 0.95), RC - 0.55, M["dark"], verts=48, bev=0.02)
    for i in range(24):
        a = 2 * math.pi * i / 24
        R.bolt(f"hb{i}", (math.cos(a) * (RC - 0.72), math.sin(a) * (RC - 0.72), ZC + 0.95), (0, 0, 1), M, size=0.04)
    for k, a in enumerate((0.6, 3.7)):
        b = Vector((math.cos(a) * (RC + 1.6), math.sin(a) * (RC + 1.6), 0))
        zb = ZE + (ZC - ZE) * (1 - (RC + 1.6 - RC) / (R0 - BATTER - RC))
        R.cyl(f"vs{k}", b + Vector((0, 0, zb - 0.3)), b + Vector((0, 0, ZC + 2.6)), 0.28, M["tank"], verts=24, bev=0.01)
        R.cyl(f"vsc{k}", b + Vector((0, 0, ZC + 2.6)), b + Vector((0, 0, ZC + 2.75)), 0.36, M["dark"], verts=24, bev=0.01)
        R.cyl(f"vsb{k}", b + Vector((0, 0, zb - 0.3)), b + Vector((0, 0, zb + 0.25)), 0.4, M["dark"], verts=24, bev=0.01)
    F.beacon("beacon", (RC - 0.4, 0.0, ZC + 0.7), M, size=1.8)
    # coolant loop penetrations
    for k in loops:
        with R.group(f"pen{k}", matrix=face_frame(k, R0 - BATTER * 0.25, ZP + 2.6)):
            for x in (-1.4, 1.4):
                R.cyl(f"sl{k}{x}", (x, -0.3, 0), (x, 0.55, 0), 0.55, M["dark"], verts=32, bev=0.02)
                R.cyl(f"fl{k}{x}", (x, 0.55, 0), (x, 0.7, 0), 0.75, M["truss"], verts=32, bev=0.01)
                for i in range(12):
                    a = 2 * math.pi * i / 12
                    R.bolt(f"pb{k}{x}{i}", (x + 0.66 * math.cos(a), 0.7, 0.66 * math.sin(a)), (0, 1, 0), M, size=0.03)
                R.cyl(f"pp{k}{x}", (x, 0.7, 0), (x, 1.6, 0), 0.34, M["blanket"], verts=28)
            F.junction_box(f"ib{k}", -0.35, 0.35, 1.6, 2.4, 0.02, M, outward=1)
    # the shielded plug door
    if door is not None:
        with R.group("door", matrix=face_frame(door, R0, ZP)):
            R.box("dback", -1.9, 1.9, -1.2, -1.0, 0.0, 4.6, M["recess_wall"], bev=0.01)
            for x in (-1.9, 1.9):
                R.box(f"dside{x}", x - 0.05 if x < 0 else x - 0.15, x + 0.15 if x < 0 else x + 0.05, -1.2, 0.8, 0.0, 4.6, M["recess_wall"], bev=0.01)
            R.box("dhead", -1.9, 1.9, -1.2, 0.8, 4.45, 4.6, M["dark"], bev=0.01)
            R.box("plug", -1.45, 1.45, -1.0, -0.45, 0.05, 3.9, M["armour"], bev=0.03)
            for x in (-1.6, 1.6):
                R.box(f"rail{x}", x - 0.08, x + 0.08, -0.95, -0.4, 0.0, 4.4, M["truss"], bev=0.006)
            for z in (0.9, 2.0, 3.1):
                R.box(f"pband{z}", -1.42, 1.42, -0.46, -0.42, z, z + 0.12, M["dark"], bev=0.006)
            R.box("sill", -1.9, 1.9, -1.2, 0.8, -0.05, 0.05, M["steel"], bev=0.006)
            R.box("dstrip", -1.4, 1.4, -0.43, -0.41, 3.95, 3.99, M["strip"], bev=0.0)
            F.floodlamp("dlamp", (0.0, 0.95, 4.9), (0, 0.5, -0.85), M, energy=500)
            R.box("dlampb", -0.05, 0.05, 0.75, 0.95, 4.75, 4.85, M["dark"], bev=0.004)
    # instrument boxes and status lights on the other faces
    for k in range(8):
        if k in loops or k == door:
            continue
        with R.group(f"inst{k}", matrix=face_frame(k, R0 - BATTER * 0.2, ZP + 1.2)):
            F.junction_box(f"jb{k}", -0.3, 0.3, 0.0, 0.7, 0.02, M, outward=1)
            R.box(f"stl{k}", -0.6, 0.6, 0.02, 0.05, 5.6, 5.64, M["status"], bev=0.0)
