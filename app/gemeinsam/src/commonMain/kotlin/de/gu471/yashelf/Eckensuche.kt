package de.gu471.yashelf

import kotlin.math.*

/**
 * Findet das Buch in der Bildmitte ohne KI: verkleinern, Farbstufen bestimmen (Fläche gegen Fläche, dünne Linien und Schrift zählen kaum), lange
 * fast senkrechte und waagerechte Linien suchen und das Viereck nehmen, dessen Seiten ringsum innen und außen verschiedene Farben trennen.
 * Reine Kantensuche genügt nicht: Stoffmuster und Möbelkanten liefern auch Linien (Aufnahmen vom 30.12.2026). null = nichts Sicheres.
 */
object Eckensuche {
    private const val LANG = 220; private const val SUCHER = 130; private const val FEIN = 800
    private const val OBEN = 60.0   // auch schwache Kanten zählen: dunkles Cover auf dunklem Tisch
    /** Gewichte der Bewertung, per Suche an Sucheraufnahmen und nachgestellten Covern bestimmt (`--gewichte`). */
    class Gewichte(val kante: Double = 1.36, val kanteMin: Double = .55, val flaeche: Double = .38, val weiter: Double = .87, val form: Double = 1.41, val schief: Double = .25,
                   val farbe: Double = 1.51, val farbeMin: Double = .17, val streifen: Int = 7, val voll: Double = 80.0, val grund: Double = .8)
    private class Linie(val a: Double, val b: Double, val wert: Double, val nah: Double = 0.0)   // senkrecht: x oben/unten, waagerecht: y links/rechts

    private class Quer(val linie: Linie, val links: Pair<Double, Double>, val rechts: Pair<Double, Double>, val wert: Double)

    fun finden(q: Punkte, genau: Boolean = true, g: Gewichte = Gewichte(), zeigen: ((List<Ecke>, String) -> Unit)? = null): List<Ecke>? = Suche(q, genau, g).let { it.finden(zeigen)?.let(it::fein) }

    /** Alles, was über ein Bild ausgerechnet ist: einmal vorbereiten, dann Kandidaten suchen ([kandidaten]) und beliebige Rahmen bewerten ([wert]). Ecken in Anteilen des Bilds. */
    class Suche(private val q: Punkte, private val genau: Boolean = true, private val g: Gewichte = Gewichte()) {
        private val f = max(1.0, max(q.breite, q.hoehe) / (if (genau) LANG else SUCHER).toDouble()); private val b = max(1, (q.breite / f).toInt()); private val h = max(1, (q.hoehe / f).toInt()); private val zuKlein = b < 40 || h < 40
        private val kante = kanten(q, b, h, f); private val farbe = weich(kleiner(q, b, h, f), b, h); private val stufe = stufen(farbe, b, h)
        private val schwelle = DoubleArray(b * h) { max(stufe.first[it], stufe.second[it]) }.also { it.sort() }.let { (it[(it.size * 0.90).toInt()] * 0.8).coerceIn(6.0, 22.0) }
        private val sx = DoubleArray(b * h) { if (stufe.first[it] >= stufe.second[it] * 0.8) min(1.0, stufe.first[it] / schwelle) else 0.0 }; private val sy = DoubleArray(b * h) { if (stufe.second[it] >= stufe.first[it] * 0.8) min(1.0, stufe.second[it] / schwelle) else 0.0 }
        private fun wx(x: Double, y: Double): Double { val i = x.roundToInt(); val j = y.roundToInt(); if (j !in 0 until h) return 0.0; var m = 0.0; for (d in -1..1) if (i + d in 0 until b) m = max(m, sx[j * b + i + d]); return m }
        private fun wy(x: Double, y: Double): Double { val i = x.roundToInt(); val j = y.roundToInt(); if (i !in 0 until b) return 0.0; var m = 0.0; for (d in -1..1) if (j + d in 0 until h) m = max(m, sy[(j + d) * b + i]); return m }
        private fun strecke(a: Pair<Double, Double>, c: Pair<Double, Double>, w: (Double, Double) -> Double, von: Double = .03, bis: Double = .97): Double { var s = 0.0
            for (n in 0 until 24) { val t = von + (bis - von) * n / 23; s += w(a.first + (c.first - a.first) * t, a.second + (c.second - a.second) * t) }; return s / 24 }
        private fun nach(p: List<Pair<Double, Double>>) = p.map { Ecke((it.first / b).toFloat(), (it.second / h).toFloat()) }
        private fun von(e: List<Ecke>) = e.map { it.x.toDouble() * b to it.y.toDouble() * h }
        /** Die besten Rahmen dieses Bilds, höchstens zehn, keine zwei fast gleich. */
        var kandidaten = emptyList<List<Ecke>>(); private set

