"""Break a closed triangle mesh into pieces that fit back together: Voronoi fracture.

Points are scattered through the solid; each piece is the part of it nearest one point (a convex cell, cut out by the
planes half way between that point and each of the others). The mesh is cut plane by plane and each cut closed with a
flat face, so every piece is a closed solid: its outside the mesh's own surface (exactly, triangle for triangle), its
inside flat fracture faces, and neighbouring pieces meet face to face.

    pieces = voronoi_pieces(pos, nrm, col, tris, seeds, cap_colour)

Each piece comes back as (pos, nrm, col, tris) in the mesh's own frame; corners where faces meet are split, so the
surface keeps its smooth shading and the fracture faces are crisp and flat.
"""
import numpy as np


class _Mesh:
    """A triangle mesh whose corners carry a shading normal and a colour, and a geometric id: corners at the same place
    (one on the surface, one on a fracture face, say) share it, which is how cuts stay watertight."""

    def __init__(self, pos, nrm, col, gid, tris):
        self.pos, self.nrm, self.col, self.gid, self.tris = pos, nrm, col, gid, tris


def _basis(n):
    a = np.array([1.0, 0, 0]) if abs(n[0]) < 0.9 else np.array([0, 1.0, 0])
    u = np.cross(n, a)
    u /= np.linalg.norm(u)
    return u, np.cross(n, u)


def _cross2(a, b):
    return a[..., 0] * b[..., 1] - a[..., 1] * b[..., 0]


def _area(P):
    return 0.5 * float(_cross2(P, np.roll(P, -1, axis=0)).sum())


def ear_clip(P):
    """Triangles filling a simple polygon (k, 2), counter-clockwise. Returns index triples."""
    n = len(P)
    if n < 3:
        return []
    prv = np.roll(np.arange(n), 1)
    nxt = np.roll(np.arange(n), -1)
    alive = np.ones(n, bool)
    scale = max(float(np.ptp(P[:, 0])), float(np.ptp(P[:, 1])), 1e-9)
    eps = 1e-12 * scale * scale
    out = []
    left, i, stall = n, 0, 0
    while left > 3:
        a, c = prv[i], nxt[i]
        cr = float(_cross2(P[i] - P[a], P[c] - P[i]))
        if abs(cr) <= eps:
            # In line with its neighbours (or doubled back): cut it off as a flat sliver, which draws nothing but keeps
            # every edge of the outline matched to the surface next to it (so later cuts still close up).
            ear, emit = True, True
        elif cr > 0:
            # An ear if no other corner is inside the triangle it would cut off.
            mask = alive.copy()
            mask[[a, i, c]] = False
            Q = P[mask]
            tol = 1e-9 * scale
            inside = (_cross2(P[i] - P[a], Q - P[a]) > tol) & (_cross2(P[c] - P[i], Q - P[i]) > tol) & \
                     (_cross2(P[a] - P[c], Q - P[c]) > tol)
            ear, emit = not inside.any(), True
        else:
            ear = False
        if ear:
            if emit:
                out.append((a, i, c))
            alive[i] = False
            nxt[a], prv[c] = c, a
            left -= 1
            stall = 0
            i = a
        else:
            i = c
            stall += 1
            if stall > left:
                # No ear (a polygon that crosses itself, from a degenerate cut): fan what's left rather than fail.
                rest = [i]
                j = nxt[i]
                while j != i:
                    rest.append(j)
                    j = nxt[j]
                out += [(rest[0], rest[k], rest[k + 1]) for k in range(1, len(rest) - 1)]
                return out
    out.append((prv[i], i, nxt[i]))
    return out


class Stats:
    cuts = 0
    holes = 0
    open_loops = 0
    odd = 0


class _Points:
    """Every place a piece's corners sit (by geometric id), growing as cuts add crossings."""

    def __init__(self, pos):
        self.p = np.array(pos, float)
        self.n = len(pos)
        self.cache = {}

    def add(self, p):
        if self.n == len(self.p):
            self.p = np.concatenate([self.p, np.zeros_like(self.p)])
        self.p[self.n] = p
        self.n += 1
        return self.n - 1

    def crossing(self, ga, gb, s):
        """Where the edge between places ga and gb crosses the plane (s: each place's height above it). Worked out once
        per edge, from the lower id's end, so every face that shares the edge gets the very same point."""
        if ga > gb:
            ga, gb = gb, ga
        hit = self.cache.get((ga, gb))
        if hit is None:
            t = s[ga] / (s[ga] - s[gb])
            hit = (self.add(self.p[ga] + t * (self.p[gb] - self.p[ga])), ga, gb, t)
            self.cache[(ga, gb)] = hit
        return hit


