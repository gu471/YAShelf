package de.gu471.yashelf

import kotlin.math.*

/** Macht aus mehreren gerade gezogenen, gleich großen Fotos desselben Covers eins ohne Spiegelungen. */
object Zusammensetzen {
    private const val R = 4           // Suchweite für den Rest nach [Ausrichten] (halbe Auflösung): Umschläge wölben sich
    private const val RAND = .04      // so viel Umgebung kommt ringsum mit aufs Bild

    /** [ecken]: Vorschlag für den Zuschnitt, ohne Schattenstreifen. */
    class Ergebnis(val bild: Punkte, val ecken: List<Ecke>)

    /**
     * Fertiges Bild aus Fotos mit ihren im Sucher gefundenen Ecken; null = auf keinem Foto ist das Buch zu finden. Die Fotos werden am Motiv aufeinander
     * ausgerichtet; was nicht sicher passt, fällt weg. Wo das Buch liegt, entscheiden alle gemeinsam: Einzelne Rahmen sitzen falsch oder nehmen Schatten mit.
     * [foto] wird je Bild zweimal gerufen, damit nie alle zugleich im Speicher liegen.
     */
    fun ausFotos(anzahl: Int, maxHoehe: Int, foto: (Int) -> Pair<Punkte, List<Ecke>>): Ergebnis? {
        class Lage(val nr: Int, val ecken: List<Ecke>, val gerade: Punkte, val suche: Eckensuche.Suche)
        val lagen = (0 until anzahl).mapNotNull { i -> val (p, sucher) = foto(i); val suche = Eckensuche.Suche(p); val e = weiter(suche.finden(spielraum = .3)?.let(suche::fein) ?: Eckensuche.nachziehen(p, sucher))
            runCatching { Lage(i, e, Entzerren.geradeziehen(p, e, 1000), suche) }.getOrNull() }
        if (lagen.isEmpty()) return null
        // Bezug ist das Foto, zu dem die meisten anderen passen, bei Gleichstand das schärfste; aus = Abbildung vom Bezug ins jeweilige Foto
        class Passend(val lage: Lage, val aus: Abbildung)
        fun passende(g: Lage) = lagen.mapNotNull { l -> val b = Abbildung.auf(l.ecken) ?: return@mapNotNull null; if (l === g) Passend(l, b) else Ausrichten.finden(g.gerade, l.gerade)?.let { a -> Passend(l, b nach a) } }
        var gruppe = emptyList<Passend>()
        for (g in lagen.sortedByDescending { Fotofuehrung.schaerfe(it.gerade) }) { val hier = passende(g); if (hier.size > gruppe.size) gruppe = hier; if (gruppe.size > lagen.size / 2) break }
        if (gruppe.isEmpty()) return null
        // Jeder Kandidat aus jedem Foto wird in allen Fotos bewertet: Lichtflecken, Schatten und Fugen liegen überall anders zum Buch, der Rand nie
        fun wohin(e: List<Ecke>, a: Abbildung) = e.map { val (x, y) = a(it.x.toDouble(), it.y.toDouble()); Ecke(x.toFloat(), y.toFloat()) }
        val hin = gruppe.map { it to it.aus.umkehren() }.filter { it.second != null }
        val gewaehlt = hin.flatMap { (q, z) -> q.lage.suche.kandidaten.map { wohin(it, z!!) } }.map { k -> val w = hin.mapNotNull { (q, _) -> q.lage.suche.wert(wohin(k, q.aus)) }; k to (if (w.size * 2 < hin.size) -9.0 else w.average()) }.maxByOrNull { it.second }
        // Diesen Rahmen in jedem Foto genau auf die Kanten ziehen, je Ecke zählt der mittlere Wert
        val eng = RAND / (1 + 2 * RAND); val rahmen = hin.map { (q, z) -> gewaehlt?.takeIf { it.second > -9 }?.let { k -> wohin(k.first, q.aus) }?.takeIf { k -> k.all { it.x in 0f..1f && it.y in 0f..1f } }?.let { wohin(q.lage.suche.fein(it), z!!) }
            ?: gewaehlt?.takeIf { it.second > -9 }?.first ?: wohin(Abbildung.auf(q.lage.ecken)!!.let { v -> listOf(eng to eng, 1 - eng to eng, 1 - eng to 1 - eng, eng to 1 - eng).map { (x, y) -> v(x, y).let { Ecke(it.first.toFloat(), it.second.toFloat()) } } }, z!!) }.map { l -> l.map { it.x.toDouble() to it.y.toDouble() } }
        if (rahmen.isEmpty()) return null
        fun mitte(v: List<Double>) = v.sorted().let { (it[(it.size - 1) / 2] + it[it.size / 2]) / 2 }
        val buch = weiter(List(4) { k -> Ecke(mitte(rahmen.map { it[k].first }).toFloat(), mitte(rahmen.map { it[k].second }).toFloat()) })
        Ausrichten.protokoll?.invoke("  ${gruppe.size} von $anzahl Fotos passen: ${gruppe.map { it.lage.nr + 1 }}; Rahmen ${rahmen.map { q -> q.map { (x, y) -> "${(x * 100).toInt()},${(y * 100).toInt()}" } }}")
        var groesse: Pair<Int, Int>? = null
        val bilder = gruppe.mapNotNull { q -> val e = buch.map { val (x, y) = q.aus(it.x.toDouble(), it.y.toDouble()); Ecke(x.toFloat(), y.toFloat()) }; val p = foto(q.lage.nr).first
            runCatching { Teil(Entzerren.geradeziehen(p, e, maxHoehe, groesse), fehlt(e, p)) }.getOrNull()?.also { groesse = it.bild.breite to it.bild.hoehe } }
        if (bilder.isEmpty()) return null
        val fertig = zusammen(bilder); val soll = innen(); val genau = Eckensuche.nachziehen(fertig, soll)
        // Nur nach außen: nach innen spränge der Schnitt leicht auf eine Linie im Titelbild.
        val nah = genau.zip(soll) { g, c -> fun aus(a: Float, b: Float) = if (abs(a - b) > .03f) b else if (b < .5f) min(a, b) else max(a, b)
            Ecke(aus(g.x, c.x), aus(g.y, c.y)) }
        return Ergebnis(fertig, Schatten.ohne(fertig, nah))
    }
    /** Entzerrtes Foto; [fehlt] sagt für eine Stelle (Anteile 0..1), ob sie außerhalb des Fotos lag. */
    private class Teil(val bild: Punkte, val fehlt: (Float, Float) -> Boolean)
    private fun fehlt(e: List<Ecke>, p: Punkte): (Float, Float) -> Boolean { val a = Abbildung.auf(e); val rx = 2.0 / p.breite; val ry = 2.0 / p.hoehe
        if (a == null || e.all { it.x in 0f..1f && it.y in 0f..1f }) return { _, _ -> false }
        return { x, y -> val (u, v) = a(x.toDouble(), y.toDouble()); u < rx || v < ry || u > 1 - rx || v > 1 - ry } }
    private fun innen(): List<Ecke> { val r = (RAND / (1 + 2 * RAND)).toFloat(); return listOf(Ecke(r, r), Ecke(1 - r, r), Ecke(1 - r, 1 - r), Ecke(r, 1 - r)) }
    private fun weiter(e: List<Ecke>): List<Ecke> { val a = Abbildung.auf(e) ?: return e; val r = RAND
        return listOf(-r to -r, 1 + r to -r, 1 + r to 1 + r, -r to 1 + r).map { (x, y) -> val (u, v) = a(x, y); Ecke(u.toFloat(), v.toFloat()) } }

