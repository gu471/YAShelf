package de.gu471.yashelf

import de.gu471.yashelf.sprachen.ENGLISCH

/** Alle Übersetzungen, nach Sprachkürzel (ISO 639-1). Eine neue Sprache = eine Datei in `sprachen/` wie `Englisch.kt` und hier eine Zeile. */
val UEBERSETZUNGEN: Map<String, Map<String, String>> = mapOf("en" to ENGLISCH)

/** Sprache der Oberfläche. Deutsch steht im Quelltext, alles andere in [UEBERSETZUNGEN]; für unbekannte Sprachen gilt Englisch. */
object Sprache {
    var kuerzel = "de"; private set
    val deutsch get() = kuerzel == "de"
    /** Beim Start aufrufen, mit der Sprache des Geräts. */
    fun waehlen(geraet: String) { kuerzel = if (geraet == "de" || geraet in UEBERSETZUNGEN) geraet else "en" }
}

private val PLATZ = Regex("""\{(\d)(:klein)?\}""")

/** [text] in der Sprache der Oberfläche; `{0}`, `{1}` … werden durch [werte] ersetzt, `{0:klein}` in Kleinbuchstaben. Fehlt eine Übersetzung, gilt Englisch, dann Deutsch. */
fun tr(text: String, vararg werte: Any?): String {
    val t = if (Sprache.deutsch) text else UEBERSETZUNGEN[Sprache.kuerzel]?.get(text) ?: ENGLISCH[text] ?: text
    return if (werte.isEmpty()) t else PLATZ.replace(t) { m -> werte.getOrNull(m.groupValues[1].toInt()).toString().let { if (m.groupValues[2].isEmpty()) it else it.lowercase() } }
}
