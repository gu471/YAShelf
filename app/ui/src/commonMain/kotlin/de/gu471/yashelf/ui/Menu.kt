package de.gu471.yashelf.ui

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

/** One line in the menu; [enabled]: this list is currently open. */
internal class MenuEntry(val text: String, val key: String, val enabled: Boolean = false, val onTap: () -> Unit)
/** Section in the menu; without [title] there is no heading above it. */
internal class MenuSection(val title: String, val points: List<MenuEntry>)

/** Top bar of the start page: menu, name of the app and, if it is not the usual one, the open list. */
@Composable internal fun TopBar(viewTitle: String?, onMenu: () -> Unit) { val f = LocalPalette.current; val name = tr("Menü")
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        // moved a bit to the left so that the lines are flush with the search field and the area is still big enough to tap
        Box(Modifier.offset(x = (-12).dp).size(48.dp).clip(RoundedCornerShape(24.dp)).clickable(onClick = onMenu).testTag("menue").semantics { contentDescription = name }, Alignment.Center) {
            Canvas(Modifier.size(24.dp, 18.dp)) { val h = 2.5.dp.toPx(); for (i in 0..2) drawRoundRect(f.text, Offset(0f, i * (size.height - h) / 2), Size(size.width, h), CornerRadius(h / 2)) } }
        TitleParts(); if (viewTitle != null) Label(" · $viewTitle", Modifier.weight(1f).testTag("ansicht"), 21, tint = f.muted, rows = 1) } }

/** Slides over the page from the left. A tap next to it or the back button closes it. */
@Composable internal fun Menu(opened: Boolean, menuSections: List<MenuSection>, close: () -> Unit) { val f = LocalPalette.current
    if (opened) LocalDevice.current.backHandler(close)
    AnimatedVisibility(opened, enter = fadeIn(), exit = fadeOut()) { Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .5f)).testTag("menue-daneben").clickable(remember { MutableInteractionSource() }, null, onClick = close)) }
    AnimatedVisibility(opened, enter = slideInHorizontally { -it }, exit = slideOutHorizontally { -it }) {
        // the empty click keeps taps on free space from closing the menu
        Column(Modifier.fillMaxHeight().width(290.dp).background(f.background).clickable(remember { MutableInteractionSource() }, null) {}.verticalScroll(rememberScrollState()).padding(12.dp, 16.dp).testTag("menue-liste")) {
            Row(Modifier.padding(start = 12.dp, bottom = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Logo(26); Label(APP_NAME, large = 21, isBold = true) }
            menuSections.filter { it.points.isNotEmpty() }.forEach { a ->
                if (a.title.isNotEmpty()) { Box(Modifier.padding(vertical = 8.dp)) { EdgeLine() }; Label(a.title, Modifier.padding(12.dp, 4.dp), 13, true, f.muted) }
                a.points.forEach { p -> Box(Modifier.fillMaxWidth().testTag(p.key).clip(RoundedCornerShape(10.dp)).background(if (p.enabled) f.accent else Color.Transparent).clickable { close(); p.onTap() }.padding(12.dp, 11.dp)) { Label(p.text, large = 16, isBold = p.enabled, tint = if (p.enabled) f.onAccent else f.text, rows = 1) } } } } }
}
