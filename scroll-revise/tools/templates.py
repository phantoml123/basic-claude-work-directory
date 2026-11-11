"""Animated diagram templates: the `d:` lines in tools/content/*.txt.

A `d:` line describes a diagram in one line; build_packs.py renders it to a looping GIF in
app/src/main/assets/packs/images/t/. Every diagram is complete in its first frame, then a
highlight walks through its parts in order (a dot travels along the arrows of a flowchart, each
symbol of an equation lights up with its meaning, and so on).

    d: flow A | B | C               boxes joined by arrows ("Title :: small text" in any box)
    d: cycle A | B | C | D          boxes round a loop
    d: eq a = −ω²x | a :: acceleration | x :: displacement     equation + what each symbol means
    d: vs Left | a | b || Right | c | d                         two columns compared row by row
    d: list First point | Second :: detail | Third              numbered key points
    d: tree Root | Child :: detail | Child                      root with branches
    d: stack Top layer :: detail | Middle | Bottom              layers, top to bottom
    d: term Key idea | spoke | spoke | spoke                    key idea with linked points
    d: code x = 0\\nwhile x < 3\\n  x = x + 1 @ 1 2 3 2 3     code, with the lines stepped through
    d: grid A ; B ; A AND B | 0 ; 0 ; 0 | 1 ; 1 ; 1             table (rows |, cells ;)
    d: bits 128,64,32,16,8,4,2,1 = 1,1,0,0,1,0,0,0             place values adding up
    d: scale Radio | Micro | IR | Visible @ long λ @ short λ   ordered scale
    d: bars Label :: 12 | Label :: 30 @ unit                    bar chart
    d: graph x^2 :: y = x² ; 2*x :: y = 2x @ -3 3 -2 9 @ x @ y curves (pt 1,2 :: label adds a point)

Any of them can start with "Heading ## " for a small heading above the diagram.
"""
import functools
import hashlib
import math
import re

from PIL import Image, ImageDraw, ImageFont

import diagramkit as K
from diagramkit import (BLACK, BLUE, FAINT, GREEN, H, MINT, MUTED, ORANGE, PINK, PURPLE, RED, S, W, WHITE,
                        YELLOW, Axes, Frame, ease, fade, mix)

VERSION = "4"  # bump to redraw every template diagram
COLORS = [BLUE, MINT, YELLOW, PURPLE, ORANGE, PINK, GREEN, RED]
HOLD, TRANS, TRAVEL = 1600, 70, 7
DIM_TEXT = fade(WHITE, 0.74)


class SpecError(Exception):
    pass


# --- fonts with a fallback for symbols Inter doesn't have -----------------------------------

DEJAVU = {
    "Regular": "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
    "SemiBold": "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
    "Bold": "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
    "Mono": "/usr/share/fonts/truetype/dejavu/DejaVuSansMono.ttf",
}


@functools.lru_cache(None)
def _glyph(weight, ch):
    f = K.font(30, weight)
    im = Image.new("L", (160, 160))
    ImageDraw.Draw(im).text((20, 20), ch, font=f, fill=255)
    return im.tobytes()


@functools.lru_cache(None)
def _missing(weight, ch):
    return _glyph(weight, ch) == _glyph(weight, "\U000F0000")


@functools.lru_cache(None)
def _dejavu(size, weight):
    return ImageFont.truetype(DEJAVU[weight], int(size * S))


@functools.lru_cache(None)
def _missing_dejavu(weight, ch):
    def draw(c):
        im = Image.new("L", (160, 160))
        ImageDraw.Draw(im).text((20, 20), c, font=_dejavu(30, weight), fill=255)
        return im.tobytes()
    return draw(ch) == draw("\U000F0000")


def fnt(size, weight, s):
    size = max(8, int(round(size)))
    missing = [ch for ch in set(s) if ord(ch) > 127 and not ch.isspace() and _missing(weight, ch)]
    if missing:
        bad = [ch for ch in missing if _missing_dejavu(weight, ch)]
        if bad:
            raise SpecError(f"no font can draw {''.join(bad)} — use another symbol or words")
        return _dejavu(size, weight)
    return K.font(size, weight)


def width(s, size, weight="SemiBold"):
    return fnt(size, weight, s).getlength(s) / S


def put(f, x, y, s, size, color, weight="SemiBold", anchor="mm"):
    f.d.text((x * S, y * S), s, fill=color, font=fnt(size, weight, s), anchor=anchor)


def wrap(s, size, weight, maxw):
    lines = []
    for para in s.split("\n"):
        cur = ""
        for word in para.split(" "):
            t = word if not cur else cur + " " + word
            if not cur or width(t, size, weight) <= maxw:
                cur = t
            else:
                lines.append(cur)
                cur = word
        lines.append(cur)
    return lines


MIN_TEXT = 17  # px in the 720-wide GIF: about 12dp on a phone, the smallest that's comfortable to read
MIN_SMALL = 16  # the same for small print under a title


def fit(s, maxw, maxh, big, small=MIN_TEXT, weight="SemiBold", lh=1.22):
    for size in range(int(big), small - 1, -1):
        lines = wrap(s, size, weight, maxw)
        if len(lines) * size * lh <= maxh and max(width(l, size, weight) for l in lines) <= maxw:
            return size, lines
    raise SpecError(f"too much text to read in the diagram: '{s[:50]}' — shorten it")


def text_block(f, x, cy, s, maxw, maxh, big, color, weight="SemiBold", small=MIN_TEXT, align="center"):
    size, lines = fit(s, maxw, maxh, big, small, weight)
    lh = size * 1.22
    y = cy - lh * len(lines) / 2 + lh / 2
    for line in lines:
        if align == "center":
            put(f, x, y, line, size, color, weight, "mm")
        else:
            put(f, x, y, line, size, color, weight, "lm")
        y += lh


