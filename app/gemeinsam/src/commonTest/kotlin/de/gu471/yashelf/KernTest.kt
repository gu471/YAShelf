package de.gu471.yashelf

import de.gu471.yashelf.sammlung.buecher.*
import kotlin.test.*

class KernTest {
    @Test fun isbn() {
        assertEquals("9783551551672", Isbn.lesen("978-3-551-55167-2"))
        assertEquals("9783551551672", Isbn.lesen("3551551677"))
        assertNull(Isbn.lesen("9783551551673"), "falsche Prüfziffer")
        assertNull(Isbn.lesen("4006381333931"), "normaler Warencode")
        assertEquals("9798000000014", Isbn.lesen("9798000000014"))
    }
    private fun a(feld: String, wert: String, zeit: Long, g: String = "pc", n: Long = zeit, id: String = "x") = Aenderung(id, feld, wert, zeit, g, n)

    @Test fun juengsteEingabeGewinntUnabhaengigVonReihenfolge() {
        val l = listOf(a("titel", "alt", 1), a("titel", "neu", 2, "laptop"), a("gelesen", "ja", 1, "laptop"))
        for (r in listOf(l, l.reversed())) Bestand.aus(r).eintraege.single().let { assertEquals("neu", it.titel); assertTrue(it.gelesen) }
    }
    @Test fun geloeschtUndGenres() {
        val b = Bestand.aus(listOf(a("titel", "T", 1), a(GELOESCHT, "ja", 2), a("Western", "ja", 1, id = GENRE_LISTE), a("Horror", "", 1, id = GENRE_LISTE)))
        assertTrue(b.eintraege.isEmpty()); assertTrue("Western" in b.genres); assertFalse("Horror" in b.genres); assertTrue("Unterhaltung" in b.genres)
    }
    private val l = listOf(
        Buch("1", titel = "Über den Wolken", autoren = listOf("Anna Zett"), seiten = 300, isbn = "9783551551672"),
        Buch("2", titel = "Parabel 10", reihe = "Parabel", band = "10", autoren = listOf("Zoe Adam")),
        Buch("3", titel = "Parabel 2", reihe = "Parabel", band = "2", seiten = 90, gelesen = true, genres = listOf("Horror")))
    @Test fun sortieren() {
        fun s(n: Sortierung, ab: Boolean = false) = Liste.sortiert(l, n, ab).joinToString("") { it.id }
        assertEquals("321", s(Sortierung.REIHE), "Band 2 vor 10, ohne Reihe am Ende"); assertEquals("321", s(Sortierung.TITEL))
        assertEquals("213", s(Buecher.NACH_AUTOR)); assertEquals("312", s(Buecher.NACH_SEITEN)); assertEquals("132", s(Buecher.NACH_SEITEN, true), "ohne Wert auch absteigend hinten")
    }
    @Test fun titelBeginntMitReihe() {
        fun p(id: String, t: String, r: String, b: String) = Buch(id, titel = t, reihe = r, band = b)
        val l = listOf(p("3", "Parabel 3: Ebbe", "Parabel", "3"), p("1", "Parabel: Am Rand der Wüste", "Parabel", "1"), p("2", "Parabel 2: Jenseits", "Parabel", "2"),
            p("0", "Oktave", "Oktave", "1"), p("9", "Parabelwelt", "", ""), p("8", "Nabel", "Parabel", "7"))
        assertEquals("801239", Liste.sortiert(l, Sortierung.TITEL).joinToString("") { it.id })
        assertEquals("932108", Liste.sortiert(l, Sortierung.TITEL, true).joinToString("") { it.id })
    }
    @Test fun suchen() {
        fun f(x: Filter) = l.filter { Liste.passt(it, x, Buecher) }.joinToString("") { it.id }
        assertEquals("1", f(Filter("wolken zett"))); assertEquals("1", f(Filter("uber"))); assertEquals("1", f(Filter("978-3-551-55167-2")))
        assertEquals("3", f(Filter("parabel", erledigt = true))); assertEquals("3", f(Filter(genre = "Horror"))); assertEquals("123", f(Filter(" ")))
    }
    @Test fun netzHinweisSprache() { val t = Buecher.texte; assertEquals(t.netzHinweis to "Verstanden", t.netzHinweis("de")); for (s in listOf("en", "fr", "ru")) assertEquals(t.netzHinweisEnglisch to "Got it", t.netzHinweis(s)) }
    @Test fun fehlendeBaende() = assertEquals(listOf(1, 3, 4, 5, 6, 7, 8, 9), Liste.fehlendeBaende(l))
    @Test fun bereinigen() {
        assertEquals(Bereinigung.Titel("Die Kinder", "", "Moor-Saga", "1"), Bereinigung.titel("Die Kinder (Moor-Saga, #1)", "", "Moor Saga", "1"))
        assertEquals(Bereinigung.Titel("Krieg", "", "The Lighthouse War", "1"), Bereinigung.titel("Krieg (The Lighthouse War #1)", "Roman", "", ""))
        assertEquals("Oktave 3", Bereinigung.titel("Oktave 3: Science Fiction Thriller (German Edition)", "", "", "").titel)
        assertEquals("E. V. Bach", Bereinigung.name("E.V. Bach")); assertEquals("Philine P. Pohlmann", Bereinigung.name("Philine P Pohlmann"))
        assertEquals(listOf("Science-Fiction", "Abenteuer"), Bereinigung.genres("Science Fiction & Fantasy,Science Fiction,Adventure"))
    }
    @Test fun ergaenzen() {
        val b = listOf(Buch("a", isbn = "1", titel = "T"))
        assertEquals(listOf("Science-Fiction", "Space Opera", "Horror"), Bereinigung.ergaenzen(b, "# x\n1\tgenres\tHorror, Space Opera\tDNB\n").single().genres)
        assertFailsWith<BookshelfCsv.Fehler> { Bereinigung.ergaenzen(b, "2\tband\t1") }; assertFailsWith<BookshelfCsv.Fehler> { Bereinigung.ergaenzen(b, "1\tbnad\t1") }
    }
    private val kopf = "\"Book Id\",\"ISBN\",\"Title\",\"Subtitle\",\"Read\",\"Description\",\"Date added\"\n"
    @Test fun kaputteAnfuehrungszeichenUndUmbrueche() {
        val b = BookshelfCsv.lesen(kopf + "\"1\",\"9783551551672\",\"A \"\"B\"\"\",\"\",1,\"Er sagte: \"ja\", dann\n\"nein\",\"doch\"\",\"2025-12-12\"\n" +
            "\"2\",\"9783423214124\",\"C\",\"\",0,,\"2025-10-17\"\n")
        assertEquals(2, b.size); assertEquals("A \"B\"", b[0].titel); assertEquals("Er sagte: \"ja\", dann\n\"nein\",\"doch\"", b[0].beschreibung)
        assertTrue(b[0].gelesen); assertEquals("", b[1].beschreibung); assertEquals("2025-10-17", b[1].hinzugefuegt)
    }
    @Test fun fremdeCsvWirdAbgelehnt() { assertFailsWith<BookshelfCsv.Fehler> { BookshelfCsv.lesen("a,b\n1,2\n") } }
}
