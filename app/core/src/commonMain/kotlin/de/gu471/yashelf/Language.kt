package de.gu471.yashelf

import de.gu471.yashelf.languages.GERMAN

/** All translations, by language code (ISO 639-1). A new language = one file in `languages/` like `German.kt` and one line here. */
val TRANSLATIONS: Map<String, Map<String, String>> = mapOf("de" to GERMAN)

/** Language of the UI. English is in the source code, everything else in [TRANSLATIONS]; English also applies for unknown languages. */
object Language {
    var languageCode = "en"; private set
    val isGerman get() = languageCode == "de"
    private var device = "en"
    /** All languages to choose from. */
    val all get() = listOf("en") + TRANSLATIONS.keys
    /** Call at startup, with the device's language. It applies as long as no other one is chosen in the app. */
    fun fromDevice(language: String) { device = language; choose(null) }
    /** null = same as the device. */
    fun choose(language: String?) { val s = language ?: device; languageCode = if (s in TRANSLATIONS) s else "en" }
    /** Name of the language in the language itself: each translation file translates "English" with its own name. */
    fun name(languageCode: String) = TRANSLATIONS[languageCode]?.get("English") ?: if (languageCode == "en") "English" else languageCode
}

private val PLACEHOLDER = Regex("""\{(\d)(:lower)?\}""")

/** [text] in the UI language; `{0}`, `{1}` … are replaced by [values], `{0:lower}` in lower case. If a translation is missing, the English text applies. */
fun tr(text: String, vararg values: Any?): String {
    val t = TRANSLATIONS[Language.languageCode]?.get(text) ?: text
    return if (values.isEmpty()) t else PLACEHOLDER.replace(t) { m -> values.getOrNull(m.groupValues[1].toInt()).toString().let { if (m.groupValues[2].isEmpty()) it else it.lowercase() } }
}