def label(f, cx, cy, w, h, s, k, big=30, subbig=22, align="center", pad=10):
    """'Title :: small print' fitted into a w × h area centred on (cx, cy)."""
    title, sep, sub = (p.strip() for p in s.partition("::"))
    tc = mix(DIM_TEXT, WHITE, k)
    iw, ih = w - 2 * pad, h - 2 * pad
    x = cx if align == "center" else cx - iw / 2
    if not sep:
        text_block(f, x, cy, title, iw, ih, big, tc, align=align)
        return
    ts, tl = fit(title, iw, ih * 0.55, big)
    ss, sl = fit(sub, iw, ih - len(tl) * ts * 1.22 - 4, subbig, MIN_SMALL, "Regular")
    total = len(tl) * ts * 1.22 + 4 + len(sl) * ss * 1.22
    y = cy - total / 2
    for line in tl:
        put(f, x, y + ts * 0.61, line, ts, tc, "SemiBold", "mm" if align == "center" else "lm")
        y += ts * 1.22
    y += 4
    sc = mix(fade(MUTED, 0.85), fade(WHITE, 0.86), k)
    for line in sl:
        put(f, x, y + ss * 0.61, line, ss, sc, "Regular", "mm" if align == "center" else "lm")
        y += ss * 1.22


def label_sizes(w, h, s, big, subbig, pad=10):
    """The title and small-print sizes label() would use."""
    title, sep, sub = (p.strip() for p in s.partition("::"))
    iw, ih = w - 2 * pad, h - 2 * pad
    if not sep:
        return fit(title, iw, ih, big)[0], subbig
    ts, tl = fit(title, iw, ih * 0.55, big)
    return ts, fit(sub, iw, ih - len(tl) * ts * 1.22 - 4, subbig, MIN_SMALL, "Regular")[0]


def uniform(parts, w, h, big, subbig=22, pad=10):
    """One title size (and one small-print size) for every box of a diagram, so they match."""
    sizes = [label_sizes(w, h, p, big, subbig, pad) for p in parts]
    return min(t for t, _ in sizes), min(x for _, x in sizes)


def box(f, cx, cy, w, h, color, k, r=12):
    if k > 0.02:
        f.rect(cx - w / 2 - 5, cy - h / 2 - 5, cx + w / 2 + 5, cy + h / 2 + 5, outline=fade(color, 0.4 * k),
               width=3, r=r + 5)
    f.rect(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2, fill=fade(color, 0.09 + 0.17 * k),
           outline=mix(fade(color, 0.5), color, k), width=2 + k, r=r)


def dot(f, x, y, color, r=7):
    f.circle(x, y, r * 1.9, fill=fade(color, 0.28))
    f.circle(x, y, r, fill=color)


def items(body, sep="|"):
    return [p.strip() for p in body.split(sep) if p.strip()]


def need(cond, msg):
    if not cond:
        raise SpecError(msg)


# --- animation ------------------------------------------------------------------------------

def schedule(n, travel=False):
    """(position, ms): hold on each part; with travel, a dot then moves on to the next part.

    The highlight jumps from part to part (no cross-fade): GIF frames that only move a small dot
    are tiny, while frames that recolour whole boxes are not.
    """
    out = []
    for i in range(n):
        out.append((float(i), HOLD))
        if travel:
            for t in range(1, TRAVEL):
                out.append((i + t / TRAVEL, TRANS))
    return out


def level(i, pos, n):
    return 1.0 if int(pos) % n == i else 0.0


def along(pts, t):
    """Point a fraction t of the way along a polyline."""
    segs = [math.dist(a, b) for a, b in zip(pts, pts[1:])]
    total = sum(segs) or 1
    goal = t * total
    for (a, b), L in zip(zip(pts, pts[1:]), segs):
        if goal <= L and L > 0:
            u = goal / L
            return a[0] + (b[0] - a[0]) * u, a[1] + (b[1] - a[1]) * u
        goal -= L
    return pts[-1]


def moving(pos, i, n):
    """How far the dot has travelled from part i towards the next one (None if it isn't)."""
    t = pos - i
    return t if 0 < t < 1 else None


# --- templates ------------------------------------------------------------------------------

def t_flow(body, area):
    parts = items(body)
    n = len(parts)
    need(2 <= n <= 8, "flow needs 2–8 boxes")
    L, T, R, B = area
    rows = [list(range(n))] if n <= 4 else [list(range(math.ceil(n / 2))), list(range(math.ceil(n / 2), n))]
    cols = len(rows[0])
    gap = 30 if cols == 4 else 40
    bw = (R - L - (cols - 1) * gap) / cols
    bh = min(190, (B - T - (len(rows) - 1) * 56) / len(rows))
    pos = {}
    for r, row in enumerate(rows):
        cy = T + (B - T) / len(rows) * (r + 0.5)
        for j, idx in enumerate(row):
            col = j if r == 0 else cols - 1 - j
            pos[idx] = (L + bw / 2 + col * (bw + gap), cy)
    arrows = []
    for i in range(n - 1):
        (x0, y0), (x1, y1) = pos[i], pos[i + 1]
        if abs(y0 - y1) < 1:
            s = 1 if x1 > x0 else -1
            arrows.append([(x0 + s * (bw / 2 + 5), y0), (x1 - s * (bw / 2 + 5), y1)])
        else:
            arrows.append([(x0, y0 + bh / 2 + 5), (x1, y1 - bh / 2 - 5)])

    ts, ss = uniform(parts, bw, bh, 34 if n <= 3 else 30 if n == 4 else 28)

    def draw(f, p):
        for i, a in enumerate(arrows):
            k = max(level(i, p, n), level(i + 1, p, n))
            f.arrow(*a[0], *a[1], mix(fade(MUTED, 0.6), COLORS[(i + 1) % 8], k * 0.8), 3, 13)
        for i in range(n):
            k = level(i, p, n)
            box(f, *pos[i], bw, bh, COLORS[i % 8], k)
            label(f, *pos[i], bw, bh, parts[i], k, big=ts, subbig=ss)
        for i, a in enumerate(arrows):
            t = moving(p, i, n)
            if t is not None and i < n - 1:
                dot(f, *along(a, t), COLORS[(i + 1) % 8])

    return draw, schedule(n, travel=True)


