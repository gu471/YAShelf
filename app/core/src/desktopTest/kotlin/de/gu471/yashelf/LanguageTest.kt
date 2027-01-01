package de.gu471.yashelf

import de.gu471.yashelf.collection.books.*
import java.io.File
import kotlin.test.*

/** Checks every language in [TRANSLATIONS]: nothing forgotten, nothing outdated, placeholders complete. */
class LanguageTest {
    @AfterTest fun back() = Language.choose("de")
    private val sourceTexts = listOf("../gemeinsam/src/commonMain", "../gemeinsam/src/jvmGemeinsamMain", "../oberflaeche/src/commonMain", "../oberflaeche/src/jvmGemeinsamMain", "../desktop/src/main", "../android/src/main")
        .flatMap { o -> File(o).also { check(it.isDirectory) { "$o fehlt" } }.walk().filter { it.extension == "kt" && it.parentFile.name != "sprachen" } }.associateWith { it.readText() }
    private val inSource = sourceTexts.values.flatMap { Regex("""\btr\("((?:[^"\\]|\\.)*)"""").findAll(it).map { m -> m.groupValues[1] } }.toSet()
    private fun parsePlaceholder(t: String) = Regex("""\{\d""").findAll(t).map { it.value }.toSortedSet()

    /** Texts that only end up in `tr` at runtime (names of fields, collections, genres …): record them while reading. */
    private fun fromCollectionTypes(): Set<String> { val all = sourceTexts.values.joinToString("\n")
        return (Regex("""Feld\("[a-z]+", "([^"]+)"""").findAll(all) + Regex("""mitName\("([^"]+)"\)""").findAll(all)).map { it.groupValues[1] }.toSet() + COLLECTIONS.flatMap { it.genres } + Kind.entries.map { it.extraInfo }.filter { it.isNotEmpty() } +
            COLLECTIONS.flatMap { s -> listOf(s.singular, s.plural, s.statusFlag?.ja, s.statusFlag?.noLabel) + s.sortings.map { it.displayText } }.filterNotNull() + setOf("Reihe", "Genre", "Tag", "gedrosselt", "Deutsch") }

    @Test fun completeness() { val required = inSource + fromCollectionTypes(); assertTrue(required.size > 150, "zu wenig gefunden: ${required.size}")
        for ((language, t) in TRANSLATIONS) { assertEquals(emptySet(), required - t.keys, "$language: Übersetzung fehlt"); assertEquals(emptySet(), t.keys - required, "$language: kommt im Quelltext nicht mehr vor")
            for ((de, u) in t) assertEquals(parsePlaceholder(de), parsePlaceholder(u), "$language: Platzhalter in „$de“") } }

    @Test fun noTextWithoutTranslation() { val directRegex = Regex("""\b(?:Schild|Schrift|Kopf|Stand|Fehler|IOException)\((?:if \([^"]*\) )?"[^"$]*\p{L}{2}""")
        val finds = sourceTexts.filterKeys { it.name !in setOf("Main.kt", "BookshelfCsv.kt") }.flatMap { (f, t) -> t.lines().filter { directRegex.containsMatchIn(it) }.map { "${f.name}: ${it.trim().take(120)}" } }
        assertEquals(emptyList(), finds) }

    @Test fun chosenBeatsDevice() { Language.fromDevice("en"); assertEquals("en", Language.languageCode); Language.choose("de"); assertEquals("de", Language.languageCode); Language.choose(null); assertEquals("en", Language.languageCode)
        Language.fromDevice("de"); assertEquals(listOf("Deutsch", "English"), listOf(Language.name("de"), Language.name("en"))); assertEquals(TRANSLATIONS.size, TRANSLATIONS.keys.map(Language::name).distinct().size) }

    @Test fun fallbackIsEnglish() { assertEquals("Zurück 3 Bücher", tr("Zurück {0} {1}", 3, "Bücher"))
        for (s in listOf("en", "fr", "ru")) { Language.choose(s); assertEquals("en", Language.languageCode); assertEquals("Got it", tr("Verstanden")); assertEquals("3 books", tr("{0} {1}", 3, Books.plural)); assertEquals("unbekannt", tr("unbekannt")) }
        val b = Book("a", title = "Beispiel", series = "Reihe A", volume = "2", published = "2025-12-31", genres = listOf("Krimi", "Eigenes"), rating = 4.5)
        assertEquals("Reihe A · Vol. 2", b.seriesWithVolume); assertEquals("2025-12-31", formatDate(b.published)); assertEquals("4.5 of 5", Field.RATING.displayText(b[Field.RATING])); assertEquals("Author", Books.BY_AUTHOR.displayText); assertEquals("Eigenes", Books.genreLabel("Eigenes"))
        assertTrue(Listing.matchesSelection(b, Filter(search = "crime"), Books)); assertTrue(Listing.matchesSelection(b, Filter(genres = Selection("Krimi")), Books)); assertEquals("Krimi", b.genres.first(), "gespeichert wird immer dasselbe")
        Language.choose("de"); assertEquals("31.12.2025", formatDate(b.published)); assertEquals("4,5 von 5", Field.RATING.displayText(b[Field.RATING])); assertFalse(Listing.matchesSelection(b, Filter(search = "crime"), Books)) }
}
