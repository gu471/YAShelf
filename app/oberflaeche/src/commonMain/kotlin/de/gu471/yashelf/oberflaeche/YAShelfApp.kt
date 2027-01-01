package de.gu471.yashelf.oberflaeche

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*
import kotlinx.coroutines.launch

sealed interface Seite {
    data object Liste : Seite
    data class Einzeln(val id: String) : Seite
    data class Bearbeiten(val id: String) : Seite
    /** Übersicht der Lücken, siehe [Sammlung.fehlt]. */
    data object Fehlt : Seite
    data object Stapel : Seite
    /** Andere Ausgabe über Titel und Person suchen. */
    data class Ausgaben(val id: String) : Seite
    /** Neu anlegen über Titel und Person. */
    data class OhneNummer(val wunsch: Boolean = false, val titel: String = "", val person: String = "", val reihe: String = "", val band: String = "") : Seite
    /** Nur prüfen, ob etwas schon da ist. */
    data object Laden : Seite
    data object Wlan : Seite
    /** Ein Handgriff für viele Einträge. */
    data object Viele : Seite
    data object Papierkorb : Seite
    /** Tags und Genres verwalten. */
    data object Ordnen : Seite
    data object Sprachen : Seite
    data object Ueber : Seite
    data object Ordner : Seite
    data object Neues : Seite
    data class Lizenz(val datei: String) : Seite
    class Import(val name: String, val tabelle: Tabelle) : Seite
    class Zuschneiden(val id: String, val bild: ByteArray, val text: Boolean = false, val ecken: List<Ecke>? = null) : Seite
    /** Alles mit demselben Genre, Tag, Autor oder derselben Reihe. */
    data class Gruppe(val art: String, val name: String, val filter: Filter) : Seite
}

private fun reihenSeite(r: String) = Seite.Gruppe("Reihe", r, Filter(gruppe = Feld.REIHE to r))

