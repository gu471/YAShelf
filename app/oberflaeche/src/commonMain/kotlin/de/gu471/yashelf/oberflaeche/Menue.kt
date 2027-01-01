package de.gu471.yashelf.oberflaeche

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*

/** Eine Zeile im Menü; [an]: diese Liste ist gerade offen. */
internal class Punkt(val text: String, val kennung: String, val an: Boolean = false, val klick: () -> Unit)
/** Abschnitt im Menü; ohne [titel] steht keine Überschrift darüber. */
internal class Abschnitt(val titel: String, val punkte: List<Punkt>)

/** Obere Leiste der Startseite: Menü, Name der App und, wenn es nicht die gewöhnliche ist, die offene Liste. */
@Composable internal fun Leiste(ansicht: String?, menue: () -> Unit) { val f = LocalFarben.current; val name = tr("Menü")
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        // etwas nach links gerückt, damit die Striche bündig mit dem Suchfeld stehen und die Fläche trotzdem groß genug zum Tippen ist
        Box(Modifier.offset(x = (-12).dp).size(48.dp).clip(RoundedCornerShape(24.dp)).clickable(onClick = menue).testTag("menue").semantics { contentDescription = name }, Alignment.Center) {
            Canvas(Modifier.size(24.dp, 18.dp)) { val h = 2.5.dp.toPx(); for (i in 0..2) drawRoundRect(f.text, Offset(0f, i * (size.height - h) / 2), Size(size.width, h), CornerRadius(h / 2)) } }
        Titel(); if (ansicht != null) Schrift(" · $ansicht", Modifier.weight(1f).testTag("ansicht"), 21, farbe = f.leise, zeilen = 1) } }

/** Schiebt sich von links über die Seite. Ein Tipp daneben oder die Zurück-Taste schließt es. */
@Composable internal fun Menue(offen: Boolean, abschnitte: List<Abschnitt>, zu: () -> Unit) { val f = LocalFarben.current
    if (offen) LocalGeraet.current.zurueckTaste(zu)
    AnimatedVisibility(offen, enter = fadeIn(), exit = fadeOut()) { Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .5f)).testTag("menue-daneben").clickable(remember { MutableInteractionSource() }, null, onClick = zu)) }
    AnimatedVisibility(offen, enter = slideInHorizontally { -it }, exit = slideOutHorizontally { -it }) {
        // der leere Klick hält Tipper auf freie Stellen davon ab, das Menü zu schließen
        Column(Modifier.fillMaxHeight().width(290.dp).background(f.grund).clickable(remember { MutableInteractionSource() }, null) {}.verticalScroll(rememberScrollState()).padding(12.dp, 16.dp).testTag("menue-liste")) {
            Row(Modifier.padding(start = 12.dp, bottom = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Logo(26); Schrift(APPNAME, gross = 21, fett = true) }
            abschnitte.filter { it.punkte.isNotEmpty() }.forEach { a ->
                if (a.titel.isNotEmpty()) { Box(Modifier.padding(vertical = 8.dp)) { Linie() }; Schrift(a.titel, Modifier.padding(12.dp, 4.dp), 13, true, f.leise) }
                a.punkte.forEach { p -> Box(Modifier.fillMaxWidth().testTag(p.kennung).clip(RoundedCornerShape(10.dp)).background(if (p.an) f.akzent else Color.Transparent).clickable { zu(); p.klick() }.padding(12.dp, 11.dp)) { Schrift(p.text, gross = 16, fett = p.an, farbe = if (p.an) f.aufAkzent else f.text, zeilen = 1) } } } } }
}
