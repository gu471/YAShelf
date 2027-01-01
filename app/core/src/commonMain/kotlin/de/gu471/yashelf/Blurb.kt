package de.gu471.yashelf

/** Make the raw text from text recognition readable: resolve hyphens at line ends, join lines into paragraphs, drop image debris. */
fun tidyRecognizedText(raw: String): String = raw.replace("\u000c", "").replace('|', 'I').split(Regex("""\n\s*\n""")).map { a ->
    a.lines().map { it.trim() }.filter { z -> z.count { it.isLetterOrDigit() } * 2 >= z.length && z.any { it.isLetterOrDigit() } }.fold("") { t, z ->
        when { t.isEmpty() -> z
            t.length > 1 && t.last() in "-‐¬" && t[t.length - 2].isLetter() && z.first().isLowerCase() -> t.dropLast(1) + z
            else -> "$t $z" } }
}.filter { a -> a.count { it.isLetter() } >= 3 }.joinToString("\n\n")

/** Result of one reading pass; [quality] = letters in confidently read words, for comparing two passes over the same image. */
class ReadResult(val text: String, val quality: Int)

/**
 * Tesseract's table output (tsv) to text. Image debris is dropped line by line (hardly any confident words); in good lines even an uncertain
 * word stays, because a typo is more likely to be noticed in proofreading than a missing word. Only short uncertain snippets disappear.
 */
fun fromTsv(tsv: String): ReadResult {
    class OcrWord(val t: String, val confidence: Double) { val characters = t.count { it.isLetterOrDigit() } }
    val rows = LinkedHashMap<List<String>, MutableList<OcrWord>>()   // Block, paragraph, line
    for (z in tsv.lines().drop(1)) { val t = z.split('\t'); if (t.size >= 12 && t[0] == "5" && t[11].isNotBlank()) rows.getOrPut(t.subList(2, 5)) { mutableListOf() } += OcrWord(t[11].trim(), t[10].toDoubleOrNull() ?: 0.0) }
    var quality = 0; var before: List<String>? = null
    val text = buildString { for ((place, w) in rows) {
        // by words, not letters: a long uncertain word ("Gravitationswellenobservatorium") would otherwise discard the whole line
        val longSide = w.filter { it.characters >= 2 }; val good = longSide.filter { it.confidence >= 60 }; if (good.sumOf { it.characters } < 3 || good.size * 5 < longSide.size * 2) continue
        if (w.any { it.t.uppercase().startsWith("ISBN") }) continue   // Barcode on the back cover
        val keep = w.filter { it.confidence >= 60 || it.characters >= 3 }; quality += w.filter { it.confidence >= 60 && it.characters >= 3 }.sumOf { it.characters }
        if (before != null) append(if (before!!.take(2) == place.take(2)) "\n" else "\n\n"); append(keep.joinToString(" ") { it.t }); before = place } }
    return ReadResult(tidyRecognizedText(text), quality)
}
