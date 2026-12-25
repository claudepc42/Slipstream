package org.schabi.newpipe.windtunnel

import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.sqrt

/**
 * A current that runs along a straight middle line and parts around round things sitting on it.
 *
 * [FlowField] can do this for any shape anywhere, but takes a moment. This one uses the textbook
 * formula for a cylinder in a slow stream, so it is quick enough to be asked again for every frame
 * while something moves along the line. All values share one unit, dp in the app.
 */
class Parting(capacity: Int = 16) {
    private var count = 0
    private var centers = FloatArray(capacity)
    private var radii = FloatArray(capacity)

    // what matters at the place last given to [moveTo]
    private var near = 0
    private var strength = FloatArray(capacity)
    private var distance = FloatArray(capacity)

    /** Forgets everything on the line. */
    fun clear() {
        count = 0
        near = 0
    }

    /** Puts something round on the middle line. */
    fun add(center: Float, radius: Float) {
        if (count == centers.size) {
            centers = centers.copyOf(count * 2)
            radii = radii.copyOf(count * 2)
            strength = FloatArray(count * 2)
            distance = FloatArray(count * 2)
        }
        centers[count] = center
        radii[count] = radius
        count++
    }

    /** How close [x] is to the next thing, measured in its own radii. Lines are straight beyond [REACH]. */
    fun closeness(x: Float): Float {
        var least = Float.MAX_VALUE
        for (i in 0 until count) least = minOf(least, abs(x - centers[i]) / radii[i])
        return least
    }

    /** Chooses the place along the line that [part] is asked about next. */
    fun moveTo(x: Float) {
        near = 0
        for (i in 0 until count) {
            val away = x - centers[i]
            val part = away / (radii[i] * REACH)
            if (abs(part) >= 1f) continue
            // the formula never quite ends; this lets it run out softly
            val fade = 1 - part * part
            strength[near] = radii[i] * radii[i] * fade * fade
            distance[near] = away * away
            near++
        }
    }

    /**
     * @param value how far a line runs from the middle line where nothing is in its way
     * @return how far it runs from the middle line here
     */
    fun part(value: Float): Float {
        if (near == 0 || value == 0f) return value
        val v = abs(value)
        var all = 0f
        for (i in 0 until near) all += strength[i]

        // Looks for the d with d * (1 - sum(strength / (distance + d * d))) = v. It lies between these.
        var low = v
        var high = (v + sqrt(v * v + 4 * all)) / 2
        var d = high
        repeat(STEPS) {
            val square = d * d
            var pull = 0f
            var slope = 1f
            for (i in 0 until near) {
                val q = distance[i] + square
                pull += strength[i] / q
                slope -= strength[i] * (distance[i] - square) / (q * q)
            }
            val miss = d * (1 - pull) - v
            if (miss > 0) high = d else low = d
            // the last steps are smaller than what a Float can tell apart, so stay within what is known
            d = if (slope > 0) (d - miss / slope).coerceIn(low, high) else (low + high) / 2
        }
        return d * sign(value)
    }

    companion object {
        /** Beyond this many radii a line does not notice an obstacle any more. */
        const val REACH = 5f
        private const val STEPS = 4
    }
}
