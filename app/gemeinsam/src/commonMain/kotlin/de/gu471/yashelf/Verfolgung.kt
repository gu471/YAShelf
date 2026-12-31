package de.gu471.yashelf

import kotlin.math.hypot

/** Beruhigt die Ecken im Sucher: glättet kleine Bewegungen, übergeht einzelne Fehlgriffe und springt erst, wenn die neue Lage sich bestätigt. */
class Verfolgung {
    private var jetzt: List<Ecke>? = null; private var neu: List<Ecke>? = null; private var bestaetigt = 0; private var verloren = 0
    fun bild(e: List<Ecke>?): List<Ecke>? {
        val q = jetzt
        if (e != null && q != null && abstand(e, q) < .1f) { jetzt = q.zip(e) { a, b -> Ecke(a.x * .4f + b.x * .6f, a.y * .4f + b.y * .6f) }; verloren = 0; bestaetigt = 0; neu = null; return jetzt }
        verloren++
        if (e != null) { bestaetigt = if (neu?.let { abstand(e, it) < .08f } == true) bestaetigt + 1 else 1; neu = e; if (bestaetigt >= 3) { jetzt = e; verloren = 0; bestaetigt = 0; neu = null } }
        if (verloren > 8) jetzt = null
        return jetzt
    }
    companion object { fun abstand(a: List<Ecke>, b: List<Ecke>) = a.zip(b).maxOf { (p, q) -> hypot(p.x - q.x, p.y - q.y) } }
}
