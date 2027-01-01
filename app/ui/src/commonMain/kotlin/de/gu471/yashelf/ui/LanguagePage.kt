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
@Composable internal fun LanguagePage(source: Source, back: () -> Unit) { var errorText by remember { mutableStateOf<String?>(null) }; val current = source.language
    fun takeInput(k: String?) { if (k == current) return; errorText = source.setLanguage(k); if (errorText == null) LanguageChoice.state++ }
    Header(tr("Interface language"), back)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Chip(tr("Same as device"), current == null, "language-device") { takeInput(null) }
            Language.all.forEach { k -> Chip(Language.name(k), current == k, "language-$k") { takeInput(k) } } }
        Label(tr("Applies to this device only. Titles, tags and other entries stay as they are."), large = 14, tint = LocalPalette.current.muted)
        errorText?.let { Label(tr("Not saved: {0}", it), isBold = true, tint = LocalPalette.current.accent) } }
}