def t_cycle(body, area):
    parts = items(body)
    n = len(parts)
    need(3 <= n <= 8, "cycle needs 3–8 boxes")
    L, T, R, B = area
    bw, bh = (230, 96) if n <= 4 else (196, 84) if n <= 6 else (164, 74)
    cx, cy = (L + R) / 2, (T + B) / 2
    rx, ry = (R - L) / 2 - bw / 2 - 4, (B - T) / 2 - bh / 2 - 2
    ang = [-math.pi / 2 + 2 * math.pi * i / n for i in range(n)]
    pos = [(cx + rx * math.cos(a), cy + ry * math.sin(a)) for a in ang]

    def inside(x, y, j):
        return abs(x - pos[j][0]) < bw / 2 + 8 and abs(y - pos[j][1]) < bh / 2 + 8

    arcs = []
    for i in range(n):
        j = (i + 1) % n
        pts = []
        for s in range(81):
            a = ang[i] + 2 * math.pi / n * s / 80
            x, y = cx + rx * math.cos(a), cy + ry * math.sin(a)
            if not inside(x, y, i) and not inside(x, y, j):
                pts.append((x, y))
        arcs.append(pts)

    ts, ss = uniform(parts, bw, bh, 28 if n <= 4 else 25 if n <= 6 else 22, 18)

    def draw(f, p):
        for i, pts in enumerate(arcs):
            if len(pts) < 2:
                continue
            k = max(level(i, p, n), level((i + 1) % n, p, n))
            c = mix(fade(MUTED, 0.6), COLORS[(i + 1) % 8], k * 0.8)
            f.line(pts[:-1], c, 3)
            f.arrow(*pts[-3], *pts[-1], c, 3, 13)
        for i in range(n):
            k = level(i, p, n)
            box(f, *pos[i], bw, bh, COLORS[i % 8], k)
            label(f, *pos[i], bw, bh, parts[i], k, big=ts, subbig=ss)
        for i, pts in enumerate(arcs):
            t = moving(p, i, n)
            if t is not None and len(pts) >= 2:
                dot(f, *along(pts, t), COLORS[(i + 1) % 8])

    return draw, schedule(n, travel=True)


def t_eq(body, area):
    parts = items(body)
    need(len(parts) >= 2, "eq needs the equation and at least one 'symbol :: meaning'")
    formula, legend = parts[0], [p.partition("::") for p in parts[1:]]
    need(all(sep for _, sep, _ in legend), "eq: write each symbol as 'symbol :: meaning'")
    legend = [(a.strip(), c.strip()) for a, _, c in legend]
    n = len(legend)
    need(n <= 8, "eq: at most 8 symbols")
    L, T, R, B = area
    fsize = 72
    while fsize > 30 and width(formula, fsize) > R - L - 40:
        fsize -= 1
    need(width(formula, fsize) <= R - L - 40, f"eq: the equation is too long for one line: {formula}")
    fy = T + 52
    fx0 = (L + R) / 2 - width(formula, fsize) / 2
    cols = 1 if n <= 3 else 2
    per = math.ceil(n / cols)
    top = T + 122
    rh = min(80, (B - top) / per - 10)
    cw = (R - L - (cols - 1) * 18) / cols
    rows = []
    for i, (sym, meaning) in enumerate(legend):
        c, r = divmod(i, per)
        x = L + c * (cw + 18) + cw / 2
        y = top + r * (rh + 10) + rh / 2
        idx = formula.find(sym)
        span = None
        if idx >= 0:
            a = fx0 + width(formula[:idx], fsize)
            span = (a, a + width(sym, fsize))
        rows.append((x, y, sym, meaning, span))
    steps = n + 1

    def draw(f, p):
        k0 = level(0, p, steps)
        for i, (x, y, sym, meaning, span) in enumerate(rows):
            k = level(i + 1, p, steps)
            col = COLORS[i % 8]
            if span and k > 0.02:
                f.rect(span[0] - 5, fy - fsize * 0.62, span[1] + 5, fy + fsize * 0.62, fill=fade(col, 0.32 * k), r=8)
                f.rect(span[0], fy + fsize * 0.56, span[1], fy + fsize * 0.56 + 4, fill=fade(col, k))
        if k0 > 0.02:
            w = width(formula, fsize)
            f.rect((L + R) / 2 - w / 2 - 18, fy - fsize * 0.75, (L + R) / 2 + w / 2 + 18, fy + fsize * 0.75,
                   outline=fade(YELLOW, 0.7 * k0), width=2, r=14)
        put(f, (L + R) / 2, fy, formula, fsize, mix(fade(WHITE, 0.88), WHITE, k0), "SemiBold")
        for i, (x, y, sym, meaning, span) in enumerate(rows):
            k = level(i + 1, p, steps)
            col = COLORS[i % 8]
            box(f, x, y, cw, rh, col, k * 0.8, r=10)
            sw = min(cw * 0.34, max(64, width(sym, 30) + 26))
            f.rect(x - cw / 2 + 6, y - rh / 2 + 6, x - cw / 2 + 6 + sw, y + rh / 2 - 6, fill=fade(col, 0.22 + 0.3 * k), r=8)
            text_block(f, x - cw / 2 + 6 + sw / 2, y, sym, sw - 8, rh - 12, 30, mix(fade(col, 0.85), WHITE, k * 0.5))
            mw = cw - sw - 28
            text_block(f, x - cw / 2 + 18 + sw, y, meaning, mw, rh - 10, 26, mix(DIM_TEXT, WHITE, k),
                       "Regular", align="left")

    return draw, schedule(steps)