        /** Wie gut die Seiten von [p] zu einem Buchrand passen, ab etwa 2 sicher; null = keiner. [mindestens]: Kann der Wert nicht mehr erreicht werden, bricht es ab. */
        private fun bewerten(p: List<Pair<Double, Double>>, streng: Boolean, mindestens: Double, zeigen: ((List<Ecke>, String) -> Unit)?): Double? {
            fun weite(i: Int, j: Int) = hypot(p[i].first - p[j].first, p[i].second - p[j].second)
            val breit = (weite(0, 1) + weite(3, 2)) / 2; val hoch = (weite(0, 3) + weite(1, 2)) / 2; val form = breit / hoch
            val flaeche = breit * hoch / (b * h); if (flaeche < .04 || form !in .4..1.3 || !mitteDrin(p, b, h)) return null
            fun seite(i: Int, j: Int, w: (Double, Double) -> Double, von: Double = .03, bis: Double = .97) = strecke(p[i], p[j], w, von, bis)
            val s = listOf(seite(0, 1, ::wy), seite(1, 2, ::wx), seite(3, 2, ::wy), seite(0, 3, ::wx)); val min = s.min(); if (streng && min < .4) return null
            // Ein Buch ist rechtwinklig; schräg gehalten weichen gegenüberliegende Seiten nur wenig voneinander ab
            fun quer(i: Int, j: Int) = (p[j].second - p[i].second) / (p[j].first - p[i].first)
            fun laengs(i: Int, j: Int) = (p[j].first - p[i].first) / (p[j].second - p[i].second)
            val nl = laengs(0, 3); val nr = laengs(1, 2); val no = quer(0, 1); val nu = quer(3, 2); val schief = abs(nl - nr) + abs(no - nu) + .5 * abs((nl + nr) / 2 + (no + nu) / 2)
            val ohne = s.average() * g.kante + min * g.kanteMin + sqrt(flaeche) * g.flaeche - abs(form - .65).coerceAtLeast(.1) * g.form - schief * g.schief
            if (zeigen == null && ohne + g.farbe + g.farbeMin <= mindestens) return null
            // Hinter den Ecken hört die Kante eines Covers auf; Linien quer durchs Bild (Tischkante, Balken im Motiv) laufen weiter
            val weiter = (seite(0, 1, ::wy, 1.04, 1.2) + seite(0, 1, ::wy, -.2, -.04) + seite(3, 2, ::wy, 1.04, 1.2) + seite(3, 2, ::wy, -.2, -.04) +
                seite(0, 3, ::wx, 1.04, 1.2) + seite(0, 3, ::wx, -.2, -.04) + seite(1, 2, ::wx, 1.04, 1.2) + seite(1, 2, ::wx, -.2, -.04)) / 8
            val vor = ohne - weiter * g.weiter; if (zeigen == null && vor + g.farbe + g.farbeMin <= mindestens) return null
            val (t, fremd) = trennung(farbe, p, b, h, g); if (streng && t.min() < .2) return null
            val wert = vor + t.average() * g.farbe + t.min() * g.farbeMin - fremd * g.grund
            zeigen?.invoke(nach(p), "${(wert * 1000).toInt()} kanten ${s.map { (it * 100).toInt() }} weiter ${(weiter * 100).toInt()} form ${(form * 100).toInt()} schief ${(schief * 100).toInt()} farbe ${t.map { (it * 100).toInt() }} fremd ${(fremd * 100).toInt()}")
            return wert }

        /** Bewertung eines beliebigen Rahmens; null, wenn er kein Buch sein kann oder aus dem Bild ragt. */
        fun wert(e: List<Ecke>): Double? = if (zuKlein || e.any { it.x !in -.01f..1.01f || it.y !in -.01f..1.01f }) null else bewerten(von(e), false, -9.0, null)

