package de.gu471.yashelf

import kotlin.test.*

class TrackingTest {
    private fun placement(dx: Float) = listOf(Corner(.2f + dx, .2f), Corner(.7f + dx, .2f), Corner(.7f + dx, .8f), Corner(.2f + dx, .8f))

    @Test fun singleMisreadIsIgnored() { val v = Tracking(); repeat(3) { v.picture(placement(0f)) }
        assertEquals(.2f, v.picture(placement(.25f))!![0].x, .001f); assertEquals(.2f, v.picture(placement(0f))!![0].x, .001f) }

    @Test fun newPlacementAppliesAfterThreeEqualFrames() { val v = Tracking(); repeat(3) { v.picture(placement(0f)) }
        repeat(2) { assertEquals(.2f, v.picture(placement(.25f))!![0].x, .001f) }; assertEquals(.45f, v.picture(placement(.25f))!![0].x, .001f) }

    @Test fun bridgesShortGapsNotLongOnes() { val v = Tracking(); assertNull(v.picture(null)); repeat(3) { v.picture(placement(0f)) }
        repeat(8) { assertNotNull(v.picture(null)) }; assertNull(v.picture(null)) }
}
