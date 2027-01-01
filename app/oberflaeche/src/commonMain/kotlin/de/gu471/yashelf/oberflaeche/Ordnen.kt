package de.gu471.yashelf.oberflaeche

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*

/** Tags und Genres umbenennen, zusammenlegen, löschen. [anwenden]: Feld, bisheriger Name, neuer Name (null = löschen). */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun OrdnenSeite(bestand: Bestand, zurueck: () -> Unit, zeigen: (Feld, String) -> Unit, anwenden: (Feld, String, String?) -> Unit) {
    val art = bestand.sammlung; val f = LocalFarben.current; var feld by remember { mutableStateOf(Feld.TAGS) }; var offen by remember { mutableStateOf<String?>(null) }; val genre = feld == Feld.GENRES
    fun name(w: String) = if (genre) art.genreName(w) else w
    Kopf(if (Feld.GENRES in art.felder) tr("Tags und Genres") else tr("Tags"), zurueck)
    if (Feld.GENRES in art.felder) Row(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(8.dp)) { Schild(tr("Tags"), !genre, "ordnen-tags") { feld = Feld.TAGS; offen = null }; Schild(tr("Genres"), genre, "ordnen-genres") { feld = Feld.GENRES; offen = null } }
    val wer = remember(bestand, feld) { val m = HashMap<String, MutableList<Eintrag>>(); bestand.alle.forEach { e -> e.liste(feld).forEach { m.getOrPut(it) { ArrayList() }.add(e) } }; m }
    val werte = (if (genre) bestand.genres + wer.keys else wer.keys.toList()).distinct().sortedBy { sortierForm(name(it)) }
    if (werte.isEmpty()) Schrift(tr("Noch keine Tags."), farbe = f.leise)
    LazyColumn(Modifier.fillMaxSize().testTag("ordnen-liste"), contentPadding = PaddingValues(bottom = 24.dp)) { items(werte, { it }) { w -> val dran = wer[w].orEmpty(); val auf = offen == w
        Column(Modifier.fillMaxWidth().background(if (auf) f.flaeche else f.grund, RoundedCornerShape(if (auf) 12.dp else 0.dp)).padding(horizontal = if (auf) 12.dp else 0.dp)) {
            Row(Modifier.fillMaxWidth().testTag("ordnen-$w").clickable { offen = if (auf) null else w }.padding(vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Schrift(name(w), Modifier.weight(1f), fett = true); Schrift(if (dran.isEmpty()) tr("nicht benutzt") else tr("{0} {1}", dran.size, if (dran.size == 1) art.einzahl else art.mehrzahl), Modifier.testTag("dran-$w"), 14, farbe = f.leise) }
            if (auf) { var text by remember(w) { mutableStateOf(name(w)) }; var loeschen by remember(w) { mutableStateOf(false) }
                val neu = text.replace('\n', ' ').trim(); val ziel = werte.firstOrNull { it != w && sortierForm(name(it)) == sortierForm(neu) }; val anders = neu.isNotEmpty() && neu != name(w)
                Column(Modifier.padding(bottom = 12.dp), Arrangement.spacedBy(10.dp)) {
                    if (!loeschen) { Eingabezeile(text, "", "ordnen-name", Modifier.fillMaxWidth()) { text = it }
                        if (anders && ziel != null) Schrift(tr("„{0}“ gibt es schon. Beide werden zusammengelegt.", name(ziel)), Modifier.testTag("ordnen-hinweis"), 14, farbe = f.akzent)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (anders) Schild(if (ziel != null) tr("Zusammenlegen") else tr("Umbenennen"), true, "ordnen-umbenennen") { offen = null; anwenden(feld, w, ziel ?: neu) }
                            if (dran.isNotEmpty()) Schild(tr("Anzeigen"), kennung = "ordnen-zeigen") { zeigen(feld, w) }
                            Schild(tr("Löschen …"), kennung = "ordnen-loeschen") { loeschen = true } } }
                    else { Schrift(if (dran.isEmpty()) tr("Wird nirgends benutzt.") else tr("Achtung, noch benutzt ({0} {1}): {2}", dran.size, if (dran.size == 1) art.einzahl else art.mehrzahl, dran.take(5).joinToString(", ") { "„${art.name(it)}“" + if (it.wunsch) " (${tr("Wunsch")})" else "" } + if (dran.size > 5) " …" else ""),
                            Modifier.testTag("ordnen-hinweis"), 14, dran.isNotEmpty(), if (dran.isEmpty()) f.leise else f.akzent)
                        if (dran.isNotEmpty()) Schrift(if (genre) tr("Beim Löschen verlieren sie dieses Genre. Sonst ändert sich an ihnen nichts.") else tr("Beim Löschen verlieren sie diesen Tag. Sonst ändert sich an ihnen nichts."), gross = 14)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Schild(tr("Löschen"), true, "ordnen-loeschen-ja") { offen = null; anwenden(feld, w, null) }; Schild(tr("Abbrechen"), kennung = "ordnen-loeschen-nein") { loeschen = false } } } } } }
        if (!auf) Linie() } }
}
