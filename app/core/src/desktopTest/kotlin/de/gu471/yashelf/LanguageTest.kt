package de.gu471.yashelf

import de.gu471.yashelf.collection.books.*
import java.io.File
import kotlin.test.*

/** Checks every language in [TRANSLATIONS]: nothing forgotten, nothing outdated, placeholders complete. */
class LanguageTest {
    @AfterTest fun back() = Language.choose("en")
    private val sourceTexts = listOf("../core/src/commonMain", "../core/src/jvmSharedMain", "../ui/src/commonMain", "../ui/src/jvmSharedMain", "../desktop/src/main", "../android/src/main")
        .flatMap { o -> File(o).also { check(it.isDirectory) { "$o missing" } }.walk().filter { it.extension == "kt" && it.parentFile.name != "languages" } }.associateWith { it.readText() }
    private val inSource = sourceTexts.values.flatMap { Regex("""\btr\("((?:[^"\\]|\\.)*)"""").findAll(it).map { m -> m.groupValues[1].replace("\\\"", "\"") } }.toSet()
    private fun parsePlaceholder(t: String) = Regex("""\{\d""").findAll(t).map { it.value }.toSortedSet()

    /** Texts that only end up in `tr` at runtime (names of fields, collections, genres …): record them while reading. */
    private fun fromCollectionTypes(): Set<String> { val all = sourceTexts.values.joinToString("\n")
        return (Regex("""Field\("[a-z]+", "([^"]+)"""").findAll(all) + Regex("""withName\("([^"]+)"\)""").findAll(all)).map { it.groupValues[1] }.toSet() + COLLECTIONS.flatMap { it.genres } + Kind.entries.map { it.extraInfo }.filter { it.isNotEmpty() } +
            COLLECTIONS.flatMap { s -> listOf(s.singular, s.plural, s.statusFlag?.yesLabel, s.statusFlag?.noLabel) + s.sortings.map { it.displayText } }.filterNotNull() + setOf("Series", "Genre", "Tag", "too many requests", "English") }

    @Test fun completeness() { val required = inSource + fromCollectionTypes(); assertTrue(required.size > 150, "too few found: ${required.size}")
        for ((language, t) in TRANSLATIONS) { assertEquals(emptySet(), required - t.keys, "$language: translation missing"); assertEquals(emptySet(), t.keys - required, "$language: no longer occurs in the source")
            for ((de, u) in t) assertEquals(parsePlaceholder(de), parsePlaceholder(u), "$language: placeholders in “$de“") } }

    @Test fun noTextWithoutTranslation() { val directRegex = Regex("""\b(?:Chip|Label|Header|Progress|Failure|IOException)\((?:if \([^"]*\) )?"[^"$]*\p{L}{2}""")
        val finds = sourceTexts.filterKeys { it.name !in setOf("Main.kt", "BookshelfCsv.kt") }.flatMap { (f, t) -> t.lines().filter { directRegex.containsMatchIn(it) }.map { "${f.name}: ${it.trim().take(120)}" } }
        assertEquals(emptyList(), finds) }

    @Test fun chosenBeatsDevice() { Language.fromDevice("de"); assertEquals("de", Language.languageCode); Language.choose("en"); assertEquals("en", Language.languageCode); Language.choose(null); assertEquals("de", Language.languageCode)
        Language.fromDevice("en"); assertEquals(listOf("English", "Deutsch"), listOf(Language.name("en"), Language.name("de"))); assertEquals(Language.all.size, Language.all.map(Language::name).distinct().size) }

    @Test fun fallbackIsEnglish() { for (s in listOf("en", "fr", "ru")) { Language.choose(s); assertEquals("en", Language.languageCode); assertEquals("Got it", tr("Got it")); assertEquals("3 Books", tr("{0} {1}", 3, Books.plural)); assertEquals("unknown text", tr("unknown text")) }
        val b = Book("a", title = "Beispiel", series = "Reihe A", volume = "2", published = "2025-12-31", genres = listOf("Crime", "Eigenes"), rating = 4.5)
        assertEquals("Reihe A · Vol. 2", b.seriesWithVolume); assertEquals("2025-12-31", formatDate(b.published)); assertEquals("4.5 of 5", Field.RATING.displayText(b[Field.RATING])); assertEquals("Author", Books.BY_AUTHOR.displayText); assertEquals("Eigenes", Books.genreLabel("Eigenes"))
        assertFalse(Listing.matchesSelection(b, Filter(search = "krimi"), Books))
        Language.choose("de"); assertEquals("Verstanden", tr("Got it")); assertEquals("unknown text", tr("unknown text")); assertEquals("31.12.2025", formatDate(b.published)); assertEquals("4,5 von 5", Field.RATING.displayText(b[Field.RATING])); assertEquals("Krimi", Books.genreLabel("Crime"))
        assertTrue(Listing.matchesSelection(b, Filter(search = "krimi"), Books)); assertTrue(Listing.matchesSelection(b, Filter(genres = Selection("Crime")), Books)); assertEquals("Crime", b.genres.first(), "what is stored is always the same") }
}
