package de.gu471.yashelf

import kotlin.math.*

/**
 * Guides through four photos: four dots lie on the book, and the circle in the middle of the image has to go onto each in turn. This way the camera is in four
 * different places and a reflection is in a different spot each time ([Composer]). Pure computation, testable without a camera.
 */
class PhotoGuide {
    class Progress(val hint: String, val trigger: Boolean, val target: Int?)
    val done = mutableSetOf<Int>()
    private var before: List<Corner>? = null; private var steady = 0; private var sharpest = 0.0

    /** Call for every camera image. [form] = width divided by height of the image. [sharpness] in any unit, it is compared with the best so far. */
    fun picture(e: List<Corner>?, sharpness: Double, form: Float): Progress {
        val old = before; before = e; if (done.size == 4) return Progress(tr("Done."), false, null)
        if (e == null) { steady = 0; return Progress(tr("Looking for the book … All of it must be in the picture, ideally on a light, plain surface."), false, null) }
        val target = (0..3).filter { it !in done }.minBy { distance(point(e, it), form) }
        val wide = max(e[1].x, e[2].x) - min(e[0].x, e[3].x); val tall = max(e[2].y, e[3].y) - min(e[0].y, e[1].y)
        if (max(wide, tall) > .66f) { steady = 0; return Progress(tr("A little further away."), false, target) }
        if (max(wide, tall) < .36f) { steady = 0; return Progress(tr("A little closer."), false, target) }
        if (e.any { it.x !in MARGIN_FREE..1 - MARGIN_FREE || it.y !in MARGIN_FREE..1 - MARGIN_FREE }) { steady = 0; return Progress(tr("The whole book must be in the picture, move back a little."), false, target) }
        sharpest = max(sharpest * .98, sharpness)
        if (distance(point(e, target), form) > HIT_TOLERANCE) { steady = 0; return Progress(tr("Move the circle onto the dot ({0} of 4 photos).", done.size), false, target) }
        val movement = old?.zip(e)?.maxOf { (a, b) -> hypot(a.x - b.x, (a.y - b.y) / form) } ?: 1f
        steady = if (movement < .015f && sharpness >= sharpest * .6) steady + 1 else 0
        return if (steady >= 2) { steady = 0; Progress(tr("Taking photo …"), true, target) } else Progress(tr("Hold still …"), false, target)
    }
    private fun distance(p: Corner, form: Float) = hypot(p.x - .5f, (p.y - .5f) / form)

    companion object {
        const val HIT_TOLERANCE = .05f
        private const val MARGIN_FREE = .03f   // Margin to the image border: the hand still drifts a bit before the photo is taken
        /** If the photo is clearly blurrier than the viewfinder image shortly before, it was shaken. Both at 480 × 640. */
        fun blurred(photo: PixelImage, viewfinderSharpness: Double) = sharpness(photo) < viewfinderSharpness * .45
        private val PLACES = listOf(.3f to .3f, .7f to .3f, .7f to .7f, .3f to .7f)
        /** Position of dot [i] in the camera image. */
        fun point(e: List<Corner>, i: Int): Corner { val (u, v) = PLACES[i]
            fun m(a: Float, b: Float, c: Float, d: Float) = (a * (1 - u) + b * u) * (1 - v) + (d * (1 - u) + c * u) * v
            return Corner(m(e[0].x, e[1].x, e[2].x, e[3].x), m(e[0].y, e[1].y, e[2].y, e[3].y)) }
        /** Sharpness: mean strength of fine brightness jumps in the middle of the image. */
        fun sharpness(q: PixelImage): Double { var s = 0.0; var n = 0; fun g(i: Int) = q.argb[i] shr 8 and 255
            for (y in q.height / 4 until q.height * 3 / 4 step 2) for (x in q.width / 4 until q.width * 3 / 4 step 2) { val i = y * q.width + x; val d = (4 * g(i) - g(i - 1) - g(i + 1) - g(i - q.width) - g(i + q.width)).toDouble(); s += d * d; n++ }
            return s / max(1, n) }
    }
}
