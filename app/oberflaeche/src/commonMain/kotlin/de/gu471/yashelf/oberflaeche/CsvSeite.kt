package de.gu471.yashelf.oberflaeche

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*

/** Vorschau eines Imports: erst ansehen, Spalten zuordnen, dann übernehmen. Bis dahin ist nichts gespeichert. */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun CsvSeite(name: String, tabelle: Tabelle, bestand: Bestand, heute: String, zurueck: () -> Unit, uebernehmen: (Importplan) -> Unit) {
    val f = LocalFarben.current; val art = bestand.sammlung
    var spalten by remember(tabelle) { mutableStateOf(CsvImport.zuordnen(tabelle, art)) }; var gilt by remember { mutableStateOf(false) }; var offen by remember { mutableStateOf<Int?>(null) }; var alle by remember { mutableStateOf(false) }
    val anfangs = remember(tabelle) { spalten }
    val plan = remember(tabelle, bestand, spalten, gilt) { CsvImport.planen(tabelle, spalten, bestand, gilt, heute) }
    Kopf(tr("CSV-Import"), zurueck) { if (!plan.leer) Schild(tr("Übernehmen"), true, "csv-uebernehmen") { uebernehmen(plan) } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), Arrangement.spacedBy(10.dp)) {
        Schrift(tr("{0}: {1} Zeilen. Gespeichert wird erst mit „Übernehmen“.", name, tabelle.zeilen.size), farbe = f.leise)
        val wuensche = plan.neu.count { it.wunsch }
        Schrift(listOfNotNull(if (wuensche > 0) tr("{0} neu, davon {1} Wünsche", plan.neu.size, wuensche) else tr("{0} neu", plan.neu.size), tr("{0} mit Änderungen", plan.aenderungen.size), tr("{0} unverändert", plan.unveraendert),
            if (plan.ausgelassen.isEmpty()) null else tr("{0} ausgelassen", plan.ausgelassen.size)).joinToString("\n"), Modifier.testTag("csv-stand"), fett = true)
        Schrift(tr("Was schon in der App steht:"), farbe = f.leise)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Schild(tr("Nur Lücken füllen"), !gilt, "csv-luecken") { gilt = false }; Schild(tr("Tabelle gilt"), gilt, "csv-gilt") { gilt = true } }
        Schrift(if (gilt) tr("Abweichende Angaben werden überschrieben, das lässt sich nicht zurücknehmen. Leere Zellen löschen nichts.") else tr("Vorhandene Angaben bleiben, wie sie sind."), gross = 13, farbe = f.leise)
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

        if (!plan.leer) Linie()
        Teil(tr("Neu"), plan.neu.map { art.name(it) + art.personen(it).let { p -> if (p.isEmpty()) "" else ", " + p.joinToString(", ") } }, "csv-neu")
        Teil(tr("Änderungen"), plan.aenderungen.map { (e, w) -> art.name(e) + ": " + w.keys.joinToString(", ") { it.name } }, "csv-aenderungen")
    }
}

/** Die ersten Zeilen einer Liste; antippen zeigt den Rest. */
@Composable private fun Teil(titel: String, zeilen: List<String>, kennung: String) { if (zeilen.isEmpty()) return; var mehr by remember(kennung) { mutableStateOf(1) }; val zeigen = mehr * 50 - 42
    Column(Modifier.testTag(kennung), Arrangement.spacedBy(4.dp)) { Schrift("$titel (${zeilen.size})", fett = true); zeilen.take(zeigen).forEach { Schrift(it, gross = 14, zeilen = 3) }
        if (zeilen.size > zeigen) Schild(tr("{0} weitere", zeilen.size - zeigen), kennung = "$kennung-mehr") { mehr++ } } }