@OptIn(ExperimentalLayoutApi::class)
@Composable fun YAShelfApp(quelle: Quelle, start: Seite = Seite.Liste) {
    val f = LocalFarben.current; val art = quelle.sammlung
    var verlauf by remember { mutableStateOf(listOf(Seite.Liste, start).distinct()) }
    var filter by remember { mutableStateOf(Filter()) }
    var nach by remember { mutableStateOf(Sortierung.TITEL) }
    var absteigend by remember { mutableStateOf(false) }
    var fehler by remember { mutableStateOf<String?>(null) }
    var hinweis by remember { mutableStateOf<String?>(null) }      // laufendes oder letztes Laden
    var laeuft by remember { mutableStateOf(false) }
    var wunschliste by remember { mutableStateOf(false) }   // welche der beiden Listen die Startseite zeigt
    val ablauf = rememberCoroutineScope()
    var nachVorher by remember { mutableStateOf(Sortierung.TITEL to false) }   // gilt wieder, wenn „Verliehen“ abgewählt wird
    var scan by remember { mutableStateOf(Scanlauf(art)) }; var ladenlauf by remember { mutableStateOf(Ladenlauf(art)) }
    val laden = { ids: List<String> -> if (!laeuft) { laeuft = true; fehler = null
        ablauf.launch { try { hinweis = quelle.ergaenzen(ids) { a, b -> hinweis = tr("Lädt: {0} von {1}", a, b) }.meldung } finally { laeuft = false } } } }
    val viele = remember { Sammellauf(art) }; var rueckbar by remember { mutableStateOf(false) }   // gerade viel geändert: Weg zurück anbieten
    val listenStand = rememberLazyListState()
    val zu = { s: Seite -> verlauf = verlauf + s; rueckbar = false; if (!laeuft) hinweis = null }
    val einspielen = { plan: Importplan, was: String, ziel: List<Seite>, danach: () -> String -> if (!laeuft) { laeuft = true; ablauf.launch { try { fehler = quelle.einspielen(plan, was)?.let { tr("Nicht gespeichert: {0}", it) }
        if (fehler == null) { verlauf = ziel; hinweis = danach(); rueckbar = quelle.letzte != null } } finally { laeuft = false } } } }
    val zurueck = { if (verlauf.size > 1) { verlauf = verlauf.dropLast(1); fehler = null } }
    val gezeigt = if (wunschliste) quelle.bestand.wuensche else quelle.bestand.eintraege
    val verliehen = quelle.bestand.eintraege.count { it.verliehenAn.isNotEmpty() }
    // Drei Ansichten, immer eine davon; „Verliehen“ kommt erst dazu, wenn es etwas zu zeigen gibt
    fun ansicht(wunsch: Boolean, verliehene: Boolean) { wunschliste = wunsch
        if (verliehene && !filter.verliehen) { nachVorher = nach to absteigend; nach = Sortierung.VERLIEHEN; absteigend = false }   // am längsten verliehen zuerst
        else if (!verliehene && filter.verliehen && nach === Sortierung.VERLIEHEN) { nach = nachVorher.first; absteigend = nachVorher.second }
        filter = filter.copy(verliehen = verliehene) }
    val treffer = remember(quelle.bestand, wunschliste, filter, nach, absteigend) {
        Liste.sortiert(gezeigt.filter { Liste.passt(it, filter, art) }, nach, absteigend) }
    val aufnehmen = { scan = Scanlauf(art, wunschliste); zu(Seite.Stapel) }
    var menue by remember { mutableStateOf(false) }; val geraet = LocalGeraet.current
    LaunchedEffect(geraet.updates) { geraet.updates?.pruefen(false) }
    @Composable fun abschnitte(): List<Abschnitt> { val b = quelle.bestand; val fehlt = b.eintraege.count { art.fehlt(it).isNotEmpty() }; val fotos = b.eintraege.filter { it.textfoto.isNotEmpty() }
        return listOf(Abschnitt("", listOfNotNull(Punkt(art.mehrzahl, "meine", !wunschliste && !filter.verliehen) { ansicht(false, false) },
                Punkt(if (b.wuensche.isEmpty()) tr("Wunschliste") else tr("Wunschliste: {0}", b.wuensche.size), "wunschliste", wunschliste) { ansicht(true, false) },
                if (verliehen > 0 || filter.verliehen) Punkt(tr("Verliehen: {0}", verliehen), "verliehen", filter.verliehen) { ansicht(false, true) } else null)),
            Abschnitt(tr("Aufnehmen"), listOfNotNull(Punkt(tr("{0} aufnehmen", art.mehrzahl), "neu", klick = aufnehmen),
                if (geraet.scanner != null) Punkt(tr("Im Laden prüfen"), "im-laden") { ladenlauf = Ladenlauf(art); zu(Seite.Laden) } else null)),
            Abschnitt(tr("Pflegen"), listOfNotNull(if (fehlt > 0) Punkt(tr("Was fehlt: {0}", fehlt), "was-fehlt") { zu(Seite.Fehlt) } else null,
                if (fotos.isNotEmpty() && geraet.texterkennung != null) Punkt(if (fotos.size == 1) tr("1 Klappentext prüfen") else tr("{0} Klappentexte prüfen", fotos.size), "texte-pruefen") { zu(Seite.Einzeln(fotos.first().id)) } else null,
                if (b.alle.isNotEmpty()) Punkt(tr("Mehrere ändern"), "viele") { viele.oeffnen(wunschliste, filter, nach, absteigend); zu(Seite.Viele) } else null,
                if (b.alle.isNotEmpty()) Punkt(if (Feld.GENRES in art.felder) tr("Tags und Genres") else tr("Tags"), "ordnen") { zu(Seite.Ordnen) } else null,
                if (quelle.letzte != null || b.geloescht.isNotEmpty()) Punkt(tr("Papierkorb"), "papierkorb-oeffnen") { zu(Seite.Papierkorb) } else null)),
            Abschnitt(tr("Abgleich und Tabellen"), listOfNotNull(geraet.abgleich?.let { (name, abgleichen) -> Punkt(name, "abgleich") { if (!laeuft) { laeuft = true; hinweis = tr("Gleicht ab …")
                    ablauf.launch { try { hinweis = abgleichen(); quelle.neuLaden() } finally { laeuft = false } } } } },
                if (geraet.wlan != null) Punkt(tr("WLAN einrichten"), "wlan") { zu(Seite.Wlan) } else null,
                if (b.alle.isNotEmpty()) geraet.ablegen?.let { ablegen -> Punkt(tr("CSV-Export"), "csv") { fehler = null; ablegen("yashelf-${art.schluessel}-${quelle.datumHeute}.csv", quelle.bestand.alsCsv().encodeToByteArray()) { r ->
                    r.onSuccess { hinweis = tr("Gespeichert: {0}, {1} Einträge", it, quelle.bestand.alle.size) }.onFailure { fehler = tr("Nicht gespeichert: {0}", it.message) } } } } else null,
                geraet.oeffnen?.let { oeffnen -> Punkt(tr("CSV-Import"), "csv-import") { fehler = null; oeffnen { r -> r.mapCatching { (name, d) -> Seite.Import(name, CsvImport.tabelle(CsvImport.text(d))) }.onSuccess(zu).onFailure { fehler = tr("Nicht gelesen: {0}", it.message) } } } })),
            // Das Umschalten baut alles neu auf und bräche Laufendes ab
            Abschnitt(tr("Einstellungen"), listOfNotNull(if (!laeuft) Punkt(tr("Sprache (Language)"), "sprache") { zu(Seite.Sprachen) } else null, geraet.datenort?.let { Punkt(tr("Datenordner"), "datenordner") { zu(Seite.Ordner) } }, geraet.updates?.let { Punkt(tr("Updates"), "updates") { zu(Seite.Neues) } }, Punkt(tr("Über YAShelf"), "ueber") { zu(Seite.Ueber) }))) }
    CompositionLocalProvider(LocalBilder provides quelle::bild) { Box(Modifier.fillMaxSize()) { Column(Modifier.fillMaxSize().background(f.grund).padding(horizontal = 16.dp)) {
        if (verlauf.last() == Seite.Liste) Leiste(if (wunschliste) tr("Wunschliste") else if (filter.verliehen) tr("Verliehen") else null) { menue = true }
        (fehler ?: quelle.meldung)?.let { Schrift(it, Modifier.fillMaxWidth().padding(top = 12.dp).testTag("meldung"), fett = true, farbe = f.akzent) }
        hinweis?.let { Schrift(it, Modifier.padding(top = 12.dp).testTag("hinweis"), farbe = f.akzent) }
        if (rueckbar && (verlauf.last() == Seite.Liste || verlauf.last() == Seite.Ordnen)) Row(Modifier.padding(top = 8.dp)) { Schild(tr("Zurücknehmen …"), kennung = "zurueck-anbieten") { zu(Seite.Papierkorb) } }
        when (val s = verlauf.last()) {
            Seite.Liste -> {
                if (quelle.netzHinweisOffen) Row(Modifier.fillMaxWidth().padding(top = 12.dp).background(f.flaeche, RoundedCornerShape(12.dp)).padding(12.dp).testTag("netzhinweis"), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Schrift(art.texte.netzHinweis, Modifier.weight(1f), 14); Schild(tr("Verstanden"), kennung = "netzhinweis-weg", klick = quelle::netzHinweisGelesen) }
                geraet.updates?.let { Updatehinweis(it) { zu(Seite.Neues) } }
                Suchkopf(quelle.bestand, wunschliste, filter, { filter = it }, nach, absteigend, treffer.size) { neu -> if (neu == nach) absteigend = !absteigend else { nach = neu; absteigend = false } }
                if (treffer.isEmpty()) Schrift(if (gezeigt.isEmpty()) { if (wunschliste) tr("Noch keine Wünsche.") else art.texte.leer } else art.texte.keinTreffer, Modifier.padding(vertical = 24.dp), farbe = f.leise)
                // ganz am Anfang gleich anbieten, womit es losgeht
                if (quelle.bestand.alle.isEmpty()) Row(Modifier.padding(bottom = 24.dp), Arrangement.spacedBy(8.dp)) { Schild(tr("{0} aufnehmen", art.mehrzahl), true, "leer-neu", aufnehmen) }
                LazyColumn(Modifier.fillMaxSize().testTag("liste"), listenStand) { items(treffer, { it.id }) { Zeile(it, art) { zu(Seite.Einzeln(it.id)) } } }
            }
            is Seite.Gruppe -> {
                val alle = Liste.sortiert(quelle.bestand.eintraege.filter { Liste.passt(it, s.filter, art) }, if (s.art == "Reihe") Sortierung.REIHE else Sortierung.TITEL)
                Kopf("${tr(s.art)}: ${if (s.art == "Genre") art.genreName(s.name) else s.name}", zurueck)
                val luecke = if (s.art == "Reihe") Liste.fehlendeBaende(alle) else emptyList()
                Schrift(tr("{0} {1}", alle.size, if (alle.size == 1) art.einzahl else art.mehrzahl) + art.zustand?.let { z -> ", ${alle.count(art::erledigt)} ${z.ja.lowercase()}" }.orEmpty() +
                    if (luecke.isEmpty()) "" else " · " + tr("fehlt: Band {0}", luecke.joinToString(", ")), Modifier.padding(bottom = 10.dp).testTag("gruppeninfo"), farbe = f.leise)
                if (s.art == "Reihe" && Feld.BAND in art.felder) { val wuensche = quelle.bestand.wuensche.filter { it.reihe == s.name }; val frei = luecke.filter { n -> wuensche.none { it.bandZahl == n.toDouble() } }
                    // Autor nur vorgeben, wenn er für die ganze Reihe gilt
                    val person = alle.map { art.personen(it).firstOrNull().orEmpty() }.distinct().singleOrNull().orEmpty()
                    if (frei.isNotEmpty() && art.werkFelder.isNotEmpty() || wuensche.isNotEmpty()) FlowRow(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                        wuensche.sortedBy { it.bandZahl ?: 999.0 }.forEach { w -> Schild(tr("Wunsch: {0}", art.name(w)), kennung = "reihenwunsch-${w.id}") { zu(Seite.Einzeln(w.id)) } }
                        if (art.werkFelder.isNotEmpty()) frei.take(12).forEach { n -> Schild(tr("Band {0} vormerken", n), kennung = "vormerken-$n") { zu(Seite.OhneNummer(true, s.name, person, s.name, n.toString())) } } } }
                Linie()
                LazyColumn(Modifier.fillMaxSize()) { items(alle, { it.id }) { Zeile(it, art) { zu(Seite.Einzeln(it.id)) } } }
            }
            is Seite.Einzeln -> {
                val b = quelle.bestand.eintrag(s.id)
                Kopf(b?.let(art::name) ?: tr("{0} nicht gefunden", art.einzahl), zurueck) { if (b != null) Schild(tr("Bearbeiten"), kennung = "bearbeiten") { zu(Seite.Bearbeiten(b.id)) } }
                if (b != null) Einzelseite(b, quelle.bestand, quelle.datumHeute, zu, { fehler = quelle.erhalten(b.id)?.let { tr("Nicht gespeichert: {0}", it) } }, { val zeigen = { id: String -> verlauf = verlauf.dropLast(1).filter { it != Seite.Einzeln(b.id) && it != Seite.Einzeln(id) } + Seite.Einzeln(id) }
                    Nummernpflege(b, quelle, ablauf, { id -> zeigen(id); laden(listOf(id)) }, zeigen) }, { laden(listOf(b.id)) }, { bild, text -> zu(Seite.Zuschneiden(b.id, bild.daten, text, bild.ecken)) },
                    { ablauf.launch { fehler = quelle.coverSetzen(b.id, null)?.let { tr("Nicht gespeichert: {0}", it) } } }) { werte -> fehler = quelle.setzen(b.id, werte)?.let { tr("Nicht gespeichert: {0}", it) } }
            }
            is Seite.Ausgaben -> quelle.bestand.eintrag(s.id)?.let { b -> AusgabenSeite(b, quelle, zurueck) { werte ->
                fehler = if (werte.isEmpty()) null else quelle.setzen(b.id, werte)?.let { tr("Nicht gespeichert: {0}", it) }; if (fehler == null) zurueck() } }
            is Seite.OhneNummer -> OhneNummerSeite(s, quelle, zurueck) { id -> verlauf = verlauf.dropLast(1) + Seite.Einzeln(id) }
            Seite.Fehlt -> FehltSeite(quelle.bestand, laeuft, zurueck, { zu(Seite.Einzeln(it)) }, laden)
            Seite.Wlan -> geraet.wlan?.let { WlanSeite(it, zurueck) }
            is Seite.Import -> CsvSeite(s.name, s.tabelle, quelle.bestand, quelle.datumHeute, zurueck) { plan -> einspielen(plan, "import", listOf(Seite.Liste)) { tr("Importiert: {0} neu, {1} geändert", plan.neu.size, plan.aenderungen.size) } }
            Seite.Viele -> VieleSeite(viele, quelle.bestand, zurueck) { l -> einspielen(Importplan(emptyList(), l, 0, emptyList(), emptyList()), "viele", listOf(Seite.Liste)) { viele.leeren(); tr("{0} geändert", l.size) } }
            Seite.Sprachen -> SprachSeite(quelle, zurueck)
            Seite.Ordner -> geraet.datenort?.let { DatenortSeite(it, zurueck) }
            Seite.Neues -> geraet.updates?.let { UpdateSeite(it, zurueck) }
            Seite.Ueber -> UeberSeite(zurueck) { zu(Seite.Lizenz(it)) }
            is Seite.Lizenz -> LizenzSeite(s.datei, zurueck)
            Seite.Ordnen -> OrdnenSeite(quelle.bestand, zurueck, { feld, w -> zu(if (feld == Feld.TAGS) Seite.Gruppe("Tag", w, Filter(tags = Auswahl(w))) else Seite.Gruppe("Genre", w, Filter(genres = Auswahl(w)))) }) { feld, alt, neu -> val plan = umbenennen(quelle.bestand, feld, alt, neu); val name = if (feld == Feld.GENRES) art.genreName(alt) else alt
                einspielen(plan, "viele", verlauf) { // ein Filter auf den alten Namen fände nichts mehr
                    filter = if (feld == Feld.TAGS) filter.copy(tags = filter.tags.copy(werte = filter.tags.werte - alt)) else filter.copy(genres = filter.genres.copy(werte = filter.genres.werte - alt))
                    if (neu == null) tr("„{0}“ gelöscht, {1} geändert", name, plan.aenderungen.size) else tr("„{0}“ heißt jetzt „{1}“, {2} geändert", name, if (feld == Feld.GENRES) art.genreName(neu) else neu, plan.aenderungen.size) } }
            Seite.Papierkorb -> PapierkorbSeite(quelle.bestand, quelle.letzte, remember(quelle.letzte, quelle.bestand) { quelle.ruecknahmen() }, zurueck, { if (!laeuft) { laeuft = true; ablauf.launch { try { fehler = quelle.zuruecknehmen()?.let { tr("Nicht gespeichert: {0}", it) }; if (fehler == null) hinweis = tr("Zurückgenommen.") } finally { laeuft = false } } } }) { id -> fehler = quelle.zurueckholen(id)?.let { tr("Nicht gespeichert: {0}", it) } }
            Seite.Laden -> LadenSeite(ladenlauf, ablauf, quelle, zurueck) { zu(Seite.Einzeln(it)) }
            Seite.Stapel -> StapelSeite(scan, ablauf, quelle, zurueck, { zu(Seite.OhneNummer(scan.wunsch)) }) { zu(Seite.Einzeln(it)) }
            is Seite.Zuschneiden -> Zuschneideseite(s.bild, s.text, s.ecken, zurueck) { jpeg -> ablauf.launch { fehler = (if (s.text) quelle.textfotoSetzen(s.id, jpeg) else quelle.coverSetzen(s.id, jpeg))?.let { tr("Nicht gespeichert: {0}", it) }; if (fehler == null) zurueck() } }
            is Seite.Bearbeiten -> quelle.bestand.eintrag(s.id)?.let { b ->
                Bearbeitungsseite(b, quelle.bestand, zurueck, { g -> quelle.genreAnlegen(g).also { fehler = it?.let { t -> tr("Nicht gespeichert: {0}", t) } } == null },
                    { fehler = quelle.loeschen(b.id)?.let { tr("Nicht gelöscht: {0}", it) }; if (fehler == null) verlauf = listOf(Seite.Liste) }) { werte ->
                    fehler = if (werte.isEmpty()) null else quelle.setzen(b.id, werte)?.let { tr("Nicht gespeichert: {0}", it) }; if (fehler == null) zurueck() }
            }
        }
    }
        Menue(menue && verlauf.last() == Seite.Liste, abschnitte()) { menue = false }
    } }
}