    /** Fertig ausgerichtete, gleich große Fotos zu einem ohne Spiegelungen. */
    fun ohneSpiegelung(fotos: List<Punkte>) = zusammen(fotos.map { Teil(it) { _, _ -> false } })

    /** Nimmt im Hauptbild Licht weg, wo der Untergrund heller ist als auf zwei anderen Fotos (helle Schrift ist keine Fläche und bleibt); wo viel gespiegelt ist oder etwas fehlt, kommt die Stelle aus einem anderen. */
    private fun zusammen(teile: List<Teil>): Punkte {
        if (teile.size == 1) return teile[0].bild
        val b = teile[0].bild.breite; val h = teile[0].bild.hoehe
        val luecke = teile.map { t -> BooleanArray(b * h) { t.fehlt((it % b + .5f) / b, (it / b + .5f) / h) } }; val voll = teile.indices.maxBy { k -> -luecke[k].count { it } * 1e6 + Fotofuehrung.schaerfe(teile[k].bild) }
        val grund = teile[voll].bild; val bh = halb(grund)
        val alle = teile.mapIndexed { k, t -> if (k == voll) grund else angleichen(ausrichten(bh, grund, t.bild), grund) }
        val boden = alle.mapIndexed { k, p -> untergrund(p).also { u -> for (i in u.indices) if (luecke[k][i]) u[i] = 999f } }
        val schrift = alle.mapIndexed { k, p -> val g = weich(p, max(2, b / 300)); weich(FloatArray(b * h) { if (luecke[k][it]) 0f else max(0f, g[it] - boden[k][it]) }, b, h, b / 50) }   // wie viel feines Helles hier steht
        // Hauptbild wird das schärfste mit wenig Spiegelung und Lücken, dann muss am wenigsten ersetzt werden
        val scharf = schaerfen(alle)
        val haupt = alle.indices.maxBy { k -> var zu = 0; var n = 0; for (i in 0 until b * h step 37) { n++; if (boden[k][i] - boden.minOf { it[i] } > 20) zu++ }
            Ausrichten.protokoll?.invoke("  Bild $k: Schärfe ${(scharf[k] * 100).toInt()} %, gespiegelt ${zu * 100 / n} %, fehlt ${luecke[k].count { it } * 100 / (b * h)} %"); scharf[k] * (1 - min(.95, 4.0 * zu / n)) }
        val rang = min(1, alle.size - 2); val rest = alle.indices.filter { it != haupt }; val aus = IntArray(b * h); val folge = IntArray(rest.size)
        for (i in aus.indices) {
            for (k in folge.indices) { var j = k; while (j > 0 && boden[folge[j - 1]][i] > boden[rest[k]][i]) { folge[j] = folge[j - 1]; j-- }; folge[j] = rest[k] }
            val k = if (boden[folge[rang]][i] > 900f) folge[0] else folge[rang]; val mehr = boden[haupt][i] - boden[k][i]; val flaeche = ((mehr - 5) / 12f).coerceIn(0f, 1f); val stark = ((mehr - 45) / 15f).coerceIn(0f, 1f)
            val w = ((schrift[k][i] - 5) / 8f).coerceIn(0f, 1f); val t = flaeche * (1 - w) + stark * w
            // An Schrift wird ein schwacher Schleier nur abgezogen, sie bleibt aus einem Foto: Mischen gäbe Doppelränder. Auf Flächen ist Ersetzen sauberer
            val klar = if (mehr > 0f) dunkler(alle[haupt].argb[i], mehr.roundToInt()) else alle[haupt].argb[i]; aus[i] = if (t == 0f) klar else mischen(klar, alle[k].argb[i], t)
        }
        return Punkte(aus, b, h)
    }
    /**
     * Schärfe je Foto, 0..1: In jedem Feld mit den anderen verglichen, es zählt das schlechte Viertel. Gedreht verwackelte Fotos sind nur am Rand unscharf und in
     * der Mitte vielleicht sogar die schärfsten. Waagerecht und senkrecht zählen getrennt, denn verwackelt wird
     * meist nur in eine Richtung. Vorher leicht geglättet, sonst hätte das nicht umgerechnete Foto einen Vorteil.
     */
    private fun schaerfen(p: List<Punkte>): List<Double> { val b = p[0].breite; val h = p[0].hoehe; val nx = 5; val ny = 8; val d = max(2, b / 400)
        val felder = p.map { q -> val g = weich(q, 1); DoubleArray(2 * nx * ny) { r -> val f = r / 2; val m = if (r % 2 == 0) d else d * b; val x0 = max(d, b * (f % nx) / nx); val x1 = min(b - d, b * (f % nx + 1) / nx); val y0 = max(d, h * (f / nx) / ny); val y1 = min(h - d, h * (f / nx + 1) / ny); var s = 0.0; var n = 0
            for (y in y0 until y1 step 2) for (x in x0 until x1 step 2) { val i = y * b + x; val w = 2 * g[i] - g[i - m] - g[i + m]; s += w * w; n++ }; s / max(1, n) } }
        val best = DoubleArray(2 * nx * ny) { f -> felder.maxOf { it[f] } }; val wichtig = best.indices.sortedByDescending { best[it] }.take(nx * ny)   // Felder mit Schrift und Kanten
        return felder.map { f -> wichtig.map { f[it] / max(1e-6, best[it]) }.sorted().take(wichtig.size / 4).average() } }

