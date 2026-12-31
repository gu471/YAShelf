package de.gu471.yashelf

import kotlin.math.*

/**
 * Führt durch vier Fotos: Auf dem Buch liegen vier Punkte, der Kreis in der Bildmitte muss nacheinander auf jeden. So steht die Kamera viermal
 * woanders und eine Spiegelung liegt jedes Mal an einer anderen Stelle ([Zusammensetzen]). Rein rechnerisch, ohne Kamera testbar.
 */
class Fotofuehrung {
    class Stand(val hinweis: String, val ausloesen: Boolean, val ziel: Int?)
    val erledigt = mutableSetOf<Int>()
    private var vorher: List<Ecke>? = null; private var ruhig = 0; private var schaerfste = 0.0

    /** Für jedes Kamerabild aufrufen. [form] = Breite durch Höhe des Bilds. [schaerfe] in beliebiger Einheit, verglichen wird mit dem bisher Besten. */
    fun bild(e: List<Ecke>?, schaerfe: Double, form: Float): Stand {
        val alt = vorher; vorher = e; if (erledigt.size == 4) return Stand(tr("Fertig."), false, null)
        if (e == null) { ruhig = 0; return Stand(tr("Suche das Buch … Es muss ganz im Bild sein, am besten auf hellem, ruhigem Grund."), false, null) }
        val ziel = (0..3).filter { it !in erledigt }.minBy { abstand(punkt(e, it), form) }
        val breit = max(e[1].x, e[2].x) - min(e[0].x, e[3].x); val hoch = max(e[2].y, e[3].y) - min(e[0].y, e[1].y)
        if (max(breit, hoch) > .66f) { ruhig = 0; return Stand(tr("Etwas weiter weg."), false, ziel) }
        if (max(breit, hoch) < .36f) { ruhig = 0; return Stand(tr("Etwas näher heran."), false, ziel) }
        if (e.any { it.x !in FREI..1 - FREI || it.y !in FREI..1 - FREI }) { ruhig = 0; return Stand(tr("Das Buch muss ganz im Bild sein, etwas weiter weg."), false, ziel) }
        schaerfste = max(schaerfste * .98, schaerfe)
        if (abstand(punkt(e, ziel), form) > TREFFER) { ruhig = 0; return Stand(tr("Kreis auf den Punkt führen ({0} von 4 Fotos).", erledigt.size), false, ziel) }
        val bewegt = alt?.zip(e)?.maxOf { (a, b) -> hypot(a.x - b.x, (a.y - b.y) / form) } ?: 1f
        ruhig = if (bewegt < .015f && schaerfe >= schaerfste * .6) ruhig + 1 else 0
        return if (ruhig >= 2) { ruhig = 0; Stand(tr("Aufnahme …"), true, ziel) } else Stand(tr("Ruhig halten …"), false, ziel)
    }
    private fun abstand(p: Ecke, form: Float) = hypot(p.x - .5f, (p.y - .5f) / form)

    companion object {
        const val TREFFER = .05f
        private const val FREI = .03f   // Abstand zum Bildrand: Bis zum Foto wandert die Hand noch etwas
        /** Ist das Foto gegenüber dem Sucherbild kurz davor deutlich unschärfer, war es verwackelt. Beide auf 480 × 640. */
        fun verwackelt(foto: Punkte, sucher: Double) = schaerfe(foto) < sucher * .45
        private val ORTE = listOf(.3f to .3f, .7f to .3f, .7f to .7f, .3f to .7f)
        /** Lage des Punkts [i] im Kamerabild. */
        fun punkt(e: List<Ecke>, i: Int): Ecke { val (u, v) = ORTE[i]
            fun m(a: Float, b: Float, c: Float, d: Float) = (a * (1 - u) + b * u) * (1 - v) + (d * (1 - u) + c * u) * v
            return Ecke(m(e[0].x, e[1].x, e[2].x, e[3].x), m(e[0].y, e[1].y, e[2].y, e[3].y)) }
        /** Schärfe: mittlere Stärke feiner Helligkeitssprünge in der Bildmitte. */
        fun schaerfe(q: Punkte): Double { var s = 0.0; var n = 0; fun g(i: Int) = q.argb[i] shr 8 and 255
            for (y in q.hoehe / 4 until q.hoehe * 3 / 4 step 2) for (x in q.breite / 4 until q.breite * 3 / 4 step 2) { val i = y * q.breite + x; val d = (4 * g(i) - g(i - 1) - g(i + 1) - g(i - q.breite) - g(i + q.breite)).toDouble(); s += d * d; n++ }
            return s / max(1, n) }
    }
}
