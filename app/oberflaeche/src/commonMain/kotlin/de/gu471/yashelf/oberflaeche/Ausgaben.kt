package de.gu471.yashelf.oberflaeche

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*
import kotlinx.coroutines.launch

/** Eingabe und Treffer einer Suche nach Titel und Person, gemeinsam für beide Seiten. */
private class Ausgabensuche(titel: String, person: String) {
    var titel by mutableStateOf(titel); var person by mutableStateOf(person); var laeuft by mutableStateOf(false); var ergebnis by mutableStateOf<Datenquelle.Ausgaben?>(null)
    suspend fun los(quelle: Quelle) { if (laeuft || titel.isBlank()) return; laeuft = true; ergebnis = null; try { ergebnis = quelle.ausgaben(titel, person) } finally { laeuft = false } }
}

@Composable private fun Suchfelder(s: Ausgabensuche, quelle: Quelle) { val ablauf = rememberCoroutineScope(); val art = quelle.sammlung
    val mitEnter = Modifier.fillMaxWidth().onPreviewKeyEvent { if (it.key == Key.Enter && it.type == KeyEventType.KeyDown) { ablauf.launch { s.los(quelle) }; true } else false }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Eingabezeile(s.titel, Feld.TITEL.name, "ausgabe-titel", mitEnter) { s.titel = it }
        if (art.personen != null) Eingabezeile(s.person, art.texte.person, "ausgabe-person", mitEnter) { s.person = it }
        Schild(if (s.laeuft) tr("Sucht …") else tr("Suchen"), !s.laeuft && s.titel.isNotBlank(), "ausgabe-los") { ablauf.launch { s.los(quelle) } }
    }
}

@Composable private fun Trefferzeile(a: Eintrag, art: Sammlung, klick: () -> Unit, unten: @Composable () -> Unit = {}) { val f = LocalFarben.current
    Column(Modifier.fillMaxWidth().testTag("ausgabe-${a.id}").clickable(onClick = klick)) {
        Linie()
        Column(Modifier.padding(vertical = 10.dp)) {
            Schrift(listOf(a.titel, a.untertitel).filter { it.isNotEmpty() }.joinToString(". "), gross = 17, fett = true, zeilen = 2)
            for (z in listOf(art.personen(a).joinToString(", "), a.reiheMitBand)) if (z.isNotEmpty()) Schrift(z, gross = 14, zeilen = 2)
            val ausgabe = art.felder.filter { it.info && it !in art.werkFelder && a[it].isNotEmpty() }.joinToString(" · ") { "${it.name}: ${it.anzeige(a[it])}" }
            if (ausgabe.isNotEmpty()) Schrift(ausgabe, gross = 13, farbe = f.leise, zeilen = 2)
            unten()
        }
    }
}

/** Kennt keine Quelle die Nummer, hilft oft eine andere Ausgabe desselben Werks. Übernommen wird nur, was in jeder Ausgabe gleich ist ([Sammlung.werkFelder]). */
@Composable internal fun AusgabenSeite(b: Eintrag, quelle: Quelle, zurueck: () -> Unit, uebernehmen: (Map<Feld, String>) -> Unit) {
    val art = quelle.sammlung; val f = LocalFarben.current; val s = remember(b.id) { Ausgabensuche(b.titel, art.personen(b).firstOrNull().orEmpty()) }
    Kopf(tr("Andere Ausgabe suchen"), zurueck)
    LazyColumn(Modifier.fillMaxSize().widthIn(max = 820.dp).testTag("ausgabenliste")) {
        item { Column(Modifier.padding(bottom = 14.dp), Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { Cover(b.cover, b.titel, 110.dp); Box(Modifier.weight(1f)) { Suchfelder(s, quelle) } }
            Schrift(tr("Antippen übernimmt, was noch leer ist: {0}. Alles andere gehört zur jeweiligen Ausgabe und bleibt frei.", art.werkFelder.joinToString(", ") { it.name }), gross = 14, farbe = f.leise)
            s.ergebnis?.let { e -> if (e.fehler != null || e.treffer.isEmpty()) Schrift(e.fehler?.let { tr("Keine Verbindung ({0}).", it) } ?: tr("Nichts gefunden. Titel und mehr lassen sich unter „Bearbeiten“ eintragen."), Modifier.testTag("ausgabe-stand"), fett = true) }
        } }
        items(art.werke(s.ergebnis?.treffer.orEmpty()), { it.id }) { a -> Trefferzeile(a, art, { uebernehmen(art.vonAusgabe(b, a)) }) }
    }
}

