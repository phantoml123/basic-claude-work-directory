"""Parametric spring-loaded pen holder for a Creality K1C toolhead.
Generates pen_holder_body.stl and pen_holder_cap.stl (both print upright, no supports).
All dimensions in mm. Edit the PARAMETERS block, then: python3 make_pen_mount.py
Requires: pip install numpy trimesh manifold3d
"""
import numpy as np, trimesh
from trimesh.creation import cylinder, box, revolve

from params import *

R   = pen_bore_d/2 + wall
T   = pen_len - tip_protrusion + (spring_free - spring_preload) + cap_plug_len
body_z0 = -tip_below_nozzle + tip_protrusion      # body bottom z (nozzle frame) = +1.0
cx, cy = SIDE*pen_x, pen_y

def cyl(r, z0, z1, x=0, y=0, sections=96):
    c = cylinder(radius=r, height=z1-z0, sections=sections); c.apply_translation([x, y, (z0+z1)/2]); return c
def xcyl(r, x0, x1, y, z):
    c = cylinder(radius=r, height=abs(x1-x0), sections=48)
    c.apply_transform(trimesh.transformations.rotation_matrix(np.pi/2, [0,1,0])); c.apply_translation([(x0+x1)/2, y, z]); return c
def bx(x0,x1,y0,y1,z0,z1):
    b = box(extents=[abs(x1-x0), y1-y0, z1-z0]); b.apply_translation([(x0+x1)/2,(y0+y1)/2,(z0+z1)/2]); return b
def xtear(r, x0, x1, y, z):
    """horizontal (X-axis) hole with a 45deg teardrop roof so it prints without support"""
    d = box(extents=[abs(x1-x0), 2*r, 2*r])
    d.apply_transform(trimesh.transformations.rotation_matrix(np.pi/4, [1,0,0])); d.apply_translation([(x0+x1)/2, y, z])
    return union([xcyl(r, x0, x1, y, z), d])
def xpoly(pts, x0, x1):
    """extrude a (y,z) polygon along X from x0 to x1"""
    from shapely.geometry import Polygon
    m = trimesh.creation.extrude_polygon(Polygon(pts), abs(x1-x0))   # polygon in XY, extruded along +Z
    m.apply_transform(np.array([[0,0,1,0],[1,0,0,0],[0,1,0,0],[0,0,0,1.]]))   # (px,py,pz)->(x=pz,y=px,z=py)
    m.apply_translation([min(x0,x1),0,0]); return m
union = lambda L: trimesh.boolean.union(L, engine="manifold")
diff  = lambda a,*b: trimesh.boolean.difference([a,*b], engine="manifold")

xi = SIDE*(wall_x+gap); xo = SIDE*(wall_x+gap+plate_t)       # plate inner / outer face x
# plate outline in (y,z): flat top, lower corners cut at 45 deg so nothing overhangs more than 45 deg
sy0, sy1 = cy-R*0.55, cy+R*0.55
zr = plate_z0 - (plate_y1 - sy1)           # where the rear 45deg slope would hit the spine
plate_profile = [(plate_y0, plate_z1), (plate_y1, plate_z1), (plate_y1, plate_z0),
                 (sy1 + (plate_z0 - max(zr, body_z0)) , max(zr, body_z0)) if False else (plate_y1-(plate_z0-body_z0), body_z0),
                 (sy0, body_z0), (sy0, plate_z0-(sy0-plate_y0)), (plate_y0, plate_z0)]
solid = union([
    cyl(R, body_z0, body_z0+T, cx, cy),                                           # pen sleeve
    xpoly(plate_profile, xi, xo),                                                  # plate with 45deg gussets (no support)
    bx(xi, cx, cy-R*0.55, cy+R*0.55, body_z0, plate_z1),                           # spine: plate -> sleeve, down to sleeve base
    xcyl(boss_d/2, xi, xi-SIDE*boss_h, screw_y, screw_z),                          # boss into stock screw recess
])
rb, rs = pen_bore_d/2, seat_hole_d/2
cone_h = rb - rs
prof = [(0,-1),(rs,-1),(rs,lip_flat),(rb,lip_flat+cone_h),(rb,T+1),(0,T+1)]
bore = revolve(np.array(prof), sections=96); bore.apply_translation([cx, cy, body_z0])
cuts = [bore, xtear(pin_d/2+0.1, cx-2*R, cx+2*R, cy, body_z0+T-7),
        xtear(1.7, xi-SIDE*(boss_h+1), xo+SIDE*1, screw_y, screw_z),                # M3 clearance through plate+boss
        xtear(head_d/2, xo-SIDE*head_depth, xo+SIDE*1, screw_y, screw_z)]           # screw-head counterbore
body = diff(solid, *cuts)
body.apply_translation([0,0,-body_z0])      # print frame: sleeve bottom at z=0
body.export("pen_holder_body.stl")

# ---------------- cap (printed flange-down) ----------------
fl = 4.0
cap = union([
    cyl(R, 0, fl, 0, 0),                                        # flange sits on top of tube
    cyl(rb-0.25, fl, fl+cap_plug_len, 0, 0),                    # plug slides into bore
    cyl(cap_boss_d/2, fl+cap_plug_len, fl+cap_plug_len+4, 0, 0) # spring centring boss
])
cap = diff(cap, xtear(pin_d/2+0.1, -2*R, 2*R, 0, fl+7))
cap.export("pen_holder_cap.stl")

for n,m in (("body",body),("cap",cap)):
    print(n, "watertight:", m.is_watertight, "bbox mm:", np.round(m.extents,1), "vol cm3:", round(m.volume/1000,1))
print(f"tube height {T:.1f} mm; spring OD {spring_od} vs bore {pen_bore_d} ok:", spring_od < pen_bore_d-0.5)

for n,m in (("body",body),("cap",cap)):
    nz=m.face_normals[:,2]; zmin=m.bounds[0][2]
    bad=(nz<-0.72)&(m.triangles_center[:,2]>zmin+0.3)
    print(f"{n}: area overhanging >45deg (needs support): {m.area_faces[bad].sum():.1f} mm2")