def t_vs(body, area):
    sides = body.split("||")
    need(len(sides) == 2, "vs needs 'Left | a | b || Right | c | d'")
    left, right = items(sides[0]), items(sides[1])
    need(len(left) >= 2 and len(right) >= 2, "vs: each side needs a heading and at least one row")
    n = max(len(left), len(right)) - 1
    need(n <= 6, "vs: at most 6 rows")
    L, T, R, B = area
    cw = (R - L - 44) / 2
    xs = (L + cw / 2, R - cw / 2)
    rh = min(96, (B - T - 72) / n - 9)
    shift = ((B - T) - (72 + n * (rh + 9) - 9)) / 2
    hy, hh = T + shift + 30, 58
    top = T + shift + 72
    rows_ = [x for side in (left, right) for x in side[1:]]
    ts, ss = uniform(rows_, cw, rh, 26, 19)
    steps = n + 1
    cols = (BLUE, ORANGE)

    def draw(f, p):
        k0 = level(0, p, steps)
        for s, side in enumerate((left, right)):
            box(f, xs[s], hy, cw, hh, cols[s], 0.55 + 0.45 * k0)
            text_block(f, xs[s], hy, side[0], cw - 20, hh - 8, 30, WHITE)
        put(f, (L + R) / 2, hy, "vs", 18, MUTED, "SemiBold")
        for r in range(n):
            k = level(r + 1, p, steps)
            y = top + r * (rh + 9) + rh / 2
            for s, side in enumerate((left, right)):
                if r + 1 < len(side):
                    box(f, xs[s], y, cw, rh, cols[s], k * 0.85, r=10)
                    label(f, xs[s], y, cw, rh, side[r + 1], k, big=ts, subbig=ss)

    return draw, schedule(steps)


def t_list(body, area):
    parts = items(body)
    n = len(parts)
    need(2 <= n <= 10, "list needs 2–10 items")
    L, T, R, B = area
    cols = 1 if n <= 5 else 2
    per = math.ceil(n / cols)
    cw = (R - L - (cols - 1) * 16) / cols
    rh = min(92, (B - T) / per - 10)
    ts, ss = uniform(parts, cw - 74, rh, 29 if cols == 1 else 24, 20, pad=4)

    def draw(f, p):
        for i, s in enumerate(parts):
            c, r = divmod(i, per)
            x = L + c * (cw + 16) + cw / 2
            y = T + r * (rh + 10) + rh / 2 + ((B - T) - per * (rh + 10) + 10) / 2
            k = level(i, p, n)
            col = COLORS[i % 8]
            box(f, x, y, cw, rh, col, k * 0.85, r=12)
            bx = x - cw / 2 + 12 + 17
            f.circle(bx, y, 18, fill=mix(fade(col, 0.45), col, k))
            put(f, bx, y + 1, str(i + 1), 21, BLACK if k > 0.5 else WHITE, "Bold")
            tw = cw - 74
            label(f, bx + 28 + tw / 2, y, tw, rh, s, k, big=ts, subbig=ss, align="left", pad=4)

    return draw, schedule(n)


def t_tree(body, area):
    parts = items(body)
    need(3 <= len(parts) <= 7, "tree needs a root and 2–6 branches")
    root, kids = parts[0], parts[1:]
    n = len(kids)
    L, T, R, B = area
    rw, rhh = min(380, R - L), 92 if "::" in root else 70
    ry = T + rhh / 2 + 2
    gap = 14
    bw = (R - L - (n - 1) * gap) / n
    ky = (ry + rhh / 2 + 40 + B) / 2
    bh = min(200 if any("::" in k for k in kids) else 120, B - (ry + rhh / 2 + 40))
    xs = [L + bw / 2 + i * (bw + gap) for i in range(n)]
    ym = ry + rhh / 2 + 20
    paths = [[((L + R) / 2, ry + rhh / 2), ((L + R) / 2, ym), (x, ym), (x, ky - bh / 2 - 4)] for x in xs]
    steps = n + 1
    ts, ss = uniform(kids, bw, bh, 30 if n <= 3 else 26 if n <= 4 else 22, 21 if n <= 4 else 18)

    def draw(f, p):
        for i, path in enumerate(paths):
            k = level(i + 1, p, steps)
            f.line(path, mix(fade(MUTED, 0.6), COLORS[(i + 1) % 8], k), 3)
        k0 = level(0, p, steps)
        box(f, (L + R) / 2, ry, rw, rhh, YELLOW, 0.4 + 0.6 * k0)
        label(f, (L + R) / 2, ry, rw, rhh, root, 0.6 + 0.4 * k0, big=32, subbig=20)
        for i, s in enumerate(kids):
            k = level(i + 1, p, steps)
            box(f, xs[i], ky, bw, bh, COLORS[(i + 1) % 8], k)
            label(f, xs[i], ky, bw, bh, s, k, big=ts, subbig=ss)
        for i, path in enumerate(paths):
            t = moving(p, i, steps)
            if t is not None:
                dot(f, *along(path, t), COLORS[(i + 1) % 8])

    return draw, schedule(steps, travel=True)


