package de.gu471.yashelf.oberflaeche

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*

/** Entwurf eines Eintrags; gespeichert werden beim Knopf nur die geänderten Felder. */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun Bearbeitungsseite(b: Eintrag, bestand: Bestand, zurueck: () -> Unit, genreAnlegen: (String) -> Boolean, loeschen: () -> Unit, speichern: (Map<Feld, String>) -> Unit) {
    val f = LocalFarben.current; val art = bestand.sammlung; val anfang = remember(b.id) { art.felder.associateWith { b[it] } }
    var werte by remember(b.id) { mutableStateOf(anfang) }
    var fehler by remember { mutableStateOf<String?>(null) }
    var frage by remember { mutableStateOf<String?>(null) }   // „verwerfen“ oder „loeschen“
    val geaendert = werte.filter { it.value.trim() != anfang.getValue(it.key) }.mapValues { it.value.trim() }
    fun setze(feld: Feld, w: String) { werte = werte + (feld to w); fehler = null }
    fun umschalten(feld: Feld, eintrag: String) { val l = werte.getValue(feld).alsListe(); setze(feld, (if (eintrag in l) l - eintrag else l + eintrag).alsText()) }
    Kopf("Bearbeiten", { if (geaendert.isEmpty()) zurueck() else frage = "verwerfen" }) {
        Schild("Speichern", geaendert.isNotEmpty(), "speichern") { fehler = geaendert.firstNotNullOfOrNull { (k, w) -> k.pruefen(w) }; if (fehler == null) speichern(geaendert.mapValues { (k, w) -> if (k.art == Art.BEWERTUNG) w.replace(',', '.') else w }) } }
    fehler?.let { Schrift(it, Modifier.padding(bottom = 10.dp), fett = true, farbe = f.akzent) }
    frage?.let { was -> Row(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Schrift(if (was == "loeschen") art.texte.loeschenFrage else "Änderungen verwerfen?", fett = true)
        Schild("Ja", true, "frage-ja") { if (was == "loeschen") loeschen() else zurueck() }; Schild("Nein", kennung = "frage-nein") { frage = null } } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).widthIn(max = 820.dp).padding(bottom = 24.dp), Arrangement.spacedBy(16.dp)) {
        if (Feld.GENRES in art.felder) Auswahl("Genres", werte[Feld.GENRES].orEmpty().alsListe(), bestand.genres, "genre", "Neues Genre", { umschalten(Feld.GENRES, it) }) { g -> if (genreAnlegen(g)) umschalten(Feld.GENRES, g) }
        val tags = werte.getValue(Feld.TAGS).alsListe()
        Auswahl("Tags", tags, bestand.eintraege.flatMap { it.tags }.distinct().sortedBy(::sortierForm), "tag", "Neuer Tag", { umschalten(Feld.TAGS, it) }) { umschalten(Feld.TAGS, it) }
        val vorschlaege = b.schlagworte.filter { v -> (tags + werte[Feld.GENRES].orEmpty().alsListe()).none { sortierForm(it) == sortierForm(v) } }
        if (vorschlaege.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Schrift("Vorschläge vom Verlag, antippen übernimmt als Tag", gross = 13, farbe = f.leise)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { vorschlaege.forEach { v -> Schild("+ $v", kennung = "vorschlag-$v") { umschalten(Feld.TAGS, v) } } }
        }
        for (feld in art.felder.filter { it.eingabe }) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Schrift(feld.name + feld.art.zusatz, gross = 13, farbe = f.leise); Eingabezeile(werte.getValue(feld), "", "feld-${feld.schluessel}", Modifier.fillMaxWidth(), feld.art == Art.MEHRZEILIG || feld.art == Art.LISTE) { setze(feld, it) } }
        Schild("${art.einzahl} löschen …", kennung = "loeschen") { frage = "loeschen" }
    }
}

/** Schilder zum An- und Abwählen, dahinter ein Feld für Neues (Enter oder „+“). */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Auswahl(titel: String, gewaehlt: List<String>, alle: List<String>, art: String, neuText: String, umschalten: (String) -> Unit, neu: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    val anlegen = { val t = text.replace('\n', ' ').trim(); if (t.isNotEmpty()) {
        val da = (alle + gewaehlt).firstOrNull { sortierForm(it) == sortierForm(t) }   // „horror“ meint das vorhandene „Horror“
        if (da == null) neu(t) else if (da !in gewaehlt) umschalten(da); text = "" } }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Schrift(titel, gross = 13, farbe = LocalFarben.current.leise)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (alle + gewaehlt).distinct().forEach { g -> Schild(g, g in gewaehlt, "wahl-$art-$g") { umschalten(g) } }
            Eingabezeile(text, neuText, "neu-$art", Modifier.width(170.dp).onPreviewKeyEvent { if (it.key == Key.Enter && it.type == KeyEventType.KeyDown) { anlegen(); true } else false }) { text = it }
            Schild("+", kennung = "neu-$art-ok") { anlegen() }
        }
    }
}

/** Nummer eintippen. Nach dem Anlegen bleibt das Feld offen für das nächste Stück. */
@Composable internal fun NeuSeite(art: Sammlung, zurueck: () -> Unit, laeuft: Boolean, ergebnis: Quelle.Ergebnis?, oeffnen: (String) -> Unit, anlegen: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    val los = { if (!laeuft && text.isNotBlank()) { anlegen(text); text = "" } }
    Kopf(art.texte.neu, zurueck)
    Column(Modifier.widthIn(max = 520.dp), Arrangement.spacedBy(14.dp)) {
        Schrift(art.texte.neuHinweis, farbe = LocalFarben.current.leise)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Eingabezeile(text, art.texte.nummerBeispiel, "isbn", Modifier.weight(1f).onPreviewKeyEvent { if (it.key == Key.Enter && it.type == KeyEventType.KeyDown) { los(); true } else false }) { text = it }
            Schild(if (laeuft) "Sucht …" else "Anlegen", !laeuft, "anlegen") { los() }
        }
        ergebnis?.let { e -> Schrift(e.meldung, fett = true); e.id?.let { id -> Schild("${art.einzahl} öffnen", kennung = "neu-oeffnen") { oeffnen(id) } } }
    }
}
