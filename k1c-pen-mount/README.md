# K1C spring-loaded pen holder

Files: `pen_holder_body.stl`, `pen_holder_cap.stl`, generator `make_pen_mount.py` (edit parameters, rerun).

**Print:** both parts upright as exported, PETG or PLA, 0.2 mm, 4 walls, 20% infill, no supports. Body is 179 mm tall: use a brim.

**Assemble:** pen nose drops in from the top and seats on the 45° cone at the bottom. Drop the pen spring on the back of the pen,
push the cap in (its small boss goes inside the spring), and lock it with a ~25 mm piece of 1.75 mm filament through the cross hole.
Spring is compressed ~3 mm at rest; pen can retract up into the spring, so the tip yields instead of tearing the paper.

**Mounting (UNVERIFIED for K1C):** the wing has two vertical M3 slots (30 mm apart, +-7 mm height adjust). I don't have the K1C
toolhead's hole pattern, so measure and edit `slot_dx`, `wing_*`, or re-orient before printing. Test-print the wing alone first.

**Tuning:** pen OD, tip protrusion, spring length are parameters. Set the pen tip ~5-8 mm below the nozzle tip at rest.
The pen sits in front of the nozzle (-Y), so offset your G-code/plotter origin by that distance.