def t_stack(body, area):
    parts = items(body)
    n = len(parts)
    need(2 <= n <= 8, "stack needs 2–8 layers")
    L, T, R, B = area
    x0, x1 = L + 36, R
    bh = min(90, (B - T) / n - 7)
    top = T + ((B - T) - n * (bh + 7) + 7) / 2
    ys = [top + i * (bh + 7) + bh / 2 for i in range(n)]

    def draw(f, p):
        f.line([(L + 12, ys[0]), (L + 12, ys[-1])], fade(MUTED, 0.5), 3)
        for i, s in enumerate(parts):
            k = level(i, p, n)
            col = COLORS[i % 8]
            box(f, (x0 + x1) / 2, ys[i], x1 - x0, bh, col, k, r=10)
            title, sep, sub = (q.strip() for q in s.partition("::"))
            tw = (x1 - x0) * (0.38 if sep else 1) - 24
            text_block(f, x0 + 14 if sep else (x0 + x1) / 2, ys[i], title, tw, bh - 8, 28, mix(DIM_TEXT, WHITE, k),
                       align="left" if sep else "center")
            if sep:
                sw = (x1 - x0) * 0.62 - 18
                text_block(f, x1 - 10 - sw, ys[i], sub, sw, bh - 8, 23, mix(fade(MUTED, 0.9), WHITE, k), "Regular",
                           align="left")
        y = ys[0] + (ys[-1] - ys[0]) * min(p, n - 1) / max(1, n - 1)
        dot(f, L + 12, y, COLORS[int(round(min(p, n - 1))) % 8], 6)

    return draw, schedule(n)


def t_term(body, area):
    parts = items(body)
    need(3 <= len(parts) <= 9, "term needs the key idea and 2–8 linked points")
    centre, spokes = parts[0], parts[1:]
    n = len(spokes)
    L, T, R, B = area
    cx, cy = (L + R) / 2, (T + B) / 2
    bw, bh = (240, 96) if n <= 4 else (200, 84) if n <= 6 else (172, 74)
    rx, ry = (R - L) / 2 - bw / 2, (B - T) / 2 - bh / 2
    start = -math.pi / 2 if n == 4 else -math.pi / 2 + math.pi / n
    ang = [start + 2 * math.pi * i / n for i in range(n)]
    cr = 84 if n <= 4 else 74

    def clear(x, y):
        """Distance from the centre to the nearest point of a box at (x, y)."""
        dx = max(abs(x - cx) - bw / 2, 0)
        dy = max(abs(y - cy) - bh / 2, 0)
        return math.hypot(dx, dy)

    pos = []
    for a in ang:
        x, y = cx + rx * math.cos(a), cy + ry * math.sin(a)
        for _ in range(60):  # push outwards (within the picture) until it clears the circle
            if clear(x, y) >= cr + 16:
                break
            x = min(max(x + 4 * math.cos(a), L + bw / 2), R - bw / 2)
            y = min(max(y + 4 * math.sin(a), T + bh / 2), B - bh / 2)
        pos.append((x, y))
    need(all(clear(x, y) >= cr + 6 for x, y in pos), "term: too many points to fit round the key idea")
    lines = []
    for (x, y), a in zip(pos, ang):
        d = math.dist((cx, cy), (x, y))
        ux, uy = (x - cx) / d, (y - cy) / d
        # stop the line at the box edge
        tx = (bw / 2 + 6) / abs(ux) if abs(ux) > 1e-6 else 1e9
        ty = (bh / 2 + 6) / abs(uy) if abs(uy) > 1e-6 else 1e9
        e = min(tx, ty)
        lines.append([(cx + ux * (cr + 4), cy + uy * (cr + 4)), (x - ux * e, y - uy * e)])
    steps = n + 1
    ts, ss = uniform(spokes, bw, bh, 27 if n <= 4 else 24 if n <= 6 else 21, 18)

    def draw(f, p):
        for i, ln in enumerate(lines):
            k = level(i + 1, p, steps)
            f.line(ln, mix(fade(MUTED, 0.55), COLORS[(i + 1) % 8], k), 3)
        k0 = level(0, p, steps)
        f.circle(cx, cy, cr + 6, outline=fade(YELLOW, 0.4 * k0), width=3)
        f.circle(cx, cy, cr, fill=fade(YELLOW, 0.14 + 0.16 * k0), outline=mix(fade(YELLOW, 0.6), YELLOW, k0), width=3)
        text_block(f, cx, cy, centre, cr * 1.62, cr * 1.4, 28, mix(fade(WHITE, 0.85), WHITE, k0))
        for i, s in enumerate(spokes):
            k = level(i + 1, p, steps)
            box(f, *pos[i], bw, bh, COLORS[(i + 1) % 8], k)
            label(f, *pos[i], bw, bh, s, k, big=ts, subbig=ss)
        for i, ln in enumerate(lines):
            t = moving(p, i, steps)
            if t is not None:
                dot(f, *along(ln, t), COLORS[(i + 1) % 8])

    return draw, schedule(steps, travel=True)


def t_code(body, area):
    src, _, order = body.partition(" @ ")
    lines = src.replace("\\n", "\n").split("\n")
    n = len(lines)
    need(2 <= n <= 13, "code needs 2–13 lines")
    seq = [int(x) - 1 for x in order.split()] if order.strip() else list(range(n))
    need(all(0 <= i < n for i in seq), "code: the @ order uses a line number that doesn't exist")
    L, T, R, B = area
    lh_max = (B - T - 24) / n
    size = 26
    while size > 15 and (size * 1.4 > lh_max or max(width(l, size, "Mono") for l in lines) > R - L - 70):
        size -= 1
    need(size * 1.4 <= lh_max and max(width(l, size, "Mono") for l in lines) <= R - L - 70,
         "code: too many or too long lines to read")
    lh = min(size * 1.6, lh_max)
    y0 = (T + B) / 2 - lh * n / 2
    steps = len(seq)

    def draw(f, p):
        f.rect(L, y0 - 12, R, y0 + lh * n + 12, fill=(16, 17, 21), outline=(44, 46, 54), width=2, r=12)
        for s, li in enumerate(seq):
            k = level(s, p, steps)
            if k > 0.02:
                y = y0 + li * lh
                f.rect(L + 6, y + 1, R - 6, y + lh - 1, fill=fade(BLUE, 0.22 * k), r=6)
                f.rect(L + 6, y + 1, L + 11, y + lh - 1, fill=fade(MINT, k), r=2)
        for i, line in enumerate(lines):
            y = y0 + i * lh + lh / 2
            k = max([level(s, p, steps) for s, li in enumerate(seq) if li == i] or [0])
            put(f, L + 34, y, str(i + 1), size * 0.75, fade(MUTED, 0.7), "Mono", "rm")
            put(f, L + 50, y, line, size, mix(fade(WHITE, 0.72), WHITE, k), "Mono", "lm")

    return draw, schedule(steps)