    /** Helligkeit des Untergrunds: dunkelster Wert im Umkreis, davon wieder der hellste (sonst schrumpfen die Flächen und ein Saum bleibt), danach weich. Schrift und schmale helle Linien verschwinden, Spiegelungen bleiben. */
    private fun untergrund(p: Punkte): FloatArray { val b = p.breite; val h = p.hoehe; val r = max(4, b / 80); val g = weich(p, max(2, b / 300))   // erst glätten: Spiegelungen auf Papier sind körnig
        fun kleinstes(von: FloatArray, n: Int, m: Int, i: (Int, Int) -> Int): FloatArray { val aus = FloatArray(von.size); val reihe = IntArray(n)
            for (z in 0 until m) { var kopf = 0; var ende = 0
                for (x in 0 until n + r) { if (x < n) { val w = von[i(x, z)]; while (ende > kopf && von[i(reihe[ende - 1], z)] >= w) ende--; reihe[ende++] = x }
                    if (reihe[kopf] < x - 2 * r) kopf++; if (x >= r) aus[i(x - r, z)] = von[i(reihe[kopf], z)] } }
            return aus }
        fun rundum(v: FloatArray) = kleinstes(kleinstes(v, b, h) { x, z -> z * b + x }, h, b) { x, z -> x * b + z }
        val klein = rundum(g); for (i in klein.indices) klein[i] = -klein[i]; val auf = rundum(klein); for (i in auf.indices) auf[i] = -auf[i]
        return weich(auf, b, h, r) }

