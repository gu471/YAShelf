package de.gu471.yashelf.oberflaeche

import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runComposeUiTest
import de.gu471.yashelf.*
import de.gu471.yashelf.sammlung.buecher.*
import kotlin.test.assertEquals
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class YAShelfAppTest {
    private class Probe(vararg b: Buch) : Quelle {
        private var nr = 0L
        private val l = b.flatMap { x -> x.werte.map { Aenderung(x.id, it.key.schluessel, it.value, 1, "test", ++nr) } }.toMutableList()
        override var bestand by mutableStateOf(Bestand.aus(l)); override val meldung: String? = null
        var kaputt = false; override var netzHinweisOffen by mutableStateOf(false); override fun netzHinweisGelesen() { netzHinweisOffen = false }
        private fun dazu(id: String, w: Map<String, String>): String? {
            if (kaputt) return "Platte voll"
            w.forEach { l += Aenderung(id, it.key, it.value, 2, "test", ++nr) }; bestand = Bestand.aus(l); return null
        }
        override fun setzen(id: String, werte: Map<Feld, String>) = dazu(id, werte.mapKeys { it.key.schluessel }).also { zuletzt = werte }
        var zuletzt: Map<Feld, String> = emptyMap()
        override fun genreAnlegen(name: String) = dazu(GENRE_LISTE, mapOf(name to "ja"))
        override fun loeschen(id: String) = dazu(id, mapOf(GELOESCHT to "ja"))
        var bildNeu: ByteArray? = null; override suspend fun coverSetzen(id: String, bild: ByteArray?): String? { bildNeu = bild; return null }
        override suspend fun textfotoSetzen(id: String, bild: ByteArray): String? = dazu(id, mapOf("textfoto" to "t.jpg"))
        override suspend fun nachschlagen(nummer: String) = when (nummer) { "9783551551672" -> Buch("", titel = "Abgrund", autoren = listOf("Philine Pohlmann")); "9783000002021" -> Buch("", titel = "Fremdes"); else -> null }
        override var letzte by mutableStateOf<Letzte?>(null); var zurueckzunehmen = emptyList<Ruecknahme>(); override fun ruecknahmen() = zurueckzunehmen; override suspend fun zuruecknehmen(): String? { letzte = null; return null }; override fun zurueckholen(id: String) = dazu(id, mapOf(GELOESCHT to ""))
        override suspend fun einspielen(plan: Importplan, art: String): String? { if (kaputt) return "Platte voll"; letzte = Letzte(art, datumHeute, plan.neu.size, plan.aenderungen.size); plan.genreListe.forEach { (g, da) -> dazu(GENRE_LISTE, mapOf(g to if (da) "ja" else "")) }; plan.neu.forEach { e -> dazu(e.id, e.werte.mapKeys { it.key.schluessel }) }; plan.aenderungen.forEach { (e, w) -> setzen(e.id, w) }; return null }
        override val datumHeute = "2027-01-01"; override fun neuLaden() {}
        override suspend fun bild(datei: String): ByteArray? = if (datei == "t.jpg") ByteArray(9) else null
        override suspend fun anlegen(nummer: String, wunsch: Boolean): Quelle.Ergebnis { dazu("n$nummer", mapOf("titel" to "Neues $nummer", "isbn" to nummer, "wunsch" to if (wunsch) "ja" else "")); return Quelle.Ergebnis("Angelegt", "n$nummer") }
        override suspend fun ergaenzen(ids: List<String>, fortschritt: (Int, Int) -> Unit): Quelle.Ergebnis { gesuchteIds = ids; return Quelle.Ergebnis("${ids.size} geprüft") }
        var antwort = Datenquelle.Ausgaben(emptyList()); var gefragt = ""; override suspend fun ausgaben(titel: String, person: String) = antwort.also { gefragt = "$titel|$person" }
        override suspend fun anlegenOhneNummer(eintrag: Eintrag, trotzdem: Boolean): Quelle.Ergebnis { if (!trotzdem && bestand.eintraege.any { it.titel == eintrag.titel }) return Quelle.Ergebnis("Schon vorhanden", "x", true)
            dazu("o${eintrag.titel}", eintrag.werte.mapKeys { it.key.schluessel }); return Quelle.Ergebnis("Angelegt", "o${eintrag.titel}") }
        override suspend fun nummerNachtragen(id: String, nummer: String): Quelle.Ergebnis { bestand.eintraege.firstOrNull { it.isbn == nummer }?.let { return Quelle.Ergebnis("Vergeben", it.id, true) }
            val b = bestand.eintraege.first { it.id == id }; kotlinx.coroutines.delay(50); dazu("isbn-$nummer", b.werte.mapKeys { it.key.schluessel } + ("isbn" to nummer)); loeschen(id); kotlinx.coroutines.delay(50); return Quelle.Ergebnis("", "isbn-$nummer") }   // Pausen: Die Seite ist zwischendurch weg, der Ablauf muss das überleben
        override fun zusammenfuehren(bleibt: String, weg: String): String? { zusammen = bleibt to weg; return if (kaputt) "Platte voll" else loeschen(weg) }; var zusammen: Pair<String, String>? = null
        var gesuchteIds: List<String> = emptyList()
    }
    /** Menü öffnen und einen Punkt antippen oder nur ansehen. */
    private fun ComposeUiTest.im(punkt: String, text: String? = null, tippen: Boolean = true) { onNodeWithTag("menue").performClick(); val n = onNodeWithTag(punkt); if (text != null) n.assertTextEquals(text); if (tippen) n.performScrollTo().performClick() else daneben() }
    private fun ComposeUiTest.nichtIm(punkt: String) { onNodeWithTag("menue").performClick(); onNodeWithTag("meine").assertExists(); onNodeWithTag(punkt).assertDoesNotExist(); daneben() }
    private fun ComposeUiTest.daneben() = onNodeWithTag("menue-daneben").performTouchInput { click(androidx.compose.ui.geometry.Offset(right - 5, 300f)) }
    private fun probe() = Probe(Buch("p1", titel = "Abgrund", reihe = "Parabel", band = "1", autoren = listOf("P. Pohlmann"), genres = listOf("Horror")),
        Buch("p3", titel = "Ebbe", reihe = "Parabel", band = "3", autoren = listOf("P. Pohlmann")), Buch("x", titel = "Zebra", autoren = listOf("A. Adam"), genres = listOf("Horror")))

    @Test fun ueberMitLizenzen() = runComposeUiTest { setContent { YAShelfApp(probe()) }
        im("ueber"); onNodeWithTag("version").assertTextEquals("Version $VERSION"); assertTrue(Regex("""\d+\.\d+\.\d+""").matches(VERSION))
        onNodeWithTag("teil-Skia").performScrollTo().performClick(); onNodeWithText("Google Inc", substring = true).assertExists()
        BESTANDTEILE.forEach { assertTrue(lizenztext(it.datei).length > 800, it.name) } }

    @Test fun suchenFilternSortieren() = runComposeUiTest {
        setContent { YAShelfApp(probe()) }
        onNodeWithTag("anzahl").assertTextEquals("3")
        onNodeWithTag("suche").performTextInput("pohlmann"); onNodeWithTag("anzahl").assertTextEquals("2 von 3"); onNodeWithTag("buch-x").assertDoesNotExist()
        onNodeWithTag("suche").performTextClearance()
        onNodeWithTag("filter-genre").performClick(); onNodeWithTag("genre-Horror").performClick(); onNodeWithTag("anzahl").assertTextEquals("2 von 3")
        onNodeWithTag("genres-aufheben").performClick(); onNodeWithTag("anzahl").assertTextEquals("3")
        fun oben(t: String) = onNodeWithTag(t).getUnclippedBoundsInRoot().top
        assertTrue(oben("buch-p1") < oben("buch-x"), "beim Start nach Titel"); assertTrue(onNodeWithTag("reihe-p1", useUnmergedTree = true).getUnclippedBoundsInRoot().top > oben("buch-p1"))
        onNodeWithTag("sortieren").performClick(); onNodeWithTag("sort-TITEL").performClick()
        assertTrue(oben("buch-x") < oben("buch-p1"), "Titel absteigend")
    }
    @Test fun reiheUndGelesen() = runComposeUiTest {
        val q = probe(); setContent { YAShelfApp(q) }
        onNodeWithTag("buch-p1").performClick(); onNodeWithTag("band-davor").assertDoesNotExist()
        onNodeWithTag("reihe").performClick(); onNodeWithTag("gruppeninfo").assertTextEquals("2 Bücher, 0 gelesen · fehlt: Band 2")
        onNodeWithTag("zurueck").performClick(); onNodeWithTag("band-danach").performClick(); onNodeWithTag("band-davor").assertExists()
        onNodeWithTag("gelesen").performClick(); assertTrue(q.bestand.eintraege.first { it.id == "p3" }.gelesen)
        q.kaputt = true; onNodeWithTag("gelesen").performClick(); onNodeWithTag("meldung").assertTextEquals("Nicht gespeichert: Platte voll")
        repeat(2) { onNodeWithTag("zurueck").performClick() }; onNodeWithTag("liste").assertExists()
    }
    @Test fun netzHinweis() = runComposeUiTest { val q = probe().apply { netzHinweisOffen = true }; setContent { YAShelfApp(q) }
        onNodeWithTag("netzhinweis").assertExists(); onNodeWithTag("netzhinweis-weg").performClick(); onNodeWithTag("netzhinweis").assertDoesNotExist(); onNodeWithTag("liste").assertExists() }
    @Test fun wasFehlt() = runComposeUiTest {
        val q = probe(); q.setzen("x", mapOf(Buecher.ISBN to "9783000001017", Feld.GESUCHT to "2026-12-30")); q.setzen("p3", mapOf(Buecher.ISBN to "9783551551672"))
        setContent { YAShelfApp(q) }; im("was-fehlt", "Was fehlt: 3")
        fun text(t: String) = onNodeWithTag(t, useUnmergedTree = true)
        text("luecken-p3").assertTextEquals("Fehlt: Cover, Klappentext, Genres"); text("stand-p3").assertTextEquals("Noch nicht gesucht")
        text("stand-x").assertTextEquals("Am 30.12.2026 gesucht, im Netz nicht gefunden"); text("stand-p1").assertTextEquals("Ohne ISBN, bitte von Hand ergänzen")
        onNodeWithTag("nur-genres").assertTextEquals("Genres: 1").performClick(); onNodeWithTag("fehlt-x").assertDoesNotExist(); onNodeWithTag("nur-genres").performClick()
        onNodeWithTag("offene-suchen").assertTextEquals("1 im Netz suchen").performClick(); waitForIdle(); assertTrue(q.gesuchteIds == listOf("p3")); onNodeWithTag("erneut-suchen").performClick(); waitForIdle(); assertTrue(q.gesuchteIds == listOf("x"))
        onNodeWithTag("fehlt-x").performClick(); onNodeWithTag("bearbeiten").assertExists(); onNodeWithTag("zurueck").performClick(); onNodeWithTag("fehltliste").assertExists()
    }
    @Test fun andereAusgabeSuchen() = runComposeUiTest {
        val q = probe(); q.setzen("n", mapOf(Buecher.ISBN to "9783000001017")); setContent { YAShelfApp(q) }
        onNodeWithTag("buch-x").performClick(); onNodeWithTag("ausgabe-suchen").assertDoesNotExist(); onNodeWithTag("zurueck").performClick()   // Titel und Autor sind da
        onNodeWithTag("buch-n").performClick(); onNodeWithTag("ausgabe-suchen").performScrollTo().performClick()
        onNodeWithTag("ausgabe-los").performClick(); waitForIdle(); assertTrue(q.gefragt == "", "ohne Titel keine Suche")
        onNodeWithTag("ausgabe-titel").performTextInput("Ebbe"); onNodeWithTag("ausgabe-person").performTextInput("Pohlmann"); onNodeWithTag("ausgabe-los").performClick(); waitForIdle()
        assertTrue(q.gefragt == "Ebbe|Pohlmann"); onNodeWithTag("ausgabe-stand").assertTextContains("Nichts gefunden", substring = true)
        q.antwort = Datenquelle.Ausgaben(emptyList(), "aus"); onNodeWithTag("ausgabe-los").performClick(); waitForIdle(); onNodeWithTag("ausgabe-stand").assertTextEquals("Keine Verbindung (aus).")
        q.antwort = Datenquelle.Ausgaben(listOf(Buch("treffer-0", isbn = "9783551551672", titel = "Ebbe", autoren = listOf("P. Pohlmann"), reihe = "Parabel", band = "3", seiten = 99, verlag = "Haus")))
        onNodeWithTag("ausgabe-los").performClick(); waitForIdle(); q.kaputt = true; onNodeWithTag("ausgabe-treffer-0").performClick(); onNodeWithTag("meldung").assertExists(); q.kaputt = false
        onNodeWithTag("ausgabe-treffer-0").performClick(); onNodeWithTag("bearbeiten").assertExists(); onNodeWithTag("ausgabe-suchen").assertDoesNotExist()
        val b = q.bestand.eintraege.first { it.id == "n" }; assertTrue(b.titel == "Ebbe" && b.band == "3" && b.isbn == "9783000001017" && b.seiten == null && b.verlag.isEmpty(), "$b")
    }
    @Test fun ohneIsbnAnlegen() = runComposeUiTest {
        val q = probe(); var melden: (List<String>) -> Unit = {}
        setContent { CompositionLocalProvider(LocalGeraet provides Geraet(textkamera = { _, m -> melden = m })) { YAShelfApp(q) } }
        im("neu"); onNodeWithTag("ohne-nummer").performClick(); onNodeWithTag("ohne-anlegen").assertDoesNotExist()
        onNodeWithTag("ohne-kamera").performClick(); runOnIdle { repeat(2) { melden(listOf("Eva Adam", "Die Probe")) } }; waitForIdle()
        onNodeWithTag("zeile-0").assertTextEquals("Die Probe").performClick(); onNodeWithTag("fuer-person").performClick(); onNodeWithTag("zeile-1").performClick(); onNodeWithTag("ohne-kamera").performClick()
        q.antwort = Datenquelle.Ausgaben(listOf(Buch("treffer-0", isbn = "9783551551672", titel = "Die Probe", autoren = listOf("Eva Adam"), verlag = "Haus", seiten = 99), Buch("treffer-1", titel = "Die Probe", autoren = listOf("Eva Adam"), verlag = "Anders")))
        onNodeWithTag("ausgabe-los").performClick(); waitForIdle(); assertTrue(q.gefragt == "Die Probe|Eva Adam", q.gefragt); onNodeWithTag("ausgabe-treffer-1").assertExists()
        onNodeWithTag("ausgabe-treffer-0").performClick(); onNodeWithTag("nimm-genau").performClick(); waitForIdle(); onNodeWithTag("bearbeiten").assertExists()
        val b = q.bestand.eintraege.first { it.id == "oDie Probe" }; assertTrue(b.verlag == "Haus" && b.seiten == 99 && b.isbn.isEmpty(), "$b"); onNodeWithTag("zurueck").performClick()
        onNodeWithTag("ohne-nummer").performClick(); onNodeWithTag("ausgabe-titel").performTextInput("Zebra"); onNodeWithTag("ohne-anlegen").performClick(); waitForIdle(); onNodeWithTag("ohne-stand").assertTextEquals("Schon vorhanden")
        onNodeWithTag("ohne-trotzdem").performClick(); waitForIdle(); assertTrue(q.bestand.eintraege.any { it.id == "oZebra" }); onNodeWithTag("bearbeiten").assertExists()
    }
    @Test fun gedruckteIsbnScannen() = runComposeUiTest {
        val q = probe(); var text: (List<String>) -> Unit = {}
        setContent { CompositionLocalProvider(LocalGeraet provides Geraet(scanner = { _, _ -> }, textkamera = { _, m -> text = m })) { YAShelfApp(q) } }
        im("neu"); onNodeWithTag("lesen-text").performClick(); waitForIdle(); runOnIdle { repeat(3) { text(listOf("Haus Verlag", "ISBN 3-551-55167-7")) } }
        onNodeWithTag("scanstand").assertTextEquals("1 neu, 0 schon vorhanden"); waitForIdle(); assertTrue(q.bestand.eintraege.any { it.isbn == "9783551551672" })
    }
    @Test fun isbnNachtragenUndZusammenfuehren() = runComposeUiTest {
        val q = probe(); var melden: (String) -> Unit = {}; q.setzen("m", mapOf(Feld.TITEL to "Ebbe", Buecher.ISBN to "9783000001017"))
        setContent { CompositionLocalProvider(LocalGeraet provides Geraet(scanner = { _, m -> melden = m })) { YAShelfApp(q) } }
        onNodeWithTag("buch-x").performClick(); onNodeWithTag("doppelt").assertDoesNotExist(); onNodeWithTag("nummer-nachtragen").performScrollTo().performClick(); onNodeWithTag("nummer-kamera").performScrollTo().performClick()
        runOnIdle { melden("4006381333931"); melden("9783000001017") }; waitForIdle(); onNodeWithTag("nummer-feld").assertTextContains("9783000001017"); onNodeWithTag("nummer-speichern").performScrollTo().performClick(); waitForIdle()
        onNodeWithTag("nummer-fehler").assertTextEquals("Vergeben"); onNodeWithTag("doppelt").assertExists()   // gleiche Nummer, anderer Titel: Zusammenführen wird angeboten
        onNodeWithTag("nummer-feld").performTextReplacement("9783551551672"); onNodeWithTag("doppelt").assertDoesNotExist(); onNodeWithTag("nummer-speichern").performScrollTo().performClick(); waitForIdle()
        waitUntil { q.gesuchteIds == listOf("isbn-9783551551672") }; onNodeWithText("Zebra").assertExists(); onNodeWithTag("nummer-nachtragen").assertDoesNotExist(); onNodeWithTag("zurueck").performClick(); onNodeWithTag("liste").assertExists()
        onNodeWithTag("buch-p3").performClick(); onNodeWithTag("zusammenfuehren").performScrollTo().performClick(); onNodeWithTag("zusammen-nein").performClick(); assertTrue(q.zusammen == null)
        q.kaputt = true; onNodeWithTag("zusammenfuehren").performClick(); onNodeWithTag("zusammen-ja").performScrollTo().performClick(); onNodeWithTag("nummer-fehler").assertExists(); q.kaputt = false
        onNodeWithTag("zusammen-ja").performScrollTo().performClick(); waitForIdle(); assertTrue(q.zusammen == ("m" to "p3"), "${q.zusammen}"); onNodeWithTag("doppelt").assertDoesNotExist(); onNodeWithTag("bearbeiten").assertExists()
    }
    @Test fun wunschliste() = runComposeUiTest {
        val q = probe(); var melden: (String) -> Unit = {}; q.setzen("w", mapOf(Feld.TITEL to "Traum", Buecher.ISBN to "9783000001017", Feld.WUNSCH to "ja", Feld.REIHE to "Parabel", Feld.BAND to "4"))
        setContent { CompositionLocalProvider(LocalGeraet provides Geraet(scanner = { _, m -> melden = m })) { YAShelfApp(q) } }
        onNodeWithTag("anzahl").assertTextEquals("3"); onNodeWithTag("buch-w").assertDoesNotExist(); im("was-fehlt", "Was fehlt: 3", false)
        im("wunschliste", "Wunschliste: 1"); onNodeWithTag("anzahl").assertTextEquals("1"); onNodeWithTag("buch-x").assertDoesNotExist()
        // neu aus der Wunschliste heraus ist ein Wunsch
        im("neu"); onNodeWithTag("lesen-tippen").performClick(); onNodeWithTag("isbn").performTextInput("77"); onNodeWithTag("anlegen").performClick(); waitForIdle(); onNodeWithTag("zurueck").performClick(); onNodeWithTag("anzahl").assertTextEquals("2")
        // Reihe: Wünsche zählen nicht als Band, fehlende lassen sich vormerken
        im("meine"); onNodeWithTag("buch-p1").performClick(); onNodeWithTag("reihe").performClick(); onNodeWithTag("gruppeninfo").assertTextEquals("2 Bücher, 0 gelesen · fehlt: Band 2"); onNodeWithTag("reihenwunsch-w").assertExists()
        q.antwort = Datenquelle.Ausgaben(listOf(Buch("treffer-0", isbn = "9783000002021", titel = "Fern", reihe = "Andere", band = "2"), Buch("treffer-1", titel = "Flut", autoren = listOf("P. Pohlmann"), reihe = "Parabel-Serie", band = "2")))
        onNodeWithTag("vormerken-2").performClick(); waitForIdle(); assertTrue(q.gefragt == "Parabel|P. Pohlmann", q.gefragt); assertTrue(onNodeWithTag("ausgabe-treffer-1").getUnclippedBoundsInRoot().top < onNodeWithTag("ausgabe-treffer-0").getUnclippedBoundsInRoot().top, "gesuchter Band oben")
        onNodeWithTag("ausgabe-treffer-1").performClick(); onNodeWithTag("nimm-wunsch").performClick(); waitForIdle(); onNodeWithTag("wunsch").assertExists(); assertTrue(q.bestand.wuensche.any { it.titel == "Flut" }); repeat(3) { onNodeWithTag("zurueck").performClick() }
        // Scannen verschiebt nichts
        im("neu"); runOnIdle { repeat(3) { melden("9783000001017") } }; onNodeWithText("Steht auf deiner Wunschliste").assertExists(); assertTrue(q.bestand.eintrag("w")!!.wunsch); onNodeWithTag("zurueck").performClick()
        im("im-laden"); runOnIdle { repeat(3) { melden("9783000001017") }; repeat(3) { melden("9783000002021") } }; waitForIdle(); onNodeWithTag("urteil-9783000001017", useUnmergedTree = true).assertTextEquals("Steht auf deiner Wunschliste")
        onNodeWithTag("laden-wunsch-9783000002021").performClick(); waitForIdle(); assertTrue(q.bestand.wuensche.any { it.isbn == "9783000002021" }); onNodeWithTag("urteil-9783000002021", useUnmergedTree = true).assertTextEquals("Steht auf deiner Wunschliste")
        onNodeWithTag("laden-erhalten-9783000001017").performClick(); assertTrue(q.bestand.eintraege.any { it.id == "w" }); onNodeWithTag("urteil-9783000001017", useUnmergedTree = true).assertTextEquals("Hast du schon"); onNodeWithTag("zurueck").performClick()
        // und zurück über „Bearbeiten“
        onNodeWithTag("buch-w").performClick(); onNodeWithTag("wunsch").assertDoesNotExist(); onNodeWithTag("bearbeiten").performClick(); onNodeWithTag("ist-wunsch").performClick(); onNodeWithTag("speichern").performClick(); onNodeWithTag("erhalten").performClick(); onNodeWithTag("wunsch").assertDoesNotExist()
    }
    private class WlanProbe(val amHandy: Boolean) : WlanAbgleich {
        override var kopplungen by androidx.compose.runtime.mutableStateOf(emptyList<Kopplung>()); var melden: (String) -> Unit = {}; var antwort = kotlinx.coroutines.CompletableDeferred<String?>(); var eingabe: () -> String = { "" }; var laeuft = 0
        override val adresse = "192.168.1.5"; override val code get() = if (laeuft > 0) List(21) { y -> BooleanArray(21) { (it + y) % 2 == 0 } } else null
        override val kamera: (@androidx.compose.runtime.Composable (androidx.compose.ui.Modifier, (String) -> Unit) -> Unit)? = if (amHandy) { _, m -> melden = m } else null
        override fun istCode(text: String) = text == "CODE"
        override suspend fun koppeln(eingabe: () -> String): String? { this.eingabe = eingabe; laeuft++; try { return antwort.await()?.also { kopplungen = listOf(Kopplung("f", it)) } } finally { laeuft--; antwort = kotlinx.coroutines.CompletableDeferred() } }
        override fun aufheben(abdruck: String) { kopplungen = emptyList() }
    }
    @Test fun wlanKoppelnAmHandy() = runComposeUiTest {
        val w = WlanProbe(true); setContent { CompositionLocalProvider(LocalGeraet provides Geraet(wlan = w)) { YAShelfApp(probe()) } }
        im("wlan"); onNodeWithTag("koppeln").performClick(); runOnIdle { w.melden("9783000001017") }; onNodeWithTag("wlan-meldung").assertTextEquals("Das ist kein Code von YAShelf."); assertTrue(w.laeuft == 0)
        runOnIdle { w.melden("CODE") }; onNodeWithTag("wlan-wartet").assertExists(); onNodeWithTag("wlan-adresse").assertTextContains("192.168.1.5", substring = true); runOnIdle { assertTrue(w.laeuft == 1 && w.eingabe() == "CODE"); w.antwort.complete("pc") }
        waitForIdle(); onNodeWithTag("wlan-meldung").assertTextEquals("Verbunden mit pc."); onNodeWithText("Gekoppelt mit pc").assertExists(); onNodeWithTag("wlan-wartet").assertDoesNotExist()
        onNodeWithTag("aufheben").performClick(); onNodeWithTag("aufheben-nein").performClick(); onNodeWithTag("kopplung").assertExists(); onNodeWithTag("aufheben").performClick(); onNodeWithTag("aufheben-ja").performClick(); onNodeWithTag("kopplung").assertDoesNotExist()
    }
    @Test fun wlanKoppelnAmRechner() = runComposeUiTest {
        val w = WlanProbe(false); setContent { CompositionLocalProvider(LocalGeraet provides Geraet(wlan = w)) { YAShelfApp(probe()) } }
        im("wlan"); onNodeWithTag("koppeln").performClick(); waitForIdle(); assertTrue(w.laeuft == 1); onNodeWithTag("wlan-eingabe").performScrollTo().performTextInput("10.0.0.7"); runOnIdle { assertTrue(w.eingabe() == "10.0.0.7") }
        onNodeWithTag("zurueck").performClick(); waitForIdle(); assertTrue(w.laeuft == 0, "Verlassen bricht ab"); im("wlan"); onNodeWithTag("koppeln").performClick(); waitForIdle(); runOnIdle { w.antwort.complete(null) }; waitForIdle(); onNodeWithTag("wlan-meldung").assertTextContains("Kein Handy", substring = true)
    }
    @Test fun verleihen() = runComposeUiTest {
        val q = probe(); var melden: (String) -> Unit = {}; q.setzen("p3", mapOf(Feld.VERLIEHEN_AN to "Ben", Feld.VERLIEHEN_AM to "2026-12-24", Buecher.ISBN to "9783000001017")); q.setzen("w", mapOf(Feld.TITEL to "Traum", Feld.WUNSCH to "ja"))
        setContent { CompositionLocalProvider(LocalGeraet provides Geraet(scanner = { _, m -> melden = m })) { YAShelfApp(q) } }
        im("verliehen", "Verliehen: 1", false); onNodeWithTag("verliehen-p3", useUnmergedTree = true).assertTextEquals("verliehen an Ben")
        onNodeWithTag("buch-x").performClick(); onNodeWithTag("verleihen").performClick(); onNodeWithTag("verleih-tag").assertTextContains("01.01.2027"); onNodeWithTag("verleih-speichern").performClick(); onNodeWithTag("verleih-fehler").assertExists()
        onNodeWithTag("verleih-an-Ben").performClick(); onNodeWithTag("verleih-name").assertTextContains("Ben"); onNodeWithTag("verleih-name").performTextReplacement(" Anna "); onNodeWithTag("verleih-tag").performTextReplacement("31.11.2026"); onNodeWithTag("verleih-speichern").performClick()
        onNodeWithTag("verleih-fehler").assertTextEquals("Bitte ein Datum wie 01.01.2027 eintragen."); onNodeWithTag("verleih-tag").performTextReplacement("30.11.2026"); q.kaputt = true; onNodeWithTag("verleih-speichern").performClick(); onNodeWithTag("verleih-name").assertTextContains(" Anna "); q.kaputt = false
        onNodeWithTag("verleih-speichern").performClick(); onNodeWithTag("verliehen-an").assertTextEquals("Verliehen an Anna seit 30.11.2026"); onNodeWithTag("verleih-name").assertDoesNotExist()
        onNodeWithTag("verleih-aendern").performClick(); onNodeWithTag("verleih-speichern").performClick(); onNodeWithTag("verleih-name").assertDoesNotExist(); onNodeWithTag("zurueck").performClick()
        // Übersicht: am längsten verliehen zuerst, danach wieder wie vorher
        fun oben(t: String) = onNodeWithTag(t).getUnclippedBoundsInRoot().top
        im("verliehen", "Verliehen: 2"); onNodeWithTag("anzahl").assertTextEquals("2"); onNodeWithTag("buch-p1").assertDoesNotExist(); assertTrue(oben("buch-x") < oben("buch-p3"))
        im("wunschliste"); onNodeWithTag("anzahl").assertTextEquals("1"); onNodeWithTag("buch-w").performClick(); onNodeWithTag("verleihen").assertDoesNotExist(); onNodeWithTag("zurueck").performClick(); im("meine"); onNodeWithTag("anzahl").assertTextEquals("3"); im("verliehen")
        for (i in listOf("x", "p3")) { onNodeWithTag("buch-$i").performClick(); onNodeWithTag("zurueckbekommen").performClick(); onNodeWithTag("verleihen").assertExists(); onNodeWithTag("zurueck").performClick() }
        im("verliehen", "Verliehen: 0", false); im("meine"); nichtIm("verliehen"); onNodeWithTag("anzahl").assertTextEquals("3"); assertTrue(oben("buch-p1") < oben("buch-x"), "wieder nach Titel")
        q.setzen("p3", mapOf(Feld.VERLIEHEN_AN to "Ben")); im("im-laden"); runOnIdle { repeat(3) { melden("9783000001017") } }; waitForIdle(); onNodeWithTag("urteil-9783000001017", useUnmergedTree = true).assertTextEquals("Hast du schon, verliehen an Ben")
    }
    /** Schmal wie ein Handy: oben nur Leiste, Suche und Filter, alles andere im Menü. */
    @Test fun menue() = runComposeUiTest { var taste: (() -> Unit)? = null
        setContent { CompositionLocalProvider(LocalGeraet provides Geraet(scanner = { _, _ -> }, zurueckTaste = { z -> DisposableEffect(z) { taste = z; onDispose { taste = null } } })) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.size(372.dp, 700.dp)) { YAShelfApp(probe()) } } }
        fun oben(x: String) = onNodeWithTag(x).getUnclippedBoundsInRoot().top
        val drin = listOf("meine", "wunschliste", "neu", "im-laden", "was-fehlt", "viele", "ordnen")
        for (x in drin) onNodeWithTag(x).assertDoesNotExist(); assertTrue(oben("sortieren") == oben("filter-tag"), "eine Zeile"); onNodeWithTag("ansicht").assertDoesNotExist()
        onNodeWithTag("menue").performClick(); for (x in drin) onNodeWithTag(x).assertExists(); onNodeWithTag("verliehen").assertDoesNotExist(); onNodeWithTag("menue-daneben").performTouchInput { click(androidx.compose.ui.geometry.Offset(right - 5, 300f)) }; onNodeWithTag("neu").assertDoesNotExist()
        onNodeWithTag("menue").performClick(); runOnIdle { taste!!() }; onNodeWithTag("neu").assertDoesNotExist(); runOnIdle { assertTrue(taste == null, "sonst käme man nicht mehr aus der App") }
        im("wunschliste"); onNodeWithTag("neu").assertDoesNotExist(); onNodeWithTag("ansicht").assertTextEquals(" · Wunschliste"); im("neu"); onNodeWithTag("lesen-tippen").assertExists(); onNodeWithTag("zurueck").performClick(); onNodeWithTag("neu").assertDoesNotExist()
    }
    @Test fun leerZeigtDenAnfang() = runComposeUiTest { setContent { YAShelfApp(Probe()) }; onNodeWithTag("leer-neu").performClick(); onNodeWithTag("isbn").assertExists() }
    @Test fun csvExport() = runComposeUiTest {
        var bekommen: Pair<String, ByteArray>? = null; var fertig: (Result<String>) -> Unit = {}; setContent { CompositionLocalProvider(LocalGeraet provides Geraet(ablegen = { n, i, f -> bekommen = n to i; fertig = f })) { YAShelfApp(probe()) } }
        im("csv"); assertTrue(bekommen!!.first == "yashelf-buecher-2027-01-01.csv"); assertTrue(bekommen!!.second.decodeToString().split("\r\n").size == 5, "Kopf, drei Bücher, Ende"); onNodeWithTag("hinweis").assertDoesNotExist()
        runOnIdle { fertig(Result.success("x.csv")) }; onNodeWithTag("hinweis").assertTextEquals("Gespeichert: x.csv, 3 Einträge"); im("csv"); runOnIdle { fertig(Result.failure(IllegalStateException("Platte voll"))) }; onNodeWithTag("meldung").assertTextEquals("Nicht gespeichert: Platte voll")
    }
    @Test fun csvImport() = runComposeUiTest { val q = probe()
        var fertig: (Result<Pair<String, ByteArray>>) -> Unit = {}; setContent { CompositionLocalProvider(LocalGeraet provides Geraet(oeffnen = { fertig = it })) { YAShelfApp(q) } }
        im("csv-import"); runOnIdle { fertig(Result.success("t.xlsx" to "PK".encodeToByteArray())) }; onNodeWithTag("meldung").assertTextContains("als CSV speichern", substring = true)
        im("csv-import"); runOnIdle { fertig(Result.success("t.csv" to "Titel;Autor;Haus;Seiten\nEbbe;P. Pohlmann;V;99\nFlut;Eva Adam;W;10\n".encodeToByteArray())) }
        onNodeWithTag("csv-stand").assertTextEquals("1 neu\n1 mit Änderungen\n0 unverändert"); assertEquals(3, q.bestand.alle.size, "noch nichts gespeichert")
        onNodeWithTag("spalte-2").performScrollTo().performClick(); onNodeWithTag("ziel-verlag").performScrollTo().performClick(); onNodeWithTag("spalte-2").assertTextEquals("→ Verlag")
        q.kaputt = true; onNodeWithTag("csv-uebernehmen").performClick(); onNodeWithTag("meldung").assertTextEquals("Nicht gespeichert: Platte voll"); onNodeWithTag("csv-stand").assertExists(); q.kaputt = false
        onNodeWithTag("csv-uebernehmen").performClick(); onNodeWithTag("hinweis").assertTextEquals("Importiert: 1 neu, 1 geändert"); assertEquals("V", q.bestand.eintrag("p3")!!.verlag); assertEquals("W", q.bestand.alle.single { it.titel == "Flut" }.verlag)
    }
    @Test fun csvVergleichen() = runComposeUiTest { val q = probe(); q.setzen("x", mapOf(Buecher.VERLAG to "Alt", Feld.VERLIEHEN_AN to "Ben", Feld.VERLIEHEN_AM to "2026-12-01"))
        setContent { CompositionLocalProvider(LocalGeraet provides Geraet(oeffnen = { it(Result.success("t.csv" to "Titel;Autor;Verlag;Seiten;Verliehen an;Verliehen am\nZebra;A. Adam;Neu;99;Eva;2026-12-31\nFlut;Eva Adam;;;;\nDüne;Eva Adam;;;;\n".encodeToByteArray())) })) { YAShelfApp(q) } }
        im("csv-import"); onNodeWithTag("app-x-verlag").assertDoesNotExist()   // Lücken füllen: Vorhandenes steht nicht zur Wahl
        onNodeWithTag("csv-gilt").performClick(); onNodeWithTag("app-x-verlag").assert(hasAnyDescendant(hasText("Alt")) or hasText("Alt", substring = true)); onNodeWithTag("app-x-seiten").assert(hasText("leer", substring = true))
        onNodeWithTag("app-x-verlag").performScrollTo().performClick(); onNodeWithTag("app-x-verliehenam").performScrollTo().performClick(); onNodeWithTag("csv-stand").assertTextEquals("2 neu\n1 mit Änderungen\n0 unverändert\n3 verworfen")
        val flut = CsvImport.planen(CsvImport.tabelle("Titel;Autor\nFlut;Eva Adam"), listOf(Feld.TITEL, Buecher.AUTOREN), q.bestand, false, "2027-01-01").neu.single().id; onNodeWithTag("neu-$flut").performScrollTo().performClick()
        onNodeWithTag("csv-uebernehmen").performClick(); onNodeWithTag("hinweis").assertTextEquals("Importiert: 1 neu, 1 geändert"); val x = q.bestand.eintrag("x")!!
        assertEquals(listOf("Alt", "99", "Ben", "2026-12-01"), listOf(x.verlag, x[Buecher.SEITEN], x.verliehenAn, x.verliehenAm)); assertEquals(listOf("Düne"), q.bestand.alle.map { it.titel }.filter { it in listOf("Düne", "Flut") })
    }
    @Test fun csvAllesVerwerfen() = runComposeUiTest { val q = probe()
        setContent { CompositionLocalProvider(LocalGeraet provides Geraet(oeffnen = { it(Result.success("t.csv" to "Titel;Autor;Verlag;Seiten\nZebra;A. Adam;Neu;99\n".encodeToByteArray())) })) { YAShelfApp(q) } }
        im("csv-import"); onNodeWithTag("verwerfen-x").performScrollTo().performClick(); onNodeWithTag("csv-uebernehmen").assertDoesNotExist()
        onNodeWithTag("aenderungen-alle").performScrollTo().performClick(); onNodeWithTag("csv-uebernehmen").assertExists()
        val lang = "Wort ".repeat(40); val (a, b) = vergleich(lang + "eins", lang + "zwei"); assertTrue(a.startsWith("… ") && a.endsWith("eins") && a.length < 50 && b.endsWith("zwei")); assertEquals("a" to "b", vergleich("a", "b"))
    }
    @Test fun mehrereScannen() = runComposeUiTest { var erkannt: (String) -> Unit = {}
        val q = Probe(Buch("a", isbn = "9783000000010", titel = "A"), Buch("b", isbn = "9783000000027", titel = "B", tags = listOf("Regal 3"), gelesen = true), Buch("w", isbn = "9783000000034", titel = "W").mit(Feld.WUNSCH, "ja"), Buch("o", titel = "Ohne"))
        setContent { CompositionLocalProvider(LocalGeraet provides Geraet(scanner = { _, e -> erkannt = e })) { YAShelfApp(q) } }
        fun scan(nr: String) = runOnIdle { repeat(2) { erkannt(nr) } }
        im("viele"); onNodeWithTag("viele-tags-dazu").performClick(); onNodeWithTag("viele-wert").performTextInput("regal 3"); onNodeWithTag("viele-wert-dazu").performClick()
        onNodeWithTag("viele-gelesen-weg").performClick(); onNodeWithTag("viele-gelesen-dazu").performClick(); onNodeWithTag("viele-tags-dazu").performClick(); onNodeWithTag("viele-wert").performTextInput("Eilig"); onNodeWithTag("viele-weiter").performClick()
        onNodeWithTag("viele-was").assertTextEquals("Tag dazu: Regal 3, Gelesen, Tag dazu: Eilig ✎").performClick(); onNodeWithTag("viele-ohne-tags-Eilig").performClick(); onNodeWithTag("viele-weiter").performClick()
        onNodeWithTag("viele-was").assertTextEquals("Tag dazu: Regal 3, Gelesen ✎")   // vorhandene Schreibweise gilt
        scan("9783000000034"); onNodeWithTag("viele-meldung").assertTextEquals("Steht auf deiner Wunschliste: W"); scan("9783551551672"); onNodeWithTag("viele-meldung").assertTextEquals("Nicht in der App: 9783551551672"); onNodeWithTag("viele-anwenden").assertDoesNotExist()
        scan("9783000000010"); onNodeWithTag("viele-meldung").assertTextEquals("Dazu: A"); scan("9783000000027"); onNodeWithTag("viele-anzahl").assertTextEquals("2 ausgewählt, bei 1 ist es schon so")
        onNodeWithTag("zurueck").performClick(); im("viele"); onNodeWithTag("viele-a").assertExists()   // Gescanntes bleibt
        onNodeWithTag("viele-ankreuzen").performClick(); onNodeWithTag("viele-o").performClick(); onNodeWithTag("viele-anwenden").assertTextEquals("Auf 2 anwenden").performClick()
        onNodeWithTag("hinweis").assertTextEquals("2 geändert"); assertEquals(listOf("A", "B", "Ohne"), q.bestand.alle.filter { "Regal 3" in it.tags && it.gelesen }.map { it.titel }.sorted())
        onNodeWithTag("zurueck-anbieten").performClick(); onNodeWithTag("letzte").assertTextEquals("0 neu, 2 geändert"); onNodeWithTag("rueckgaengig").performClick(); assertTrue(q.letzte != null, "erst nach Rückfrage"); onNodeWithTag("rueckgaengig-ja").performClick(); onNodeWithTag("hinweis").assertTextEquals("Zurückgenommen."); onNodeWithTag("letzte").assertDoesNotExist()
    }
    @Test fun wunschScannen() = runComposeUiTest { val q = probe(); var melden: (String) -> Unit = {}
        setContent { CompositionLocalProvider(LocalGeraet provides Geraet(scanner = { _, m -> melden = m })) { YAShelfApp(q) } }; im("neu"); onNodeWithTag("isbn").assertDoesNotExist(); onNodeWithTag("neu-wunsch").performClick()
        runOnIdle { repeat(3) { melden("9783551551672") } }; waitForIdle(); onNodeWithText("Neu auf der Wunschliste").assertExists(); assertTrue(q.bestand.eintrag("n9783551551672")!!.wunsch)
        // zurück auf „Habe ich“ und eintippen: dieselbe Liste, aber im Bestand
        onNodeWithTag("neu-da").performClick(); onNodeWithTag("lesen-tippen").performClick(); onNodeWithTag("isbn").performTextInput("978-3-00-000202-1"); onNodeWithTag("anlegen").performClick(); waitForIdle()
        assertTrue(!q.bestand.eintrag("n9783000002021")!!.wunsch); onNodeWithTag("scanstand").assertTextEquals("2 neu, 0 schon vorhanden"); onNodeWithTag("isbn").performTextInput("9783000002021"); onNodeWithTag("anlegen").performClick(); waitForIdle()
        onNodeWithTag("scanstand").assertTextEquals("2 neu, 1 schon vorhanden")
    }
    @Test fun tagsUndGenresVerwalten() = runComposeUiTest { val q = Probe(Buch("a", titel = "A", tags = listOf("x", "y"), genres = listOf("Horror")), Buch("b", titel = "B", tags = listOf("x")), Buch("w", titel = "W", tags = listOf("x")).mit(Feld.WUNSCH, "ja")); setContent { YAShelfApp(q) }
        onNodeWithTag("filter-tag").performClick(); onNodeWithTag("tag-x").performClick(); im("ordnen"); onNodeWithTag("dran-x", useUnmergedTree = true).assertTextEquals("3 Bücher"); onNodeWithTag("dran-y", useUnmergedTree = true).assertTextEquals("1 Buch")
        // umbenennen auf einen vorhandenen Namen legt zusammen, mit Hinweis
        onNodeWithTag("ordnen-y").performClick(); onNodeWithTag("ordnen-umbenennen").assertDoesNotExist(); onNodeWithTag("ordnen-name").performTextReplacement("X"); onNodeWithTag("ordnen-hinweis").assertExists(); onNodeWithTag("ordnen-umbenennen").assertTextEquals("Zusammenlegen").performClick(); waitForIdle()
        assertTrue(q.bestand.eintrag("a")!!.tags == listOf("x"), "${q.bestand.eintrag("a")!!.tags}"); onNodeWithTag("ordnen-y").assertDoesNotExist()
        onNodeWithTag("ordnen-x").performClick(); onNodeWithTag("ordnen-loeschen").performClick(); onNodeWithTag("ordnen-hinweis").assertTextEquals("Achtung, noch benutzt (3 Bücher): „A“, „B“, „W“ (Wunsch)"); onNodeWithTag("ordnen-loeschen-nein").performClick(); assertTrue(q.bestand.eintrag("b")!!.tags == listOf("x"))
        onNodeWithTag("ordnen-loeschen").performClick(); onNodeWithTag("ordnen-loeschen-ja").performClick(); waitForIdle(); assertTrue(q.bestand.alle.all { it.tags.isEmpty() })
        // Genre ohne Bücher und eines mit
        onNodeWithTag("ordnen-genres").performClick(); onNodeWithTag("dran-Krimi", useUnmergedTree = true).assertTextEquals("nicht benutzt"); onNodeWithTag("ordnen-liste").performScrollToNode(hasTestTag("ordnen-Horror")); onNodeWithTag("ordnen-Horror").performClick(); onNodeWithTag("ordnen-name").performTextReplacement("Grusel"); onNodeWithTag("ordnen-umbenennen").performClick(); waitForIdle()
        assertTrue(q.bestand.eintrag("a")!!.genres == listOf("Grusel") && "Horror" !in q.bestand.genres && "Grusel" in q.bestand.genres)
        onNodeWithTag("zurueck").performClick(); onNodeWithTag("filter-tag").assertTextEquals("Tag"); onNodeWithTag("anzahl").assertTextEquals("2")
    }
    @Test fun papierkorbZeigtWasGeaendertWurde() = runComposeUiTest { val q = Probe(Buch("a", titel = "A")); q.letzte = Letzte("viele", "2027-01-01", 1, 7)
        q.zurueckzunehmen = listOf(Ruecknahme("a", "tags", "x", "x\ny", false), Ruecknahme("a", "gelesen", "", "ja", true), Ruecknahme("n", GELOESCHT, "", "", false), Ruecknahme(GENRE_LISTE, "Horror", "ja", "", false)) + (1..6).map { Ruecknahme("z$it", "verlag", "", "V", false) }
        setContent { YAShelfApp(q) }; im("papierkorb-oeffnen"); val l = onNodeWithTag("papierkorb"); onNodeWithTag("war-a-tags").assertTextEquals("Tags: + y"); onNodeWithTag("war-a-gelesen").assertTextEquals("Gelesen: Nein → Ja"); onNodeWithText("Seitdem noch einmal geändert, bleibt so.").assertExists()
        onNodeWithTag("war-genres").assertTextEquals("Liste der Genres: − Horror"); l.performScrollToNode(hasTestTag("war-alle")); onNodeWithTag("war-z6").assertDoesNotExist(); onNodeWithTag("war-alle").assertTextEquals("Alle 8 zeigen").performClick(); l.performScrollToNode(hasTestTag("war-z6"))
    }
    @Test fun lichtBeimScannen() = runComposeUiTest { val licht = mutableStateOf(false); setContent { CompositionLocalProvider(LocalGeraet provides Geraet(scanner = { _, _ -> }, textkamera = { _, _ -> }, licht = licht)) { YAShelfApp(probe()) } }
        im("neu"); onNodeWithTag("kamera-licht").assertTextEquals("Licht an").performClick(); assertTrue(licht.value); onNodeWithTag("kamera-licht").assertTextEquals("Licht aus"); onNodeWithTag("lesen-text").performClick(); assertTrue(licht.value, "bleibt beim Umschalten an")
        onNodeWithTag("zurueck").performClick(); waitForIdle(); assertTrue(!licht.value, "Verlassen schaltet aus")
    }
    @Test fun knoepfeNebeneinander() = runComposeUiTest { setContent { CompositionLocalProvider(LocalGeraet provides Geraet(bildwege = listOf("Datei" to {}))) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.size(372.dp, 700.dp)) { YAShelfApp(probe()) } } }
        onNodeWithTag("buch-x").performClick(); val oben = listOf("cover-aendern", "verleihen", "text-foto").map { onNodeWithTag(it).getUnclippedBoundsInRoot().top }.toSet(); assertTrue(oben.size == 1, "eine Zeile: $oben")
        onNodeWithTag("cover-aendern").performClick(); onNodeWithTag("bildweg-Datei").assertExists(); onNodeWithTag("verleihen").performClick(); onNodeWithTag("bildweg-Datei").assertDoesNotExist(); onNodeWithTag("verleih-name").assertExists()
        onNodeWithTag("text-foto").performClick(); onNodeWithTag("verleih-name").assertDoesNotExist(); onNodeWithTag("textweg-Datei").assertExists(); onNodeWithTag("text-foto").performClick(); onNodeWithTag("textweg-Datei").assertDoesNotExist()
    }
    @Test fun kameraSagtWasGeschieht() = runComposeUiTest { setContent { CompositionLocalProvider(LocalGeraet provides Geraet(scanner = { _, _ -> })) { YAShelfApp(probe()) } }
        im("neu"); onNodeWithTag("kamera-was").assertTextEquals("Bücher aufnehmen"); onNodeWithTag("neu-wunsch").performClick(); onNodeWithTag("kamera-was").assertTextEquals("Auf die Wunschliste setzen"); onNodeWithTag("zurueck").performClick()
        im("im-laden"); onNodeWithTag("kamera-was").assertTextEquals("Im Laden prüfen"); onNodeWithTag("zurueck").performClick()
        im("viele"); onNodeWithTag("viele-tags-dazu").performClick(); onNodeWithTag("viele-wert").performTextInput("Regal 3"); onNodeWithTag("viele-wert-dazu").performClick(); onNodeWithTag("viele-gelesen-dazu").performClick(); onNodeWithTag("viele-weiter").performClick()
        onNodeWithTag("kamera-was").assertTextEquals("Mehrere ändern · Tag dazu: Regal 3, Gelesen")
    }
    @Test fun mehrereGenresFiltern() = runComposeUiTest { setContent { YAShelfApp(Probe(Buch("a", titel = "A", genres = listOf("Horror", "Krimi")), Buch("b", titel = "B", genres = listOf("Horror")), Buch("c", titel = "C"))) }
        onNodeWithTag("filter-genre").performClick(); onNodeWithTag("genre-Horror").performClick(); onNodeWithTag("filter-genre").assertTextEquals("Horror"); onNodeWithTag("genre-Krimi").performClick(); onNodeWithTag("anzahl").assertTextEquals("1 von 3"); onNodeWithTag("filter-genre").assertTextEquals("2 Genres")
        onNodeWithTag("genres-eines").performClick(); onNodeWithTag("anzahl").assertTextEquals("2 von 3"); onNodeWithTag("genre-ohne").performClick(); onNodeWithTag("anzahl").assertTextEquals("1 von 3"); onNodeWithTag("buch-c").assertExists()
    }
    @Test fun mehrereTagsFiltern() = runComposeUiTest { setContent { YAShelfApp(Probe(Buch("a", titel = "A", tags = listOf("x", "y")), Buch("b", titel = "B", tags = listOf("x")), Buch("c", titel = "C", tags = listOf("y")), Buch("d", titel = "D"))) }
        onNodeWithTag("filter-tag").performClick(); onNodeWithTag("tag-x").performClick(); onNodeWithTag("anzahl").assertTextEquals("2 von 4"); onNodeWithTag("filter-tag").assertTextEquals("x"); onNodeWithTag("tags-eines").assertDoesNotExist()
        onNodeWithTag("tag-y").performClick(); onNodeWithTag("anzahl").assertTextEquals("1 von 4"); onNodeWithTag("filter-tag").assertTextEquals("2 Tags"); onNodeWithTag("tags-eines").performClick(); onNodeWithTag("anzahl").assertTextEquals("3 von 4")
        onNodeWithTag("filter-tag").performClick(); onNodeWithTag("tag-x").assertDoesNotExist(); onNodeWithTag("filter-tag").performClick(); onNodeWithTag("tag-x").performClick(); onNodeWithTag("buch-c").assertExists(); onNodeWithTag("anzahl").assertTextEquals("2 von 4")
        onNodeWithTag("tag-ohne").performClick(); onNodeWithTag("anzahl").assertTextEquals("1 von 4"); onNodeWithTag("filter-tag").performClick(); onNodeWithTag("tag-x").performClick(); onNodeWithTag("tags-aufheben").performClick(); onNodeWithTag("anzahl").assertTextEquals("4")
    }
    /** Das zuletzt Gescannte steht oben und ist zu sehen, auch wenn die Liste länger als der Bildschirm ist. */
    @Test fun mehrereScannenSpringtNachOben() = runComposeUiTest { var erkannt: (String) -> Unit = {}
        val nummern = (0..11).map { i -> val z = "97830000" + (1000 + i); z + (10 - z.mapIndexed { n, c -> (c - '0') * if (n % 2 == 0) 1 else 3 }.sum() % 10) % 10 }; val q = Probe(*nummern.mapIndexed { i, n -> Buch("s$i", isbn = n, titel = "T$i") }.toTypedArray())
        setContent { CompositionLocalProvider(LocalGeraet provides Geraet(scanner = { _, e -> erkannt = e })) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.size(372.dp, 700.dp)) { YAShelfApp(q) } } }
        im("viele"); onNodeWithTag("viele-gelesen-dazu").performClick(); onNodeWithTag("viele-weiter").performClick()
        nummern.forEachIndexed { i, n -> runOnIdle { repeat(2) { erkannt(n) } }; onNodeWithTag("viele-s$i").assertIsDisplayed() }
        Thread.sleep(2600); runOnIdle { repeat(2) { erkannt(nummern[0]) } }; onNodeWithTag("viele-meldung").assertTextEquals("Schon ausgewählt: T0"); onNodeWithTag("viele-s0").assertIsDisplayed(); onNodeWithTag("viele-anzahl").assertTextEquals("12 ausgewählt")
    }
    @Test fun mehrereAnkreuzenAmRechner() = runComposeUiTest { val q = probe(); setContent { YAShelfApp(q) }
        onNodeWithTag("suche").performTextInput("pohlmann"); im("viele"); onNodeWithTag("viele-gelesen-dazu").performClick(); onNodeWithTag("viele-weiter").performClick(); onNodeWithTag("viele-x").assertDoesNotExist()
        onNodeWithTag("viele-alle").assertTextEquals("Alle 2 ankreuzen").performClick(); onNodeWithTag("viele-p1").performClick(); onNodeWithTag("viele-nur").performClick(); onNodeWithTag("viele-p1").assertDoesNotExist(); onNodeWithTag("viele-p3").assertExists()
        // hier weitersuchen: das Angekreuzte bleibt, auch wenn es nicht mehr zu sehen ist
        onNodeWithTag("suche").performTextReplacement("zebra"); onNodeWithTag("viele-p3").assertDoesNotExist(); onNodeWithTag("viele-x").performClick(); onNodeWithTag("viele-anzahl").assertTextEquals("2 ausgewählt"); onNodeWithTag("viele-x").performClick()
        onNodeWithTag("suche").performTextClearance(); onNodeWithTag("filter-genre").performClick(); onNodeWithTag("genre-Horror").performClick(); onNodeWithTag("viele-alle").assertTextEquals("Alle 2 ankreuzen"); onNodeWithTag("viele-anzahl").assertTextEquals("1 ausgewählt")
        onNodeWithTag("viele-anwenden").performClick(); onNodeWithTag("hinweis").assertTextEquals("1 geändert"); assertEquals(listOf("p3"), q.bestand.alle.filter { it.gelesen }.map { it.id })
    }
    @Test fun papierkorb() = runComposeUiTest { val q = probe(); setContent { YAShelfApp(q) }; nichtIm("papierkorb-oeffnen")
        runOnIdle { q.loeschen("x") }; im("papierkorb-oeffnen"); onNodeWithTag("holen-x").performClick(); assertTrue(q.bestand.eintrag("x") != null); onNodeWithTag("geloescht-x").assertDoesNotExist()
    }
    @Test fun genreSeite() = runComposeUiTest {
        setContent { YAShelfApp(probe()) }
        onNodeWithTag("buch-x").performClick(); onNodeWithTag("genre-Horror").performClick()
        onNodeWithTag("buch-p1").assertExists(); onNodeWithTag("buch-p3").assertDoesNotExist()
    }
    @Test fun bearbeiten() = runComposeUiTest {
        val q = probe(); setContent { YAShelfApp(q) }
        onNodeWithTag("buch-x").performClick(); onNodeWithTag("bearbeiten").performClick()
        onNodeWithTag("feld-seiten").performScrollTo().performTextInput("abc"); onNodeWithTag("speichern").performClick(); onNodeWithText("Seiten: bitte eine Zahl.").assertExists()
        onNodeWithTag("feld-seiten").performTextReplacement("320"); onNodeWithTag("feld-bewertung").performScrollTo().performTextInput("4,5")
        onNodeWithTag("neu-genre").performScrollTo().performTextInput("Western"); onNodeWithTag("neu-genre-ok").performClick()
        onNodeWithTag("neu-genre").performTextInput("horror"); onNodeWithTag("neu-genre-ok").performClick()
        onNodeWithTag("neu-tag").performScrollTo().performTextInput("Aliens"); onNodeWithTag("neu-tag-ok").performClick()
        onNodeWithTag("speichern").performClick()
        val b = q.bestand.eintraege.first { it.id == "x" }
        assertTrue(b.seiten == 320 && b.bewertung == 4.5 && b.genres == listOf("Horror", "Western") && b.tags == listOf("Aliens"), "$b"); assertTrue("Western" in q.bestand.genres)
        assertTrue(q.zuletzt.keys == setOf(Buecher.SEITEN, Feld.BEWERTUNG, Feld.GENRES, Feld.TAGS), "nur Geändertes: ${q.zuletzt.keys}")
        onNodeWithTag("tag-Aliens").assertExists()
    }
    @Test fun verwerfenFragtUndFehlerBehaeltEntwurf() = runComposeUiTest {
        val q = probe(); setContent { YAShelfApp(q, Seite.Bearbeiten("x")) }
        onNodeWithTag("feld-titel").performScrollTo().performTextReplacement("Y"); onNodeWithTag("zurueck").performClick(); onNodeWithTag("frage-nein").performClick()
        q.kaputt = true; onNodeWithTag("speichern").performClick(); onNodeWithTag("meldung").assertExists(); onNodeWithTag("feld-titel").assertTextContains("Y")
        onNodeWithTag("zurueck").performClick(); onNodeWithTag("frage-ja").performClick(); onNodeWithTag("liste").assertExists(); onNodeWithText("Zebra").assertExists()
    }
    @Test fun loeschenUndNeu() = runComposeUiTest {
        val q = probe(); setContent { YAShelfApp(q) }
        onNodeWithTag("buch-x").performClick(); onNodeWithTag("bearbeiten").performClick(); onNodeWithTag("loeschen").performScrollTo().performClick(); onNodeWithTag("frage-ja").performClick()
        onNodeWithTag("anzahl").assertTextEquals("2"); im("neu"); onNodeWithTag("isbn").performTextInput("123"); onNodeWithTag("anlegen").performClick()
        waitForIdle(); onNodeWithTag("scan-0").performClick(); onNodeWithText("Neues 123").assertExists()
        repeat(2) { onNodeWithTag("zurueck").performClick() }; onNodeWithTag("anzahl").assertTextEquals("3")
    }
    @Test fun stapelScan() = runComposeUiTest {
        val q = probe(); var melden: (String) -> Unit = {}; val toene = mutableListOf<Boolean>()
        setContent { CompositionLocalProvider(LocalGeraet provides Geraet(scanner = { _, m -> melden = m }, rueckmeldung = { toene += it })) { YAShelfApp(q) } }
        im("neu")
        runOnIdle { repeat(20) { melden("9783551551672") }; repeat(5) { melden("4006381333931") }; repeat(9) { melden("9783423214124") } }
        onNodeWithTag("scanstand").assertTextEquals("2 neu, 0 schon vorhanden"); assertTrue(toene == listOf(true, true))
        onNodeWithTag("scan-0").performClick(); onNodeWithText("Neues 9783551551672").assertExists(); onNodeWithTag("zurueck").performClick()
        onNodeWithTag("scanstand").assertTextEquals("2 neu, 0 schon vorhanden")   // Liste ist nach dem Öffnen noch da
    }
    @Test fun scanlisteSpringtZumNeuesten() = runComposeUiTest {
        val q = probe(); var melden: (String) -> Unit = {}
        setContent { CompositionLocalProvider(LocalGeraet provides Geraet(scanner = { _, m -> melden = m })) { YAShelfApp(q, Seite.Stapel) } }
        fun isbn(n: Int) = "97800000$n".let { a -> (0..9).map { a + it }.first { Isbn.lesen(it) != null } }
        for (n in 1001..1025) { runOnIdle { repeat(3) { melden(isbn(n)) } }; waitForIdle() }
        onNodeWithTag("scanstand").assertTextEquals("25 neu, 0 schon vorhanden"); onNodeWithTag("scan-24").assertIsDisplayed(); onNodeWithTag("scan-0").assertDoesNotExist()
        onNodeWithTag("scanliste").performScrollToIndex(24); onNodeWithTag("scan-24").assertDoesNotExist()
        runOnIdle { repeat(3) { melden(isbn(1030)) } }; waitForIdle(); onNodeWithTag("scan-25").assertIsDisplayed()
    }
    @Test fun ohneGenreUndOhneTag() = runComposeUiTest {
        setContent { YAShelfApp(probe()) }
        onNodeWithTag("filter-genre").performClick(); onNodeWithTag("genre-ohne").performClick(); onNodeWithTag("anzahl").assertTextEquals("1 von 3"); onNodeWithTag("buch-p3").assertExists()
        onNodeWithTag("filter-genre").performClick(); onNodeWithTag("genres-aufheben").performClick(); onNodeWithTag("anzahl").assertTextEquals("3"); onNodeWithTag("filter-tag").performClick(); onNodeWithTag("tag-ohne").performClick(); onNodeWithTag("anzahl").assertTextEquals("3")
    }
    @Test fun klappentextVomFoto() = runComposeUiTest {
        val q = probe(); q.setzen("x", mapOf(Feld.TEXTFOTO to "t.jpg", Feld.BESCHREIBUNG to "Alt"))
        setContent { CompositionLocalProvider(LocalGeraet provides Geraet(texterkennung = { "Erkannt" })) { YAShelfApp(q) } }
        im("texte-pruefen", "1 Klappentext prüfen"); onNodeWithTag("text-erkannt").performTextInput("!")
        assertTrue(q.bestand.eintraege.first { it.id == "x" }.beschreibung == "Alt", "erst mit Übernehmen"); onNodeWithTag("text-uebernehmen").performScrollTo().performClick()
        val b = q.bestand.eintraege.first { it.id == "x" }; assertTrue("Erkannt" in b.beschreibung && "!" in b.beschreibung && b.textfoto.isEmpty(), "$b"); onNodeWithTag("text-erkannt").assertDoesNotExist()
    }
    @Test fun imLadenPruefenLegtNichtsAn() = runComposeUiTest {
        val q = probe(); q.setzen("x", mapOf(Buecher.ISBN to "9783000001017")); var melden: (String) -> Unit = {}; val gemeldet = mutableListOf<Boolean>()
        setContent { CompositionLocalProvider(LocalGeraet provides Geraet(scanner = { _, m -> melden = m }, rueckmeldung = { gemeldet += it })) { YAShelfApp(q) } }
        im("im-laden")
        for ((isbn, urteil) in listOf("9783000001017" to "Hast du schon", "9783551551672" to "Hast du schon, andere Ausgabe", "9783000002021" to "Hast du noch nicht", "9781000003031" to "Diese ISBN hast du nicht")) {
            runOnIdle { repeat(3) { melden(isbn) } }; waitForIdle(); onNodeWithTag("urteil-$isbn", useUnmergedTree = true).assertTextEquals(urteil) }
        assertTrue(gemeldet == listOf(false, true, true, true) && q.bestand.eintraege.size == 3, "$gemeldet, ${q.bestand.eintraege.size}")
    }
    @Test fun lupeBeimZiehen() = runComposeUiTest {
        val foto = YAShelfAppTest::class.java.getResource("/foto.png")!!.readBytes()
        setContent { Thema(false) { YAShelfApp(probe(), Seite.Zuschneiden("x", foto)) } }; waitForIdle()
        onNodeWithTag("lupe").assertDoesNotExist(); onNodeWithTag("ecke-0").performTouchInput { down(center); moveBy(androidx.compose.ui.geometry.Offset(30f, 30f)); moveBy(androidx.compose.ui.geometry.Offset(5f, 5f)) }
        onNodeWithTag("lupe").assertIsDisplayed()
        onNodeWithTag("ecke-0").performTouchInput { up() }; onNodeWithTag("lupe").assertDoesNotExist()
    }
    @Test fun coverErsetzen() = runComposeUiTest {
        val q = probe(); val bild = javaClass.getResourceAsStream("/foto.png")!!.readBytes(); var groesse = 0 to 0
        setContent { CompositionLocalProvider(LocalGeraet provides Geraet(bildwege = listOf("Datei" to { f -> f(Bild(bild)) }), alsJpeg = { p -> groesse = p.breite to p.hoehe; byteArrayOf(7) })) { YAShelfApp(q, Seite.Einzeln("x")) } }
        onNodeWithTag("cover-aendern").performClick(); onNodeWithTag("bildweg-Datei").performClick()
        onNodeWithTag("ecke-0").performTouchInput { swipe(center, center + androidx.compose.ui.geometry.Offset(40f, 40f)) }
        onNodeWithTag("uebernehmen").performClick(); waitUntil { q.bildNeu != null }
        assertTrue(q.bildNeu!!.contentEquals(byteArrayOf(7)) && groesse.first in 50..100 && groesse.second in 80..150, "$groesse"); onNodeWithTag("cover-aendern").assertExists()
    }
}
