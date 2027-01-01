package de.gu471.yashelf.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.decodeToImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class Palette(val background: Color, val surface: Color, val text: Color, val muted: Color, val edgeLine: Color, val accent: Color, val onAccent: Color)
val LIGHT = Palette(Color(0xFFF7F5F1), Color.White, Color(0xFF1F2328), Color(0xFF5E6670), Color(0xFFDAD6CE), Color(0xFF1F5F8B), Color.White)
val DARK = Palette(Color(0xFF16181B), Color(0xFF202327), Color(0xFFECEAE6), Color(0xFFA5ACB4), Color(0xFF3A3F45), Color(0xFF8CC4EC), Color(0xFF10202C))
val LocalPalette = staticCompositionLocalOf { LIGHT }

@Composable fun AppTheme(dark: Boolean = isSystemInDarkTheme(), contents: @Composable () -> Unit) =
    CompositionLocalProvider(LocalPalette provides if (dark) DARK else LIGHT) { key(LanguageChoice.state) { contents() } }

@Composable fun Label(text: String, modifier: Modifier = Modifier, large: Int = 15, isBold: Boolean = false, tint: Color = LocalPalette.current.text, rows: Int = Int.MAX_VALUE) =
    BasicText(text, modifier, TextStyle(color = tint, fontSize = large.sp, lineHeight = (large * 1.4).sp, fontWeight = if (isBold) FontWeight.SemiBold else FontWeight.Normal),
        maxLines = rows, overflow = TextOverflow.Ellipsis)

/** Tappable chip: filter, genre, tag, author, series. */
@Composable fun Chip(text: String, enabled: Boolean = false, key: String = text, onTap: () -> Unit) {
    val f = LocalPalette.current; val form = RoundedCornerShape(16.dp)
    Box(Modifier.testTag(key).clip(form).background(if (enabled) f.accent else f.surface).border(1.dp, if (enabled) f.accent else f.edgeLine, form)
        .clickable(onClick = onTap).padding(horizontal = 12.dp, vertical = 6.dp)) { Label(text, large = 14, tint = if (enabled) f.onAccent else f.text, rows = 1) }
}

@Composable fun InputLine(value: String, placeholder: String, key: String, modifier: Modifier = Modifier, isMultiline: Boolean = false, onValueChange: (String) -> Unit) {
    val f = LocalPalette.current; val form = RoundedCornerShape(8.dp)
    BasicTextField(value, onValueChange, modifier.testTag(key), singleLine = !isMultiline, textStyle = TextStyle(color = f.text, fontSize = 16.sp), cursorBrush = SolidColor(f.accent),
        decorationBox = { field -> Box(Modifier.background(f.surface, form).border(1.dp, f.edgeLine, form).padding(12.dp, 10.dp), Alignment.CenterStart) {
            if (value.isEmpty()) Label(placeholder, large = 16, tint = f.muted, rows = 1); field() } })
}

@Composable fun EdgeLine() = Box(Modifier.fillMaxWidth().height(1.dp).background(LocalPalette.current.edgeLine))

/** Most recently shown covers, so that they are not read again every time while scrolling (file names are unique per image). */
private const val MAX_PICTURES = 80
private val pictures = LinkedHashMap<String, ImageBitmap>()
val LocalPictures = staticCompositionLocalOf<suspend (String) -> ByteArray?> { { null } }

/** Cover or empty area with the initial letter. */
@Composable fun Cover(file: String, title: String, width: Dp, modifier: Modifier = Modifier) {
    val load = LocalPictures.current; val f = LocalPalette.current
    val picture by produceState(pictures[file], file) {
        value = pictures[file]
        if (value == null && file.isNotEmpty()) value = load(file)?.let { d -> runCatching { d.decodeToImageBitmap() }.getOrNull() }?.also { b ->
            pictures[file] = b; if (pictures.size > MAX_PICTURES) pictures.remove(pictures.keys.first()) }
    }
    val form = RoundedCornerShape(3.dp)
    Box(modifier.width(width).height(width * 1.5f).clip(form).background(f.edgeLine), Alignment.Center) {
        val b = picture
        if (b != null) Image(b, "Cover: $title", Modifier.fillMaxSize(), contentScale = ContentScale.Fit, filterQuality = FilterQuality.Medium)
        else Label(title.take(1), large = (width.value / 2.6f).toInt(), tint = f.muted)
    }
}
