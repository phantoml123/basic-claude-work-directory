"""Question diagrams: check a dg: description (as the app's maths/Diagram.kt reads it) and draw a preview PNG.

    python3 tools/diagrams.py 'graph -1 4 -4 12; plot 2x^2 - 3x; point 1 -1 "P"; tangent 2x^2 - 3x at 1' out.png

See Diagram.kt for the commands. check() raises DiagramError if a description can't be read, so build_packs stops on a
diagram the app couldn't draw.
"""
import math
import re
import sys

from skills import parse


class DiagramError(Exception):
    pass


def _split(spec):
    out, cur, quoted = [], [], False
    for ch in spec:
        if ch == '"':
            quoted = not quoted
        if ch == ";" and not quoted:
            out.append("".join(cur))
            cur = []
        else:
            cur.append(ch)
    out.append("".join(cur))
    return [c.strip() for c in out if c.strip()]


def _tokens(s):
    return re.findall(r'"[^"]*"|\S+', s)


def _num(s):
    e = parse(s)
    if e is None or e.variables():
        raise DiagramError(f"not a number: {s}")
    v = e.ev({})
    if isinstance(v, complex) or math.isnan(v):
        raise DiagramError(f"not a number: {s}")
    return v


def _curve(s):
    e = parse(s)
    if e is None:
        raise DiagramError(f"can't read the curve {s}")
    return e


def read(spec):
    """The diagram as (window, items), as the app reads it. Raises DiagramError if it can't be read."""
    window, items, later = None, [], []
    for cmd in _split(spec):
        word, _, rest = cmd.partition(" ")
        rest = rest.strip()
        try:
            if word in ("graph", "space"):
                t = _tokens(rest)
                window = {"x0": _num(t[0]), "x1": _num(t[1]), "y0": _num(t[2]), "y1": _num(t[3]), "axes": word == "graph",
                          "grid": "grid" in t, "equal": word == "space"}
                if window["x1"] <= window["x0"] or window["y1"] <= window["y0"]:
                    raise DiagramError("the window's ends are the wrong way round")
            elif word == "plot":
                words = rest.split(" ")
                flags = set()
                while words and words[-1] in ("dash", "accent"):
                    flags.add(words.pop())
                items.append(("plot", _curve(" ".join(words)), flags))
            elif word == "point":
                t = _tokens(rest)
                lab = next((x.strip('"') for x in t[2:] if x.startswith('"')), None)
                items.append(("point", _num(t[0]), _num(t[1]), lab, "open" in t))
            elif word in ("line", "vector"):
                t = _tokens(rest)
                lab = next((x.strip('"') for x in t[4:] if x.startswith('"')), None)
                items.append(("line", _num(t[0]), _num(t[1]), _num(t[2]), _num(t[3]), "dash" in t,
                              word == "vector" or "arrow" in t, lab, word == "vector"))
            elif word in ("tangent", "normal", "vline", "hline"):
                later.append(cmd)
            elif word == "shade":
                f, _, rng = rest.partition(" from ")
                t = _tokens(rng)
                items.append(("shade", _curve(f), _num(t[0]), _num(t[2])))
            elif word == "polygon":
                v = [_num(x) for x in _tokens(rest)]
                if len(v) < 6 or len(v) % 2:
                    raise DiagramError("a polygon needs at least three x y pairs")
                items.append(("polygon", list(zip(v[0::2], v[1::2]))))
            elif word == "circle":
                t = _tokens(rest)
                items.append(("circle", _num(t[0]), _num(t[1]), _num(t[2])))
            elif word == "label":
                t = _tokens(rest)
                items.append(("label", _num(t[0]), _num(t[1]), " ".join(t[2:]).strip('"')))
            else:
                raise DiagramError(f"unknown command '{word}'")
        except IndexError:
            raise DiagramError(f"'{cmd}' is missing something")
    if window is None:
        raise DiagramError("a diagram needs a graph or space window")
    for cmd in later:
        word, _, rest = cmd.partition(" ")
        if word in ("vline", "hline"):
            t = _tokens(rest)
            v = _num(t[0])
            if word == "vline":
                items.append(("line", v, window["y0"], v, window["y1"], "dash" in t, False, None, False))
            else:
                items.append(("line", window["x0"], v, window["x1"], v, "dash" in t, False, None, False))
            continue
        f_text, _, at = rest.partition(" at ")
        f = _curve(f_text)
        a = _num(at.strip())
        y = f.ev({"x": a})
        h = 1e-5
        m = (f.ev({"x": a + h}) - f.ev({"x": a - h})) / (2 * h)
        if word == "normal" and abs(m) < 1e-12:
            items.append(("line", a, window["y0"], a, window["y1"], False, False, None, True))
        else:
            slope = m if word == "tangent" else -1 / m
            items.append(("line", window["x0"], y + slope * (window["x0"] - a), window["x1"], y + slope * (window["x1"] - a),
                          False, False, None, True))
    return window, items


