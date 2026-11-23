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


def _cut(m, caps, pts, n, d, tag):
    """Keep the part of a piece with n.x <= d. The piece is its outside surface [m] (a triangle mesh) and its fracture
    faces [caps] (outlines: (normal, loop of places, which neighbour it faces)); the cut adds a new fracture face along
    the plane (facing [tag]). Returns the new (m, caps), or None if nothing is left."""
    s = pts.p[:pts.n] @ n - d
    s = np.where(np.abs(s) < 1e-9, 1e-9, s)  # nothing exactly on the plane: every crossing is a clean one
    pts.cache = {}
    sv = s[m.gid]
    out = sv > 0
    o = out[m.tris]
    count = o.sum(1) if len(m.tris) else np.zeros(0, int)
    cap_out = [s[loop] > 0 for _, loop, _ in caps]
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
    for (nk, loop, kt), co in zip(caps, cap_out):
        if not co.any():
            kept.append((nk, loop, kt))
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
                kept.append((nk, out_loop, kt))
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
        kept.append((n.copy(), loop, tag))
    return m, kept


def _inside(P, Q):
    """Which of the points Q (m, 2) are inside the polygon P (k, 2) (even-odd rule)."""
    a, b = P, np.roll(P, -1, axis=0)
    qy, qx = Q[:, 1:2], Q[:, 0:1]
    crosses = (a[None, :, 1] > qy) != (b[None, :, 1] > qy)
    x_at = a[None, :, 0] + (qy - a[None, :, 1]) * (b[None, :, 0] - a[None, :, 0]) / np.where(
        np.abs(b[None, :, 1] - a[None, :, 1]) < 1e-15, 1e-15, b[None, :, 1] - a[None, :, 1])
    return ((crosses & (qx < x_at)).sum(1) % 2) == 1


def _edge_distance(P, Q):
    """How far each point of Q (m, 2) is from the outline of polygon P (k, 2)."""
    a, b = P[None, :, :], np.roll(P, -1, axis=0)[None, :, :]
    q = Q[:, None, :]
    ab = b - a
    t = np.clip(((q - a) * ab).sum(2) / np.maximum((ab * ab).sum(2), 1e-18), 0, 1)
    return np.linalg.norm(q - (a + t[..., None] * ab), axis=2).min(1)


def _orient(a, b, c):
    return (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0])


def _in_circle(a, b, c, d):
    """Positive when d is inside the circle through the counter-clockwise triangle a, b, c."""
    m = np.array([[a[0] - d[0], a[1] - d[1], (a[0] - d[0]) ** 2 + (a[1] - d[1]) ** 2],
                  [b[0] - d[0], b[1] - d[1], (b[0] - d[0]) ** 2 + (b[1] - d[1]) ** 2],
                  [c[0] - d[0], c[1] - d[1], (c[0] - d[0]) ** 2 + (c[1] - d[1]) ** 2]])
    return float(np.linalg.det(m))


def triangulate(P, Q):
    """Triangles filling the polygon P (k, 2, counter-clockwise) using the points Q (m, 2) inside it too: the polygon is
    ear-clipped, each inner point splits the triangle it falls in, then edges are flipped until the triangles are as
    even as they can be (Delaunay), never across the outline. Indices are into P then Q."""
    pts = np.concatenate([P, Q]) if len(Q) else P
    T = [list(t) for t in ear_clip(P)]
    k = len(P)
    for qi in range(len(Q)):
        q = pts[k + qi]
        A = np.array(T)
        a, b, c = pts[A[:, 0]], pts[A[:, 1]], pts[A[:, 2]]
        w = np.stack([_cross2(b - a, q - a), _cross2(c - b, q - b), _cross2(a - c, q - c)], 1)
        area = _cross2(b - a, c - a)
        ok = area > 1e-14
        score = np.where(ok, w.min(1) / np.where(ok, area, 1), -np.inf)
        t = int(np.argmax(score))
        if score[t] < -1e-9:
            continue
        i, j, l = T[t]
        T[t] = [i, j, k + qi]
        T.append([j, l, k + qi])
        T.append([l, i, k + qi])
    # Flip to Delaunay (the outline's edges have no twin inside, so they are never flipped).
    owner = {}
    for ti, (a, b, c) in enumerate(T):
        owner[(a, b)] = ti
        owner[(b, c)] = ti
        owner[(c, a)] = ti
    stack = list(owner.keys())
    flips = 0
    while stack and flips < 20 * len(T):
        a, b = stack.pop()
        t1 = owner.get((a, b))
        t2 = owner.get((b, a))
        if t1 is None or t2 is None:
            continue
        tri1, tri2 = T[t1], T[t2]
        c = next(v for v in tri1 if v != a and v != b)
        d = next(v for v in tri2 if v != a and v != b)
        pa, pb, pc, pd = pts[a], pts[b], pts[c], pts[d]
        if _orient(pa, pb, pc) <= 0 or _in_circle(pa, pb, pc, pd) <= 1e-15:
            continue
        if _orient(pa, pd, pc) <= 1e-15 or _orient(pd, pb, pc) <= 1e-15:
            continue  # not convex: can't flip
        for e in ((tri1[0], tri1[1]), (tri1[1], tri1[2]), (tri1[2], tri1[0]), (tri2[0], tri2[1]), (tri2[1], tri2[2]), (tri2[2], tri2[0])):
            owner.pop(e, None)
        T[t1] = [a, d, c]
        T[t2] = [d, b, c]
        for ti in (t1, t2):
            x, y, z = T[ti]
            owner[(x, y)] = ti
            owner[(y, z)] = ti
            owner[(z, x)] = ti
        stack += [(a, d), (d, a), (d, b), (b, d), (b, c), (c, b), (c, a), (a, c)]
        flips += 1
    return pts, np.array(T, np.int64).reshape(-1, 3)


