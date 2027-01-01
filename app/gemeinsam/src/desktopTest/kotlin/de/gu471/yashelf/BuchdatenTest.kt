package de.gu471.yashelf

import de.gu471.yashelf.sammlung.buecher.*
import java.io.IOException
import kotlin.test.*

class BuchdatenTest {
    private val isbn = "9783551551672"
    private fun feld(tag: String, vararg u: Pair<String, String>) = "<datafield tag=\"$tag\">" + u.joinToString("") { "<subfield code=\"${it.first}\">${it.second}</subfield>" } + "</datafield>"
    private fun satz(vararg f: String) = "<record xmlns=\"http://www.loc.gov/MARC21/slim\">${f.joinToString("")}</record>"
    private fun antwort(vararg s: String) = "<r xmlns=\"http://www.loc.gov/zing/srw/\"><records>${s.joinToString("") { "<record><recordData>$it</recordData></record>" }}</records></r>".encodeToByteArray()
    private val druck = satz(feld("020", "a" to isbn), feld("041", "a" to "ger"), feld("100", "a" to "Adam, A. B.", "4" to "aut"), feld("700", "a" to "Zett, Eva", "4" to "trl"),
        feld("245", "a" to "\u0098Die\u009c Probe", "b" to "Roman"), feld("264", "b" to "Verlag X", "c" to "Februar 2021"), feld("300", "a" to "383 Seiten"),
        feld("490", "a" to "Piper", "v" to "30503"), feld("800", "t" to "Probenreihe", "v" to "[Band 2]"), feld("653", "a" to "(Produktform)Paperback"), feld("653", "a" to "Aliens"), feld("653", "a" to "Bestseller"),
        feld("856", "3" to "Inhaltstext", "u" to "https://x/blurb"))
    private val online = satz(feld("020", "a" to isbn), feld("245", "a" to "Online"), feld("300", "a" to "Online-Ressource"))
    private val fremd = satz(feld("020", "a" to "9783423214124"), feld("245", "a" to "Fremd"), feld("300", "a" to "9 Seiten"))
    private val bild = ByteArray(2000).also { it[0] = 0xFF.toByte(); it[1] = 0xD8.toByte() }