def check(spec):
    read(spec)


def _step(rng):
    raw = rng / 6
    mag = 10 ** math.floor(math.log10(raw))
    f = raw / mag
    return mag * (1 if f < 1.5 else 2 if f < 3.5 else 5 if f < 7.5 else 10)


def png(spec, path, width=640):
    """A preview of the diagram, roughly as the app draws it (dark card, blue curves, green tangents)."""
    from PIL import Image, ImageDraw
    w, items = read(spec)
    ratio = max(0.6, min(2.2, (w["x1"] - w["x0"]) / (w["y1"] - w["y0"]))) if w["equal"] else 4 / 3
    height = int(width / ratio)
    img = Image.new("RGB", (width, height), (24, 26, 32))
    d = ImageDraw.Draw(img)
    pad = 44
    left, right, top, bottom = pad, width - pad * 0.6, pad * 0.6, height - pad

    def px(x):
        return left + (x - w["x0"]) / (w["x1"] - w["x0"]) * (right - left)

    def py(y):
        return bottom - (y - w["y0"]) / (w["y1"] - w["y0"]) * (bottom - top)

    muted, text, blue, green = (162, 167, 179), (242, 243, 245), (138, 180, 255), (124, 243, 181)
    if w["axes"]:
        ax, ay = py(min(max(0, w["y0"]), w["y1"])), px(min(max(0, w["x0"]), w["x1"]))
        d.line([(left, ax), (right, ax)], fill=muted, width=2)
        d.line([(ay, bottom), (ay, top)], fill=muted, width=2)
        sx, sy = _step(w["x1"] - w["x0"]), _step(w["y1"] - w["y0"])
        t = math.ceil(w["x0"] / sx) * sx
        while t <= w["x1"] + 1e-9:
            if abs(t) > 1e-9:
                d.line([(px(t), ax - 4), (px(t), ax + 4)], fill=muted, width=2)
                d.text((px(t) - 6, ax + 6), f"{t:g}", fill=muted)
            t += sx
        t = math.ceil(w["y0"] / sy) * sy
        while t <= w["y1"] + 1e-9:
            if abs(t) > 1e-9:
                d.line([(ay - 4, py(t)), (ay + 4, py(t))], fill=muted, width=2)
                d.text((ay - 26, py(t) - 6), f"{t:g}", fill=muted)
            t += sy
    for it in items:
        k = it[0]
        if k == "plot":
            pts, n, span = [], 400, w["y1"] - w["y0"]
            for i in range(n + 1):
                x = w["x0"] + (w["x1"] - w["x0"]) * i / n
                y = it[1].ev({"x": x})
                if isinstance(y, complex) or math.isnan(y) or math.isinf(y) or not (w["y0"] - span < y < w["y1"] + span):
                    if len(pts) > 1:
                        d.line(pts, fill=green if "accent" in it[2] else blue, width=3)
                    pts = []
                    continue
                pts.append((px(x), py(y)))
            if len(pts) > 1:
                d.line(pts, fill=green if "accent" in it[2] else blue, width=3)
        elif k == "line":
            d.line([(px(it[1]), py(it[2])), (px(it[3]), py(it[4]))], fill=green if it[8] else text, width=3)
            if it[7]:
                d.text(((px(it[1]) + px(it[3])) / 2 + 6, (py(it[2]) + py(it[4])) / 2 - 18), it[7], fill=text)
        elif k == "point":
            x, y = px(it[1]), py(it[2])
            d.ellipse([x - 5, y - 5, x + 5, y + 5], fill=None if it[4] else text, outline=text, width=2)
            if it[3]:
                d.text((x + 8, y - 20), it[3], fill=text)
        elif k == "polygon":
            d.polygon([(px(x), py(y)) for x, y in it[1]], outline=text)
        elif k == "circle":
            r = abs(px(it[1] + it[3]) - px(it[1]))
            d.ellipse([px(it[1]) - r, py(it[2]) - r, px(it[1]) + r, py(it[2]) + r], outline=text, width=2)
        elif k == "shade":
            poly = [(px(it[2]), py(0))] + [(px(it[2] + (it[3] - it[2]) * i / 100), py(it[1].ev({"x": it[2] + (it[3] - it[2]) * i / 100})))
                                          for i in range(101)] + [(px(it[3]), py(0))]
            d.polygon(poly, fill=(40, 52, 78))
        elif k == "label":
            d.text((px(it[1]), py(it[2])), it[3], fill=text)
    img.save(path)
    return path


if __name__ == "__main__":
    print(png(sys.argv[1], sys.argv[2]))
