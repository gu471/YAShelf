package de.gu471.yashelf.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*

private const val PROJECT_PAGE = "https://github.com/gu471/YAShelf"

/** Version, origin and the licenses of the libraries, whose texts a prebuilt program has to ship with. */
@Composable internal fun AboutPage(back: () -> Unit, license: (String) -> Unit) { val f = LocalPalette.current; val network = LocalUriHandler.current
    Header(tr("About YAShelf"), back)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), Arrangement.spacedBy(10.dp)) {
        Label(tr("Version {0}", VERSION), Modifier.testTag("version"), 18, true)
        Label(tr("Free software under the GNU General Public License, version 3, without any warranty. The source code is on the project page."))
        Label(PROJECT_PAGE, Modifier.clickable { runCatching { network.openUri(PROJECT_PAGE) } }.testTag("project-page"), tint = f.accent)
        EdgeLine()
        Label(tr("Included libraries"), isBold = true); Label(tr("Tap to read the licence."), large = 14, tint = f.muted)
        COMPONENTS.forEach { b -> Column(Modifier.fillMaxWidth().clickable { license(b.file) }.padding(vertical = 4.dp).testTag("part-${b.name}")) {
            Label(b.name); Label(b.license + when (b.platform) { "phone" -> " · " + tr("phone only"); "computer" -> " · " + tr("PC only"); else -> "" }, large = 13, tint = f.muted) } } }
}

@Composable internal fun LicensePage(file: String, back: () -> Unit) { Header(file.removeSuffix(".txt"), back)
    // in paragraphs, so that long texts are not measured as one single block
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp).testTag("license-text"), Arrangement.spacedBy(8.dp)) { licenseText(file).split(Regex("\n\\s*\n")).filter { it.isNotBlank() }.forEach { Label(it.trim('\n'), large = 13) } } }
