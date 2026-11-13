# K1/K1C spring-loaded pen holder (fitted to Creality's K1 CAD)

Files: `pen_holder_body.stl`, `pen_holder_cap.stl`, `make_pen_mount.py` (parametric), `render_closeup.png`, `render_full.png`.

## How it mounts
Dimensions come from Creality's K1 assembly STEP (nozzle axis, cover wall at x=+-23.96 mm, stock M3 side screw at
y=-2.2 mm / z=+35.6 mm from nozzle tip, X-carriage extends to x=24.15). The plate lies flat on the toolhead cover's RIGHT side
wall (0.5 mm clear of the carriage) and is held by the **stock M3 side screw that holds the cover**: remove the M3x4,
fit an **M3x10** through the plate instead (head sits in the counterbore). Set `SIDE = -1` in the script for the left side.
Checked against the CAD: touches only the cover wall (intended); 4.7 mm from the blower, 3 mm from the duct; clear of
the X rods (3.6 mm) and belts.

## Pen position
Pen axis is 36 mm to the right and 31.35 mm to the front of the nozzle; pen tip hangs 7 mm below the nozzle tip.
Put those offsets in your G-code (X +36, Y -31.35). Pen reach: you lose ~36 mm at the left edge and ~31 mm at the back of the bed.

## Limits you must know
- Holder is 179 mm tall: **take the lid off** (lid starts ~z+99 mm above nozzle tip; holder reaches z+180).
- The sleeve sticks out 18.5 mm past the carriage on the right: jog slowly to the right limit before running anything.
- Mount point unverified on real hardware. Check fit by printing just the plate (cut at z=45) first.
- Home with the pen removed (nozzle-based Z homing).
