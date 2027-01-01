package de.gu471.yashelf

import de.gu471.yashelf.languages.ENGLISH

/** All translations, by language code (ISO 639-1). A new language = one file in `languages/` like `English.kt` and one line here. */
val TRANSLATIONS: Map<String, Map<String, String>> = mapOf("en" to ENGLISH)

/** Language of the UI. German is in the source code, everything else in [TRANSLATIONS]; English applies for unknown languages. */
object Language {
    var languageCode = "de"; private set
    val isGerman get() = languageCode == "de"
    private var device = "de"
    /** Call at startup, with the device's language. It applies as long as no other one is chosen in the app. */
    fun fromDevice(language: String) { device = language; choose(null) }
    /** null = same as the device. */
    fun choose(language: String?) { val s = language ?: device; languageCode = if (s == "de" || s in TRANSLATIONS) s else "en" }
    /** Name of the language in the language itself: each translation file translates "Deutsch" with its own name. */
    fun name(languageCode: String) = if (languageCode == "de") "Deutsch" else TRANSLATIONS[languageCode]?.get("Deutsch") ?: languageCode
}

private val PLACEHOLDER = Regex("""\{(\d)(:klein)?\}""")

/** [text] in the UI language; `{0}`, `{1}` … are replaced by [fieldValues], `{0:shrink}` in lower case. If a translation is missing, English applies, then German. */
fun tr(text: String, vararg fieldValues: Any?): String {
    val t = if (Language.isGerman) text else TRANSLATIONS[Language.languageCode]?.get(text) ?: ENGLISH[text] ?: text
    return if (fieldValues.isEmpty()) t else PLACEHOLDER.replace(t) { m -> fieldValues.getOrNull(m.groupValues[1].toInt()).toString().let { if (m.groupValues[2].isEmpty()) it else it.lowercase() } }
}
