package de.gu471.yashelf.oberflaeche

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*

/** Zählt hoch, wenn eine andere Sprache gewählt ist. [tr] merkt Compose nicht, deshalb baut [Thema] dann alles neu auf. */
object Sprachwahl { var stand by mutableStateOf(0) }

/** Sprache der Oberfläche, je Gerät. Jede Sprache steht in ihren eigenen Worten da, damit man auch aus einer fremden zurückfindet. */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun SprachSeite(quelle: Quelle, zurueck: () -> Unit) { var fehler by remember { mutableStateOf<String?>(null) }; val jetzt = quelle.sprache
    fun nimm(k: String?) { if (k == jetzt) return; fehler = quelle.spracheSetzen(k); if (fehler == null) Sprachwahl.stand++ }
    Kopf(tr("Sprache (Language)"), zurueck)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Schild(tr("Wie das Gerät"), jetzt == null, "sprache-geraet") { nimm(null) }
            (listOf("de") + UEBERSETZUNGEN.keys).forEach { k -> Schild(Sprache.name(k), jetzt == k, "sprache-$k") { nimm(k) } } }
        Schrift(tr("Gilt nur auf diesem Gerät. Titel, Tags und andere Eingaben bleiben, wie sie sind."), gross = 14, farbe = LocalFarben.current.leise)
        fehler?.let { Schrift(tr("Nicht gespeichert: {0}", it), fett = true, farbe = LocalFarben.current.akzent) } }
}
