package de.gu471.yashelf.oberflaeche

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*

/** Auswahl für „Mehrere ändern“. Lebt länger als die Seite: Wer aus Versehen zurückgeht, verliert das Gescannte nicht. */
internal class Sammellauf(art: Sammlung) {
    val stapel = Stapel(lesen = art::nummerLesen); val start = kotlin.time.TimeSource.Monotonic.markNow(); val gewaehlt = mutableStateListOf<String>()
    /** Was die Liste beim Öffnen zeigte, also schon gefiltert. */
    var zurWahl by mutableStateOf(emptyList<String>())
    /** Was alles gelten soll; [fertig]: jetzt werden die Stücke ausgesucht. */
    var handgriffe by mutableStateOf(emptyList<Handgriff>()); var fertig by mutableStateOf(false)
    /** Gerade offene Auswahl eines Tags oder Genres und der dort getippte Text. */
    var feld by mutableStateOf<Feld?>(null); var dazu by mutableStateOf(true); var text by mutableStateOf("")
    var scannt by mutableStateOf(true); var meldung by mutableStateOf("")
    fun nehmen(h: Handgriff) { handgriffe = handgriffe.mit(h); feld = null; text = "" }
    fun leeren() { gewaehlt.clear(); meldung = ""; handgriffe = emptyList(); fertig = false; feld = null; text = "" }
}

