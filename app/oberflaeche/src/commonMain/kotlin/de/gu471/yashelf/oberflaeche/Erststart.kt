package de.gu471.yashelf.oberflaeche

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*
import kotlinx.coroutines.launch

/** Wo Bücher und Cover auf dem Rechner liegen. */
interface Datenort {
    val ordner: String
    /** Über YASHELF_DATEN vorgegeben, in der App nicht änderbar. */
    val fest: Boolean
    /** Auswahlfenster; Abbrechen meldet nichts. */
    fun waehlen(anfang: String, fertig: (String) -> Unit)
    /** Der Ordner, der es wirklich wird, und ob dort schon Bücher liegen; oder eine Fehlermeldung. */
    fun pruefen(eingabe: String): Result<Pair<String, Boolean>>
    /** Kopiert das Vorhandene dorthin und öffnet die Sammlung dort. Fehlertext oder null. */
    suspend fun wechseln(eingabe: String): String?
}

/** Was es Neues gibt und wie weit es ist. */
sealed interface Updatestand {
    data object Ruhe : Updatestand
    data object Sucht : Updatestand
    data object Aktuell : Updatestand
    data class Neu(val version: String, val text: List<String>) : Updatestand
    data class Laedt(val version: String, val prozent: Int) : Updatestand
    /** Geladen und geprüft. [hinweis]: wie es weitergeht; [jetzt]: lässt sich auf Knopfdruck installieren. */
    data class Bereit(val version: String, val hinweis: String, val jetzt: Boolean) : Updatestand
    data class Fehler(val text: String) : Updatestand
}

/** Updates fertiger Programme. Selbst gebaute haben keine. */
interface Updates {
    /** null = noch nicht gefragt. */
    val suchen: Boolean?
    val installieren: Boolean
    /** false: Die App darf nur melden und laden (deb-Paket). */
    val kannInstallieren: Boolean
    val stand: Updatestand
    fun einstellen(suchen: Boolean, installieren: Boolean): String?
    /** Ohne [vonHand] höchstens einmal am Tag und nur, wenn eingeschaltet. Lädt auch gleich, wenn automatisch installiert werden soll. */
    suspend fun pruefen(vonHand: Boolean)
    suspend fun laden()
    fun einspielen()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun JaNein(ja: Boolean?, kennung: String, setzen: (Boolean) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Schild(tr("Ja"), ja == true, "$kennung-ja") { setzen(true) }; Schild(tr("Nein"), ja == false, "$kennung-nein") { setzen(false) } }

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Ordnerwahl(ort: Datenort, wert: String, aendern: (String) -> Unit) { val f = LocalFarben.current
    Eingabezeile(wert, tr("Ordner"), "ordner", Modifier.fillMaxWidth(), aendern = aendern)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Schild(tr("Ordner wählen"), kennung = "ordner-waehlen") { ort.waehlen(wert, aendern) } }
    ort.pruefen(wert).onSuccess { (ziel, da) -> Schrift(if (da) tr("Hier liegen schon Bücher, sie werden geöffnet: {0}", ziel) else tr("Bücher und Cover kommen nach: {0}", ziel), Modifier.testTag("ordner-ziel"), 14, farbe = f.leise) }
        .onFailure { Schrift(it.message.orEmpty(), Modifier.testTag("ordner-fehler"), 14, true, f.akzent) } }

@Composable private fun Updatefragen(u: Updates, suchen: Boolean?, installieren: Boolean?, setzen: (Boolean?, Boolean?) -> Unit) { val f = LocalFarben.current
    Schrift(tr("Nach Updates suchen?"), fett = true); Schrift(tr("Die App fragt dann höchstens einmal am Tag bei GitLab nach einer neuen Version. Über dich oder deine Bücher wird dabei nichts gesendet, GitLab sieht wie jede Webseite deine Internetadresse."), gross = 14, farbe = f.leise)
    JaNein(suchen, "suchen") { setzen(it, if (it) installieren else false) }
    if (suchen == true && u.kannInstallieren) { Schrift(tr("Updates automatisch installieren?"), fett = true); Schrift(tr("Sonst zeigt die App nur, dass es etwas Neues gibt, und wartet auf dich."), gross = 14, farbe = f.leise)
        JaNein(installieren, "installieren") { setzen(suchen, it) } } }