        /** Bester Rahmen, noch grob; [spielraum] = so viel schlechtere kommen auch unter die [kandidaten]. */
        fun finden(zeigen: ((List<Ecke>, String) -> Unit)? = null, spielraum: Double = 0.0): List<Ecke>? { if (zuKlein) return null
            val (links, rechts) = linien(b, h) { x, y -> wx(x, y) }; val (oben, unten) = linien(h, b) { y, x -> wy(x, y) }
            val gut = ArrayList<Pair<Double, List<Pair<Double, Double>>>>(); var bestWert = -9.0
            for (l in links) for (r in rechts) { if (r.a - l.a < b * .15 || r.b - l.b < b * .15) continue
                // Ober- und Unterseite hängen nur von drei Linien ab: einmal rechnen statt für jede Paarung
                fun quer(li: List<Linie>) = li.mapNotNull { x -> val a = schnitt(l, x, b, h); val c = schnitt(r, x, b, h)
                    if (listOf(a, c).any { it.first < -2 || it.first > b + 1 || it.second < -2 || it.second > h + 1 }) null else { val s = strecke(a, c, ::wy); if (s < .4) null else Quer(x, a, c, s) } }
                val obenHier = quer(oben); val untenHier = quer(unten)
                for (oq in obenHier) for (uq in untenHier) { val o = oq.linie; val u = uq.linie; if (u.a - o.a < h * .15 || u.b - o.b < h * .15) continue
                    val grenze = bestWert - spielraum; if (zeigen == null && (oq.wert + uq.wert + 2) / 4 * g.kante + min(oq.wert, uq.wert) * g.kanteMin + g.flaeche + g.farbe + g.farbeMin <= grenze) continue
                    val p = listOf(oq.links, oq.rechts, uq.rechts, uq.links); val w = bewerten(p, true, grenze, zeigen) ?: continue
                    if (w > grenze) { gut += w to p; bestWert = max(bestWert, w) } } }
            val aus = ArrayList<List<Ecke>>(); for ((_, p) in gut.sortedByDescending { it.first }) { if (aus.size == (if (spielraum > 0) 10 else 1)) break; val e = nach(rasten(p)); if (aus.none { Verfolgung.abstand(it, e) < .015f }) aus += e }
            kandidaten = aus; return aus.firstOrNull() }
        private fun rasten(grob: List<Pair<Double, Double>>): List<Pair<Double, Double>> { val fest = einrasten(grob, stufe.first, stufe.second, b, h)
            // Einrasten nur, wenn ringsum weiter Unterlage liegt: Auf dunklem Grund ist sonst eine Linie im Motiv stärker als der Buchrand
            val (t0, f0) = trennung(farbe, grob, b, h, g); val (t1, f1) = trennung(farbe, fest, b, h, g); return if (t1.min() >= t0.min() - .05 && f1 <= f0 + .03) fest else grob }
        /** Ungefähr bekannten Rahmen genau auf die Kanten ziehen. */
        fun fein(e: List<Ecke>) = feinschliff(q, von(e), kante.first, kante.second, b, h, f, genau)
    }

    /** Rückt jede Seite auf die stärkste Farbstufe in der Nähe. Bis hierher zählte nur, ob eine Kante da ist; so gewinnt die Buchkante. */
    private fun einrasten(p: List<Pair<Double, Double>>, tx: DoubleArray, ty: DoubleArray, b: Int, h: Int): List<Pair<Double, Double>> {
        var q = p; val weg = max(b, h) / 20
        repeat(2) {
            fun seite(i: Int, j: Int, senk: Boolean): Linie { val (ax, ay) = q[i]; val (bx, by) = q[j]; var best = -1e9; var bu = 0; var bv = 0
                for (u in -weg..weg) for (v in -weg..weg) { var s = 0.0
                    for (n in 0 until 24) { val t = .04 + .92 * n / 23; val d = u + (v - u) * t; val x = (ax + (bx - ax) * t + if (senk) d else 0.0).roundToInt(); val y = (ay + (by - ay) * t + if (senk) 0.0 else d).roundToInt()
                        if (x in 0 until b && y in 0 until h) s += min(120.0, (if (senk) tx else ty)[y * b + x]) }
                    s = s / 24 - (abs(u) + abs(v)) * .5
                    if (s > best) { best = s; bu = u; bv = v } }
                // auf Bildrand zu Bildrand verlängern, wie schnitt() es erwartet
                return if (senk) { val x0 = ax + bu; val m = (bx + bv - x0) / (by - ay); Linie(x0 - m * ay, x0 + m * (h - 1 - ay), 0.0) } else { val y0 = ay + bu; val m = (by + bv - y0) / (bx - ax); Linie(y0 - m * ax, y0 + m * (b - 1 - ax), 0.0) } }
            val o = seite(0, 1, false); val r = seite(1, 2, true); val u = seite(3, 2, false); val l = seite(0, 3, true)
            q = listOf(schnitt(l, o, b, h), schnitt(r, o, b, h), schnitt(r, u, b, h), schnitt(l, u, b, h)) }
        return q
    }

