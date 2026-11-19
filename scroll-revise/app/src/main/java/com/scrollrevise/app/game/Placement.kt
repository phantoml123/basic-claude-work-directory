package com.scrollrevise.app.game

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * The geometry of placing buildings freely on the ground: whether a point is on a building, whether two buildings'
 * footprints overlap, and whether one fits inside the base's circle. A footprint is a circle or a rectangle (turned by
 * an angle, in radians, about its centre).
 */
object Placement {
    /** A little room kept between buildings, so they never quite touch. */
    const val GAP = 0.04

    /** Is the point (px, py) on a [shape] centred at (x, y), turned by [angle]? */
    fun contains(shape: Footprint, x: Double, y: Double, angle: Double, px: Double, py: Double): Boolean {
        val dx = px - x
        val dy = py - y
        if (shape.round) return dx * dx + dy * dy <= shape.a * shape.a
        val c = cos(-angle)
        val s = sin(-angle)
        val lx = dx * c - dy * s
        val ly = dx * s + dy * c
        return abs(lx) <= shape.a / 2 && abs(ly) <= shape.b / 2
    }

    /** The corners of a rectangular footprint, going round. */
    fun corners(shape: Footprint, x: Double, y: Double, angle: Double): List<Pair<Double, Double>> {
        val c = cos(angle)
        val s = sin(angle)
        val hw = shape.a / 2
        val hd = shape.b / 2
        return listOf(-hw to -hd, hw to -hd, hw to hd, -hw to hd).map { (lx, ly) -> (x + lx * c - ly * s) to (y + lx * s + ly * c) }
    }

    /** Does the whole of [shape] (at x, y, turned by [angle]) lie within a circle of [radius] round the middle? */
    fun inside(shape: Footprint, x: Double, y: Double, angle: Double, radius: Double): Boolean {
        val d = hypot(x, y)
        return when {
            shape.round -> d + shape.a <= radius + 1e-9
            // (Quick answers from its bounding circle before working out the corners.)
            d + shape.reach <= radius + 1e-9 -> true
            d - shape.reach > radius + 1e-9 -> false
            else -> corners(shape, x, y, angle).all { (cx, cy) -> hypot(cx, cy) <= radius + 1e-9 }
        }
    }

    /** Do two footprints overlap (or come closer than [GAP])? */
    fun overlaps(a: Footprint, ax: Double, ay: Double, aAngle: Double, b: Footprint, bx: Double, by: Double, bAngle: Double): Boolean {
        // Quick test: too far apart for even their bounding circles to touch.
        if (hypot(ax - bx, ay - by) > a.reach + b.reach + GAP) return false
        return when {
            a.round && b.round -> hypot(ax - bx, ay - by) < a.a + b.a + GAP
            a.round -> circleRect(ax, ay, a.a + GAP, b, bx, by, bAngle)
            b.round -> circleRect(bx, by, b.a + GAP, a, ax, ay, aAngle)
            else -> rectRect(a, ax, ay, aAngle, b, bx, by, bAngle)
        }
    }

    private fun circleRect(cx: Double, cy: Double, r: Double, rect: Footprint, x: Double, y: Double, angle: Double): Boolean {
        val c = cos(-angle)
        val s = sin(-angle)
        val dx = cx - x
        val dy = cy - y
        val lx = dx * c - dy * s
        val ly = dx * s + dy * c
        val nx = lx.coerceIn(-rect.a / 2, rect.a / 2)
        val ny = ly.coerceIn(-rect.b / 2, rect.b / 2)
        return hypot(lx - nx, ly - ny) < r
    }

    /** Separating axes: two rectangles overlap unless some edge direction of one keeps their shadows apart. */
    private fun rectRect(a: Footprint, ax: Double, ay: Double, aAngle: Double, b: Footprint, bx: Double, by: Double, bAngle: Double): Boolean {
        val ca = corners(a, ax, ay, aAngle)
        val cb = corners(b, bx, by, bAngle)
        for (angle in listOf(aAngle, aAngle + Math.PI / 2, bAngle, bAngle + Math.PI / 2)) {
            val ux = cos(angle)
            val uy = sin(angle)
            val pa = ca.map { it.first * ux + it.second * uy }
            val pb = cb.map { it.first * ux + it.second * uy }
            if (pa.max() + GAP <= pb.min() || pb.max() + GAP <= pa.min()) return false
        }
        return true
    }

    /**
     * A free spot for [shape] inside [radius], clear of [others] (each a footprint, centre and angle): the first that
     * fits, spiralling out from near (startX, startY). Null if nowhere does.
     */
    fun freeSpot(
        shape: Footprint, radius: Double, others: List<Placed>, angle: Double = 0.0, startX: Double = 0.0, startY: Double = 0.0,
    ): Pair<Double, Double>? {
        val step = 0.25
        var ring = 0
        // (Rings further out than this from the start lie wholly outside the circle.)
        val maxRing = ((radius + hypot(startX, startY)) / step).toInt() + 2
        while (ring <= maxRing) {
            val n = max(1, ring * 6)
            for (k in 0 until n) {
                val a = 2 * Math.PI * k / n
                val x = startX + ring * step * cos(a)
                val y = startY + ring * step * sin(a)
                if (!inside(shape, x, y, angle, radius)) continue
                if (others.none { overlaps(shape, x, y, angle, it.shape, it.x, it.y, it.angle) }) return x to y
            }
            ring++
        }
        return null
    }
}
