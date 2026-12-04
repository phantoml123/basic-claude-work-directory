"""Robot arm (docs/planet/17-buildings-by-component.md, Assembler).

A heavy six-axis industrial arm on a pedestal: a printed plinth and steel pedestal; a turret with its motor; the
upper arm and forearm in cast housings with dark joint covers and motors at each joint; a hose and cable loop
along the arm; a wrist and a two-finger gripper; a status light on the turret.

Local frame: the arm stands on the origin, reaching toward +x.
"""
import math

from mathutils import Matrix, Vector

import real as R


def FOOT(**_):
    return (-1.5, 1.5, -1.5, 1.5)


VIEWS = {
    "day": ((5.5, -6.5, 2.8), (1.0, 0.0, 2.2), 28, False),
    "night": ((5.5, -6.5, 2.8), (1.0, 0.0, 2.2), 28, True),
}


def link(name, a, b, w, h, M, mat="armour"):
    d = (b - a)
    ln = d.length
    q = d.normalized().to_track_quat("X", "Z")
    mtx = Matrix.Translation(a) @ q.to_matrix().to_4x4()
    o = R.rbox(name, 0.0, ln, -w / 2, w / 2, -h / 2, h / 2, M[mat], radius=min(w, h) * 0.3, seg=4)
    o.matrix_world = mtx
    return o


def build(M, turn=20.0, shoulder=40.0, elbow=-70.0):
    R.cyl("plinth", (0, 0, -0.3), (0, 0, 0.3), 1.1, M["printed"], verts=8, bev=0.03)
    R.cyl("ped", (0, 0, 0.3), (0, 0, 1.2), 0.55, M["truss"], verts=24, bev=0.02)
    R.cyl("pedfl", (0, 0, 0.3), (0, 0, 0.4), 0.75, M["dark"], verts=24, bev=0.01)
    for k in range(8):
        a = 2 * math.pi * k / 8
        R.bolt(f"pb{k}", (0.65 * math.cos(a), 0.65 * math.sin(a), 0.4), (0, 0, 1), M, size=0.03)
    t = math.radians(turn)
    fwd = Vector((math.cos(t), math.sin(t), 0))
    side = Vector((-fwd.y, fwd.x, 0))
    R.cyl("turret", (0, 0, 1.2), (0, 0, 1.75), 0.62, M["armour"], verts=32, bev=0.04)
    R.cyl("tmot", Vector((0, 0, 1.4)) - fwd * 0.55, Vector((0, 0, 1.4)) - fwd * 0.95, 0.2, M["dark"], verts=18, bev=0.01)
    sh = Vector((0, 0, 2.1)) + fwd * 0.15
    R.hull("shoulder_house", [Vector((0, 0, 1.75)) + side * s + fwd * f + Vector((0, 0, z)) for s in (-0.5, 0.5) for f in (-0.35, 0.45) for z in (0.0, 0.7)],
           M["armour"], bev=0.06)
    R.cyl("shaxle", sh - side * 0.62, sh + side * 0.62, 0.32, M["dark"], verts=24, bev=0.02)
    R.cyl("shmot", sh + side * 0.62, sh + side * 0.95, 0.2, M["dark"], verts=18, bev=0.01)
    a1 = math.radians(shoulder)
    up = (fwd * math.cos(a1) + Vector((0, 0, 1)) * math.sin(a1)).normalized()
    el = sh + up * 2.2
    link("upper", sh, el, 0.55, 0.42, M)
    R.cyl("elaxle", el - side * 0.42, el + side * 0.42, 0.27, M["dark"], verts=24, bev=0.02)
    R.cyl("elmot", el - side * 0.42, el - side * 0.72, 0.17, M["dark"], verts=18, bev=0.01)
    a2 = a1 + math.radians(elbow)
    fdir = (fwd * math.cos(a2) + Vector((0, 0, 1)) * math.sin(a2)).normalized()
    wr = el + fdir * 1.9
    link("fore", el, wr, 0.4, 0.34, M)
    R.cyl("wrist", wr, wr + fdir * 0.3, 0.18, M["dark"], verts=18, bev=0.01)
    R.cyl("flange", wr + fdir * 0.3, wr + fdir * 0.36, 0.2, M["truss"], verts=18, bev=0.005)
    g = wr + fdir * 0.36
    R.box("gbody", -0.12, 0.12, -0.18, 0.18, -0.12, 0.12, M["dark"], bev=0.02).location = g + fdir * 0.12
    for s in (-1, 1):
        p = g + fdir * 0.22 + side * (s * 0.12)
        R.hull(f"finger{s}", [p + fdir * f + side * w + Vector((0, 0, z)) for f in (0.0, 0.35) for w in (-0.03, 0.03) for z in (-0.06, 0.06)], M["steel"], bev=0.01)
    R.tube("hose", [Vector((0, 0, 1.6)) - fwd * 0.4 + side * 0.4, sh + side * 0.55 + Vector((0, 0, 0.4)), el + side * 0.35 + Vector((0, 0, 0.35)),
                    wr - fdir * 0.4 + side * 0.25], 0.05, M["rubber"], bend=0.5)
    R.sphere("stat", 0.05, Vector((0, 0, 1.75)) - fwd * 0.45 + side * 0.35, M["status"], segs=10)