    private fun mitteDrin(p: List<Pair<Double, Double>>, b: Int, h: Int): Boolean { val x = b / 2.0; val y = h / 2.0
        return (0..3).all { i -> val (ax, ay) = p[i]; val (bx, by) = p[(i + 1) % 4]; (bx - ax) * (y - ay) - (by - ay) * (x - ax) > 0 } }

    /**
     * Je Seite: Anteil der Abschnitte, an denen sich die Farbe knapp innen und knapp außen deutlich unterscheidet. Dazu, wie fremd der Grund außen an der
     * auffälligsten Seite gegenüber dem Grund ringsum ist: Liegt eine Seite auf einer Linie im Motiv, ist dort außen noch Buch statt Unterlage.
     */
    private fun trennung(k: List<DoubleArray>, p: List<Pair<Double, Double>>, b: Int, h: Int, g: Gewichte): Pair<List<Double>, Double> {
        val n = 14; val grund = Array(k.size) { DoubleArray(4 * n) }
        val t = (0..3).map { i ->
            val (ax, ay) = p[i]; val (bx, by) = p[(i + 1) % 4]; val l = hypot(bx - ax, by - ay); val nx = -(by - ay) / l; val ny = (bx - ax) / l; var summe = 0.0   // Normale zeigt nach innen
            for (m in 0 until n) { val t = .06 + .88 * m / (n - 1); val x = ax + (bx - ax) * t; val y = ay + (by - ay) * t; var beste = 0.0
                for ((ci, c) in k.withIndex()) { var innen = 0.0; var aussen = 0.0
                    for (d in 2..g.streifen) { innen += c[(y + ny * d).roundToInt().coerceIn(0, h - 1) * b + (x + nx * d).roundToInt().coerceIn(0, b - 1)]; aussen += c[(y - ny * d).roundToInt().coerceIn(0, h - 1) * b + (x - nx * d).roundToInt().coerceIn(0, b - 1)] }
                    grund[ci][i * n + m] = aussen / (g.streifen - 1); beste = max(beste, abs(innen - aussen) / (g.streifen - 1)) }
                summe += min(1.0, beste / g.voll) }
            summe / n }
        val mitte = grund.map { it.sortedArray()[2 * n] }
        val fremd = (0..3).maxOf { i -> (0 until n).sumOf { m -> min(1.0, grund.indices.maxOf { c -> abs(grund[c][i * n + m] - mitte[c]) } / 80) } / n }
        return t to fremd }

    /** Farbstufe quer und hoch: Mittel eines Feldes davor gegen eines dahinter (je 4 × 3 Punkte). */
    private fun stufen(k: List<DoubleArray>, b: Int, h: Int): Pair<DoubleArray, DoubleArray> { val tx = DoubleArray(b * h); val ty = DoubleArray(b * h); val w = b + 1
        for (c in k) { val t = DoubleArray(w * (h + 1)); for (y in 0 until h) { var z = 0.0; for (x in 0 until b) { z += c[y * b + x]; t[(y + 1) * w + x + 1] = t[y * w + x + 1] + z } }
            fun m(x: Int, y: Int, br: Int, ho: Int) = (t[(y + ho) * w + x + br] - t[y * w + x + br] - t[(y + ho) * w + x] + t[y * w + x]) / (br * ho)
            for (y in 4 until h - 5) for (x in 4 until b - 5) { val i = y * b + x
                tx[i] = max(tx[i], abs(m(x + 1, y - 1, 4, 3) - m(x - 4, y - 1, 4, 3))); ty[i] = max(ty[i], abs(m(x - 1, y + 1, 3, 4) - m(x - 1, y - 4, 3, 4))) } }
        return tx to ty }

