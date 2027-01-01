package de.gu471.yashelf.oberflaeche

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*

/** Vorschau eines Imports: erst ansehen, Spalten zuordnen, dann übernehmen. Bis dahin ist nichts gespeichert. */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun CsvSeite(name: String, tabelle: Tabelle, bestand: Bestand, heute: String, zurueck: () -> Unit, uebernehmen: (Importplan) -> Unit) {
    val f = LocalFarben.current; val art = bestand.sammlung
    var spalten by remember(tabelle) { mutableStateOf(CsvImport.zuordnen(tabelle, art)) }; var gilt by remember { mutableStateOf(false) }; var offen by remember { mutableStateOf<Int?>(null) }; var alle by remember { mutableStateOf(false) }
    val anfangs = remember(tabelle) { spalten }
    val ganz = remember(tabelle, bestand, spalten, gilt) { CsvImport.planen(tabelle, spalten, bestand, gilt, heute) }
    var verworfen by remember(tabelle) { mutableStateOf(emptySet<Pair<String, Feld?>>()) }; val plan = remember(ganz, verworfen) { ganz.ohne(verworfen) }
    fun waehlen(was: Collection<Pair<String, Feld?>>, nehmen: Boolean) { verworfen = if (nehmen) verworfen - was.toSet() else verworfen + was }
    Kopf(tr("CSV-Import"), zurueck) { if (!plan.leer) Schild(tr("Übernehmen"), true, "csv-uebernehmen") { uebernehmen(plan) } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), Arrangement.spacedBy(10.dp)) {
        Schrift(tr("{0}: {1} Zeilen. Gespeichert wird erst mit „Übernehmen“.", name, tabelle.zeilen.size), farbe = f.leise)
        val wuensche = plan.neu.count { it.wunsch }
        Schrift(listOfNotNull(if (wuensche > 0) tr("{0} neu, davon {1} Wünsche", plan.neu.size, wuensche) else tr("{0} neu", plan.neu.size), tr("{0} mit Änderungen", plan.aenderungen.size), tr("{0} unverändert", plan.unveraendert),
            if (plan.ausgelassen.isEmpty()) null else tr("{0} ausgelassen", plan.ausgelassen.size),
            (ganz.neu.size - plan.neu.size + ganz.aenderungen.sumOf { it.second.size } - plan.aenderungen.sumOf { it.second.size }).let { if (it == 0) null else tr("{0} verworfen", it) }).joinToString("\n"), Modifier.testTag("csv-stand"), fett = true)
        Schrift(tr("Was schon in der App steht:"), farbe = f.leise)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Schild(tr("Nur Lücken füllen"), !gilt, "csv-luecken") { gilt = false }; Schild(tr("Tabelle gilt"), gilt, "csv-gilt") { gilt = true } }
        Schrift(if (gilt) tr("Abweichende Angaben werden überschrieben, das lässt sich nicht zurücknehmen. Leere Zellen löschen nichts.") else tr("Vorhandene Angaben bleiben, wie sie sind. „Tabelle gilt“ zeigt auch, was abweicht."), gross = 13, farbe = f.leise)
        Teil(tr("Ausgelassen"), plan.ausgelassen, "csv-ausgelassen"); Teil(tr("Hinweise"), plan.hinweise, "csv-hinweise")

        Linie(); Schrift(tr("Spalten"), fett = true)
        @Composable fun spalte(i: Int) { val beispiel = tabelle.zeilen.firstNotNullOfOrNull { (_, z) -> z.getOrNull(i)?.trim()?.ifEmpty { null } }.orEmpty().replace('\n', ' ')
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) { Schrift("„${tabelle.kopf[i]}“" + if (beispiel.isEmpty()) "" else "  $beispiel", gross = 14, zeilen = 1)
                Schild("→ " + (spalten[i]?.name ?: tr("weglassen")), spalten[i] != null, "spalte-$i") { offen = if (offen == i) null else i }
                if (offen == i) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    fun setzen(z: Feld?) { spalten = spalten.toMutableList().also { it[i] = z }; offen = null }
                    Schild(tr("weglassen"), kennung = "ziel-weglassen") { setzen(null) }; CsvImport.ziele(art).forEach { z -> Schild(z.name, kennung = "ziel-${z.schluessel}") { setzen(z) } } } } }
        // Unbekanntes zuerst und immer sichtbar; Erkanntes nur auf Wunsch
        val (erkannt, fremd) = tabelle.kopf.indices.partition { anfangs[it] != null }
        if (fremd.isNotEmpty()) Schrift(tr("Nicht erkannt. Antippen, um ein Feld zu wählen:"), farbe = f.leise); fremd.forEach { spalte(it) }
        if (erkannt.isNotEmpty()) Schild(tr("Erkannt: {0}", erkannt.size), alle, "csv-erkannt") { alle = !alle }
        if (alle) erkannt.forEach { spalte(it) }

        if (ganz.aenderungen.isNotEmpty()) { Linie(); val alles = ganz.aenderungen.flatMap { (e, w) -> w.keys.map { e.id to it } }; val keine = alles.all { it in verworfen }
            Schrift(tr("Änderungen") + " (${ganz.aenderungen.size})", fett = true); Schrift(tr("Antippen, was gelten soll."), farbe = f.leise)
            Schild(if (keine) tr("Alle übernehmen") else tr("Alle verwerfen"), kennung = "aenderungen-alle") { waehlen(alles, keine) } }
        Seitenweise(ganz.aenderungen, "csv-aenderungen") { (e, w) -> val felder = w.keys.map { e.id to it }; val weg = felder.all { it in verworfen }
            Column(Modifier.fillMaxWidth().background(f.flaeche, RoundedCornerShape(12.dp)).padding(12.dp), Arrangement.spacedBy(8.dp)) { Schrift(art.name(e), fett = true)
                w.forEach { (feld, neu) -> val nehmen = (e.id to feld) !in verworfen; val (a, b) = vergleich(feld.lesbar(e[feld], art), feld.lesbar(neu, art))
                    // Name und Tag eines Verleihs gelten nur zusammen
                    val mit = if (feld == Feld.VERLIEHEN_AN || feld == Feld.VERLIEHEN_AM) felder.filter { it.second == Feld.VERLIEHEN_AN || it.second == Feld.VERLIEHEN_AM } else listOf(e.id to feld)
                    Schrift(feld.name, gross = 13, farbe = f.leise); Wahl(tr("App"), a, !nehmen, "app-${e.id}-$feld") { waehlen(mit, false) }; Wahl(tr("Tabelle"), b, nehmen, "tabelle-${e.id}-$feld") { waehlen(mit, true) } }
                if (w.size > 1) Schild(if (weg) tr("Alles übernehmen") else tr("Alles verwerfen"), kennung = "verwerfen-${e.id}") { waehlen(felder, weg) } } }

        if (ganz.neu.isNotEmpty()) { Linie(); Schrift(tr("Neu") + " (${ganz.neu.size})", fett = true) }
        Seitenweise(ganz.neu, "csv-neu") { e -> val nehmen = (e.id to null) !in verworfen
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Schrift(art.name(e), farbe = if (nehmen) f.text else f.leise, zeilen = 2); art.personen(e).joinToString(", ").let { if (it.isNotEmpty()) Schrift(it, gross = 13, farbe = f.leise, zeilen = 1) } }
                Schild(if (nehmen) tr("Verwerfen") else tr("Verworfen"), !nehmen, "neu-${e.id}") { waehlen(listOf(e.id to null), !nehmen) } } }
    }
}

