package de.gu471.yashelf

import de.gu471.yashelf.sammlung.buecher.*
import java.io.File
import kotlin.test.*

/** Prüft jede Sprache in [UEBERSETZUNGEN]: nichts vergessen, nichts Veraltetes, Platzhalter vollständig. */
class SpracheTest {
    @AfterTest fun zurueck() = Sprache.waehlen("de")
    private val quelltext = listOf("../gemeinsam/src/commonMain", "../gemeinsam/src/jvmGemeinsamMain", "../oberflaeche/src/commonMain", "../oberflaeche/src/jvmGemeinsamMain", "../desktop/src/main", "../android/src/main")
        .flatMap { o -> File(o).also { check(it.isDirectory) { "$o fehlt" } }.walk().filter { it.extension == "kt" && it.parentFile.name != "sprachen" } }.associateWith { it.readText() }
    private val imQuelltext = quelltext.values.flatMap { Regex("""\btr\("((?:[^"\\]|\\.)*)"""").findAll(it).map { m -> m.groupValues[1] } }.toSet()
    private fun platz(t: String) = Regex("""\{\d""").findAll(t).map { it.value }.toSortedSet()

    /** Texte, die erst zur Laufzeit in `tr` landen (Namen von Feldern, Sammlungen, Genres …): beim Lesen mitschreiben. */
    private fun ausDenSammlungen(): Set<String> { val alle = quelltext.values.joinToString("\n")
        return (Regex("""Feld\("[a-z]+", "([^"]+)"""").findAll(alle) + Regex("""mitName\("([^"]+)"\)""").findAll(alle)).map { it.groupValues[1] }.toSet() + SAMMLUNGEN.flatMap { it.genres } + Art.entries.map { it.zusatz }.filter { it.isNotEmpty() } +
            SAMMLUNGEN.flatMap { s -> listOf(s.einzahl, s.mehrzahl, s.zustand?.ja, s.zustand?.nein) + s.sortierungen.map { it.anzeige } }.filterNotNull() + setOf("Reihe", "Genre", "Tag", "gedrosselt", "Deutsch") }

    @Test fun vollstaendig() { val noetig = imQuelltext + ausDenSammlungen(); assertTrue(noetig.size > 150, "zu wenig gefunden: ${noetig.size}")
        for ((sprache, t) in UEBERSETZUNGEN) { assertEquals(emptySet(), noetig - t.keys, "$sprache: Übersetzung fehlt"); assertEquals(emptySet(), t.keys - noetig, "$sprache: kommt im Quelltext nicht mehr vor")
            for ((de, u) in t) assertEquals(platz(de), platz(u), "$sprache: Platzhalter in „$de“") } }

    @Test fun keinTextOhneUebersetzung() { val direkt = Regex("""\b(?:Schild|Schrift|Kopf|Stand|Fehler|IOException)\((?:if \([^"]*\) )?"[^"$]*\p{L}{2}""")
        val funde = quelltext.filterKeys { it.name !in setOf("Main.kt", "BookshelfCsv.kt") }.flatMap { (f, t) -> t.lines().filter { direkt.containsMatchIn(it) }.map { "${f.name}: ${it.trim().take(120)}" } }
        assertEquals(emptyList(), funde) }

    @Test fun gewaehltGehtVorGeraet() { Sprache.vomGeraet("en"); assertEquals("en", Sprache.kuerzel); Sprache.waehlen("de"); assertEquals("de", Sprache.kuerzel); Sprache.waehlen(null); assertEquals("en", Sprache.kuerzel)
        Sprache.vomGeraet("de"); assertEquals(listOf("Deutsch", "English"), listOf(Sprache.name("de"), Sprache.name("en"))); assertEquals(UEBERSETZUNGEN.size, UEBERSETZUNGEN.keys.map(Sprache::name).distinct().size) }

    @Test fun rueckfallIstEnglisch() { assertEquals("Zurück 3 Bücher", tr("Zurück {0} {1}", 3, "Bücher"))
        for (s in listOf("en", "fr", "ru")) { Sprache.waehlen(s); assertEquals("en", Sprache.kuerzel); assertEquals("Got it", tr("Verstanden")); assertEquals("3 books", tr("{0} {1}", 3, Buecher.mehrzahl)); assertEquals("unbekannt", tr("unbekannt")) }
        val b = Buch("a", titel = "Beispiel", reihe = "Reihe A", band = "2", erschienen = "2025-12-31", genres = listOf("Krimi", "Eigenes"), bewertung = 4.5)
        assertEquals("Reihe A · Vol. 2", b.reiheMitBand); assertEquals("2025-12-31", datum(b.erschienen)); assertEquals("4.5 of 5", Feld.BEWERTUNG.anzeige(b[Feld.BEWERTUNG])); assertEquals("Author", Buecher.NACH_AUTOR.anzeige); assertEquals("Eigenes", Buecher.genreName("Eigenes"))
        assertTrue(Liste.passt(b, Filter(suche = "crime"), Buecher)); assertTrue(Liste.passt(b, Filter(genres = Auswahl("Krimi")), Buecher)); assertEquals("Krimi", b.genres.first(), "gespeichert wird immer dasselbe")
        Sprache.waehlen("de"); assertEquals("31.12.2025", datum(b.erschienen)); assertEquals("4,5 von 5", Feld.BEWERTUNG.anzeige(b[Feld.BEWERTUNG])); assertFalse(Liste.passt(b, Filter(suche = "crime"), Buecher)) }
}