def _cut(m, caps, pts, n, d):
    """Keep the part of a piece with n.x <= d. The piece is its outside surface [m] (a triangle mesh) and its fracture
    faces [caps] (outlines: (normal, loop of places)); the cut adds a new fracture face along the plane. Returns the new
    (m, caps), or None if nothing is left."""
    s = pts.p[:pts.n] @ n - d
    s = np.where(np.abs(s) < 1e-9, 1e-9, s)  # nothing exactly on the plane: every crossing is a clean one
    pts.cache = {}
    sv = s[m.gid]
    out = sv > 0
    o = out[m.tris]
    count = o.sum(1) if len(m.tris) else np.zeros(0, int)
    cap_out = [s[loop] > 0 for _, loop in caps]
    if (len(count) == 0 or count.max() == 0) and not any(c.any() for c in cap_out):
        return m, caps
    if (len(count) == 0 or count.min() == 3) and all(c.all() for c in cap_out):
        return None
    Stats.cuts += 1
    segs = {}  # the new face's outline: place -> next place round it
    # The outside surface: triangles across the plane are cut, their cut edges outline the new face.
    pos, nrm, col, gid = list(m.pos), list(m.nrm), list(m.col), list(m.gid)
    new_vert = {}

    def crossing(a, b):
        key = (a, b) if a < b else (b, a)
        if key in new_vert:
            return new_vert[key]
        g, ga, gb, t = pts.crossing(m.gid[a], m.gid[b], s)
        if m.gid[a] != ga:
            a, b = b, a
        nv = m.nrm[a] + t * (m.nrm[b] - m.nrm[a])
        pos.append(pts.p[g].copy())
        nrm.append(nv / max(np.linalg.norm(nv), 1e-12))
        col.append(m.col[a] + t * (m.col[b] - m.col[a]))
        gid.append(g)
        new_vert[key] = len(pos) - 1
        return new_vert[key]

    tris = [m.tris[count == 0]] if len(count) else []
    for t in (m.tris[(count > 0) & (count < 3)] if len(count) else []):
        oo = out[t]
        if oo.sum() == 2:
            r = int(np.argmin(oo))            # one corner kept: (i, P_ij, P_ki)
            i, j, k = t[r], t[(r + 1) % 3], t[(r + 2) % 3]
            pij, pki = crossing(i, j), crossing(k, i)
            tris.append(np.array([[i, pij, pki]]))
            segs[gid[pki]] = gid[pij]
        else:
            r = int(np.argmax(oo))            # two kept: (i, j, P_jk), (i, P_jk, P_ki)
            k, i, j = t[r], t[(r + 1) % 3], t[(r + 2) % 3]
            pjk, pki = crossing(j, k), crossing(k, i)
            tris.append(np.array([[i, j, pjk], [i, pjk, pki]]))
            segs[gid[pki]] = gid[pjk]
    T = np.concatenate(tris) if tris else np.zeros((0, 3), np.int64)
    used = np.unique(T)
    remap = np.full(len(pos), -1)
    remap[used] = np.arange(len(used))
    m = _Mesh(np.array(pos).reshape(-1, 3)[used], np.array(nrm).reshape(-1, 3)[used], np.array(col).reshape(-1, 3)[used],
              np.array(gid, np.int64)[used], remap[T])
    # The fracture faces already made: each outline cut along the line where it meets the plane.
    kept = []
    for (nk, loop), co in zip(caps, cap_out):
        if not co.any():
            kept.append((nk, loop))
            continue
        if co.all():
            continue
        L = len(loop)
        line = np.cross(n, nk)
        line /= max(np.linalg.norm(line), 1e-12)
        events = []   # (along the line, place, is it where the outline leaves the kept side, index of the edge)
        for e in range(L):
            a, b = loop[e], loop[(e + 1) % L]
            if co[e] != co[(e + 1) % L]:
                g = pts.crossing(a, b, s)[0]
                events.append((float(pts.p[g] @ line), g, not co[e], e))
        if len(events) % 2:
            Stats.odd += 1
            continue
        # Inside the face, the line runs between crossings in pairs (sorted along it): the outline leaves the kept
        # side at one end of each and comes back at the other.
        by_line = sorted(events)
        partner = {}
        ok = True
        for x, y in zip(by_line[0::2], by_line[1::2]):
            if x[2] == y[2]:
                ok = False
                break
            ex, en = (x, y) if x[2] else (y, x)
            partner[ex[1]] = en[1]
            segs[en[1]] = ex[1]   # the new face runs the other way along this edge
        if not ok:
            Stats.odd += 1
            continue
        # Walk the kept outline: in at a crossing, round the kept corners, out at the next crossing, along the line.
        run = {}
        order = sorted(events, key=lambda ev: ev[3])
        for idx, ev in enumerate(order):
            if ev[2]:
                continue
            ext = order[(idx + 1) % len(order)]
            corners = []
            e = (ev[3] + 1) % L
            while True:
                corners.append(loop[e])
                if e == ext[3]:
                    break
                e = (e + 1) % L
            run[ev[1]] = [ev[1]] + corners + [ext[1]]
        while run:
            start = next(iter(run))
            out_loop, g = [], start
            while g in run:
                r = run.pop(g)
                out_loop += r
                g = partner[r[-1]]
            if g == start and len(out_loop) >= 3:
                kept.append((nk, out_loop))
            else:
                Stats.open_loops += 1
    # The new face: chain its outline into loops.
    while segs:
        start, g = next(iter(segs.items()))
        loop = [start]
        del segs[start]
        while g != start and g in segs:
            loop.append(g)
            g = segs.pop(g)
        if g != start or len(loop) < 3:
            Stats.open_loops += 1
            continue
        kept.append((n.copy(), loop))
    return m, kept