def t_grid(body, area):
    rows = [[c.strip() for c in r.split(";")] for r in items(body)]
    need(len(rows) >= 2, "grid needs a header row and at least one more row (rows |, cells ;)")
    nc = max(len(r) for r in rows)
    need(nc <= 8 and len(rows) <= 9, "grid: at most 8 columns and 9 rows")
    rows = [r + [""] * (nc - len(r)) for r in rows]
    L, T, R, B = area
    rh = min(70, (B - T) / len(rows) - 4)
    want = [max(width(r[c], 26) for r in rows) + 24 for c in range(nc)]
    scale = (R - L) / sum(want)
    cw = [w * scale for w in want] if scale < 1 else [w + ((R - L) - sum(want)) / nc for w in want]
    size = 28
    while size >= MIN_TEXT and not all(
            len(wrap(r[c], size, "SemiBold", cw[c] - 14)) * size * 1.22 <= rh - 6 and
            max(width(x, size) for x in wrap(r[c], size, "SemiBold", cw[c] - 14)) <= cw[c] - 14
            for r in rows for c in range(nc)):
        size -= 1
    need(size >= MIN_TEXT, "grid: too much text in the cells to read")
    top = T + ((B - T) - len(rows) * (rh + 4) + 4) / 2
    steps = len(rows)

    def draw(f, p):
        for ri, r in enumerate(rows):
            k = level(ri, p, steps)
            y = top + ri * (rh + 4)
            col = BLUE if ri == 0 else COLORS[ri % 8]
            fill = fade(BLUE, 0.22 + 0.12 * k) if ri == 0 else fade(col, 0.07 + 0.2 * k)
            f.rect(L, y, R, y + rh, fill=fill, outline=mix(fade(col, 0.25), col, k), width=1 + k, r=8)
            x = L
            for c in range(nc):
                if c:
                    f.line([(x, y + 6), (x, y + rh - 6)], fade(MUTED, 0.35), 1)
                lines_ = wrap(r[c], size, "SemiBold", cw[c] - 14)
                lh = size * 1.22
                yy = y + rh / 2 - lh * len(lines_) / 2 + lh / 2
                for ln in lines_:
                    put(f, x + cw[c] / 2, yy, ln, size, WHITE if ri == 0 else mix(DIM_TEXT, WHITE, k),
                        "SemiBold" if ri == 0 or c == 0 else "Regular")
                    yy += lh
                x += cw[c]

    return draw, schedule(steps)


def t_bits(body, area):
    vals, sep, bits = body.partition("=")
    need(sep, "bits needs 'place values = bits'")
    vals = [v.strip() for v in vals.split(",")]
    bits = [b.strip() for b in bits.split(",")]
    need(len(vals) == len(bits) and 2 <= len(vals) <= 16, "bits: same number of place values and bits (2–16)")
    nums = [float(v.replace("−", "-")) for v in vals]
    ones = [i for i, b in enumerate(bits) if b == "1"]
    need(ones, "bits: needs at least one 1")
    n = len(vals)
    L, T, R, B = area
    cw = min(80, (R - L) / n - 6)
    x0 = (L + R) / 2 - (n * (cw + 6) - 6) / 2
    xs = [x0 + i * (cw + 6) + cw / 2 for i in range(n)]
    vy, by = T + 70, T + 150
    total = sum(nums[i] for i in ones)

    def fmt(v):
        return str(int(v)) if v == int(v) else f"{v:g}"

    steps = len(ones) + 1
    vsize = min(28, fit(max(vals, key=len), cw - 4, 40, 28, 14)[0])

    def draw(f, p):
        s = int(round(p)) % steps
        for i in range(n):
            k = max(level(ones.index(i), p, steps), level(steps - 1, p, steps)) if i in ones else 0.0
            col = COLORS[i % 8] if bits[i] == "1" else MUTED
            put(f, xs[i], vy, vals[i], vsize, mix(fade(MUTED, 0.9), col, k), "SemiBold")
            box(f, xs[i], by, cw, cw * 1.05, col, k if bits[i] == "1" else 0.0, r=10)
            put(f, xs[i], by, bits[i], min(44, cw * 0.6), mix(fade(WHITE, 0.6 if bits[i] == "1" else 0.35), WHITE, k), "Bold")
        shown = ones[: s + 1] if s < steps - 1 else ones
        line = " + ".join(vals[i] for i in shown)
        if s == steps - 1:
            line += " = " + fmt(total)
        text_block(f, (L + R) / 2, B - 60, line.replace("-", "−"), R - L, 90, 44, WHITE, small=20)

    return draw, schedule(steps)


