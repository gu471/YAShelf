package de.gu471.yashelf.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*

/** Counts up when another language is chosen. Compose does not notice [tr], so [AppTheme] then rebuilds everything. */
object LanguageChoice { var state by mutableStateOf(0) }

/** UI language, per device. Each language is listed in its own words, so that you can find your way back from a foreign one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun LanguagePage(source: Source, back: () -> Unit) { var errorText by remember { mutableStateOf<String?>(null) }; val nowTime = source.language
    fun takeInput(k: String?) { if (k == nowTime) return; errorText = source.setLanguage(k); if (errorText == null) LanguageChoice.state++ }
    Header(tr("Sprache (Language)"), back)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Chip(tr("Wie das Gerät"), nowTime == null, "sprache-geraet") { takeInput(null) }
            (listOf("de") + TRANSLATIONS.keys).forEach { k -> Chip(Language.name(k), nowTime == k, "sprache-$k") { takeInput(k) } } }
        Label(tr("Gilt nur auf diesem Gerät. Titel, Tags und andere Eingaben bleiben, wie sie sind."), large = 14, tint = LocalPalette.current.muted)
        errorText?.let { Label(tr("Nicht gespeichert: {0}", it), isBold = true, tint = LocalPalette.current.accent) } }
}
