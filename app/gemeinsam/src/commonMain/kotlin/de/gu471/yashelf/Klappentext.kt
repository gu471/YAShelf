package de.gu471.yashelf

/** Rohtext der Texterkennung lesbar machen: Trennstriche am Zeilenende auflösen, Zeilen zu Absätzen verbinden, Bildreste weglassen. */
fun erkanntenTextOrdnen(roh: String): String = roh.replace("\u000c", "").replace('|', 'I').split(Regex("""\n\s*\n""")).map { a ->
    a.lines().map { it.trim() }.filter { z -> z.count { it.isLetterOrDigit() } * 2 >= z.length && z.any { it.isLetterOrDigit() } }.fold("") { t, z ->
        when { t.isEmpty() -> z
            t.length > 1 && t.last() in "-‐¬" && t[t.length - 2].isLetter() && z.first().isLowerCase() -> t.dropLast(1) + z
            else -> "$t $z" } }
}.filter { a -> a.count { it.isLetter() } >= 3 }.joinToString("\n\n")

/** Ergebnis eines Lesedurchgangs; [guete] = Buchstaben in sicher gelesenen Wörtern, zum Vergleich zweier Durchgänge über dasselbe Bild. */
class Gelesen(val text: String, val guete: Int)

/**
 * Tabellenausgabe von Tesseract (tsv) zu Text. Bildreste fallen zeilenweise weg (kaum sichere Wörter); in guten Zeilen bleibt auch ein unsicheres
 * Wort stehen, denn ein Tippfehler fällt beim Gegenlesen eher auf als ein fehlendes Wort. Nur kurze unsichere Schnipsel verschwinden.
 */
fun ausTsv(tsv: String): Gelesen {
    class Wort(val t: String, val sicher: Double) { val zeichen = t.count { it.isLetterOrDigit() } }
    val zeilen = LinkedHashMap<List<String>, MutableList<Wort>>()   // Block, Absatz, Zeile
    for (z in tsv.lines().drop(1)) { val t = z.split('\t'); if (t.size >= 12 && t[0] == "5" && t[11].isNotBlank()) zeilen.getOrPut(t.subList(2, 5)) { mutableListOf() } += Wort(t[11].trim(), t[10].toDoubleOrNull() ?: 0.0) }
    var guete = 0; var vorher: List<String>? = null
    val text = buildString { for ((ort, w) in zeilen) {
        // nach Wörtern, nicht Buchstaben: ein langes unsicheres Wort („Gravitationswellenobservatorium“) verwirft sonst die ganze Zeile
        val lang = w.filter { it.zeichen >= 2 }; val gut = lang.filter { it.sicher >= 60 }; if (gut.sumOf { it.zeichen } < 3 || gut.size * 5 < lang.size * 2) continue
        if (w.any { it.t.uppercase().startsWith("ISBN") }) continue   // Barcode auf der Rückseite
        val bleibt = w.filter { it.sicher >= 60 || it.zeichen >= 3 }; guete += w.filter { it.sicher >= 60 && it.zeichen >= 3 }.sumOf { it.zeichen }
        if (vorher != null) append(if (vorher!!.take(2) == ort.take(2)) "\n" else "\n\n"); append(bleibt.joinToString(" ") { it.t }); vorher = ort } }
    return Gelesen(erkanntenTextOrdnen(text), guete)
}