def t_scale(body, area):
    parts = body.split(" @ ")
    marks = items(parts[0])
    n = len(marks)
    need(2 <= n <= 10, "scale needs 2–10 marks")
    lnote = parts[1].strip() if len(parts) > 1 else ""
    rnote = parts[2].strip() if len(parts) > 2 else ""
    L, T, R, B = area
    y = (T + B) / 2 - 10
    lw = min(200, (R - L - 60) / (n - 1) * 1.85)
    x0, x1 = L + max(30, lw / 2 - 4), R - max(30, lw / 2 - 4)
    xs = [x0 + (x1 - x0) * i / (n - 1) for i in range(n)]
    lw = min(lw, (x1 - x0) / (n - 1) * 1.85)

    def draw(f, p):
        for s in range(60):
            a, b = x0 + (x1 - x0) * s / 60, x0 + (x1 - x0) * (s + 1) / 60
            c = COLORS[int(s / 60 * n) % 8]
            f.rect(a, y - 7, b + 1, y + 7, fill=fade(c, 0.55))
        for i, (x, s) in enumerate(zip(xs, marks)):
            k = level(i, p, n)
            col = COLORS[i % 8]
            f.circle(x, y, 11 + 5 * k, fill=mix(fade(col, 0.6), col, k), outline=BLACK, width=3)
            up = i % 2 == 0
            ly = y - 70 if up else y + 70
            f.line([(x, y + (-14 if up else 14)), (x, ly + (22 if up else -22))], mix(fade(MUTED, 0.5), col, k), 2)
            label(f, x, ly, lw, 70, s, k, big=24, subbig=18, pad=2)
        if lnote:
            put(f, x0, B - 14, "← " + lnote, 21, MUTED, "Regular", "lm")
        if rnote:
            put(f, x1, B - 14, rnote + " →", 21, MUTED, "Regular", "rm")

    return draw, schedule(n)


def t_bars(body, area):
    parts = body.split(" @ ")
    bars = [p.partition("::") for p in items(parts[0])]
    need(all(sep for _, sep, _ in bars), "bars: write each bar as 'label :: value'")
    names = [a.strip() for a, _, _ in bars]
    vals = [float(c.strip().replace("−", "-")) for _, _, c in bars]
    unit = parts[1].strip() if len(parts) > 1 else ""
    n = len(names)
    need(2 <= n <= 10, "bars needs 2–10 bars")
    L, T, R, B = area
    base, top = B - 50, T + 34
    vmax = max(vals) or 1
    bw = min(90, (R - L) / n - 14)
    xs = [L + (R - L) * (i + 0.5) / n for i in range(n)]

    def draw(f, p):
        f.line([(L, base), (R, base)], MUTED, 2)
        for i in range(n):
            k = level(i, p, n)
            col = COLORS[i % 8]
            h = (base - top) * vals[i] / vmax
            f.rect(xs[i] - bw / 2, base - h, xs[i] + bw / 2, base, fill=mix(fade(col, 0.45), col, k), r=6)
            v = f"{vals[i]:g}" + (f" {unit}" if unit else "")
            put(f, xs[i], base - h - 18, v, 23, mix(fade(WHITE, 0.6), WHITE, k), "SemiBold")
            text_block(f, xs[i], base + 26, names[i], (R - L) / n - 6, 46, 23, mix(DIM_TEXT, WHITE, k), "Regular")

    return draw, schedule(n)


SAFE = {k: getattr(math, k) for k in ("sin", "cos", "tan", "asin", "acos", "atan", "exp", "sqrt", "log", "log10",
                                      "pi", "e", "floor", "ceil", "sinh", "cosh", "tanh")}
SAFE.update(abs=abs, min=min, max=max, ln=math.log)


def expr_fn(src):
    py = src.replace("^", "**").replace("−", "-").replace("×", "*").replace("π", "pi")
    code = compile(py, "<graph>", "eval")

    def fn(x):
        v = eval(code, {"__builtins__": {}}, dict(SAFE, x=x))
        return None if isinstance(v, complex) else float(v)

    return fn


def _y(fn, x):
    try:
        return fn(x)
    except (ValueError, ZeroDivisionError, OverflowError):
        return None


def trace(fn, x0, x1, n=480):
    """Pieces of y = fn(x), extended to the exact edge wherever the function stops existing
    (so a semicircle reaches the axis instead of stopping just short)."""
    pieces, cur = [], []
    prev_x, prev_y = None, None
    for k in range(n + 1):
        x = x0 + (x1 - x0) * k / n
        y = _y(fn, x)
        if (y is None) != (prev_y is None) and prev_x is not None:
            a, b = (prev_x, x) if prev_y is not None else (x, prev_x)  # a: defined, b: not
            for _ in range(30):
                m = (a + b) / 2
                if _y(fn, m) is None:
                    b = m
                else:
                    a = m
            edge = (a, _y(fn, a))
            if prev_y is not None:
                cur.append(edge)
            else:
                cur = [edge]
        if y is None:
            if cur:
                pieces.append(cur)
            cur = []
        else:
            cur.append((x, y))
        prev_x, prev_y = x, y
    if cur:
        pieces.append(cur)
    return pieces