@Composable internal fun Kopf(titel: String, zurueck: () -> Unit, rechts: @Composable () -> Unit = {}) { LocalGeraet.current.zurueckTaste(zurueck); Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    Schild(tr("‹ Zurück"), kennung = "zurueck", klick = zurueck); Schrift(titel, Modifier.weight(1f), 21, true, zeilen = 2); rechts()
} }

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun Suchkopf(bestand: Bestand, wunschliste: Boolean, filter: Filter, setzen: (Filter) -> Unit, nach: Sortierung, absteigend: Boolean, anzahl: Int, sortieren: (Sortierung) -> Unit) {
    var offen by remember { mutableStateOf<String?>(null) }   // aufgeklappte Auswahl: „sortieren“, „genre“ oder „tag“
    val art = bestand.sammlung; val eintraege = if (wunschliste) bestand.wuensche else if (filter.verliehen) bestand.eintraege.filter { it.verliehenAn.isNotEmpty() } else bestand.eintraege
    val auf = { was: String -> offen = if (offen == was) null else was }
    Column(Modifier.padding(top = 6.dp, bottom = 14.dp), Arrangement.spacedBy(10.dp)) {
        Eingabezeile(filter.suche, art.texte.suche, "suche", Modifier.fillMaxWidth()) { setzen(filter.copy(suche = it)) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Schild("${nach.anzeige} ${if (absteigend) "↓" else "↑"}", offen == "sortieren", "sortieren") { auf("sortieren") }
            art.zustand?.let { z -> Schild(when (filter.erledigt) { null -> tr("Alle"); true -> z.ja; false -> z.nein }, filter.erledigt != null, "filter-gelesen") {
                setzen(filter.copy(erledigt = when (filter.erledigt) { null -> false; false -> true; true -> null })) } }
            if (Feld.GENRES in art.felder) Schild(when { filter.genres.ohne -> tr("Ohne Genre"); filter.genres.werte.size > 1 -> tr("{0} Genres", filter.genres.werte.size); else -> filter.genres.werte.firstOrNull()?.let(art::genreName) ?: tr("Genre") }, filter.genres.aktiv, "filter-genre") { auf("genre") }
            val tags = eintraege.flatMap { it.tags }.distinct().sortedBy(::sortierForm)
            Schild(when { filter.tags.ohne -> tr("Ohne Tag"); filter.tags.werte.size > 1 -> tr("{0} Tags", filter.tags.werte.size); else -> filter.tags.werte.firstOrNull() ?: tr("Tag") }, filter.tags.aktiv, "filter-tag") { auf("tag") }
            Schrift(if (anzahl == eintraege.size) "$anzahl" else tr("{0} von {1}", anzahl, eintraege.size), Modifier.padding(top = 6.dp).testTag("anzahl"), 14, farbe = LocalFarben.current.leise)
            if (offen != null) Spacer(Modifier.fillMaxWidth())
            when (offen) {
                "sortieren" -> art.sortierungen.forEach { s -> Schild(s.anzeige, s == nach, "sort-${s.name}") { sortieren(s); offen = null } }
                "genre" -> Mehrfach(filter.genres, bestand.genres.filter { g -> eintraege.any { g in it.genres } }, "genre", art::genreName, { offen = null }) { setzen(filter.copy(genres = it)) }
                "tag" -> Mehrfach(filter.tags, tags, "tag", { it }, { offen = null }) { setzen(filter.copy(tags = it)) }
            }
        }
    }
    Linie()
}