    private fun grau(c: Int) = (77 * (c shr 16 and 255) + 151 * (c shr 8 and 255) + 28 * (c and 255)) shr 8
    private fun mischen(a: Int, b: Int, t: Float): Int { fun k(s: Int) = ((a shr s and 255) * (1 - t) + (b shr s and 255) * t).roundToInt() shl s
        return (255 shl 24) or k(16) or k(8) or k(0) }
    private fun dunkler(c: Int, d: Int): Int { val w = d.coerceAtMost(60); return (255 shl 24) or (max(0, (c shr 16 and 255) - w) shl 16) or (max(0, (c shr 8 and 255) - w) shl 8) or max(0, (c and 255) - w) }
    /** Anteil fast weißer Punkte. */
    private fun hell(p: Punkte): Double { var n = 0; for (i in p.argb.indices step 7) if (grau(p.argb[i]) > 248) n++; return n * 7.0 / p.argb.size }
    private class Grau(val g: IntArray, val b: Int, val h: Int) { /** Überstrahlt: beim Ausrichten nicht mitzählen. */ val weiss = weich(g, b, h, 8).let { w -> BooleanArray(w.size) { w[it] > 215 } } }
    private fun halb(p: Punkte): Grau { val b = p.breite / 2; val h = p.hoehe / 2; return Grau(IntArray(b * h) { val i = it / b * 2 * p.breite + it % b * 2; (grau(p.argb[i]) + grau(p.argb[i + 1]) + grau(p.argb[i + p.breite]) + grau(p.argb[i + p.breite + 1])) / 4 }, b, h) }

