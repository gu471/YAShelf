package de.gu471.yashelf.oberflaeche

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*

private const val PROJEKTSEITE = "https://gitlab.com/gu471/YAShelf"

/** Version, Herkunft und die Lizenzen der Bibliotheken, deren Texte ein fertiges Programm mitbringen muss. */
@Composable internal fun UeberSeite(zurueck: () -> Unit, lizenz: (String) -> Unit) { val f = LocalFarben.current; val netz = LocalUriHandler.current
    Kopf(tr("Über YAShelf"), zurueck)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), Arrangement.spacedBy(10.dp)) {
        Schrift(tr("Version {0}", VERSION), Modifier.testTag("version"), 18, true)
        Schrift(tr("Freie Software unter der GNU General Public License, Version 3, ohne jede Gewährleistung. Den Quelltext gibt es auf der Projektseite."))
        Schrift(PROJEKTSEITE, Modifier.clickable { runCatching { netz.openUri(PROJEKTSEITE) } }.testTag("projektseite"), farbe = f.akzent)
        Linie()
        Schrift(tr("Enthaltene Bibliotheken"), fett = true); Schrift(tr("Antippen zeigt den Lizenztext."), gross = 14, farbe = f.leise)
        BESTANDTEILE.forEach { b -> Column(Modifier.fillMaxWidth().clickable { lizenz(b.datei) }.padding(vertical = 4.dp).testTag("teil-${b.name}")) {
            Schrift(b.name); Schrift(b.lizenz + when (b.wo) { "handy" -> " · " + tr("nur Handy"); "rechner" -> " · " + tr("nur Rechner"); else -> "" }, gross = 13, farbe = f.leise) } } }
}

@Composable internal fun LizenzSeite(datei: String, zurueck: () -> Unit) { Kopf(datei.removeSuffix(".txt"), zurueck)
    // in Absätzen, damit lange Texte nicht als ein einziger Block gemessen werden
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp).testTag("lizenztext"), Arrangement.spacedBy(8.dp)) { lizenztext(datei).split(Regex("\n\\s*\n")).filter { it.isNotBlank() }.forEach { Schrift(it.trim('\n'), gross = 13) } } }
