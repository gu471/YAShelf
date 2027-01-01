package de.gu471.yashelf

import kotlin.math.*

/** Bild als ARGB-Punkte, zeilenweise. */
class Punkte(val argb: IntArray, val breite: Int, val hoehe: Int)
data class Ecke(val x: Float, val y: Float)   // Anteil 0..1 von links bzw. oben

object Entzerren {
    /** Schneidet das Viereck (links oben, rechts oben, rechts unten, links unten) aus und zieht es gerade; höchstens [maxHoehe] Punkte hoch oder genau [groesse]. */
    fun geradeziehen(q: Punkte, ecken: List<Ecke>, maxHoehe: Int = 1200, groesse: Pair<Int, Int>? = null): Punkte {
        val p = ecken.map { it.x * (q.breite - 1).toDouble() to it.y * (q.hoehe - 1).toDouble() }
        fun weite(a: Int, b: Int) = hypot(p[a].first - p[b].first, p[a].second - p[b].second)
        val b0 = max(weite(0, 1), weite(3, 2)); val h0 = max(weite(0, 3), weite(1, 2)); val f = min(1.0, maxHoehe / h0)
        val b = groesse?.first ?: max(1, (b0 * f).roundToInt()); val h = groesse?.second ?: max(1, (h0 * f).roundToInt())
        // Abbildung Einheitsquadrat → Viereck (projektiv)
        val (x0, y0) = p[0]; val (x1, y1) = p[1]; val (x2, y2) = p[2]; val (x3, y3) = p[3]
        val dx1 = x1 - x2; val dx2 = x3 - x2; val dy1 = y1 - y2; val dy2 = y3 - y2; val sx = x0 - x1 + x2 - x3; val sy = y0 - y1 + y2 - y3
        val n = dx1 * dy2 - dx2 * dy1; require(abs(n) > 1e-6) { tr("Ecken liegen auf einer Linie") }
        val g = (sx * dy2 - dx2 * sy) / n; val k = (dx1 * sy - sx * dy1) / n
        val a = x1 - x0 + g * x1; val c = x3 - x0 + k * x3; val d = y1 - y0 + g * y1; val e = y3 - y0 + k * y3
        val proben = max(1, ceil(1 / f).toInt()).coerceAtMost(4)   // beim Verkleinern mitteln, sonst flimmert Schrift
        val aus = IntArray(b * h)
        for (y in 0 until h) for (x in 0 until b) {
            var r = 0.0; var gr = 0.0; var bl = 0.0
            for (py in 0 until proben) for (px in 0 until proben) {
                val u = (x + (px + 0.5) / proben) / b; val v = (y + (py + 0.5) / proben) / h; val w = g * u + k * v + 1
                val qx = ((a * u + c * v + x0) / w).coerceIn(0.0, q.breite - 1.0); val qy = ((d * u + e * v + y0) / w).coerceIn(0.0, q.hoehe - 1.0)
                val ix = min(qx.toInt(), max(0, q.breite - 2)); val iy = min(qy.toInt(), max(0, q.hoehe - 2)); val fx = qx - ix; val fy = qy - iy
                for (j in 0..1) for (i in 0..1) {
                    val z = q.argb[min(iy + j, q.hoehe - 1) * q.breite + min(ix + i, q.breite - 1)]; val t = (if (i == 0) 1 - fx else fx) * (if (j == 0) 1 - fy else fy)
                    r += (z shr 16 and 255) * t; gr += (z shr 8 and 255) * t; bl += (z and 255) * t
                }
            }
            val m = proben * proben
            aus[y * b + x] = (255 shl 24) or ((r / m).roundToInt() shl 16) or ((gr / m).roundToInt() shl 8) or (bl / m).roundToInt()
        }
        return Punkte(aus, b, h)
    }
}

/** Sammelt Textzeilen aus vielen Kamerabildern; es zählt nur, was in zwei Bildern gleich gelesen wurde. Neues steht oben. */
class Textzeilen(private val hoechstens: Int = 12) {
    private val einmal = HashSet<String>(); var zeilen: List<String> = emptyList(); private set
    fun dazu(gelesen: List<String>) { for (z in gelesen.map { it.trim() }) { val k = sortierForm(z)
        if (k.count { it.isLetterOrDigit() } < 3 || k.length * 2 < z.length || zeilen.any { sortierForm(it) == k }) continue
        if (!einmal.add(k)) zeilen = (listOf(z) + zeilen).take(hoechstens) } }
}

/** Entscheidet beim Stapel-Scan, was ein erkannter Barcode auslöst. Die Kamera meldet denselben Code viele Male je Sekunde. */
class Stapel(private val pauseMs: Long = 2500, private val lesen: (String) -> String?) {
    enum class Art { NEU, SCHON_DA }
    private val zuletzt = HashMap<String, Long>(); private var kandidat: String? = null
    /** null = nichts tun. [bekannt]: steht die Nummer schon in der Liste? */
    fun gesehen(code: String, jetzt: Long, bekannt: (String) -> Boolean): Pair<String, Art>? {
        val nr = lesen(code) ?: return null
        if (kandidat != nr && nr !in zuletzt) { kandidat = nr; return null }   // zweimal hintereinander gleich, gegen Lesefehler
        val vorher = zuletzt.put(nr, jetzt)
        if (vorher != null && jetzt - vorher < pauseMs) return null                  // liegt noch vor der Kamera
        return nr to if (vorher != null || bekannt(nr)) Art.SCHON_DA else Art.NEU
    }
}