private fun Feld.lesbar(w: String, art: Sammlung) = when { w.isEmpty() -> tr("leer"); this == Feld.GENRES -> w.alsListe().joinToString(", ", transform = art::genreName); this.art == Art.JA_NEIN -> tr("Ja"); else -> anzeige(w) }

/** Lange Texte, die gleich anfangen, erst kurz vor dem ersten Unterschied beginnen lassen, sonst sähen beide gleich aus. */
internal fun vergleich(a: String, b: String): Pair<String, String> { val gleich = a.commonPrefixWith(b).length; if (gleich < 80) return a to b
    val ab = a.lastIndexOf(' ', gleich - 30).let { if (it < 0) gleich - 30 else it + 1 }; return "… " + a.drop(ab) to "… " + b.drop(ab) }

/** Einer der beiden Werte; der gewählte ist umrandet und angehakt. */
@Composable private fun Wahl(quelle: String, wert: String, an: Boolean, kennung: String, klick: () -> Unit) { val f = LocalFarben.current; val form = RoundedCornerShape(8.dp)
    Row(Modifier.fillMaxWidth().testTag(kennung).clip(form).background(f.grund).border(if (an) 2.dp else 1.dp, if (an) f.akzent else f.linie, form).clickable(onClick = klick).padding(10.dp, 7.dp), Arrangement.spacedBy(8.dp)) {
        Schrift((if (an) "✓ " else "") + quelle, Modifier.width(76.dp), 13, an, if (an) f.akzent else f.leise); Schrift(wert, Modifier.weight(1f), 14, farbe = if (an) f.text else f.leise, zeilen = 4) } }

/** Die ersten Stücke einer Liste; antippen zeigt mehr. */
@Composable private fun <T> Seitenweise(liste: List<T>, kennung: String, stueck: @Composable (T) -> Unit) { var mehr by remember(kennung) { mutableStateOf(1) }; val zeigen = mehr * 50 - 42
    liste.take(zeigen).forEach { stueck(it) }; if (liste.size > zeigen) Schild(tr("{0} weitere", liste.size - zeigen), kennung = "$kennung-mehr") { mehr++ } }

/** Überschrift und die ersten Zeilen einer Liste. */
@Composable private fun Teil(titel: String, zeilen: List<String>, kennung: String) { if (zeilen.isEmpty()) return;
    Column(Modifier.testTag(kennung), Arrangement.spacedBy(4.dp)) { Schrift("$titel (${zeilen.size})", fett = true); Seitenweise(zeilen, kennung) { Schrift(it, gross = 14, zeilen = 3) } } }