def _fill(m, caps, pts, cap_colour):
    """The finished piece as one mesh: its outside surface plus its fracture faces, filled in."""
    pos, nrm, col, gid, tris = [m.pos], [m.nrm], [m.col], [m.gid], [m.tris]
    base = len(m.pos)
    for nk, loop in caps:
        u, v = _basis(nk)
        P3 = pts.p[loop]
        P2 = np.stack([P3 @ u, P3 @ v], 1)
        if _area(P2) <= 0:
            Stats.holes += 1  # an island inside another face (a hole right through it): rare, left open
            continue
        pos.append(P3)
        nrm.append(np.repeat(nk[None, :], len(loop), axis=0))
        col.append(cap_colour(P3))
        gid.append(np.array(loop, np.int64))
        tris.append(np.array(ear_clip(P2), np.int64).reshape(-1, 3) + base)
        base += len(loop)
    return np.concatenate(pos), np.concatenate(nrm), np.concatenate(col), np.concatenate(tris), np.concatenate(gid)


def voronoi_pieces(pos, nrm, col, tris, seeds, cap_colour):
    """The closed mesh (pos, nrm, col, tris) broken into one piece per seed (points inside it). cap_colour(points)
    colours the fracture faces. Returns a list of (pos, nrm, col, tris, gid) (gid: which corners share a place), or
    None for a seed whose cell missed the mesh."""
    out = []
    for i, s in enumerate(seeds):
        pts = _Points(pos)
        m, caps = _Mesh(pos, nrm, col, np.arange(len(pos)), tris), []
        # Nearest neighbours first: they cut the most away, so the later cuts have less to work on.
        order = sorted((j for j in range(len(seeds)) if j != i), key=lambda j: np.linalg.norm(seeds[j] - s))
        for j in order:
            n = seeds[j] - s
            n = n / np.linalg.norm(n)
            cut = _cut(m, caps, pts, n, float(n @ (s + seeds[j]) / 2))
            if cut is None:
                break
            m, caps = cut
        out.append(None if cut is None else _fill(m, caps, pts, cap_colour))
    return out


def volume(pos, tris):
    """The volume a closed, outward-facing mesh encloses."""
    a, b, c = pos[tris[:, 0]], pos[tris[:, 1]], pos[tris[:, 2]]
    return float(np.einsum("ij,ij->i", a, np.cross(b, c)).sum() / 6)


def open_edges(gid, tris):
    """Edges (by place) not shared by exactly one other triangle the other way round: 0 for a closed solid."""
    g = gid[tris]
    e = np.concatenate([g[:, [0, 1]], g[:, [1, 2]], g[:, [2, 0]]])
    fwd = {}
    for a, b in map(tuple, e):
        fwd[(a, b)] = fwd.get((a, b), 0) + 1
    return sum(1 for (a, b), k in fwd.items() if fwd.get((b, a), 0) != k)