    @Test fun nationalbibliothek() {
        val f = Buchdaten { u -> when { "sru" in u -> antwort(fremd, online, druck); "blurb" in u -> "<html><head>x</head><body>A &amp; B<br/><br/>C&#8211;D<br/>Quelle/Source: <a>b</a></body></html>".encodeToByteArray(); "dnb.de/opac" in u -> bild; else -> null } }.suchen(isbn)
        assertEquals(Buch("isbn-$isbn", isbn, "Die Probe", "", listOf("A. B. Adam"), listOf("Eva Zett"), "Verlag X", "2021", 383, "de", reihe = "Probenreihe", band = "2",
            beschreibung = "A & B\n\nC–D", schlagworte = listOf("Aliens")), f.eintrag)
        assertContentEquals(bild, f.bild); assertTrue(f.fehler.isEmpty())
    }
    @Test fun ersatzquelleUndPlatzhalterbild() {
        val ol = """{"ISBN:$isbn":{"title":"Oktave","subtitle":"Science Fiction Thriller","authors":[{"name":"T. A"}],"pagination":"212","publish_date":"Apr 06, 2018"}}"""
        val f = Buchdaten { u -> when { "sru" in u -> antwort(fremd); "api/books" in u -> ol.encodeToByteArray(); "opac" in u -> "<html>".encodeToByteArray(); else -> null } }.suchen(isbn)
        assertEquals("Oktave", f.eintrag.titel); assertEquals(212, f.eintrag.seiten); assertEquals("2018", f.eintrag.erschienen); assertNull(f.bild)
    }
    @Test fun netzfehlerIstKeinLeererTreffer() {
        val f = Buchdaten { throw IOException("kein Netz") }.suchen(isbn); assertTrue(f.leer); assertEquals(5, f.fehler.size)
        val nichts = Buchdaten { u -> if ("sru" in u) antwort() else null }.suchen(isbn); assertTrue(nichts.leer); assertTrue(nichts.fehler.isEmpty())
    }
    private fun k10(vararg s: String) = Buchdaten { u -> if ("k10plus" in u) antwort(*s) else null }.suchen(isbn).eintrag
    @Test fun verbundkatalog() {
        val b = k10(satz(feld("020", "a" to "3551551677"), feld("041", "a" to "spa"), feld("100", "a" to "Adam, Zoe", "0" to "(DE-588)1"), feld("700", "a" to "Zett, Eva", "e" to "HerausgeberIn"), feld("700", "a" to "Bach, Udo", "e" to "VerfasserIn"),
            feld("245", "a" to "Prueba"), feld("264", "b" to "\"Casa\"", "c" to "2009"), feld("300", "a" to "[32], 431, 8 S"), feld("490", "a" to "Ensayos", "v" to "42")))
        assertEquals(Buch("isbn-$isbn", isbn, "Prueba", autoren = listOf("Zoe Adam", "Udo Bach"), verlag = "Casa", erschienen = "2009", seiten = 431, sprache = "es"), b, "Verlagsreihe zählt nicht als Reihe")
    }
    @Test fun originalschriftVorUmschrift() {
        val b = k10(satz(feld("020", "a" to isbn), feld("100", "6" to "880-03", "a" to "Probev, Ivan", "e" to "VerfasserIn"), feld("245", "6" to "880-01", "a" to "Proba"), feld("264", "b" to "Dom"), feld("300", "a" to "346 Seiten"),
            feld("880", "6" to "100-03/Cyrl", "a" to "Пробев, Иван", "e" to "VerfasserIn"), feld("880", "6" to "245-01/Cyrl", "a" to "Проба")))
        assertEquals("Проба", b.titel); assertEquals(listOf("Иван Пробев"), b.autoren); assertEquals("Dom", b.verlag)
    }
    @Test fun andereAusgabe() {
        fun band(isbn: String, vararg mehr: String) = satz(feld("020", "a" to isbn), feld("041", "a" to "ger"), feld("100", "a" to "Adam, A. B.", "4" to "aut"), feld("245", "a" to "Die Probe"), feld("264", "b" to "Haus", "c" to "2024"),
            feld("490", "a" to "Adam, A. B., Die Reihe", "v" to "1"), feld("490", "a" to "Die Reihe / A. B. Adam", "v" to "Buch 1"), *mehr)
        var frage = ""; val d = Buchdaten { u -> frage = java.net.URLDecoder.decode(u, "UTF-8"); antwort(band("9783423214124"), band(isbn, feld("300", "a" to "155 Seiten")), satz(feld("245", "a" to "Anderes"))) }
        val a = d.ausgaben("Die Reihe: \"Die Probe\"", "A. B. Adam"); assertTrue("tit all \"Die Reihe Die Probe\" and per all \"A. B. Adam\"" in frage, frage)
        assertNull(a.fehler); assertEquals(listOf("Die Probe", "Die Probe", "Anderes"), a.treffer.map { it.titel }); assertEquals(listOf("Die Probe", "Anderes"), Buecher.werke(a.treffer).map { it.titel }, "dasselbe Werk nur einmal"); assertEquals(155, a.treffer[0].seiten, "gedruckte Ausgabe zuerst")
        assertEquals(mapOf(Feld.TITEL to "Die Probe", Buecher.AUTOREN to "A. B. Adam", Feld.REIHE to "Die Reihe", Feld.BAND to "1", Buecher.SPRACHE to "de"), Buecher.vonAusgabe(Buch("x", isbn = "9783000001017"), a.treffer[0]), "nichts von der Ausgabe")
        assertEquals(setOf(Buecher.AUTOREN, Buecher.SPRACHE), Buecher.vonAusgabe(Buch("x", titel = "Meins", reihe = "Eigene"), a.treffer[0]).keys, "Eigenes bleibt")
        val fragen = mutableListOf<String>(); Buchdaten { u -> fragen += java.net.URLDecoder.decode(u, "UTF-8"); antwort() }.ausgaben("Die Probe Haus 1961", ""); assertEquals(listOf("tit all", "woe all"), fragen.map { it.substringAfter("query=").take(7) }, "ohne Treffer überall suchen")
        frage = ""; assertTrue(d.ausgaben(" ?", "Adam").treffer.isEmpty()); assertEquals("", frage, "ohne Titel keine Abfrage")
        assertNotNull(Buchdaten { throw IOException("kein Netz") }.ausgaben("Probe", "").fehler)
    }
    @Test fun gedruckteIsbn() {
        for (t in listOf("ISBN 978-3-551-55167-2", "ISBN-13: 978-3-551-55167-2", "lSBN 3-551-55167-7", "ISBN-10 3 551 55167 7 DM 12,80", "Printed\n9783551551672", "ISBN 3-55l-55167-7", "ISBN 3–551–55167–7\n2. Auflage 1999")) assertEquals("9783551551672", Isbn.ausText(t), t)
        for (t in listOf("3-551-55167-7", "ISBN 3-551-55167-8", "Telefon 0355 1551672", "ISBN", "978-3-551-55167-3", "")) assertNull(Isbn.ausText(t), t)
    }
    @Test fun zusammenfuehren() {
        val mit = Buch("m", isbn = isbn, titel = "Die Probe", verlag = "Haus", tags = listOf("Regal"), anmerkung = "Eins", hinzugefuegt = "2026-12-31"); val ohne = Buch("o", titel = "Die Probe", verlag = "Anders", seiten = 9, gelesen = true, bewertung = 4.5, tags = listOf("regal", "Geschenk"), anmerkung = "Zwei", hinzugefuegt = "2026-12-01", reihe = "R", band = "2")
        assertEquals(Buch("m", isbn = isbn, titel = "Die Probe", verlag = "Haus", seiten = 9, gelesen = true, bewertung = 4.5, tags = listOf("Regal", "Geschenk"), anmerkung = "Eins\n\nZwei", hinzugefuegt = "2026-12-01", reihe = "R", band = "2"), Buecher.zusammengefuehrt(mit, ohne))
        assertEquals("o", Liste.doppelt(listOf(mit, ohne), mit, Buecher)?.id); assertEquals("m", Liste.doppelt(listOf(mit, ohne), ohne, Buecher)?.id)
        assertNull(Liste.doppelt(listOf(mit, Buch("n", isbn = "9783000001017", titel = "Die Probe")), mit, Buecher), "zwei Ausgaben"); assertNull(Liste.doppelt(listOf(ohne, Buch("o2", titel = "Die Probe")), ohne, Buecher), "zwei Exemplare")
    }
    @Test fun werbungIstKeinUntertitel() { fun u(t: String) = Bereinigung.titel("Die Probe", t, "", "").untertitel
        for (w in listOf("Roman - Das große Epos vom Autor von X", "Thriller – Der Bestseller", "Roman", "roman - x ; Thriller")) assertEquals("", u(w), w)
        for (w in listOf("Romanze - ein Versuch", "Am Rand der Wüste", "Ein Roman - in Briefen", "Roman-Biografie")) assertEquals(w, u(w)) }
    @Test fun verleih() {
        for ((t, soll) in listOf("1.1.2027" to "2027-01-01", "31. 12. 2026" to "2026-12-31", "2026-2-3" to "2026-02-03", "29.2.2028" to "2028-02-29", "29.2.2027" to null, "31.4.2027" to null, "1.13.2027" to null, "0.1.2027" to null, "2027" to null, "" to null, "gestern" to null)) assertEquals(soll, datumLesen(t), t)
        val a = Buch("a", isbn = isbn, titel = "Die Probe").mit(Feld.VERLIEHEN_AN, "Anna").mit(Feld.VERLIEHEN_AM, "2026-12-01"); val b = Buch("b", titel = "Die Probe"); val c = b.mit(Feld.VERLIEHEN_AN, "Ben")
        assertTrue(Liste.passt(a, Filter(verliehen = true), Buecher)); assertFalse(Liste.passt(b, Filter(verliehen = true), Buecher)); assertTrue(Liste.passt(a, Filter(suche = "anna"), Buecher)); assertEquals("", a.mit(Feld.WUNSCH, "ja").verliehenAn)
        Buecher.zusammengefuehrt(b, a).let { assertEquals("Anna" to "2026-12-01", it.verliehenAn to it.verliehenAm) }; Buecher.zusammengefuehrt(c, a).let { assertEquals("Ben" to "", it.verliehenAn to it.verliehenAm, "nicht Bens Name mit Annas Tag") }
        assertEquals(listOf("a", "z", "b"), Liste.sortiert(listOf(b, Buch("z").mit(Feld.VERLIEHEN_AM, "2027-01-01"), a), Sortierung.VERLIEHEN).map { it.id })
    }
    @Test fun csv() { var n = 0L
        fun bestand(vararg b: Eintrag) = Bestand.aus(b.flatMap { x -> x.werte.map { Aenderung(x.id, it.key.schluessel, it.value, 1, "t", ++n) } })
        val b = bestand(Buch("a", isbn = isbn, titel = "Zwei; \"Proben\"", autoren = listOf("Eva Adam", "Ben Ort"), genres = listOf("Krimi"), bewertung = 4.5, gelesen = true, erschienen = "2025-12-31", anmerkung = "- eins\n- zwei").mit(Feld.COVER, "geheim.jpg").mit(Feld.VERLIEHEN_AN, "Ben"),
            Buch("w", titel = "=HYPERLINK(1)").mit(Feld.WUNSCH, "ja"))
        val t = b.alsCsv(); assertTrue(t.startsWith("\uFEFFTitel;Untertitel;Autoren;Reihe;Band;Klappentext;")); assertFalse("geheim.jpg" in t); assertTrue("\r\n'=HYPERLINK(1);" in t, "Formel entschärft"); assertTrue("\"Zwei; \"\"Proben\"\"\";;Eva Adam, Ben Ort;" in t); assertTrue("\"- eins\n- zwei\"" in t)
        for (w in listOf(";4,5;", ";2025-12-31;", ";Krimi;", ";Ben;")) assertTrue(w in t, w); val kopf = t.lines().first().split(';'); val wunsch = t.split("\r\n").first { "HYPERLINK" in it }.split(';'); assertEquals(kopf.size, wunsch.size); assertEquals("ja", wunsch[kopf.indexOf("Wunsch")])
        Sprache.waehlen("en"); try { b.alsCsv().let { assertTrue(it.startsWith("\uFEFFTitle,")); assertTrue("\"Eva Adam, Ben Ort\"" in it && ",Crime," in it && ",4.5," in it, it) } } finally { Sprache.waehlen("de") }
    }
    @Test fun reihenZuordnen() {
        fun t(titel: String, reihe: String) = Bereinigung.titel(titel, "", reihe, "2").titel
        assertEquals("Die Probe", t("Die Probe – Adam’s Welt", "Adam's Welt-Serie")); assertEquals("Die Probe", t("Die Probe (Adams Welt)", "Adams Welt")); assertEquals("Die Probe: Teil - eins", t("Die Probe: Teil - eins", "Adams Welt"))
        assertEquals("Adams Welt: Die Probe", t("Adams Welt: Die Probe", "Adams Welt"), "vorn bleibt er stehen"); assertEquals("Adams Welt", t("Adams Welt", "Adams Welt"))
        val da = listOf(Buch("a", titel = "A", reihe = "Adam’s Welt"), Buch("b", titel = "B", reihe = "Eine Serie")); fun r(n: String) = Liste.reiheAngleichen(da, Buch("x", reihe = n, band = "2")).reihe
        assertEquals("Adam’s Welt", r("Adam's Welt-Serie")); assertEquals("Adams Mond", r("Adams Mond")); assertEquals("", r("")); assertEquals("Serie", r("Serie"))
    }
    @Test fun kennungOhneIsbn() {
        val k = Buecher.kennungOhneNummer("Die Probe", "Eva Adam"); assertEquals("buecher-ohne-eccd2972145eec70", k, "steht in den Dateien, darf sich nie ändern")
        assertEquals(k, Buecher.kennungOhneNummer("die  Probe!", "Adam, Eva")); assertNotEquals(k, Buecher.kennungOhneNummer("Die Probe", "Eva Bach"))
        val a = Buch("t", isbn = isbn, titel = "Die Probe", autoren = listOf("Eva Adam"), verlag = "Haus", seiten = 9); assertEquals(Buch(k, titel = "Die Probe", autoren = listOf("Eva Adam"), verlag = "Haus", seiten = 9), Buecher.ohneNummer(a, true))
        assertEquals(Buch(k, titel = "Die Probe", autoren = listOf("Eva Adam")), Buecher.ohneNummer(a, false))
    }
    @Test fun textzeilenErstBeimZweitenMal() { val t = Textzeilen(2); t.dazu(listOf("Die Probe", "~ —")); assertEquals(emptyList(), t.zeilen); t.dazu(listOf("DIE PROBE", "Eva Adam")); t.dazu(listOf("Eva Adam", "~ —", "Die Probe")); assertEquals(listOf("Eva Adam", "DIE PROBE"), t.zeilen) }
    @Test fun verbundkatalogNurBeiLuecken() { val gefragt = mutableListOf<String>(); Buchdaten { u -> gefragt += u; if ("services.dnb" in u) antwort(druck) else null }.suchen(isbn); assertTrue(gefragt.none { "k10plus" in it }) }
    @Test fun ergaenztNurLeeres() {
        val alt = Buch("a", titel = "Meins", reihe = "R"); val e = Buecher.ergaenzt(alt, Buch("b", titel = "X", seiten = 5, reihe = "Q", band = "9"))
        assertEquals(Buch("a", titel = "Meins", reihe = "R", seiten = 5), e)
        val p = Buch("a", titel = "Parabel: Am Rand der Wüste"); assertEquals(p, Buecher.ergaenzt(p, Buch("b", untertitel = Bereinigung.titel("Parabel", "am Rand der Wüste ; Roman", "", "").untertitel)))
    }
    @Test fun genres() {
        fun g(vararg f: String, gattung: String = "", ddc: String = "830") = Buchdaten.genres(f.toList(), listOf(gattung), listOf(ddc, "B"))
        assertEquals(listOf("Science-Fiction", "Horror"), g("(VLB-WN)2131: Taschenbuch / Belletristik/Science Fiction", "horror", "weltraumhorror"))
        assertEquals(listOf("Science-Fiction", "Thriller"), g("(BISAC Subject Heading)FIC028020", "(BISAC Subject Heading)FIC015000", "(BISAC Subject Heading)PET006000", "SF", "Thriller"), "nur der erste BISAC-Code zählt")
        assertEquals(listOf("Science-Fiction", "Space Opera"), g("SpaceOpera")); assertEquals(listOf("Thriller"), g(gattung = "Krimis, Thriller, Spionage"))
        assertEquals(listOf("Sachbuch"), g(ddc = "153.4")); assertEquals(emptyList(), g(gattung = "Belletristische Darstellung"))
    }
    @Test fun nurFehlendesHolen() {
        val gefragt = mutableListOf<String>(); val d = Buchdaten { gefragt += it; null }
        d.suchen("9783551551672", mitAngaben = false); assertEquals(true, gefragt.isNotEmpty() && gefragt.none { "services.dnb.de" in it || "api/books" in it }, "$gefragt")
        gefragt.clear(); d.suchen("9783551551672", mitBild = false); assertEquals(true, gefragt.none { "cover" in it }, "$gefragt")
    }
    @Test fun erkanntenTextOrdnen() = assertEquals("Ein Raumschiff fliegt los.\n\nSci-Fi am Rand", erkanntenTextOrdnen("Ein Raum-\nschiff fliegt\nlos.\n\n~ — =\n\nSci-Fi\nam Rand\n\u000c"))
    @Test fun bildresteFallenWegWoerterBleiben() {
        fun w(zeile: Int, sicher: Int, t: String, absatz: Int = 1) = "5\t1\t1\t$absatz\t$zeile\t1\t0\t0\t9\t9\t$sicher\t$t"
        assertEquals("Es war Gravitation da\n\nEnde", ausTsv(listOf("level\t…", w(1, 95, "Es"), w(1, 90, "war"), w(1, 20, "Gravitation"), w(1, 40, "ur"), w(1, 96, "da"),
            w(1, 91, "Ende", 2), w(1, 25, "RER", 3), w(1, 30, "eEn", 3)).joinToString("\n")).text)
    }
    @Test fun fotofuehrungLoestViermalAus() {
        val f = Fotofuehrung(); val form = .75f; val offen = mutableListOf<Int>()
        fun buch(mx: Float, my: Float, b: Float = .5f) = listOf(Ecke(mx - b / 2, my - .3f), Ecke(mx + b / 2, my - .3f), Ecke(mx + b / 2, my + .3f), Ecke(mx - b / 2, my + .3f))
        assertEquals(null, f.bild(null, 9.0, form).ziel); assertEquals("Etwas weiter weg.", f.bild(buch(.5f, .5f, .9f), 9.0, form).hinweis)
        repeat(9) { assertEquals(false, f.bild(buch(.5f, .5f), 9.0, form).ausloesen, "Mitte ist kein Punkt") }
        for ((x, y) in listOf(.6f to .62f, .4f to .62f, .4f to .38f, .6f to .38f)) { var n = 0
            while (true) { val s = f.bild(buch(x, y), if (n < 5) 1.0 else 9.0, form); n++; if (s.ausloesen) { offen += s.ziel!!; f.erledigt += s.ziel!!; break }; check(n < 12) { s.hinweis } }
            assertEquals(true, n >= 7, "unscharf zählt nicht: $n") }
        assertEquals(setOf(0, 1, 2, 3), offen.toSet()); assertEquals(false, f.bild(buch(.6f, .62f), 9.0, form).ausloesen)
    }
}
