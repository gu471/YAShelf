package de.gu471.yashelf

import kotlin.test.*

class VerfolgungTest {
    private fun lage(dx: Float) = listOf(Ecke(.2f + dx, .2f), Ecke(.7f + dx, .2f), Ecke(.7f + dx, .8f), Ecke(.2f + dx, .8f))

    @Test fun einzelnerFehlgriffWirdUebergangen() { val v = Verfolgung(); repeat(3) { v.bild(lage(0f)) }
        assertEquals(.2f, v.bild(lage(.25f))!![0].x, .001f); assertEquals(.2f, v.bild(lage(0f))!![0].x, .001f) }

    @Test fun neueLageGiltNachDreiGleichenBildern() { val v = Verfolgung(); repeat(3) { v.bild(lage(0f)) }
        repeat(2) { assertEquals(.2f, v.bild(lage(.25f))!![0].x, .001f) }; assertEquals(.45f, v.bild(lage(.25f))!![0].x, .001f) }

    @Test fun kurzeLueckenUeberbruecktLangeNicht() { val v = Verfolgung(); assertNull(v.bild(null)); repeat(3) { v.bild(lage(0f)) }
        repeat(8) { assertNotNull(v.bild(null)) }; assertNull(v.bild(null)) }
}
