#!/usr/bin/env python3
"""Draws the looping animated diagrams (GIFs) used by the built-in revision packs.

Run from the scroll-revise folder:

    python3 tools/make_diagrams.py              # all of them
    python3 tools/make_diagrams.py osmosis tcpip # just some
    python3 tools/make_diagrams.py --list        # names

Needs Pillow (and the Inter font, falling back to DejaVu). Writes
app/src/main/assets/packs/images/<name>.gif. The drawings live in diagrams_cs.py,
diagrams_physics.py and diagrams_maths.py; shared helpers are in diagramkit.py.
Check results with tools/render_sheet.py, which puts sample frames side by side.
"""
import os
import sys

import diagrams_cs
import diagrams_maths
import diagrams_physics
from diagramkit import save

DIAGRAMS = {**diagrams_cs.DIAGRAMS, **diagrams_physics.DIAGRAMS, **diagrams_maths.DIAGRAMS}


def main():
    args = sys.argv[1:]
    if args == ["--list"]:
        print("\n".join(sorted(DIAGRAMS)))
        return
    names = args or list(DIAGRAMS)
    unknown = [n for n in names if n not in DIAGRAMS]
    if unknown:
        sys.exit(f"Unknown diagram(s): {', '.join(unknown)}. Use --list to see the names.")
    total = 0
    for name in names:
        frames, ms, start_at = DIAGRAMS[name]()
        path = save(name, frames, ms, start_at=start_at)
        kb = os.path.getsize(path) // 1024
        total += kb
        print(f"{name:20s} {len(frames):3d} frames {kb:5d} KB")
    print(f"{len(names)} diagrams, {total} KB")


if __name__ == "__main__":
    main()