    /** Ungefähr bekannte Ecken (z. B. aus dem Sucher) auf die Kanten im Foto ziehen. */
    fun nachziehen(q: Punkte, e: List<Ecke>): List<Ecke> { val f = max(1.0, max(q.breite, q.hoehe) / LANG.toDouble()); val b = (q.breite / f).toInt(); val h = (q.hoehe / f).toInt(); val (gx, gy) = kanten(q, b, h, f)
        return feinschliff(q, e.map { it.x * b - .5 to it.y * h - .5 }, gx, gy, b, h, f, true) }

    /** Erst im kleinen Bild, dann ([genau]) in feinerer Auflösung. */
    private fun feinschliff(q: Punkte, start: List<Pair<Double, Double>>, gx: DoubleArray, gy: DoubleArray, b: Int, h: Int, f: Double, genau: Boolean): List<Ecke> {
        var p = schleifen(start, gx, gy, b, h, listOf(2.0, 1.0, .5, .25), 5.0); var fb = b; var fh = h; val f2 = max(1.0, max(q.breite, q.hoehe) / FEIN.toDouble())
        if (genau && f2 < f) { fb = (q.breite / f2).toInt(); fh = (q.hoehe / f2).toInt(); val (x2, y2) = kanten(q, fb, fh, f2); val m = fb.toDouble() / b; val n = fh.toDouble() / h
            p = schleifen(p.map { (it.first + .5) * m - .5 to (it.second + .5) * n - .5 }, x2, y2, fb, fh, listOf(3.0, 1.5, .75, .4), 9.0) }
        return p.map { Ecke(((it.first + .5) / fb).toFloat().coerceIn(0f, 1f), ((it.second + .5) / fh).toFloat().coerceIn(0f, 1f)) }
    }

    /** Jede Ecke in kleinen Schritten dorthin schieben, wo ihre beiden Seiten genau auf der Kante liegen; höchstens [weg] Punkte weit. */
    private fun schleifen(start: List<Pair<Double, Double>>, gx: DoubleArray, gy: DoubleArray, b: Int, h: Int, schritte: List<Double>, weg: Double): List<Pair<Double, Double>> {
        fun fein(k: DoubleArray, x: Double, y: Double): Double { val i = floor(x).toInt(); val j = floor(y).toInt(); if (i < 0 || j < 0 || i >= b - 1 || j >= h - 1) return 0.0; val u = x - i; val v = y - j
            return min(OBEN * 3, (k[j * b + i] * (1 - u) + k[j * b + i + 1] * u) * (1 - v) + (k[(j + 1) * b + i] * (1 - u) + k[(j + 1) * b + i + 1] * u) * v) }
        fun lage(p: List<Pair<Double, Double>>): Double { var s = 0.0; for (i in 0..3) { val a = p[i]; val z = p[(i + 1) % 4]; val k = if (i % 2 == 0) gy else gx
            for (n in 0 until 80) { val t = .02 + .96 * n / 79; s += fein(k, a.first + (z.first - a.first) * t, a.second + (z.second - a.second) * t) } }; return s }
        var p = start; var w = lage(p)
        for (schritt in schritte) { var runde = 0; do { var besser = false
            for (i in 0..3) for (dx in -1..1) for (dy in -1..1) { val n = p.toMutableList().also { it[i] = p[i].first + dx * schritt to p[i].second + dy * schritt }
                if (abs(n[i].first - start[i].first) > weg || abs(n[i].second - start[i].second) > weg) continue; val v = lage(n); if (v > w + 1e-6) { w = v; p = n; besser = true } } } while (besser && ++runde < 12) }
        return p
    }

    /** Kantenstärke quer und hoch, je Punkt der stärkste Farbkanal. */
    private fun kanten(q: Punkte, b: Int, h: Int, f: Double): Pair<DoubleArray, DoubleArray> {
        val gx = DoubleArray(b * h); val gy = DoubleArray(b * h)
        for (k in weich(kleiner(q, b, h, f), b, h)) for (y in 1 until h - 1) for (x in 1 until b - 1) { val i = y * b + x
            val dx = abs(k[i - b + 1] + 2 * k[i + 1] + k[i + b + 1] - k[i - b - 1] - 2 * k[i - 1] - k[i + b - 1]); val dy = abs(k[i + b - 1] + 2 * k[i + b] + k[i + b + 1] - k[i - b - 1] - 2 * k[i - b] - k[i - b + 1])
            if (dx > gx[i]) gx[i] = dx; if (dy > gy[i]) gy[i] = dy }
        return gx to gy
    }