def _fill(m, caps, pts, cap_colour, rough=None, spacing=0.07, me=0, rng=None):
    """The finished piece: its outside surface, and its fracture faces filled in. With [rough] (points -> how far to push
    each one out of its face), the faces get inner points [spacing] apart and are pushed in and out by it, tapering to
    nothing at their edges so they still meet the surface and each other; each face between two pieces is pushed the
    same way for both (along the line from the lower-numbered piece's point to the other's), so they still fit.
    Returns (outside, faces), each (pos, nrm, col, tris, gid)."""
    pos, nrm, col, gid, tris = [], [], [], [], []
    base = 0
    next_gid = pts.n
    rng = rng or np.random.default_rng(0)
    for nk, loop, tag in caps:
        u, v = _basis(nk)
        P3 = pts.p[loop]
        P2 = np.stack([P3 @ u, P3 @ v], 1)
        if _area(P2) <= 0:
            Stats.holes += 1  # an island inside another face (a hole right through it): rare, left open
            continue
        Q = np.zeros((0, 2))
        if rough is not None:
            # A jittered triangular grid of inner points, kept clear of the outline.
            lo, hi = P2.min(0), P2.max(0)
            ys = np.arange(lo[1] + spacing / 2, hi[1], spacing * 0.866)
            grid = [(x + (r % 2) * spacing / 2, y) for r, y in enumerate(ys) for x in np.arange(lo[0] + spacing / 2, hi[0], spacing)]
            if grid:
                Q = np.array(grid) + rng.uniform(-0.25, 0.25, (len(grid), 2)) * spacing
                Q = Q[_inside(P2, Q)]
                if len(Q):
                    Q = Q[_edge_distance(P2, Q) > 0.55 * spacing]
        A2, T = triangulate(P2, Q)
        plane = float(P3[0] @ nk)
        X = (A2[:, 0:1] * u + A2[:, 1:2] * v) + nk * plane
        X[:len(loop)] = P3                       # the outline exactly where it was (bit for bit)
        if rough is not None and len(Q):
            canon = nk if me < tag else -nk
            inner = slice(len(loop), len(X))
            d = _edge_distance(P2, A2[inner])
            t = np.clip(d / (1.3 * spacing), 0, 1)
            X[inner] += canon * (rough(X[inner]) * t * t * (3 - 2 * t))[:, None]
        # Shading normals from the (now rough) face itself.
        fn = np.cross(X[T[:, 1]] - X[T[:, 0]], X[T[:, 2]] - X[T[:, 0]])
        N = np.zeros_like(X)
        for c3 in range(3):
            np.add.at(N, T[:, c3], fn)
        N /= np.maximum(np.linalg.norm(N, axis=1, keepdims=True), 1e-12)
        flip = (N @ nk) < 0.2
        N[flip] = nk
        pos.append(X)
        nrm.append(N)
        col.append(cap_colour(X))
        g = np.concatenate([np.array(loop, np.int64), np.arange(next_gid, next_gid + len(X) - len(loop))])
        next_gid += len(X) - len(loop)
        gid.append(g)
        tris.append(T + base)
        base += len(X)
    faces = (np.concatenate(pos), np.concatenate(nrm), np.concatenate(col), np.concatenate(tris), np.concatenate(gid)) \
        if pos else (np.zeros((0, 3)), np.zeros((0, 3)), np.zeros((0, 3)), np.zeros((0, 3), np.int64), np.zeros(0, np.int64))
    return (m.pos, m.nrm, m.col, m.tris, m.gid), faces


def voronoi_pieces(pos, nrm, col, tris, seeds, cap_colour, rough=None, spacing=0.07, seed=0):
    """The closed mesh (pos, nrm, col, tris) broken into one piece per seed (points inside it). cap_colour(points)
    colours the fracture faces; rough(points), if given, roughens them (see [_fill]). Returns, for each seed, its
    (outside, faces), each (pos, nrm, col, tris, gid) (gid: which corners share a place), or None for a seed whose cell
    missed the mesh."""
    out = []
    rng = np.random.default_rng(seed)
    for i, s in enumerate(seeds):
        pts = _Points(pos)
        m, caps = _Mesh(pos, nrm, col, np.arange(len(pos)), tris), []
        # Nearest neighbours first: they cut the most away, so the later cuts have less to work on.
        order = sorted((j for j in range(len(seeds)) if j != i), key=lambda j: np.linalg.norm(seeds[j] - s))
        cut = (m, caps)
        for j in order:
            n = seeds[j] - s
            n = n / np.linalg.norm(n)
            cut = _cut(m, caps, pts, n, float(n @ (s + seeds[j]) / 2), j)
            if cut is None:
                break
            m, caps = cut
        out.append(None if cut is None else _fill(m, caps, pts, cap_colour, rough, spacing, i, rng))
    return out


def joined(piece):
    """A piece's outside and faces as one mesh (pos, tris, gid), for checking it's closed."""
    (p1, _, _, t1, g1), (p2, _, _, t2, g2) = piece
    return np.concatenate([p1, p2]), np.concatenate([t1, t2 + len(p1)]), np.concatenate([g1, g2])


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