/** Genres oder Tags zum Filtern; bleibt offen, damit sich mehrere antippen lassen. Steht in einer FlowRow. */
@Composable private fun Mehrfach(a: Auswahl, alle: List<String>, art: String, name: (String) -> String, zu: () -> Unit, setzen: (Auswahl) -> Unit) {
    (alle + a.werte).distinct().forEach { w -> Schild(name(w), w in a.werte, "$art-$w") { setzen(a.umschalten(w)) } }
    Schild(tr("ohne"), a.ohne, "$art-ohne") { setzen(Auswahl(ohne = !a.ohne)); zu() }
    if (a.aktiv) { Spacer(Modifier.fillMaxWidth())
        if (a.werte.size > 1) { Schild(tr("alle davon"), a.jeder, "${art}s-alle") { setzen(a.copy(jeder = true)) }; Schild(tr("eines genügt"), !a.jeder, "${art}s-eines") { setzen(a.copy(jeder = false)) } }
        Schild(tr("Aufheben"), kennung = "${art}s-aufheben") { setzen(Auswahl()); zu() } }
}

@Composable private fun Zeile(b: Eintrag, art: Sammlung, klick: () -> Unit) {
    val f = LocalFarben.current
    Column(Modifier.fillMaxWidth().testTag("buch-${b.id}").clickable(onClick = klick)) {
        Row(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Cover(b.cover, b.titel, 44.dp)
            // oben zwei Spalten (Titel + Person | Genre + erledigt), die Reihe darunter über die ganze Breite
            Column(Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Schrift(art.name(b), gross = 17, fett = true, zeilen = 2)
                        Schrift(art.personen(b).joinToString(", ").ifEmpty { art.texte.ohnePerson }, gross = 14, farbe = f.leise, zeilen = 1)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        b.genres.take(3).chunked(2).forEach { Schrift(it.joinToString(", ", transform = art::genreName), gross = 13, farbe = f.leise, zeilen = 1) }
                        if (art.erledigt(b)) Schrift("✓ ${art.zustand!!.ja.lowercase()}", gross = 13, farbe = f.akzent)
                    }
                }
                if (b.reihe.isNotEmpty()) Schrift(b.reiheMitBand, Modifier.testTag("reihe-${b.id}"), 14, farbe = f.leise, zeilen = 2)
                if (b.verliehenAn.isNotEmpty()) Schrift(tr("verliehen an {0}", b.verliehenAn), Modifier.testTag("verliehen-${b.id}"), 14, farbe = f.akzent, zeilen = 1)
            }
        }
        Linie()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Einzelseite(b: Eintrag, bestand: Bestand, heute: String, zu: (Seite) -> Unit, erhalten: () -> Unit, pflege: @Composable () -> Unit, laden: () -> Unit, neuesBild: (Bild, Boolean) -> Unit, bildWeg: () -> Unit, setzen: (Map<Feld, String>) -> Unit) {
    val f = LocalFarben.current; val art = bestand.sammlung
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).widthIn(max = 820.dp).padding(bottom = 24.dp), Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Cover(b.cover, b.titel, 150.dp)
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (b.untertitel.isNotEmpty()) Schrift(b.untertitel, gross = 17, farbe = f.leise)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            art.personen(b).forEach { a -> Schild(a, kennung = "person-$a") { zu(Seite.Gruppe(art.texte.person, a, Filter(gruppe = art.personen!! to a))) } }
            art.zustand?.let { z -> val ja = art.erledigt(b); Schild(if (ja) "✓ ${z.ja}" else z.nein, ja, "gelesen") { setzen(mapOf(z.feld to if (ja) "" else "ja")) } }
        }
        if (b.reihe.isNotEmpty()) {
            Schild(b.reiheMitBand, kennung = "reihe") { zu(reihenSeite(b.reihe)) }
            val reihe = Liste.sortiert((bestand.eintraege + b).distinctBy { it.id }.filter { it.reihe == b.reihe }, Sortierung.REIHE); val i = reihe.indexOfFirst { it.id == b.id }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                reihe.getOrNull(i - 1)?.let { v -> Schild("‹ ${v.titel}", kennung = "band-davor") { zu(Seite.Einzeln(v.id)) } }
                reihe.getOrNull(i + 1)?.let { n -> Schild("${n.titel} ›", kennung = "band-danach") { zu(Seite.Einzeln(n.id)) } }
            }
        }
        if (b.genres.isNotEmpty() || b.tags.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            b.genres.forEach { g -> Schild(art.genreName(g), kennung = "genre-$g") { zu(Seite.Gruppe("Genre", g, Filter(genres = Auswahl(g)))) } }
            b.tags.forEach { t -> Schild("# $t", kennung = "tag-$t") { zu(Seite.Gruppe("Tag", t, Filter(tags = Auswahl(t)))) } }
        }
        } }
        // Ein Knopf offen, sein Inhalt darunter. Schließt sich, sobald gespeichert ist; scheitert das Speichern, bleibt die Eingabe stehen
        var offen by remember(b.id, b.cover, b.textfoto, b.verliehenAn, b.verliehenAm) { mutableStateOf<String?>(null) }; val wege = LocalGeraet.current.bildwege; val textDazu = Feld.TEXTFOTO in art.felder && b.textfoto.isEmpty() && wege.isNotEmpty()
        if (wege.isNotEmpty() || !b.wunsch && b.verliehenAn.isEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { fun um(w: String) { offen = if (offen == w) null else w }
            if (wege.isNotEmpty()) Schild(if (b.cover.isEmpty()) tr("Cover dazu") else tr("Cover ändern"), offen == "cover", "cover-aendern") { um("cover") }
            if (!b.wunsch && b.verliehenAn.isEmpty()) Schild(tr("Verleihen"), offen == "verleih", "verleihen") { um("verleih") }
            if (textDazu) Schild(tr("Klappentext"), offen == "text", "text-foto") { um("text") } }
        if (offen == "cover" || offen == "text" && textDazu) Column(Modifier.fillMaxWidth().background(f.flaeche, RoundedCornerShape(12.dp)).padding(12.dp), Arrangement.spacedBy(8.dp)) { val text = offen == "text"
            Schrift(if (text) tr("Klappentext vom Foto") else if (b.cover.isEmpty()) tr("Cover hinzufügen") else tr("Cover ändern"), fett = true)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { wege.forEach { (name, weg) -> Schild(name, kennung = (if (text) "textweg-" else "bildweg-") + name) { weg { neuesBild(it, text) } } }
                if (!text && b.cover.isNotEmpty()) Schild(tr("Entfernen"), kennung = "cover-weg") { offen = null; bildWeg() } } }
        if (b.wunsch) Row(Modifier.fillMaxWidth().background(f.flaeche, RoundedCornerShape(12.dp)).padding(12.dp).testTag("wunsch"), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Schrift(tr("Steht auf deiner Wunschliste"), Modifier.weight(1f), fett = true); Schild(tr("Habe ich jetzt"), true, "erhalten", erhalten) }
        if (!b.wunsch) Verleih(b, bestand, heute, offen == "verleih", { offen = if (it) "verleih" else null }, setzen)
        pflege()
        if (art.ergaenzbar(b)) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { Schild(if (b.gesucht.isEmpty()) tr("Fehlendes laden") else tr("Erneut suchen"), kennung = "laden", klick = laden)
            if (b.gesucht.isNotEmpty()) Schrift(tr("Am {0} gesucht: {1} nicht gefunden.", datum(b.gesucht), art.fehlt(b).joinToString(", ") { it.name }), gross = 14, farbe = f.leise) }
        if (art.ausgabeSuchbar(b)) Schild(tr("Andere Ausgabe suchen"), kennung = "ausgabe-suchen") { zu(Seite.Ausgaben(b.id)) }
        if (b.textfoto.isNotEmpty()) Textfoto(b, setzen)
        SelectionContainer { Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (b.anmerkung.isNotEmpty()) Column { Schrift(tr("Anmerkung"), gross = 13, farbe = f.leise); Schrift(b.anmerkung, gross = 16) }
            Schrift(b.beschreibung.ifEmpty { tr("Noch keine Beschreibung.") }, gross = 16, farbe = if (b.beschreibung.isEmpty()) f.leise else f.text)
            Column { for (feld in art.felder) if (feld.info && b[feld].isNotEmpty())
                Row { Schrift(feld.name, Modifier.width(120.dp), 14, farbe = f.leise); Schrift(feld.anzeige(b[feld]), gross = 14) } }
        } }
    }
}