    /** Verschiebt [q] feldweise auf [grund]: Ecken sind nur auf ein paar Punkte genau und Umschläge wölben sich. */
    private fun ausrichten(gh: Grau, grund: Punkte, q: Punkte): Punkte {
        val qh = halb(q); val nx = 8; val ny = 12; val fx = gh.b / nx; val fy = gh.h / ny; val vx = FloatArray(nx * ny) { Float.NaN }; val vy = FloatArray(nx * ny)
        for (j in 0 until ny) for (i in 0 until nx) {
            val x0 = i * fx; val y0 = j * fy; var mg = 0.0; var n = 0; for (y in y0 until y0 + fy step 2) for (x in x0 until x0 + fx step 2) { if (gh.weiss[y * gh.b + x]) continue; mg += gh.g[y * gh.b + x]; n++ }; if (n < fx * fy / 10) continue; mg /= n
            var streu = 0.0; for (y in y0 until y0 + fy step 2) for (x in x0 until x0 + fx step 2) if (!gh.weiss[y * gh.b + x]) streu += (gh.g[y * gh.b + x] - mg).pow(2)
            if (streu / n < 60) continue                       // einfarbig: hier lässt sich nichts ausrichten
            fun guete(dx: Int, dy: Int, s: Int): Double { var ab = 0.0; var bb = 1.0; var mb = 0.0; var a = 0.0; var m = 0; var gg = 1.0
                for (y in y0 until y0 + fy step s) for (x in x0 until x0 + fx step s) { val u = x + dx; val v = y + dy; if (u < 0 || v < 0 || u >= qh.b || v >= qh.h || gh.weiss[y * gh.b + x] || qh.weiss[v * qh.b + u]) continue; val w = qh.g[v * qh.b + u]; val g = gh.g[y * gh.b + x]; ab += w * (g - mg); a += g - mg; gg += (g - mg) * (g - mg); mb += w; bb += w.toDouble() * w; m++ }
                if (m < fx * fy / (s * s * 10)) return -1.0; mb /= m; return (ab - mb * a) / sqrt(max(1.0, bb - m * mb * mb) * max(1.0, gg - a * a / m)) }
            var bx = 0; var by = 0; var best = -1e9
            for (dy in -R..R) for (dx in -R..R) { val w = guete(dx, dy, 3); if (w > best) { best = w; bx = dx; by = dy } }
            if (best > .75) { vx[j * nx + i] = bx * 2f; vy[j * nx + i] = by * 2f }
        }
        val sicher = vx.indices.filter { !vx[it].isNaN() }; if (sicher.isEmpty()) return q
        // Lücken und Ausreißer: Median der nächsten sicheren Felder
        fun glatt(v: FloatArray) = FloatArray(nx * ny) { k -> sicher.sortedBy { hypot((it % nx - k % nx).toDouble(), (it / nx - k / nx).toDouble()) }.take(5).map { v[it] }.sorted().let { it[it.size / 2] } }
        val sx = glatt(vx); val sy = glatt(vy); val b = grund.breite; val h = grund.hoehe
        return Punkte(IntArray(b * h) { val x = it % b; val y = it / b
            val gx = ((x / 2f) / fx - .5f).coerceIn(0f, nx - 1.001f); val gy = ((y / 2f) / fy - .5f).coerceIn(0f, ny - 1.001f); val i = gx.toInt(); val j = gy.toInt(); val u = gx - i; val v = gy - j; val k = j * nx + i
            fun m(a: FloatArray) = (a[k] * (1 - u) + a[k + 1] * u) * (1 - v) + (a[k + nx] * (1 - u) + a[k + nx + 1] * u) * v
            val px = (x + m(sx)).coerceIn(0f, b - 1.001f); val py = (y + m(sy)).coerceIn(0f, h - 1.001f); val ix = px.toInt(); val iy = py.toInt(); val n = iy * b + ix
            if (px == ix.toFloat() && py == iy.toFloat()) q.argb[n] else mischen(mischen(q.argb[n], q.argb[n + 1], px - ix), mischen(q.argb[n + b], q.argb[n + b + 1], px - ix), py - iy) }, b, h)
    }

    /** Belichtung und Farbstich an [grund] anpassen (Median der Verhältnisse, Spiegelungen stören dabei nicht). */
    private fun angleichen(q: Punkte, grund: Punkte): Punkte {
        val f = listOf(16, 8, 0).map { s -> val v = ArrayList<Float>(); for (i in q.argb.indices step 211) { val a = grund.argb[i] shr s and 255; val c = q.argb[i] shr s and 255; if (a in 15..235 && c in 15..235) v += a.toFloat() / c }
            if (v.size < 50) 1f else v.sorted()[v.size / 2].coerceIn(.5f, 2f) }
        return Punkte(IntArray(q.argb.size) { val c = q.argb[it]; fun k(s: Int, n: Int) = min(255, ((c shr s and 255) * f[n]).roundToInt()) shl s
            (255 shl 24) or k(16, 0) or k(8, 1) or k(0, 2) }, q.breite, q.hoehe)
    }

    private fun weich(p: Punkte, r: Int) = weich(IntArray(p.argb.size) { grau(p.argb[it]) }, p.breite, p.hoehe, r)
    private fun weich(g: IntArray, b: Int, h: Int, r: Int) = weich(FloatArray(g.size) { g[it].toFloat() }, b, h, r)
    private fun weich(g: FloatArray, b: Int, h: Int, r: Int): FloatArray { val zw = FloatArray(b * h); val aus = FloatArray(b * h)
        for (y in 0 until h) { var s = 0f; for (x in -r..r) s += g[y * b + x.coerceIn(0, b - 1)]; for (x in 0 until b) { zw[y * b + x] = s / (2f * r + 1); s += g[y * b + min(b - 1, x + r + 1)] - g[y * b + max(0, x - r)] } }
        for (x in 0 until b) { var s = 0f; for (y in -r..r) s += zw[y.coerceIn(0, h - 1) * b + x]; for (y in 0 until h) { aus[y * b + x] = s / (2f * r + 1); s += zw[min(h - 1, y + r + 1) * b + x] - zw[max(0, y - r) * b + x] } }
        return aus }
}