/** Neu anlegen ohne Nummer: Titel und Person eintippen oder mit der Kamera lesen, dann einen Treffer nehmen oder ohne anlegen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun OhneNummerSeite(start: Seite.OhneNummer, quelle: Quelle, zurueck: () -> Unit, fertig: (String) -> Unit) {
    val art = quelle.sammlung; val f = LocalFarben.current; val ablauf = rememberCoroutineScope(); val s = remember { Ausgabensuche(start.titel, start.person) }; val kamera = LocalGeraet.current.textkamera
    var liest by remember { mutableStateOf(false) }; val gesammelt = remember { Textzeilen() }; var zeilen by remember { mutableStateOf(emptyList<String>()) }; var fuerPerson by remember { mutableStateOf(false) }
    var offen by remember { mutableStateOf<String?>(null) }; var stand by remember { mutableStateOf<Quelle.Ergebnis?>(null) }; var wunsch by remember { mutableStateOf<Eintrag?>(null) }; var speichert by remember { mutableStateOf(false) }
    fun anlegen(e: Eintrag, trotzdem: Boolean = false) { if (speichert) return; speichert = true; wunsch = e
        ablauf.launch { try { val r = quelle.anlegenOhneNummer(e, trotzdem); if (r.id != null && !r.doppelt) fertig(r.id) else stand = r } finally { speichert = false } } }
    /** Wunsch nach einem Treffer: Hat er eine Nummer, kommt sie mit, damit der Laden-Scan ihn erkennt. */
    fun vormerken(a: Eintrag) { val nr = art.nummer(a); if (nr.isEmpty()) { anlegen(art.ohneNummer(a, true).mit(Feld.WUNSCH, "ja")); return }; if (speichert) return; speichert = true; wunsch = null
        ablauf.launch { try { val r = quelle.anlegen(nr, true); if (r.id != null) fertig(r.id) else stand = r } finally { speichert = false } } }
    // Mit vorgegebener Reihe zuerst suchen und den gesuchten Band nach oben
    LaunchedEffect(Unit) { if (start.titel.isNotEmpty() && start.person.isNotEmpty()) s.los(quelle) }
    fun rang(a: Eintrag) = if (start.reihe.isEmpty()) 0 else if (reihenForm(a.reihe) != reihenForm(start.reihe)) 2 else if (a.band == start.band) 0 else 1
    fun eingabe() = Eintrag("", mapOf(Feld.TITEL to s.titel.trim()) + (art.personen?.let { mapOf(it to s.person.split(',', ';').map(String::trim).filter(String::isNotEmpty).alsText()) } ?: emptyMap()) +
        mapOf(Feld.REIHE to start.reihe, Feld.BAND to start.band).filterValues { it.isNotEmpty() } + if (start.wunsch) mapOf(Feld.WUNSCH to "ja") else emptyMap())
    Kopf(if (start.band.isNotEmpty()) tr("{0}: Band {1} vormerken", start.reihe, start.band) else if (start.wunsch) tr("{0} vormerken", art.einzahl) else tr("{0} ohne {1}", art.einzahl, art.nummer.name), zurueck)
    LazyColumn(Modifier.fillMaxSize().widthIn(max = 820.dp).testTag("ohneliste")) {
        item { Column(Modifier.padding(bottom = 14.dp), Arrangement.spacedBy(12.dp)) {
            if (kamera != null) {
                Schild(if (liest) tr("Kamera aus") else tr("Mit der Kamera lesen"), liest, "ohne-kamera") { liest = !liest }
                if (liest) { kamera(Modifier.fillMaxWidth().height(260.dp)) { gesammelt.dazu(it); zeilen = gesammelt.zeilen }
                    Schrift(tr("Am besten die Titelseite innen: Verzierte Schrift auf dem Cover wird oft nicht erkannt."), gross = 14, farbe = f.leise)
                    if (zeilen.isNotEmpty() && art.personen != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Schrift(tr("Antippen für:"), gross = 14, farbe = f.leise)
                        Schild(Feld.TITEL.name, !fuerPerson, "fuer-titel") { fuerPerson = false }; Schild(art.texte.person, fuerPerson, "fuer-person") { fuerPerson = true } }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { zeilen.forEachIndexed { i, z -> Schild(z, kennung = "zeile-$i") {
                        if (fuerPerson) s.person = "${s.person} $z".trim() else s.titel = "${s.titel} $z".trim() } } } }
            }
            Suchfelder(s, quelle)
            stand?.let { e -> Schrift(e.meldung, Modifier.testTag("ohne-stand"), fett = true, farbe = f.akzent)
                if (e.doppelt) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Schild(tr("{0} öffnen", art.einzahl), true, "ohne-oeffnen") { e.id?.let(fertig) }; Schild(tr("Trotzdem anlegen"), kennung = "ohne-trotzdem") { wunsch?.let { anlegen(it, true) } } } }
            s.ergebnis?.let { e -> Schrift(when { e.fehler != null -> tr("Keine Verbindung ({0}).", e.fehler!!); e.treffer.isEmpty() -> tr("Nichts gefunden."); else -> tr("{0} Treffer. Passenden antippen.", e.treffer.size) }, Modifier.testTag("ausgabe-stand"), fett = true)
                if (e.treffer.size > 9) Schrift(tr("Zu viele? Verlag oder Jahr hinter den Titel schreiben und noch einmal suchen."), gross = 14, farbe = f.leise) }
            if (s.titel.isNotBlank()) Schild(tr("Ohne Treffer anlegen"), kennung = "ohne-anlegen") { anlegen(eingabe().let { e -> art.ohneNummer(e, false).let { if (e.wunsch) it.mit(Feld.WUNSCH, "ja") else it } }) }
        } }
        // Ausgaben ohne Nummer zuerst: Auf dem eigenen Stück steht ja auch keine
        items(s.ergebnis?.treffer.orEmpty().sortedWith(compareBy({ rang(it) }, { !start.wunsch && art.nummer(it).isNotEmpty() })), { it.id }) { a -> Trefferzeile(a, art, { offen = if (offen == a.id) null else a.id }) {
            if (offen == a.id && start.wunsch) Schild(tr("Vormerken"), true, "nimm-wunsch") { vormerken(a) }
            else if (offen == a.id) Column(Modifier.padding(top = 8.dp), Arrangement.spacedBy(6.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Schild(tr("Genau meine Ausgabe"), true, "nimm-genau") { anlegen(art.ohneNummer(a, true)) }; Schild(tr("Andere Ausgabe"), kennung = "nimm-andere") { anlegen(art.ohneNummer(a, false)) } }
                Schrift(tr("Bei „Andere Ausgabe“ bleiben Verlag, Jahr und Seiten leer."), gross = 13, farbe = f.leise) }
        } }
    }
}