def t_graph(body, area):
    parts = [p.strip() for p in body.split(" @ ")]
    need(len(parts) >= 2, "graph needs 'curves @ xmin xmax ymin ymax [@ x label @ y label]'")
    words = parts[1].split()
    equal = "equal" in words  # same scale on both axes (circles look round, right angles look right)
    rng = [float(v.replace("−", "-")) for v in words if v != "equal"]
    need(len(rng) == 4, "graph: the range is 'xmin xmax ymin ymax' (optionally followed by 'equal')")
    xl = parts[2] if len(parts) > 2 else "x"
    yl = parts[3] if len(parts) > 3 else "y"
    curves, points = [], []
    for c in parts[0].split(";"):
        c = c.strip()
        src, _, name = (q.strip() for q in c.partition("::"))
        if src.startswith("pt "):
            x, y = (float(v.replace("−", "-")) for v in src[3:].split(","))
            points.append((x, y, name))
        else:
            try:
                fn = expr_fn(src)
                fn((rng[0] + rng[1]) / 2.0 + 1e-3)
            except (SyntaxError, NameError, TypeError) as e:
                raise SpecError(f"graph: can't read '{src}' ({e})")
            except (ValueError, ZeroDivisionError, OverflowError):
                pass
            curves.append((fn, name))
    need(curves, "graph needs at least one curve")
    L, T, R, B = area
    legend_h = 30 if any(name for _, name in curves) else 0
    ax_box = (L + 30, T + 24 + legend_h, R - 34, B - 30)
    if equal:
        bw, bh = ax_box[2] - ax_box[0], ax_box[3] - ax_box[1]
        unit = min(bw / (rng[1] - rng[0]), bh / (rng[3] - rng[2]))
        w, h = unit * (rng[1] - rng[0]), unit * (rng[3] - rng[2])
        cx, cy = (ax_box[0] + ax_box[2]) / 2, (ax_box[1] + ax_box[3]) / 2
        ax_box = (cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
    # curves with the same name (e.g. the two halves of a circle) share a colour and a legend entry
    keys = [name or f"#{i}" for i, (_, name) in enumerate(curves)]
    order = list(dict.fromkeys(keys))
    single = len(order) == 1
    colour = [MINT if single else COLORS[(order.index(k) + 1) % 8] for k in keys]
    samples = []
    for fn, _ in curves:
        pts = []
        for s in range(241):
            x = rng[0] + (rng[1] - rng[0]) * s / 240
            try:
                y = fn(x)
            except (ValueError, ZeroDivisionError, OverflowError):
                y = None
            pts.append((x, y))
        samples.append(pts)
    pieces = [trace(fn, rng[0], rng[1]) for fn, _ in curves]
    nc = len(curves)
    sched = []
    for i in range(nc):
        for s in range(16):
            sched.append((i + s / 16, 90))
        sched.append((i + 0.999, 1200))

    def draw(f, p):
        ax = Axes(f, *ax_box, (rng[0], rng[1]), (rng[2], rng[3]))
        ax.draw()
        ox, oy = ax.px(0, 0)
        oy = min(max(oy, ax_box[1]), ax_box[3])
        ox = min(max(ox, ax_box[0]), ax_box[2])
        put(f, ax_box[2] + 8, oy + 22, xl, 22, MUTED, "SemiBold", "rm")
        put(f, ox + 12, ax_box[1] - 4, yl, 22, MUTED, "SemiBold", "lm")
        ci = min(nc - 1, int(p))
        t = p - ci
        for i, ((fn, name), pts) in enumerate(zip(curves, samples)):
            on = keys[i] == keys[ci]
            col = colour[i] if on else fade(colour[i], 0.45)
            for piece in pieces[i]:
                run = []
                for x, y in piece:  # break the line where it leaves the plotted y range
                    if rng[2] - 1e-9 <= y <= rng[3] + 1e-9:
                        run.append(ax.px(x, y))
                    else:
                        f.line(run, col, 4 if on else 3)
                        run = []
                f.line(run, col, 4 if on else 3)
        fn, _ = curves[ci]
        pts = [q for q in samples[ci] if q[1] is not None and rng[2] <= q[1] <= rng[3]]
        if pts:
            x, y = pts[min(len(pts) - 1, int(t * len(pts)))]
            X, Y = ax.px(x, y)
            dot(f, X, Y, colour[ci], 7)
        for x, y, name in points:
            X, Y = ax.px(x, y)
            f.circle(X, Y, 7, fill=YELLOW)
            if name:
                put(f, X + 12, Y - 16, name, 21, YELLOW, "SemiBold", "lm")
        x = L + 34
        for key in order:
            if key.startswith("#"):
                continue
            i = keys.index(key)
            name, col = key, colour[i]
            k = 1.0 if key == keys[ci] else 0.45
            f.rect(x, T + 8, x + 24, T + 13, fill=fade(col, k))
            put(f, x + 32, T + 10, name, 22, fade(WHITE, 0.6 + 0.4 * k), "SemiBold", "lm")
            x += 32 + width(name, 22) + 30

    return draw, sched


TEMPLATES = {"flow": t_flow, "cycle": t_cycle, "eq": t_eq, "vs": t_vs, "list": t_list, "tree": t_tree,
             "stack": t_stack, "term": t_term, "code": t_code, "grid": t_grid, "bits": t_bits, "scale": t_scale,
             "bars": t_bars, "graph": t_graph}


def parse(spec):
    kind, _, body = spec.strip().partition(" ")
    if kind not in TEMPLATES:
        raise SpecError(f"unknown diagram '{kind}' (use one of: {', '.join(TEMPLATES)})")
    heading = ""
    if " ## " in body:
        heading, body = (p.strip() for p in body.split(" ## ", 1))
    area = (22, 16 + (42 if heading else 0), W - 22, H - 16)
    draw, sched = TEMPLATES[kind](body.strip(), area)
    return heading, draw, sched


def check(spec):
    """Raises SpecError if the spec is wrong or its text doesn't fit (draws one frame)."""
    heading, draw, sched = parse(spec)
    f = Frame()
    if heading:
        text_block(f, W / 2, 30, heading, W - 60, 36, 26, MUTED)
    for p, _ in sched[:1] + sched[-1:]:
        draw(f, p)


def name_for(spec):
    return hashlib.sha1((VERSION + "\n" + spec.strip()).encode()).hexdigest()[:12] + ".gif"


def render(spec, path):
    heading, draw, sched = parse(spec)
    frames, durations = [], []
    for p, ms in sched:
        f = Frame()
        if heading:
            text_block(f, W / 2, 30, heading, W - 60, 36, 26, MUTED)
        draw(f, p)
        frames.append(f.done())
        durations.append(ms)
    save(path, frames, durations)


def save(path, frames, durations, colors=48):
    picks = frames[:: max(1, len(frames) // 6)][:6]
    sample = Image.new("RGB", (W, H * len(picks)))
    for k, fr in enumerate(picks):
        sample.paste(fr, (0, H * k))
    palette = sample.quantize(colors=colors, method=Image.Quantize.MEDIANCUT)
    q = [fr.quantize(palette=palette, dither=Image.Dither.NONE) for fr in frames]
    q[0].save(path, "GIF", save_all=True, append_images=q[1:], duration=durations, loop=0, disposal=1)
