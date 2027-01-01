package de.gu471.yashelf

import kotlin.math.hypot

/** Calms the corners in the viewfinder: smooths small movements, ignores individual misses and only jumps once the new position is confirmed. */
class Tracking {
    private var nowTime: List<Corner>? = null; private var new: List<Corner>? = null; private var confirmed = 0; private var lost = 0
    fun picture(e: List<Corner>?): List<Corner>? {
        val q = nowTime
        if (e != null && q != null && distance(e, q) < .1f) { nowTime = q.zip(e) { a, b -> Corner(a.x * .4f + b.x * .6f, a.y * .4f + b.y * .6f) }; lost = 0; confirmed = 0; new = null; return nowTime }
        lost++
        if (e != null) { confirmed = if (new?.let { distance(e, it) < .08f } == true) confirmed + 1 else 1; new = e; if (confirmed >= 3) { nowTime = e; lost = 0; confirmed = 0; new = null } }
        if (lost > 8) nowTime = null
        return nowTime
    }
    companion object { fun distance(a: List<Corner>, b: List<Corner>) = a.zip(b).maxOf { (p, q) -> hypot(p.x - q.x, p.y - q.y) } }
}