/** Klappentext vom Foto: aufnehmen (Handy), erkennen und gegenlesen (Rechner). Gespeichert wird erst mit „Übernehmen“. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Textfoto(b: Eintrag, setzen: (Map<Feld, String>) -> Unit) {
    val geraet = LocalGeraet.current; val f = LocalFarben.current; val erkennung = geraet.texterkennung; val laden = LocalBilder.current
    if (erkennung == null) { Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Schrift(tr("Klappentext-Foto liegt bereit, der Text wird nach dem Abgleich am Rechner erkannt."), Modifier.weight(1f).testTag("text-wartet"), 14, farbe = f.leise); Schild(tr("Verwerfen"), kennung = "text-weg") { setzen(mapOf(Feld.TEXTFOTO to "")) } }; return }
    var text by remember(b.textfoto) { mutableStateOf<String?>(null) }; var fehler by remember(b.textfoto) { mutableStateOf<String?>(null) }
    LaunchedEffect(b.textfoto) { try { val d = laden(b.textfoto); if (d == null) fehler = tr("Das Foto fehlt noch auf diesem Rechner.") else text = erkennung(d) }
        catch (e: IllegalStateException) { if (e is kotlin.coroutines.cancellation.CancellationException) throw e; fehler = e.message } }
    Column(Modifier.fillMaxWidth().background(f.flaeche).padding(14.dp), Arrangement.spacedBy(10.dp)) {
        Schrift(tr("Klappentext vom Foto"), fett = true); Schrift(fehler ?: if (text == null) tr("Text wird erkannt …") else if (text!!.isBlank()) tr("Kein Text erkannt.") else tr("Bitte gegenlesen, der Text lässt sich hier ändern.") +
            if (b.beschreibung.isEmpty()) "" else " " + tr("Übernehmen ersetzt die Beschreibung unten."), Modifier.testTag("text-stand"), 14, farbe = if (fehler != null) f.akzent else f.leise)
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { Cover(b.textfoto, b.titel, 230.dp); text?.let { t -> Eingabezeile(t, tr("Text"), "text-erkannt", Modifier.weight(1f), true) { text = it } } }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!text.isNullOrBlank()) Schild(tr("Übernehmen"), true, "text-uebernehmen") { setzen(mapOf(Feld.BESCHREIBUNG to text!!.trim(), Feld.TEXTFOTO to "")) }
            Schild(tr("Verwerfen"), kennung = "text-weg") { setzen(mapOf(Feld.TEXTFOTO to "")) } }
    }
}