/** Fragen vor dem ersten Öffnen. [ort] oder [updates] null = danach wird nicht gefragt. [fehlt]: der eingestellte Ordner ist gerade nicht da. */
@Composable fun Erststart(ort: Datenort?, updates: Updates?, fehlt: Boolean = false, nochmal: () -> Unit = {}, fertig: () -> Unit) { val f = LocalFarben.current; val ablauf = rememberCoroutineScope()
    var ordner by remember { mutableStateOf(ort?.ordner.orEmpty()) }; var suchen by remember { mutableStateOf<Boolean?>(null) }; var installieren by remember { mutableStateOf<Boolean?>(null) }
    var fehler by remember { mutableStateOf<String?>(null) }; var laeuft by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(f.grund).verticalScroll(rememberScrollState()).widthIn(max = 700.dp).padding(20.dp, 24.dp), Arrangement.spacedBy(12.dp)) {
        Schrift(if (fehlt) tr("Ordner nicht gefunden") else tr("Willkommen bei YAShelf"), gross = 24, fett = true)
        if (fehlt) { Schrift(tr("Deine Bücher liegen laut Einstellung hier, der Ordner ist aber gerade nicht da: {0}", ort?.ordner.orEmpty()), Modifier.testTag("ordner-fehlt")); Schrift(tr("Liegt er auf einem anderen Laufwerk, schließe es an. Oder wähle unten einen anderen Ordner."), farbe = f.leise)
            Row { Schild(tr("Noch einmal nachsehen"), true, "nochmal", nochmal) }; Linie() }
        if (ort != null) { Schrift(tr("Wo sollen deine Bücher liegen?"), fett = true); Schrift(tr("Ein Ordner, den ein anderes Programm zwischen deinen Rechnern abgleicht, geht auch. Später änderbar in den Einstellungen."), gross = 14, farbe = f.leise); Ordnerwahl(ort, ordner) { ordner = it; fehler = null } }
        if (ort != null && updates != null) Linie()
        if (updates != null) Updatefragen(updates, suchen, installieren) { s, i -> suchen = s; installieren = i }
        fehler?.let { Schrift(it, Modifier.testTag("erststart-fehler"), fett = true, farbe = f.akzent) }
        val offen = updates != null && (suchen == null || suchen == true && updates.kannInstallieren && installieren == null)
        if (offen) Schrift(tr("Bitte noch Ja oder Nein wählen. Auch das lässt sich später ändern."), gross = 14, farbe = f.leise)
        // denselben fehlenden Ordner leer anzulegen, sähe aus, als wären alle Bücher weg
        else if (fehlt && ort != null && ordner.trim() == ort.ordner) {} else Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) { Schild(if (laeuft) tr("Einen Moment …") else tr("Los geht's"), true, "erststart-fertig") { if (!laeuft) { laeuft = true; ablauf.launch {
            fehler = ort?.wechseln(ordner) ?: updates?.einstellen(suchen == true, installieren == true); laeuft = false; if (fehler == null) fertig() } } } } }
}