/** Erst sagen, was gelten soll, dann die Stücke scannen oder ankreuzen. Gespeichert wird mit einem Knopf, in einem Zug. */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun VieleSeite(lauf: Sammellauf, bestand: Bestand, zurueck: () -> Unit, anwenden: (List<Pair<Eintrag, Map<Feld, String>>>) -> Unit) {
    val art = bestand.sammlung; val f = LocalFarben.current; val geraet = LocalGeraet.current; val waehlt = !lauf.fertig || lauf.handgriffe.isEmpty()
    val gewaehlt = lauf.gewaehlt.mapNotNull(bestand::eintrag); val aenderungen = if (waehlt) emptyList() else gewaehlt.map { it to lauf.handgriffe.auf(it) }.filter { it.second.isNotEmpty() }
    Kopf(tr("Mehrere ändern"), zurueck)
    fun name(feld: Feld, dazu: Boolean) = when (feld) { Feld.TAGS -> if (dazu) tr("Tag dazu") else tr("Tag weg"); Feld.GENRES -> if (dazu) tr("Genre dazu") else tr("Genre weg"); else -> art.zustand!!.let { if (dazu) it.ja else it.nein } }
    fun zeigen(feld: Feld, w: String) = if (feld == Feld.GENRES) art.genreName(w) else w
    fun name(h: Handgriff) = name(h.feld, h.dazu) + if (h.wert.isEmpty()) "" else ": " + zeigen(h.feld, h.wert)
    if (waehlt) {
        Schrift(tr("Was soll gelten? Auch mehreres zusammen."), Modifier.padding(bottom = 10.dp), fett = true)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { for (x in listOfNotNull(Feld.TAGS, Feld.GENRES.takeIf { it in art.felder }, art.zustand?.feld)) for (dazu in listOf(true, false))
            Schild(name(x, dazu), if (x.art == Art.LISTE) lauf.feld == x && lauf.dazu == dazu else lauf.handgriffe.any { it.feld == x && it.dazu == dazu }, "viele-$x-${if (dazu) "dazu" else "weg"}") {
                if (x.art == Art.LISTE) { if (lauf.feld == x && lauf.dazu == dazu) lauf.feld = null else { lauf.feld = x; lauf.dazu = dazu }; lauf.text = "" }
                else if (lauf.handgriffe.any { it.feld == x && it.dazu == dazu }) lauf.handgriffe = lauf.handgriffe.filter { it.feld != x } else lauf.handgriffe = lauf.handgriffe.mit(Handgriff(x, dazu)) } }
        val feld = lauf.feld; val werte = if (feld == null) emptyList() else if (feld == Feld.GENRES && lauf.dazu) bestand.genres else bestand.alle.filter { lauf.dazu || it.id in lauf.zurWahl || it.id in lauf.gewaehlt }.flatMap { it.liste(feld) }.distinct().sortedBy(::sortierForm)
        // vorhandene Schreibweise gilt: „regal 3“ meint „Regal 3“
        fun getippt() { if (feld != null && lauf.text.isNotBlank()) lauf.nehmen(Handgriff(feld, lauf.dazu, werte.firstOrNull { sortierForm(zeigen(feld, it)) == sortierForm(lauf.text) } ?: lauf.text.trim())) }
        if (lauf.handgriffe.isNotEmpty() || lauf.text.isNotBlank()) Row(Modifier.fillMaxWidth().padding(top = 14.dp).background(f.flaeche, RoundedCornerShape(12.dp)).padding(12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            FlowRow(Modifier.weight(1f).testTag("viele-gewaehlt"), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { lauf.handgriffe.forEach { h -> Schild(name(h) + " ✕", kennung = "viele-ohne-${h.feld}-${h.wert}") { lauf.handgriffe = lauf.handgriffe - h } } }
            Schild(tr("Weiter"), true, "viele-weiter") { getippt(); lauf.feld = null; lauf.fertig = true } }
        if (feld != null) {
            if (lauf.dazu) Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Eingabezeile(lauf.text, if (feld == Feld.TAGS) tr("Neuer Tag, z. B. Regal 3") else tr("Neues Genre"), "viele-wert", Modifier.weight(1f)) { lauf.text = it }
                if (lauf.text.isNotBlank()) Schild(tr("Dazu"), kennung = "viele-wert-dazu") { getippt() } }
            if (werte.isEmpty() && !lauf.dazu) Schrift(tr("Hier gibt es nichts wegzunehmen."), Modifier.padding(top = 14.dp), farbe = f.leise)
            FlowRow(Modifier.padding(top = 14.dp, bottom = 24.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { werte.filter { lauf.text.isBlank() || sortierForm(lauf.text) in sortierForm(zeigen(feld, it)) }.forEach { w -> Schild(zeigen(feld, w), kennung = "viele-wert-$w") { lauf.nehmen(Handgriff(feld, lauf.dazu, w)) } } } }
        return
    }
    val kamera = geraet.scanner != null; val scannt = kamera && lauf.scannt
    FlowRow(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        Schild(lauf.handgriffe.joinToString(", ") { name(it) } + " ✎", kennung = "viele-was") { lauf.fertig = false }
        if (kamera) { Schild(tr("Scannen"), scannt, "viele-scannen") { lauf.scannt = true }; Schild(tr("Liste"), !scannt, "viele-ankreuzen") { lauf.scannt = false } } }
    if (scannt) Nummernkamera(art) { code -> lauf.stapel.gesehen(code, lauf.start.elapsedNow().inWholeMilliseconds) { false }?.let { (nr, _) ->
        val e = bestand.alle.firstOrNull { art.nummer(it) == nr }; val neu = e != null && !e.wunsch && e.id !in lauf.gewaehlt; if (e != null && !e.wunsch) { lauf.gewaehlt.remove(e.id); lauf.gewaehlt.add(0, e.id) }; geraet.rueckmeldung(neu)
        lauf.meldung = if (e == null) tr("Nicht in der App: {0}", nr) else if (e.wunsch) tr("Steht auf deiner Wunschliste: {0}", art.name(e)) else if (neu) tr("Dazu: {0}", art.name(e)) else tr("Schon ausgewählt: {0}", art.name(e)) } }
    if (scannt) Schrift(lauf.meldung.ifEmpty { tr("Ein Stück nach dem anderen vor die Kamera halten. Antippen nimmt es wieder heraus.") }, Modifier.padding(top = 10.dp).testTag("viele-meldung"), farbe = if (lauf.meldung.isEmpty()) f.leise else f.akzent, zeilen = 2)
    Row(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Schrift(tr("{0} ausgewählt", gewaehlt.size) + if (gewaehlt.size > aenderungen.size) ", " + tr("bei {0} ist es schon so", gewaehlt.size - aenderungen.size) else "", Modifier.weight(1f).testTag("viele-anzahl"), fett = true)
        if (aenderungen.isNotEmpty()) Schild(tr("Auf {0} anwenden", aenderungen.size), true, "viele-anwenden") { anwenden(aenderungen) } }
    if (!scannt) Row(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(8.dp)) { Schild(tr("Alle {0}", lauf.zurWahl.size), kennung = "viele-alle") { lauf.gewaehlt.addAll(lauf.zurWahl - lauf.gewaehlt.toSet()) }
        Schild(tr("Keine"), kennung = "viele-keine") { lauf.gewaehlt.clear(); lauf.meldung = "" } }
    Linie()
    // Beim Ankreuzen auch zeigen, was gescannt wurde und nicht in der gefilterten Liste steht
    val zeilen = if (scannt) gewaehlt else gewaehlt.filter { it.id !in lauf.zurWahl } + lauf.zurWahl.mapNotNull(bestand::eintrag)
    // Das zuletzt Gescannte steht oben; ohne das hielte die Liste an der bisherigen Stelle fest
    val stand = rememberLazyListState(); LaunchedEffect(scannt, lauf.gewaehlt.firstOrNull()) { if (scannt && zeilen.isNotEmpty()) stand.scrollToItem(0) }
    LazyColumn(Modifier.fillMaxSize().testTag("viele-liste"), stand) { items(zeilen, { it.id }) { e -> val an = e.id in lauf.gewaehlt
        Row(Modifier.fillMaxWidth().testTag("viele-${e.id}").clickable { if (an) lauf.gewaehlt.remove(e.id) else lauf.gewaehlt.add(0, e.id) }.padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Schrift(if (an) "✓" else "", Modifier.width(18.dp), 18, true, f.akzent); Cover(e.cover, e.titel, 34.dp)
            Column(Modifier.weight(1f)) { Schrift(art.name(e), fett = an, zeilen = 2); art.personen(e).joinToString(", ").let { if (it.isNotEmpty()) Schrift(it, gross = 13, farbe = f.leise, zeilen = 1) } } }
        Linie() } }
}

/** Gelöschtes zurückholen und die letzte große Änderung zurücknehmen. */
@Composable internal fun PapierkorbSeite(bestand: Bestand, letzte: Letzte?, zurueck: () -> Unit, rueckgaengig: () -> Unit, holen: (String) -> Unit) {
    val art = bestand.sammlung; val f = LocalFarben.current; var frage by remember(letzte) { mutableStateOf(false) }
    Kopf(tr("Papierkorb"), zurueck)
    LazyColumn(Modifier.fillMaxSize().testTag("papierkorb"), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        if (letzte != null) item { Column(Modifier.fillMaxWidth().background(f.flaeche, RoundedCornerShape(12.dp)).padding(12.dp), Arrangement.spacedBy(8.dp)) {
            Schrift(if (letzte.art == "import") tr("Letzter Import, {0}", datum(letzte.tag)) else tr("Zuletzt mehrere geändert, {0}", datum(letzte.tag)), fett = true)
            Schrift(tr("{0} neu, {1} geändert", letzte.neu, letzte.geaendert), Modifier.testTag("letzte"))
            Schrift(tr("Zurücknehmen stellt die alten Angaben wieder her. Was du danach selbst geändert hast, bleibt.") + if (letzte.neu > 0) " " + tr("Neue Einträge kommen in den Papierkorb.") else "", gross = 13, farbe = f.leise)
            if (!frage) Schild(tr("Zurücknehmen …"), kennung = "rueckgaengig") { frage = true }
            else Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Schrift(tr("Wirklich zurücknehmen?")); Schild(tr("Ja"), true, "rueckgaengig-ja", rueckgaengig); Schild(tr("Nein"), kennung = "rueckgaengig-nein") { frage = false } } } }
        item { Schrift(if (bestand.geloescht.isEmpty()) tr("Nichts gelöscht.") else tr("Gelöscht, das Neueste zuerst. Es bleibt in den Dateien und lässt sich zurückholen."), farbe = f.leise) }
        items(bestand.geloescht, { it.id }) { e -> val nummerDa = art.nummer(e).isNotEmpty() && bestand.alle.any { art.nummer(it) == art.nummer(e) }
            Row(Modifier.fillMaxWidth().testTag("geloescht-${e.id}"), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Cover(e.cover, e.titel, 34.dp)
                Column(Modifier.weight(1f)) { Schrift(art.name(e), zeilen = 2); art.personen(e).joinToString(", ").let { if (it.isNotEmpty()) Schrift(it, gross = 13, farbe = f.leise, zeilen = 1) }
                    if (nummerDa || Liste.andereAusgabe(bestand.alle, e, art) != null) Schrift(tr("Steht noch einmal in der App, zum Beispiel nach dem Zusammenführen."), gross = 13, farbe = f.leise) }
                if (!nummerDa) Schild(tr("Zurückholen"), kennung = "holen-${e.id}") { holen(e.id) } } }
    }
}
