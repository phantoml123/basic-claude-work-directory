"""The shared colours and materials of every building (docs/planet/14-art-direction.md, "Materials and colour").

    M = palette.materials()
    R.box("x", ..., M["wall"])

Materials are made the first time they're asked for, so a component can use any of them without the others being
built. Mid and dark greys; nothing white; no orange anywhere: glows are cool white, cyan or green.
"""
import real as R

G = dict(ground=0.0)

MAKERS = {
    # cladding
    "wall": lambda: R.paint("wall", "#5d6064", rough=0.55, seam=(1.25, 0.78), **G),
    "pier": lambda: R.paint("pier", "#505357", rough=0.5, chip="#7d8186", **G),
    "slope": lambda: R.paint("slope", "#63666a", rough=0.5, seam=(1.25, 0.9), **G),
    "dormer": lambda: R.paint("dormer", "#55585c", rough=0.5, **G),
    "skirt": lambda: R.paint("skirt", "#3c3f42", rough=0.6, seam=(1.25, 0.8), chip="#6d7176", **G),
    "dark": lambda: R.paint("dark", "#26292c", rough=0.45, chip="#7a7f84", chip_metal=0.9, mottle=0.03, **G),
    "recess_wall": lambda: R.paint("recess_wall", "#2a2d30", rough=0.6, seam=(1.25, 0.875), **G),
    "upper": lambda: R.paint("upper", "#686b6f", rough=0.5, seam=(1.25, 0.62), **G),
    "shaft": lambda: R.paint("shaft", "#64676b", rough=0.5, seam=(2.5, 2.0), **G),
    "pad": lambda: R.paint("pad", "#4a4844", rough=0.85, seam=(6.0, 6.0), chip="#5a5854", mottle=0.12, dust=1.6, **G),
    "marking": lambda: R.paint("marking", "#7c7e80", rough=0.8, mottle=0.15, dust=1.4, **G),
    "roof": lambda: R.paint("roof", "#4c4f53", rough=0.65, seam=(2.5, 1.25), **G),
    "truss": lambda: R.paint("truss", "#404346", rough=0.45, chip="#8a9095", chip_metal=0.9, metal=0.2, **G),
    "armour": lambda: R.paint("armour", "#585b5f", rough=0.55, seam=(1.4, 1.1), chip="#7d8186", **G),
    "tank": lambda: R.paint("tank", "#5a5d61", rough=0.45, seam=(1.6, 1.2), chip="#8a8f94", chip_metal=0.9, **G),
    "blanket": lambda: R.paint("blanket", "#2f3133", rough=0.85, seam=(0.6, 0.6), mottle=0.08, chip="#3a3c3e", **G),
    "frosted": lambda: R.frosted(),
    "frosted_ring": lambda: R.frosted("frosted_ring", colour="#4f4b47", reach=1.2),
    "frosted_tip": lambda: R.frosted("frosted_tip", colour="#5a5d61", reach=3.0, above=20.0),
    "rocket": lambda: R.paint("rocket", "#5b5e62", rough=0.46, chip="#9aa0a5", chip_metal=0.9, mottle=0.04, **G),
    # metals and plain finishes
    "grate": lambda: R.plain("grate", "#26282a", rough=0.6, metal=0.5, bump=0.3),
    "steel": lambda: R.steel(),
    "galv": lambda: R.steel("galv", colour="#7a7e82", rough=0.52),
    "alu": lambda: R.plain("alu", "#c9ccce", rough=0.18, metal=1.0),
    "machined": lambda: R.plain("machined", "#6c7074", rough=0.32, metal=1.0, bump=0.05),
    "chrome": lambda: R.plain("chrome", "#d8dadc", rough=0.08, metal=1.0),
    "fins_hs": lambda: R.plain("fins_hs", "#3a3d41", rough=0.4, metal=0.8),
    "radiator": lambda: R.plain("radiator", "#2b2e31", rough=0.35, metal=0.6, bump=0.15),
    "nozzle": lambda: R.plain("nozzle", "#3b3936", rough=0.35, metal=1.0, bump=0.1),
    "rubber": lambda: R.plain("rubber", "#121314", rough=0.75),
    "black": lambda: R.plain("black", "#121314", rough=0.8),
    "pv": lambda: R.plain("pv", "#0d1218", rough=0.12, metal=0.3),
    "pv_cells": lambda: R.pv(cell=1.0 / 6.0),
    "backsheet": lambda: R.paint("backsheet", "#3b3e42", rough=0.7, mottle=0.04),
    # ground
    "sinter": lambda: R.sinter(colour="#4f4b47"),
    "printed": lambda: R.printed(colour="#555556"),
    "printed_blast": lambda: R.printed("printed_blast", colour="#555556", scorch=True),
    "apron": lambda: R.apron(colour="#4b4b4b"),
    "apron_mark": lambda: R.apron("apron_mark", colour="#636567"),
    "regolith": lambda: R.regolith(colour="#4e4e50"),
    "rock": lambda: R.rock(colour="#58575a"),
    # glass and lights
    "glass": lambda: R.glass(),
    "frost": lambda: R.glass("frost", tint=(0.55, 0.68, 0.66, 1.0), rough=0.35),
    "backlight": lambda: R.emitter("backlight", (0.55, 1.0, 0.9, 1.0), day=0.25, night=2.2, base="#0a0d0c"),
    "led": lambda: R.emitter("led", (1.0, 0.96, 0.9, 1.0), day=0.0, night=40.0, base="#d6d6d0"),
    "red": lambda: R.emitter("red", (1.0, 0.08, 0.05, 1.0), day=1.5, night=12.0, base="#5a0f0c"),
    "status": lambda: R.emitter("status", (0.2, 1.0, 0.75, 1.0), day=2.0, night=3.0, base="#0c2a20"),
    "downlight": lambda: R.emitter("downlight", (1.0, 0.96, 0.9, 1.0), day=0.0, night=25.0, base="#d8d8d4"),
    "strip": lambda: R.emitter("strip", (0.75, 0.95, 1.0, 1.0), day=0.6, night=8.0, base="#1a2226"),
    "edge": lambda: R.emitter("edge", (0.85, 0.95, 1.0, 1.0), day=0.8, night=18.0, base="#20262a"),
    "glow": lambda: R.emitter("glow", (0.7, 0.9, 1.0, 1.0), day=6.0, night=14.0, base="#1c2830"),
}


class Materials(dict):
    def __missing__(self, key):
        m = MAKERS[key]()
        self[key] = m
        return m


def materials():
    return Materials()