@Composable internal fun DatenortSeite(ort: Datenort, zurueck: () -> Unit) { val f = LocalFarben.current; val ablauf = rememberCoroutineScope(); var neu by remember { mutableStateOf<String?>(null) }; var fehler by remember { mutableStateOf<String?>(null) }; var laeuft by remember { mutableStateOf(false) }
    Kopf(tr("Datenordner"), zurueck)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).widthIn(max = 700.dp).padding(bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
        Schrift(tr("Bücher und Cover liegen hier:")); Schrift(ort.ordner, Modifier.testTag("ordner-jetzt"), fett = true)
        if (ort.fest) Schrift(tr("Vorgegeben durch die Umgebungsvariable YASHELF_DATEN, deshalb hier nicht änderbar."), gross = 14, farbe = f.leise)
        else if (neu == null) Row { Schild(tr("Anderen Ordner nehmen"), kennung = "ordner-aendern") { neu = ort.ordner } }
        else { Linie(); Ordnerwahl(ort, neu!!) { neu = it; fehler = null }
            Schrift(tr("Alles wird dorthin kopiert. Der alte Ordner bleibt, wie er ist, und kann danach weg."), gross = 14, farbe = f.leise); fehler?.let { Schrift(it, Modifier.testTag("ordner-wechselfehler"), fett = true, farbe = f.akzent) }
            Row { Schild(if (laeuft) tr("Einen Moment …") else tr("Kopieren und wechseln"), true, "ordner-wechseln") { if (!laeuft) { laeuft = true; ablauf.launch { fehler = ort.wechseln(neu!!); laeuft = false; if (fehler == null) neu = null } } } } } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun UpdateSeite(u: Updates, zurueck: () -> Unit) { val f = LocalFarben.current; val ablauf = rememberCoroutineScope(); var fehler by remember { mutableStateOf<String?>(null) }
    Kopf(tr("Updates"), zurueck)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).widthIn(max = 700.dp).padding(bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
        Schrift(tr("Installiert ist Version {0}.", VERSION)); val s = u.stand
        Schrift(when (s) { Updatestand.Ruhe -> ""; Updatestand.Sucht -> tr("Sucht …"); Updatestand.Aktuell -> tr("Das ist die neueste."); is Updatestand.Neu -> tr("Neu: Version {0}", s.version); is Updatestand.Laedt -> tr("Lädt Version {0}: {1} %", s.version, s.prozent)
            is Updatestand.Bereit -> tr("Version {0} ist geladen und geprüft.", s.version) + " " + s.hinweis; is Updatestand.Fehler -> s.text }, Modifier.testTag("update-stand"), fett = true, farbe = f.akzent)
        if (s is Updatestand.Neu) s.text.forEach { Schrift("• $it", gross = 14) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { when { s is Updatestand.Neu -> Schild(if (u.kannInstallieren) tr("Laden und installieren") else tr("Herunterladen"), true, "update-laden") { ablauf.launch { u.laden(); (u.stand as? Updatestand.Bereit)?.let { if (it.jetzt) u.einspielen() } } }
            s is Updatestand.Bereit && s.jetzt -> Schild(tr("Jetzt installieren"), true, "update-jetzt", u::einspielen); s is Updatestand.Bereit || s is Updatestand.Laedt || s == Updatestand.Sucht -> {}; else -> Schild(tr("Jetzt suchen"), true, "update-suchen") { ablauf.launch { u.pruefen(true) } } } }
        Linie(); Updatefragen(u, u.suchen, u.installieren) { a, b -> fehler = u.einstellen(a == true, b == true) }
        fehler?.let { Schrift(tr("Nicht gespeichert: {0}", it), fett = true, farbe = f.akzent) } }
}

/** Zeile auf der Startseite, wenn es etwas zu tun gibt. */
@Composable internal fun Updatehinweis(u: Updates, oeffnen: () -> Unit) { val f = LocalFarben.current; val text = when (val s = u.stand) { is Updatestand.Neu -> tr("Neu: Version {0}", s.version); is Updatestand.Bereit -> tr("Version {0} ist geladen und geprüft.", s.version); else -> return }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp).background(f.flaeche, RoundedCornerShape(12.dp)).padding(12.dp).testTag("updatehinweis"), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Schrift(text, Modifier.weight(1f), 14); Schild(tr("Ansehen"), kennung = "update-ansehen", klick = oeffnen) } }
