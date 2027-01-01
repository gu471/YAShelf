package de.gu471.yashelf.oberflaeche

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*

/** Auf der Seite eines Eintrags: verleihen, Angaben berichtigen, zurückbekommen. Zurück heißt: beide Felder leeren. */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun Verleih(b: Eintrag, bestand: Bestand, heute: String, setzen: (Map<Feld, String>) -> Unit) {
    // Schließt sich von selbst, sobald gespeichert ist; scheitert das Speichern, bleibt die Eingabe stehen
    val f = LocalFarben.current; val da = b.verliehenAn; var auf by remember(b.id, da, b.verliehenAm) { mutableStateOf(false) }
    if (da.isEmpty() && !auf) { Schild(tr("Verleihen"), kennung = "verleihen") { auf = true }; return }
    Column(Modifier.fillMaxWidth().background(f.flaeche, RoundedCornerShape(12.dp)).padding(12.dp).testTag("verleih"), Arrangement.spacedBy(8.dp)) {
        if (da.isNotEmpty()) Schrift(if (b.verliehenAm.isEmpty()) tr("Verliehen an {0}", da) else tr("Verliehen an {0} seit {1}", da, datum(b.verliehenAm)), Modifier.testTag("verliehen-an"), fett = true)
        if (!auf) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Schild(tr("Ist zurück"), true, "zurueckbekommen") { setzen(mapOf(Feld.VERLIEHEN_AN to "", Feld.VERLIEHEN_AM to "")) }; Schild(tr("Ändern"), kennung = "verleih-aendern") { auf = true } }; return@Column }
        var name by remember { mutableStateOf(da) }; var tag by remember { mutableStateOf(datum(b.verliehenAm.ifEmpty { heute })) }; var fehler by remember { mutableStateOf<String?>(null) }
        val namen = bestand.eintraege.map { it.verliehenAn }.filter { it.isNotEmpty() }.distinct().sortedBy(::sortierForm)
        Schrift(tr("An wen?"), gross = 13, farbe = f.leise); Eingabezeile(name, tr("Name oder Kürzel"), "verleih-name", Modifier.widthIn(max = 420.dp)) { name = it; fehler = null }
        if (namen.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { namen.forEach { n -> Schild(n, n == name, "verleih-an-$n") { name = n; fehler = null } } }
        Schrift(tr("Seit wann?"), gross = 13, farbe = f.leise); Eingabezeile(tag, datum(heute), "verleih-tag", Modifier.widthIn(max = 160.dp)) { tag = it; fehler = null }
        fehler?.let { Schrift(it, Modifier.testTag("verleih-fehler"), fett = true, farbe = f.akzent) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Schild(tr("Speichern"), name.isNotBlank(), "verleih-speichern") { val n = name.replace('\n', ' ').trim(); val am = datumLesen(tag)
                if (n.isEmpty()) fehler = tr("Bitte einen Namen eintragen.") else if (am == null) fehler = tr("Bitte ein Datum wie {0} eintragen.", datum(heute))
                else { val neu = mapOf(Feld.VERLIEHEN_AN to (namen.firstOrNull { sortierForm(it) == sortierForm(n) && it != da } ?: n), Feld.VERLIEHEN_AM to am); if (neu.all { (k, w) -> b[k] == w }) auf = false else setzen(neu) } }
            Schild(tr("Abbrechen"), kennung = "verleih-abbrechen") { auf = false } }
    }
}