    /**
     * Beste Linien (n Punkte quer, m Schritte lang), höchstens etwa 15° schräg, je 14 vor und hinter der Mitte, höchstens zwei je Stelle. Es zählt nur das
     * Stück, das von der Bildmitte aus zusammenhängt: Das Buch enthält die Mitte, lange Linien anderswo (Stoff, Möbelkante) verdrängen es so nicht.
     * Für die Hälfte der Auswahl zählt Länge nur bis zur üblichen Buchgröße und Nähe zur Mitte etwas mehr.
     */
    private fun linien(n: Int, m: Int, w: (Double, Double) -> Double): Pair<List<Linie>, List<Linie>> {
        val schraeg = (m * .27).toInt(); val roh = ArrayList<Linie>()
        for (a in -schraeg / 2 until n + schraeg / 2) for (d in -schraeg..schraeg step 2) {
            fun stueck(schritt: Int): Double { var s = 0.0; var best = 0.0; var t = m / 2; while (t in 0 until m) { s += w(a + d * t / (m - 1.0), t.toDouble()) - .45; if (s > best) best = s else if (s < best - 4) break; t += schritt }; return best }
            val s = stueck(-2) + stueck(2); if (s * 2 > m * .08) { val fern = abs(a + d / 2.0 - n / 2.0) / (n / 2.0); roh += Linie(a.toDouble(), (a + d).toDouble(), s, min(s, m * .11) * (1 - .5 * fern)) } }
        // je zur Hälfte die längsten und die mittennahen: das eine findet große Cover mit Linien im Motiv, das andere kleine vor unruhigem Grund
        fun beste(l: List<Linie>): List<Linie> { val aus = ArrayList<Linie>()
            fun dazu(sortiert: List<Linie>, bis: Int) { for (x in sortiert) { if (aus.size >= bis) break; val hier = aus.count { abs(it.a + it.b - x.a - x.b) < 12 }; if (hier < 2 && aus.none { abs(it.a - x.a) + abs(it.b - x.b) < 7 }) aus += x } }
            dazu(l.sortedByDescending { it.wert }, 7); dazu(l.sortedByDescending { it.nah }, 14); return aus }
        return roh.partition { it.a + it.b < n }.let { (vor, nach) -> beste(vor) to beste(nach) }
    }
    private fun schnitt(s: Linie, w: Linie, b: Int, h: Int): Pair<Double, Double> {   // x = s.a + ds·y, y = w.a + dw·x
        val ds = (s.b - s.a) / (h - 1); val dw = (w.b - w.a) / (b - 1); val x = (s.a + ds * w.a) / (1 - ds * dw); return x to w.a + dw * x }
    private fun kleiner(q: Punkte, b: Int, h: Int, f: Double): List<DoubleArray> {
        val k = List(3) { DoubleArray(b * h) }
        for (y in 0 until h) for (x in 0 until b) { val x0 = (x * f).toInt(); val x1 = max(x0 + 1, min(q.breite, ((x + 1) * f).toInt())); val y0 = (y * f).toInt(); val y1 = max(y0 + 1, min(q.hoehe, ((y + 1) * f).toInt()))
            var r = 0; var g = 0; var bl = 0; for (j in y0 until y1) for (i in x0 until x1) { val c = q.argb[j * q.breite + i]; r += c shr 16 and 255; g += c shr 8 and 255; bl += c and 255 }
            val n = ((x1 - x0) * (y1 - y0)).toDouble(); k[0][y * b + x] = r / n; k[1][y * b + x] = g / n; k[2][y * b + x] = bl / n }
        return k
    }
    private fun weich(k: List<DoubleArray>, b: Int, h: Int) = k.map { q -> val z = q.copyOf()
        for (y in 1 until h - 1) for (x in 1 until b - 1) { var s = 0.0; for (j in -1..1) for (i in -1..1) s += q[(y + j) * b + x + i]; z[y * b + x] = s / 9 }; z }
}
